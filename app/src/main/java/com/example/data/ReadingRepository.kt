package com.example.data

import com.example.data.model.ReadingBundle
import com.example.data.model.ReadingOption
import com.example.data.model.ReadingSection
import com.example.data.network.UsccbScraper
import com.example.data.room.DailyReading
import com.example.data.room.ReadingDao
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ReadingRepository(private val dao: ReadingDao) {
    companion object {
        /**
         * Bump when the USCCB scraper/parser output format changes (e.g. site markup changes)
         * or when newly cached fields must be populated (v2: celebration options / optionId).
         * Older cached rows are re-downloaded instead of showing stale or badly formatted text.
         */
        const val PARSE_VERSION = 2
    }

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val type = Types.newParameterizedType(List::class.java, ReadingSection::class.java)
    private val adapter = moshi.adapter<List<ReadingSection>>(type)
    private val optionsType = Types.newParameterizedType(List::class.java, ReadingOption::class.java)
    private val optionsAdapter = moshi.adapter<List<ReadingOption>>(optionsType)

    fun getFavoriteReadings(): Flow<List<DailyReading>> = dao.getFavoriteReadings()

    fun getCachedCount(): Flow<Int> = dao.getCachedReadingsCount()

    suspend fun isDateCached(dateCode: String): Boolean = withContext(Dispatchers.IO) {
        val reading = dao.getReadingByDateDirect(dateCode)
        reading != null && reading.contentJson.isNotBlank()
    }

    suspend fun toggleFavorite(dateCode: String) = withContext(Dispatchers.IO) {
        val current = dao.getReadingByDateDirect(dateCode)
        if (current != null) {
            dao.updateFavorite(dateCode, !current.isFavorite)
        }
    }

    fun isFavorite(dateCode: String): Flow<Boolean> = flow {
        dao.getReadingForDate(dateCode).collect {
            emit(it?.isFavorite == true)
        }
    }

    fun getReadings(
        dateCode: String,
        displayDate: String,
        forceRefresh: Boolean = false,
        optionId: String? = null
    ): Flow<Result<ReadingBundle>> = flow {
        // 1. Check local persistent SQLite cache in Room first
        val localReading = dao.getReadingByDateDirect(dateCode)
        if (localReading != null && localReading.contentJson.isNotBlank() && !forceRefresh && localReading.parseVersion >= PARSE_VERSION) {
            val cached = localToBundle(localReading)
            if (cached != null) {
                emit(Result.success(cached))
                return@flow
            }
        }

        // 2. Fetch from USCCB network (optionId selects one celebration on multi-Mass days)
        val result: Result<ReadingBundle> = try {
            val bundle = UsccbScraper.fetchReadings(dateCode, optionId)
            dao.insertReading(
                DailyReading(
                    date = dateCode,
                    title = bundle.title,
                    lectionary = bundle.lectionary,
                    contentJson = adapter.toJson(bundle.sections),
                    isFavorite = localReading?.isFavorite ?: false,
                    parseVersion = PARSE_VERSION,
                    optionId = bundle.selectedOptionId ?: "",
                    optionsJson = optionsAdapter.toJson(bundle.options)
                )
            )
            Result.success(bundle)
        } catch (e: Exception) {
            // 3. Fallback to local cache if network failed
            val fallback = localReading?.let { localToBundle(it) }
            fallback?.let { Result.success(it) } ?: Result.failure(
                Exception(
                    "Sin conexión a internet y las lecturas de este día aún no se encuentran en la memoria local.\n\n" +
                            "Conéctate a una red wifi o de datos móviles para descargarlas y guardarlas en tu dispositivo."
                )
            )
        }

        emit(result)
    }

    /**
     * Downloads and stores the readings of a date (optionally one celebration of a multi-Mass day)
     * if they aren't already cached. Used by the "Solemnidades" section.
     */
    suspend fun ensureCached(dateCode: String, optionId: String? = null): Boolean = withContext(Dispatchers.IO) {
        val local = dao.getReadingByDateDirect(dateCode)
        val isFresh = local != null && local.contentJson.isNotBlank() && local.parseVersion >= PARSE_VERSION &&
                (optionId == null || local.optionId.equals(optionId, ignoreCase = true))
        if (isFresh) return@withContext true
        try {
            val bundle = UsccbScraper.fetchReadings(dateCode, optionId)
            dao.insertReading(
                DailyReading(
                    date = dateCode,
                    title = bundle.title,
                    lectionary = bundle.lectionary,
                    contentJson = adapter.toJson(bundle.sections),
                    isFavorite = local?.isFavorite ?: false,
                    parseVersion = PARSE_VERSION,
                    optionId = bundle.selectedOptionId ?: "",
                    optionsJson = optionsAdapter.toJson(bundle.options)
                )
            )
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun localToBundle(row: DailyReading): ReadingBundle? {
        val sections = try {
            adapter.fromJson(row.contentJson)
        } catch (_: Exception) {
            null
        }
        if (sections.isNullOrEmpty()) return null
        val options = try {
            if (row.optionsJson.isBlank()) emptyList() else optionsAdapter.fromJson(row.optionsJson) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        return ReadingBundle(
            title = row.title,
            lectionary = row.lectionary,
            sections = sections,
            options = options,
            selectedOptionId = row.optionId.ifBlank { null }
        )
    }

    /**
     * Pre-fetches and saves readings for a full week backwards and forwards (-7 to +7 days, 15 days total).
     * All retrieved readings are permanently stored in Room SQLite storage so they survive app restarts and reboots.
     */
    suspend fun prefetchWeekRange(
        baseDate: Date = Date(),
        onProgress: ((cachedCount: Int, total: Int) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        val calendar = Calendar.getInstance()
        val dateFormat = SimpleDateFormat("MMddyy", Locale.US)

        // Day offsets prioritizing immediate surroundings:
        // Today (0), tomorrow (+1), yesterday (-1), and progressively outward to +7 and -7 days
        val offsets = listOf(0, 1, -1, 2, -2, 3, -3, 4, -4, 5, -5, 6, -6, 7, -7)
        var count = 0

        for (offset in offsets) {
            calendar.time = baseDate
            calendar.add(Calendar.DAY_OF_MONTH, offset)
            val code = dateFormat.format(calendar.time)

            // If already cached in Room with valid, up-to-date content, skip downloading
            val existing = dao.getReadingByDateDirect(code)
            if (existing != null && existing.contentJson.isNotBlank() && existing.parseVersion >= PARSE_VERSION) {
                count++
                onProgress?.invoke(count, offsets.size)
                continue
            }

            // Fetch from network and save to Room
            try {
                val bundle = UsccbScraper.fetchReadings(code)
                if (bundle.sections.isNotEmpty()) {
                    dao.insertReading(
                        DailyReading(
                            date = code,
                            title = bundle.title,
                            lectionary = bundle.lectionary,
                            contentJson = adapter.toJson(bundle.sections),
                            isFavorite = existing?.isFavorite ?: false,
                            parseVersion = PARSE_VERSION,
                            optionId = bundle.selectedOptionId ?: "",
                            optionsJson = optionsAdapter.toJson(bundle.options)
                        )
                    )
                }
                count++
                onProgress?.invoke(count, offsets.size)
                // Polite delay between network calls to avoid hitting rate limits
                delay(200)
            } catch (e: Exception) {
                // If a day fails (e.g. no internet or USCCB error), continue silently with other days
            }
        }
    }
}
