package com.example.data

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
         * Bump when the USCCB scraper/parser output format changes (e.g. site markup changes).
         * Older cached rows are re-downloaded instead of showing badly formatted text.
         */
        const val PARSE_VERSION = 1
    }

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val type = Types.newParameterizedType(List::class.java, ReadingSection::class.java)
    private val adapter = moshi.adapter<List<ReadingSection>>(type)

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
        forceRefresh: Boolean = false
    ): Flow<Result<Triple<String, String, List<ReadingSection>>>> = flow {
        // 1. Check local persistent SQLite cache in Room first
        val localReading = dao.getReadingByDateDirect(dateCode)
        if (localReading != null && localReading.contentJson.isNotBlank() && !forceRefresh && localReading.parseVersion >= PARSE_VERSION) {
            val sections = try {
                adapter.fromJson(localReading.contentJson)
            } catch (e: Exception) {
                null
            }
            if (!sections.isNullOrEmpty()) {
                emit(Result.success(Triple(localReading.title, localReading.lectionary, sections)))
                return@flow
            }
        }

        // 2. Fetch from USCCB network
        val result: Result<Triple<String, String, List<ReadingSection>>> = try {
            val (title, lectionary, sections) = UsccbScraper.fetchReadings(dateCode)
            val json = adapter.toJson(sections)
            val isFav = localReading?.isFavorite ?: false
            dao.insertReading(
                DailyReading(
                    date = dateCode,
                    title = title,
                    lectionary = lectionary,
                    contentJson = json,
                    isFavorite = isFav,
                    parseVersion = PARSE_VERSION
                )
            )
            Result.success(Triple(title, lectionary, sections))
        } catch (e: Exception) {
            // 3. Fallback to local cache if network failed
            var fallbackSuccess: Result<Triple<String, String, List<ReadingSection>>>? = null
            if (localReading != null && localReading.contentJson.isNotBlank()) {
                val sections = try {
                    adapter.fromJson(localReading.contentJson)
                } catch (_: Exception) {
                    null
                }
                if (!sections.isNullOrEmpty()) {
                    fallbackSuccess = Result.success(Triple(localReading.title, localReading.lectionary, sections))
                }
            }

            fallbackSuccess ?: Result.failure(
                Exception(
                    "Sin conexión a internet y las lecturas de este día aún no se encuentran en la memoria local.\n\n" +
                            "Conéctate a una red wifi o de datos móviles para descargarlas y guardarlas en tu dispositivo."
                )
            )
        }

        emit(result)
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
                val (title, lectionary, sections) = UsccbScraper.fetchReadings(code)
                if (sections.isNotEmpty()) {
                    val json = adapter.toJson(sections)
                    dao.insertReading(
                        DailyReading(
                            date = code,
                            title = title,
                            lectionary = lectionary,
                            contentJson = json,
                            isFavorite = existing?.isFavorite ?: false,
                            parseVersion = PARSE_VERSION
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
