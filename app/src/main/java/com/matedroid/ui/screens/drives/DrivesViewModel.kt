package com.matedroid.ui.screens.drives

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matedroid.data.api.models.DriveData
import com.matedroid.data.api.models.Units
import com.matedroid.data.local.SettingsDataStore
import com.matedroid.data.repository.ApiResult
import com.matedroid.data.repository.TeslamateRepository
import com.matedroid.domain.DriveRouteRepository
import com.matedroid.domain.LocalDayBoundaries
import com.matedroid.domain.isSignificant
import com.matedroid.R
import android.content.Context
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.osmdroid.util.GeoPoint
import java.time.LocalDate
import java.util.Locale
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import com.matedroid.ui.screens.common.ChartGranularity
import com.matedroid.ui.screens.common.DateFilter
import com.matedroid.ui.screens.common.buildTimeSeries

enum class DriveDistanceFilter(
    val maxDistanceKm: Double?,
    val minDistanceKm: Double?
) {
    ALL(null, null),
    COMMUTE(10.0, null),           // < 10 km / 6 mi
    DAY_TRIP(100.0, 10.0),         // 10-100 km / 6-60 mi
    ROAD_TRIP(null, 100.0);        // > 100 km / 60 mi
}

data class DriveChartData(
    val label: String,
    val count: Int,
    val totalDistance: Double,
    val totalDurationMin: Int,
    val maxSpeed: Int,
    val sortKey: Long
)


data class DrivesUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    // Set while a filter-driven reload is in flight. Distinct from `isLoading`,
    // which intentionally stays false on filter change to avoid the full-screen
    // flash. Drives a centered overlay spinner that lets the existing list show
    // through.
    val isFilterLoading: Boolean = false,
    val drives: List<DriveData> = emptyList(),
    val chartData: List<DriveChartData> = emptyList(),
    val chartGranularity: ChartGranularity = ChartGranularity.MONTHLY,
    val error: String? = null,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val summary: DrivesSummary = DrivesSummary(),
    val units: Units? = null,
    val distanceFilter: DriveDistanceFilter = DriveDistanceFilter.ALL,
    val dateFilter: DateFilter = DateFilter.LAST_7_DAYS,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null,
    val scrollPosition: Int = 0,
    val scrollOffset: Int = 0
)

/** State of the map with all the listed drives. Kept apart from [DrivesUiState]: it updates per route. */
data class DrivesMapUiState(
    val isLoading: Boolean = true,
    val routes: List<List<GeoPoint>> = emptyList(),
    /** Drives looked up so far, out of [requestedCount]. */
    val processedCount: Int = 0,
    val requestedCount: Int = 0,
    /** Every listed drive, including those beyond the map's limit. */
    val driveCount: Int = 0
)

data class DrivesSummary(
    val totalDrives: Int = 0,
    val totalDistanceKm: Double = 0.0,
    val totalDurationMin: Int = 0,
    val avgDistancePerDrive: Double = 0.0,
    val avgDurationPerDrive: Int = 0,
    val maxSpeedKmh: Int = 0
)

@HiltViewModel
class DrivesViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: TeslamateRepository,
    private val settingsDataStore: SettingsDataStore,
    private val driveRouteRepository: DriveRouteRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(restoreInitialState(savedStateHandle))
    val uiState: StateFlow<DrivesUiState> = _uiState.asStateFlow()

    private val _mapState = MutableStateFlow(DrivesMapUiState())
    val mapState: StateFlow<DrivesMapUiState> = _mapState.asStateFlow()

    private var routesJob: Job? = null
    private var isMapShown: Boolean = false

    private var carId: Int? = null
    private var showShortDrivesCharges: Boolean = false
    private var allDrives: List<DriveData> = emptyList()
    private var isInitialized: Boolean = false

    companion object {
        /** Each route not yet cached is a request, so "All time" cannot ask for thousands. */
        internal const val MAX_MAP_DRIVES = 200
        private const val MAX_PARALLEL_ROUTE_REQUESTS = 4

        private const val KEY_DATE_FILTER = "filter_date"
        private const val KEY_DISTANCE_FILTER = "filter_distance"
        private const val KEY_CUSTOM_START = "filter_custom_start"
        private const val KEY_CUSTOM_END = "filter_custom_end"

        private fun restoreInitialState(handle: SavedStateHandle): DrivesUiState {
            val dateFilter = handle.get<String>(KEY_DATE_FILTER)
                ?.let { runCatching { DateFilter.valueOf(it) }.getOrNull() }
                ?: DateFilter.LAST_7_DAYS
            val distanceFilter = handle.get<String>(KEY_DISTANCE_FILTER)
                ?.let { runCatching { DriveDistanceFilter.valueOf(it) }.getOrNull() }
                ?: DriveDistanceFilter.ALL
            val customStart = handle.get<String>(KEY_CUSTOM_START)
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val customEnd = handle.get<String>(KEY_CUSTOM_END)
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            return DrivesUiState(
                dateFilter = dateFilter,
                distanceFilter = distanceFilter,
                customStartDate = customStart,
                customEndDate = customEnd
            )
        }
    }

    fun setCarId(id: Int) {
        if (carId == id && isInitialized) {
            // Already initialized with this car, don't reload
            return
        }
        carId = id
        loadUnits(id)

        // Only apply restored (or default) filter on first initialization. CUSTOM
        // needs the explicit date pair — setDateFilter is a no-op for CUSTOM.
        if (!isInitialized) {
            isInitialized = true
            val state = _uiState.value
            val customStart = state.customStartDate
            val customEnd = state.customEndDate
            if (state.dateFilter == DateFilter.CUSTOM && customStart != null && customEnd != null) {
                setCustomDateRange(customStart, customEnd)
            } else {
                setDateFilter(state.dateFilter)
            }
        }
    }

    fun setDateFilter(filter: DateFilter) {
        if (filter == DateFilter.CUSTOM) return
        val endDate = LocalDate.now()
        val startDate = filter.days?.let { days ->
            if (days > 0) endDate.minusDays(days - 1) else endDate
        }
        _uiState.update { it.copy(
            dateFilter = filter,
            startDate = startDate,
            endDate = if (filter.days != null) endDate else null,
            customStartDate = null,
            customEndDate = null
        )}
        savedStateHandle[KEY_DATE_FILTER] = filter.name
        savedStateHandle[KEY_CUSTOM_START] = null
        savedStateHandle[KEY_CUSTOM_END] = null
        loadDrives(startDate, if (filter.days != null) endDate else null)
    }

    fun setCustomDateRange(start: LocalDate, end: LocalDate) {
        _uiState.update { it.copy(
            dateFilter = DateFilter.CUSTOM,
            startDate = start,
            endDate = end,
            customStartDate = start,
            customEndDate = end
        )}
        savedStateHandle[KEY_DATE_FILTER] = DateFilter.CUSTOM.name
        savedStateHandle[KEY_CUSTOM_START] = start.toString()
        savedStateHandle[KEY_CUSTOM_END] = end.toString()
        loadDrives(start, end)
    }

    fun saveScrollPosition(index: Int, offset: Int) {
        _uiState.update { it.copy(scrollPosition = index, scrollOffset = offset) }
    }

    fun setDistanceFilter(filter: DriveDistanceFilter) {
        _uiState.update { it.copy(distanceFilter = filter) }
        savedStateHandle[KEY_DISTANCE_FILTER] = filter.name
        applyFiltersAndUpdateState()
    }

    /** The map is on screen: from now on its routes follow the listed drives. */
    fun onMapShown() {
        if (isMapShown) return
        isMapShown = true
        loadRoutes()
    }

    fun refresh() {
        carId?.let {
            _uiState.update { it.copy(isRefreshing = true) }
            val state = _uiState.value
            loadDrives(state.startDate, state.endDate)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    private fun loadUnits(carId: Int) {
        viewModelScope.launch {
            when (val result = repository.getCarStatus(carId)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(units = result.data.units) }
                }
                is ApiResult.Error -> { /* ignore, units will default to metric */ }
            }
        }
    }

    private fun loadDrives(startDate: LocalDate? = null, endDate: LocalDate? = null) {
        val id = carId ?: return

        viewModelScope.launch {
            val state = _uiState.value
            // Only show the full-screen spinner on the true initial load — i.e. when
            // we've never successfully fetched any data yet. Using state.drives (the
            // filtered view) would trip the spinner whenever the active distance
            // filter happened to zero out the list, flashing the whole screen on
            // every date-range change.
            val isInitial = !state.isRefreshing && allDrives.isEmpty()
            _uiState.update {
                it.copy(
                    isLoading = if (isInitial) true else it.isLoading,
                    // Filter-driven reloads (when we already have data and aren't
                    // pull-to-refresh-ing) get a non-blocking overlay spinner
                    // instead. Set here, cleared in the success/error tail.
                    isFilterLoading = !isInitial && !state.isRefreshing,
                )
            }

            // Load the display setting
            showShortDrivesCharges = settingsDataStore.showShortDrivesCharges.first()

            // Local-day RFC3339 boundaries (see LocalDayBoundaries for why not UTC).
            val startDateStr = startDate?.let { LocalDayBoundaries.startOfDay(it) }
            val endDateStr = endDate?.let { LocalDayBoundaries.endOfDay(it) }

            when (val result = repository.getDrives(id, startDateStr, endDateStr)) {
                is ApiResult.Success -> {
                    allDrives = result.data
                    val granularity = determineGranularity(startDate, endDate)

                    _uiState.update {
                        it.copy(
                            chartGranularity = granularity,
                            error = null
                        )
                    }

                    applyFiltersAndUpdateState()
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isFilterLoading = false,
                            error = result.message
                        )
                    }
                }
            }
        }
    }

    private fun applyFiltersAndUpdateState() {
        val state = _uiState.value
        val distanceFilter = state.distanceFilter
        val granularity = state.chartGranularity

        // First apply short drives filter (see ShortEntryFilter for the shared rule)
        var filteredDrives = if (showShortDrivesCharges) {
            allDrives
        } else {
            allDrives.filter { it.isSignificant() }
        }

        // Apply distance filter for list display
        val displayDrives = filteredDrives.filter { drive ->
            val distance = drive.distance ?: 0.0
            val minOk = distanceFilter.minDistanceKm?.let { distance >= it } ?: true
            val maxOk = distanceFilter.maxDistanceKm?.let { distance < it } ?: true
            minOk && maxOk
        }

        // Apply distance filter to all drives for summary/charts (include short drives)
        val drivesForStats = allDrives.filter { drive ->
            val distance = drive.distance ?: 0.0
            val minOk = distanceFilter.minDistanceKm?.let { distance >= it } ?: true
            val maxOk = distanceFilter.maxDistanceKm?.let { distance < it } ?: true
            minOk && maxOk
        }

        // Calculate summary and chart data from filtered drives
        val summary = calculateSummary(drivesForStats)
        val chartData = calculateChartData(drivesForStats, granularity, state.startDate)

        _uiState.update {
            it.copy(
                isLoading = false,
                isRefreshing = false,
                isFilterLoading = false,
                drives = displayDrives,
                summary = summary,
                chartData = chartData
            )
        }
        loadRoutes()
    }

    /** Draws the cached routes straight away, then downloads the missing ones, newest first. */
    private fun loadRoutes() {
        val id = carId ?: return
        if (!isMapShown) return
        val listed = _uiState.value.drives
        val drives = listed.take(MAX_MAP_DRIVES)

        routesJob?.cancel()
        routesJob = viewModelScope.launch {
            val cached = driveRouteRepository.getCachedRoutes(id, drives)
            val missing = drives.filter { it.driveId !in cached }
            _mapState.value = DrivesMapUiState(
                isLoading = missing.isNotEmpty(),
                routes = drives.mapNotNull { cached[it.driveId]?.takeIf(::isDrawable) },
                processedCount = cached.size,
                requestedCount = drives.size,
                driveCount = listed.size
            )
            if (missing.isEmpty()) return@launch

            val permits = Semaphore(MAX_PARALLEL_ROUTE_REQUESTS)
            val fetched = missing.map { drive ->
                async {
                    val route = permits.withPermit { driveRouteRepository.fetchRoute(id, drive) }
                    _mapState.update { it.copy(processedCount = it.processedCount + 1) }
                    drive.driveId to route
                }
            }.awaitAll().toMap()

            _mapState.update { state ->
                state.copy(
                    isLoading = false,
                    routes = drives.mapNotNull {
                        (cached[it.driveId] ?: fetched[it.driveId])?.takeIf(::isDrawable)
                    }
                )
            }
        }
    }

    private fun isDrawable(route: List<GeoPoint>): Boolean = route.size >= 2

    private fun determineGranularity(startDate: LocalDate?, endDate: LocalDate?): ChartGranularity {
        if (startDate == null || endDate == null) return ChartGranularity.MONTHLY
        val days = ChronoUnit.DAYS.between(startDate, endDate)
        return when {
            days <= 30 -> ChartGranularity.DAILY
            days <= 90 -> ChartGranularity.WEEKLY
            else -> ChartGranularity.MONTHLY
        }
    }

    private fun calculateChartData(drives: List<DriveData>, granularity: ChartGranularity, startDate: LocalDate?): List<DriveChartData> =
        buildTimeSeries(
            items = drives,
            granularity = granularity,
            startDate = startDate,
            resources = appContext.resources,
            dateOf = { it.startDate },
        ) { label, sortKey, bucket ->
            createChartPoint(label = label, sortKey = sortKey, drives = bucket)
        }

    // Helper function to centralize chart data creation
    private fun createChartPoint(label: String, sortKey: Long, drives: List<DriveData>): DriveChartData {
        return DriveChartData(
            label = label,
            count = drives.size,
            totalDistance = drives.sumOf { it.distance ?: 0.0 },
            totalDurationMin = drives.sumOf { it.durationMin ?: 0 },
            maxSpeed = drives.maxOfOrNull { it.speedMax ?: 0 } ?: 0,
            sortKey = sortKey
        )
    }

    private fun calculateSummary(drives: List<DriveData>): DrivesSummary {
        if (drives.isEmpty()) return DrivesSummary()

        val totalDistance = drives.sumOf { it.distance ?: 0.0 }
        val totalDuration = drives.sumOf { it.durationMin ?: 0 }
        val maxSpeed = drives.mapNotNull { it.speedMax }.maxOrNull() ?: 0
        val count = drives.size

        return DrivesSummary(
            totalDrives = count,
            totalDistanceKm = totalDistance,
            totalDurationMin = totalDuration,
            avgDistancePerDrive = if (count > 0) totalDistance / count else 0.0,
            avgDurationPerDrive = if (count > 0) totalDuration / count else 0,
            maxSpeedKmh = maxSpeed
        )
    }
}
