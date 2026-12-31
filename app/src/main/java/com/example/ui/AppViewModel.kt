package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ReadingRepository
import com.example.data.model.ReadingOption
import com.example.data.model.ReadingSection
import com.example.data.model.Solemnity
import com.example.data.model.SolemnityCalendar
import com.example.data.model.diagnoseSections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/** One entry of the "Solemnidades" screen with its offline-cache status. */
data class SolemnityItem(
    val solemnity: Solemnity,
    val cached: Boolean = false
)

data class SolemnityProgress(val done: Int, val total: Int)

sealed class ReadingUiState {
    object Loading : ReadingUiState()
    data class Success(
        val title: String,
        val lectionary: String,
        val sections: List<ReadingSection>,
        val dateDisplay: String,
        val isOfflineCached: Boolean = true,
        val options: List<ReadingOption> = emptyList(),
        val selectedOptionId: String? = null,
        val warnings: List<String> = emptyList()
    ) : ReadingUiState()
    data class Error(val message: String) : ReadingUiState()
}

class AppViewModel(private val repository: ReadingRepository) : ViewModel() {
    private val _uiState = MutableStateFlow<ReadingUiState>(ReadingUiState.Loading)
    val uiState: StateFlow<ReadingUiState> = _uiState.asStateFlow()

    private val _currentDate = MutableStateFlow(Date())
    val currentDate: StateFlow<Date> = _currentDate.asStateFlow()

    private val _isFavorite = MutableStateFlow(false)
    val isFavorite: StateFlow<Boolean> = _isFavorite.asStateFlow()

    private val _favoriteReadings = MutableStateFlow<List<com.example.data.room.DailyReading>>(emptyList())
    val favoriteReadings: StateFlow<List<com.example.data.room.DailyReading>> = _favoriteReadings.asStateFlow()

    private val _fontSizeOffset = MutableStateFlow(0) // -2, 0, +2, +4, +6 sp
    val fontSizeOffset: StateFlow<Int> = _fontSizeOffset.asStateFlow()

    private val _cachedCount = MutableStateFlow(0)
    val cachedCount: StateFlow<Int> = _cachedCount.asStateFlow()

    private val _isCurrentDateCached = MutableStateFlow(false)
    val isCurrentDateCached: StateFlow<Boolean> = _isCurrentDateCached.asStateFlow()

    private val _isPrefetching = MutableStateFlow(false)
    val isPrefetching: StateFlow<Boolean> = _isPrefetching.asStateFlow()

    fun increaseFontSize() {
        if (_fontSizeOffset.value < 6) {
            _fontSizeOffset.value += 2
        }
    }

    fun decreaseFontSize() {
        if (_fontSizeOffset.value > -4) {
            _fontSizeOffset.value -= 2
        }
    }

    fun nextDay() {
        val cal = Calendar.getInstance()
        cal.time = _currentDate.value
        cal.add(Calendar.DAY_OF_MONTH, 1)
        setDate(cal.time)
    }

    fun previousDay() {
        val cal = Calendar.getInstance()
        cal.time = _currentDate.value
        cal.add(Calendar.DAY_OF_MONTH, -1)
        setDate(cal.time)
    }

    fun setToday() {
        setDate(Date())
    }

    fun toggleFavorite() {
        viewModelScope.launch {
            val formatCode = SimpleDateFormat("MMddyy", Locale.US).format(_currentDate.value)
            repository.toggleFavorite(formatCode)
            _isFavorite.value = !_isFavorite.value
        }
    }

    init {
        // 1. Immediately fetch today's readings so the user has immediate access
        fetchReadings(Date())

        // 2. Observe favorite readings reactive updates
        viewModelScope.launch {
            repository.getFavoriteReadings().collect { favorites ->
                _favoriteReadings.value = favorites
            }
        }

        // 3. Observe total cached readings count in Room database
        viewModelScope.launch {
            repository.getCachedCount().collect { count ->
                _cachedCount.value = count
            }
        }

        // 4. Background prefetch: Automatically download and save 1 full week backwards
        // and 1 full week forwards (-7 to +7 days, 15 days total) into Room.
        // Data is persistently stored in SQLite so it survives device power-off and restart.
        viewModelScope.launch(Dispatchers.IO) {
            _isPrefetching.value = true
            try {
                repository.prefetchWeekRange(Date())
            } finally {
                _isPrefetching.value = false
                checkCurrentDateCacheStatus(_currentDate.value)
            }
        }
    }

    fun setDate(date: Date) {
        _currentDate.value = date
        checkCurrentDateCacheStatus(date)
        fetchReadings(date)
    }

    fun refreshCurrentDate() {
        val selected = (uiState.value as? ReadingUiState.Success)?.selectedOptionId
        fetchReadings(_currentDate.value, forceRefresh = true, optionId = selected)
    }

    /** Switches to another celebration of the same day (Christmas Vigil / Midnight / Dawn / Day...). */
    fun selectOption(optionId: String) {
        val current = _uiState.value
        if (current is ReadingUiState.Success && current.selectedOptionId.equals(optionId, ignoreCase = true)) return
        fetchReadings(_currentDate.value, forceRefresh = true, optionId = optionId)
    }

    fun setDateFromCode(dateCode: String) {
        try {
            val date = SimpleDateFormat("MMddyy", Locale.US).parse(dateCode)
            if (date != null) {
                setDate(date)
            }
        } catch (e: Exception) {
            // fallback
        }
    }

    private fun checkCurrentDateCacheStatus(date: Date) {
        viewModelScope.launch(Dispatchers.IO) {
            val formatCode = SimpleDateFormat("MMddyy", Locale.US).format(date)
            _isCurrentDateCached.value = repository.isDateCached(formatCode)
        }
    }

    // ---------------------------------------------------------------- Solemnidades

    private val _solemnityItems = MutableStateFlow<List<SolemnityItem>>(emptyList())
    val solemnityItems: StateFlow<List<SolemnityItem>> = _solemnityItems.asStateFlow()

    private val _solemnityProgress = MutableStateFlow<SolemnityProgress?>(null)
    val solemnityProgress: StateFlow<SolemnityProgress?> = _solemnityProgress.asStateFlow()

    private var solemnityJob: Job? = null

    /**
     * Builds the solemnities of [year] and downloads (in the background, one by one) any reading
     * that isn't cached yet, so the whole list stays available offline.
     */
    fun loadSolemnities(year: Int) {
        solemnityJob?.cancel()
        solemnityJob = viewModelScope.launch(Dispatchers.IO) {
            val base = SolemnityCalendar.forYear(year).map {
                SolemnityItem(it, repository.isDateCached(it.dateCode))
            }
            _solemnityItems.value = base

            val pending = base.filter { !it.cached }
            _solemnityProgress.value = SolemnityProgress(0, pending.size)
            if (pending.isEmpty()) return@launch

            var done = 0
            for (item in pending) {
                repository.ensureCached(item.solemnity.dateCode, item.solemnity.optionId)
                done++
                _solemnityProgress.value = SolemnityProgress(done, pending.size)
                val code = item.solemnity.dateCode
                _solemnityItems.value = _solemnityItems.value.map {
                    if (it.solemnity.dateCode == code) it.copy(cached = repository.isDateCached(code)) else it
                }
                delay(120)
            }
        }
    }

    /** Opens a solemnity; optionId picks e.g. the Ascension among that day's celebrations. */
    fun openSolemnity(dateCode: String, optionId: String?) {
        val date = try {
            SimpleDateFormat("MMddyy", Locale.US).parse(dateCode)
        } catch (e: Exception) {
            null
        } ?: return
        _currentDate.value = date
        checkCurrentDateCacheStatus(date)
        if (optionId != null) {
            fetchReadings(date, forceRefresh = true, optionId = optionId)
        } else {
            fetchReadings(date)
        }
    }

    private fun fetchReadings(date: Date, forceRefresh: Boolean = false, optionId: String? = null) {
        _uiState.value = ReadingUiState.Loading
        viewModelScope.launch {
            val formatCode = SimpleDateFormat("MMddyy", Locale.US).format(date)
            val formatDisplay = SimpleDateFormat("EEEE, d 'de' MMMM yyyy", Locale.forLanguageTag("es-ES")).format(date)
            
            repository.getReadings(formatCode, formatDisplay, forceRefresh, optionId).collect { result ->
                result.onSuccess { bundle ->
                    val isCached = repository.isDateCached(formatCode)
                    _isCurrentDateCached.value = isCached
                    _uiState.value = ReadingUiState.Success(
                        title = bundle.title,
                        lectionary = bundle.lectionary,
                        sections = bundle.sections,
                        dateDisplay = formatDisplay,
                        isOfflineCached = isCached,
                        options = bundle.options,
                        selectedOptionId = bundle.selectedOptionId,
                        warnings = diagnoseSections(bundle.sections)
                    )
                    launch {
                        repository.isFavorite(formatCode).collect { isFav ->
                            _isFavorite.value = isFav
                        }
                    }
                }.onFailure {
                    _isCurrentDateCached.value = false
                    _uiState.value = ReadingUiState.Error(
                        "No se pudieron cargar las lecturas de este día.\n\n" +
                                "Modo sin conexión: ${it.localizedMessage ?: it.message}"
                    )
                }
            }
        }
    }
}
