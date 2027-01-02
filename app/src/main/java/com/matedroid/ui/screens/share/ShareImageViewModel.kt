package com.matedroid.ui.screens.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.matedroid.R
import com.matedroid.data.api.models.CarData
import com.matedroid.data.api.models.DriveData
import com.matedroid.data.api.models.Units
import com.matedroid.data.local.SettingsDataStore
import com.matedroid.data.local.dao.AggregateDao
import com.matedroid.data.local.dao.ChargeSummaryDao
import com.matedroid.data.local.dao.DriveSummaryDao
import com.matedroid.data.local.dao.GeocodeCacheDao
import com.matedroid.data.local.entity.DriveSummary
import com.matedroid.data.model.Currency
import com.matedroid.data.repository.ApiResult
import com.matedroid.data.repository.StatsRepository
import com.matedroid.data.repository.TeslamateRepository
import com.matedroid.data.sync.toDriveSummary
import com.matedroid.domain.DriveRouteRepository
import com.matedroid.domain.UnitSystem
import com.matedroid.domain.model.CarImageResolver
import com.matedroid.domain.model.CarStats
import com.matedroid.domain.model.UnitFormatter
import com.matedroid.domain.model.YearFilter
import com.matedroid.domain.share.RoutePrivacy
import com.matedroid.domain.share.ShareContent
import com.matedroid.domain.share.ShareFormat
import com.matedroid.domain.share.ShareItem
import com.matedroid.domain.share.ShareKind
import com.matedroid.domain.share.ShareOptions
import com.matedroid.domain.share.ShareOptionsStore
import com.matedroid.domain.share.SharePlaces
import com.matedroid.ui.navigation.Screen
import com.matedroid.ui.screens.charges.ChargeStatsCalculator
import com.matedroid.ui.screens.stats.buildRecordRows
import com.matedroid.util.formatDuration
import com.matedroid.util.formatMedium
import com.matedroid.util.formatMediumNoYear
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import java.io.File
import java.io.IOException
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

data class ShareImageUiState(
    val options: ShareOptions = ShareOptions(),
    val availableItems: Set<ShareItem> = emptySet(),
    val preview: Bitmap? = null,
    /** [preview] no longer matches the options or the routes; a new one is on its way. */
    val isStale: Boolean = true,
    /** Routes looked up so far, out of [routeCount]. */
    val routesLoaded: Int = 0,
    val routeCount: Int = 0,
    val isLoadingRoutes: Boolean = true,
    val failedRoutes: Int = 0,
    /** Hiding the ends left nothing of the route to draw. */
    val isRouteHidden: Boolean = false,
    /** Nothing to share: the drives could not be found, here or on the server. */
    val isEmpty: Boolean = false,
    /** False for a summary, which has no map and so nothing to hide on it. */
    val hasMap: Boolean = true,
    /** A summary could not show the car, because the server did not answer. */
    val isCarMissing: Boolean = false,
    val isPreparing: Boolean = false,
    val shareFailed: Boolean = false,
    /** Set once the image is written; the screen launches the share sheet and clears it. */
    val fileToShare: Uri? = null
) {
    /** The switches still off cannot be turned on until another one is turned off. */
    val isFull: Boolean
        get() = options.items.count { it.isFigure && it in availableItems && !isHeadline(it) } >=
            ShareItem.MAX_FIGURES

    /** A summary has the distance in large type next to the car, not among the figures. */
    fun isHeadline(item: ShareItem): Boolean = item == ShareItem.DISTANCE && !hasMap

    val canShare: Boolean get() = preview != null && !isStale && !isLoadingRoutes && !isPreparing
}

@HiltViewModel
class ShareImageViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
    private val teslamateRepository: TeslamateRepository,
    private val routeRepository: DriveRouteRepository,
    private val driveSummaryDao: DriveSummaryDao,
    private val chargeSummaryDao: ChargeSummaryDao,
    private val aggregateDao: AggregateDao,
    private val geocodeCacheDao: GeocodeCacheDao,
    private val statsRepository: StatsRepository,
    private val settingsDataStore: SettingsDataStore,
    private val optionsStore: ShareOptionsStore,
    private val renderer: ShareImageRenderer
) : ViewModel() {

    private val request = savedStateHandle.toRoute<Screen.ShareImage>()

    private val _uiState = MutableStateFlow(ShareImageUiState(hasMap = !request.kind.isSummary))
    val uiState: StateFlow<ShareImageUiState> = _uiState.asStateFlow()

    private val options = MutableStateFlow<ShareOptions?>(null)
    private val content = MutableStateFlow<ShareContent?>(null)
    private val routes = MutableStateFlow<Map<Int, List<GeoPoint>>>(emptyMap())
    private var places = SharePlaces(emptyList())
    private var carImage: Bitmap? = null

    init {
        viewModelScope.launch {
            val saved = optionsStore.options(request.kind).first()
            _uiState.update { it.copy(options = saved) }
            options.value = saved
        }
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { loadContent() }
            if (loaded == null) {
                _uiState.update { it.copy(isEmpty = true, isLoadingRoutes = false) }
                return@launch
            }
            _uiState.update { it.copy(availableItems = loaded.availableItems) }
            if (loaded.kind.isSummary) {
                _uiState.update { it.copy(isLoadingRoutes = false, isCarMissing = carImage == null) }
                content.value = loaded
            } else {
                content.value = loaded
                loadRoutes(loaded.drives)
            }
        }
        viewModelScope.launch {
            combine(content.filterNotNull(), options.filterNotNull(), routes, ::Triple)
                .collectLatest { (content, options, routes) -> draw(content, options, routes) }
        }
    }

    fun setFormat(format: ShareFormat) = change { it.copy(format = format) }

    fun toggleItem(item: ShareItem) {
        val state = _uiState.value
        val isAdding = item !in state.options.items
        if (isAdding && state.isFull && item.isFigure && !state.isHeadline(item)) return
        change { it.copy(items = if (item in it.items) it.items - item else it.items + item) }
    }

    fun setHideRouteEnds(hide: Boolean) = change { it.copy(hideRouteEnds = hide) }

    private fun change(transform: (ShareOptions) -> ShareOptions) {
        val changed = transform(options.value ?: return)
        options.value = changed
        // The drawn image no longer matches what is ticked, so it must not be shared meanwhile.
        _uiState.update { it.copy(options = changed, isStale = true) }
        viewModelScope.launch { optionsStore.save(request.kind, changed) }
    }

    // region Loading

    private suspend fun loadContent(): ShareContent? = coroutineScope {
        val carId = request.carId
        val kind = request.kind
        val car = async { (teslamateRepository.getCar(carId) as? ApiResult.Success)?.data }
        val units = async { (teslamateRepository.getCarStatus(carId) as? ApiResult.Success)?.data?.units }

        val all = driveSummaryDao.getAllForCar(carId)
        val year = request.year.takeIf { it > 0 }
        fun isInPeriod(date: String) = year == null || date.startsWith("$year-")
        val drives = when (kind) {
            ShareKind.ALL_TIME, ShareKind.YEAR, ShareKind.STATS -> all.filter { isInPeriod(it.startDate) }
            else -> pickDrives(carId, all, request.driveIds.toIds())
        }
        if (drives.isEmpty()) {
            car.cancel()
            units.cancel()
            return@coroutineScope null
        }

        val charges = when (kind) {
            ShareKind.DRIVE, ShareKind.FILTERED -> null
            ShareKind.TRIP -> request.chargeIds.toIds().let { ids ->
                chargeSummaryDao.getAllForCar(carId).filter { it.chargeId in ids }
            }
            ShareKind.YEAR, ShareKind.ALL_TIME, ShareKind.STATS ->
                chargeSummaryDao.getAllForCar(carId).filter { isInPeriod(it.startDate) }
        }
        val dcChargeIds = aggregateDao
            .getDcChargeIdsWithFallback(carId, ChargeStatsCalculator.DC_AVG_POWER_THRESHOLD_KW)
            .toSet()
        val driveIds = drives.mapTo(HashSet()) { it.driveId }
        val countries = aggregateDao.getDriveAggregatesForCar(carId)
            .filter { it.driveId in driveIds }
            .mapNotNull { it.startCountryCode }
            .distinct().size
        if (kind.isSummary) {
            carImage = car.await()?.let { loadCarImage(it) }
        } else {
            places = SharePlaces(geocodeCacheDao.getAll())
        }

        val shownUnits = units.await() ?: Units(unitOfLength = if (UnitSystem.isImperial) "mi" else "km")
        val currency = Currency.findByCode(settingsDataStore.settings.first().currencyCode).symbol
        val stats = if (kind == ShareKind.STATS) {
            val period = if (year != null) YearFilter.Year(year) else YearFilter.AllTime
            formatStats(statsRepository.getStats(carId, period), shownUnits, currency)
        } else {
            emptyMap()
        }

        ShareContent.from(
            kind = kind,
            drives = drives,
            charges = charges,
            dcChargeIds = dcChargeIds,
            countries = countries,
            year = year,
            customName = request.name,
            carModel = car.await()?.carDetails?.model?.let { "Tesla Model $it" },
            units = shownUnits,
            currencySymbol = currency,
            stats = stats
        )
    }

    /** Worded by the same code as the Stats screen, so a record reads the same in both places. */
    private fun formatStats(stats: CarStats, units: Units, currency: String): Map<ShareItem, String> = buildMap {
        val quick = stats.quickStats
        val deep = stats.deepStats
        buildRecordRows(context, quick, deep, units, currency, stats.yearFilter).forEach {
            put(it.item, "${it.heroValue} ${it.heroUnit}".trim())
        }
        // The screen says "N/A" here; in a picture it is better left out.
        if (deep?.driveWithMostClimbing?.elevationGainM == null) remove(ShareItem.MOST_CLIMBING)
        quick.totalDrivingDays?.let { put(ShareItem.DRIVING_DAYS, "%,d".format(it)) }
        if (quick.totalEnergyAddedKwh > 0) {
            put(ShareItem.ENERGY_ADDED, UnitFormatter.formatEnergy(quick.totalEnergyAddedKwh))
        }
        quick.avgCostPerKwh?.let {
            put(ShareItem.COST_PER_KWH, UnitFormatter.formatCost(it, currency, perKwh = true))
        }
        val charged = deep?.let { it.acChargeEnergyKwh + it.dcChargeEnergyKwh } ?: 0.0
        if (deep != null && charged > 0) {
            val dc = (deep.dcChargeEnergyKwh / charged * 100).roundToInt()
            put(ShareItem.AC_DC, "${100 - dc} / $dc %")
        }
    }

    /** The picture the dashboard shows, including a model or wheels picked by hand. */
    private suspend fun loadCarImage(car: CarData): Bitmap? {
        val model = car.carDetails?.model
        val color = car.carExterior?.exteriorColor
        val picked = settingsDataStore.carImageOverrides.first()[car.carId]
        val path = if (picked != null) {
            CarImageResolver.getAssetPathForOverride(
                picked.variant, CarImageResolver.mapColor(color), picked.wheelCode
            )
        } else {
            CarImageResolver.getAssetPath(model, color, car.carExterior?.wheelType, car.carDetails?.trimBadging)
        }
        return sequenceOf(path, CarImageResolver.getDefaultAssetPath(model)).firstNotNullOfOrNull { asset ->
            try {
                context.assets.open(asset).use { BitmapFactory.decodeStream(it) }
            } catch (_: IOException) {
                null
            }
        }
    }

    /** The first sync takes hours, and the drives list does not wait for it, so neither can this. */
    private suspend fun pickDrives(
        carId: Int, synced: List<DriveSummary>, ids: Set<Int>
    ): List<DriveSummary> {
        val found = synced.filter { it.driveId in ids }
        if (found.size == ids.size) return found
        val missing = ids - found.mapTo(HashSet()) { it.driveId }
        val listed = (teslamateRepository.getDrives(carId) as? ApiResult.Success)?.data.orEmpty()
        return found + listed.filter { it.driveId in missing }.map { it.toDriveSummary(carId) }
    }

    /** Draws the cached routes straight away, then downloads the missing ones, newest first. */
    private suspend fun loadRoutes(drives: List<DriveSummary>) {
        val wanted = drives.asReversed().map { DriveData(driveId = it.driveId, startDate = it.startDate) }
        val loaded = routeRepository.getCachedRoutes(request.carId, wanted).toMutableMap()
        val missing = wanted.filter { it.driveId !in loaded }
        _uiState.update {
            it.copy(
                routesLoaded = loaded.size,
                routeCount = wanted.size,
                isLoadingRoutes = missing.isNotEmpty(),
                isStale = it.isStale || loaded.isNotEmpty()
            )
        }
        routes.value = loaded.toMap()
        if (missing.isEmpty()) return

        val permits = Semaphore(MAX_PARALLEL_ROUTE_REQUESTS)
        var failed = 0
        // Everything below runs on the main thread, so plain variables are safe to share.
        coroutineScope {
            missing.map { drive ->
                async {
                    val route = permits.withPermit { routeRepository.fetchRoute(request.carId, drive) }
                    if (route != null) loaded[drive.driveId] = route else failed++
                    _uiState.update { it.copy(routesLoaded = it.routesLoaded + 1) }
                    if (_uiState.value.routesLoaded % REDRAW_EVERY == 0) routes.value = loaded.toMap()
                }
            }.awaitAll()
        }
        // Without a new route nothing is drawn again, and the picture on show is the final one.
        val hasNewRoutes = loaded != routes.value
        _uiState.update {
            it.copy(isLoadingRoutes = false, failedRoutes = failed, isStale = it.isStale || hasNewRoutes)
        }
        routes.value = loaded.toMap()
    }

    // endregion

    private suspend fun draw(
        content: ShareContent, options: ShareOptions, routes: Map<Int, List<GeoPoint>>
    ) {
        val locale = context.resources.configuration.locales[0]
        val (model, isHidden) = withContext(Dispatchers.Default) {
            val shown = if (options.hideRouteEnds) {
                routes.mapValues { (_, route) -> RoutePrivacy.trimEnds(route) }
            } else {
                routes
            }
            val drawable = shown.values.filter { it.size >= 2 }
            val model = ShareImageModel(
                format = options.format,
                overline = content.carModel.takeIf { ShareItem.CAR in options.items },
                title = title(content, options, routes),
                subtitle = dates(content).takeIf { ShareItem.DATES in options.items },
                figures = figures(content, options.items),
                routes = drawable,
                places = places.toMark(content, routes, shown),
                showPlaces = ShareItem.PLACES in options.items,
                appName = context.getString(R.string.app_name).takeIf { ShareItem.APP_NAME in options.items },
                car = ShareImageModel.Car(
                    image = carImage,
                    headline = figureValue(content, ShareItem.DISTANCE)
                        .takeIf { ShareItem.DISTANCE in options.items }
                ).takeIf { content.kind.isSummary },
                chart = chart(content, locale).takeIf {
                    ShareItem.CHART in options.items && ShareItem.CHART in content.availableItems
                },
                locale = locale
            )
            model to (drawable.isEmpty() && routes.values.any { it.size >= 2 })
        }
        val bitmap = renderer.render(model)
        // Something changed while this one was being painted: the next one is the one to show.
        if (options != this.options.value || routes !== this.routes.value) return
        _uiState.update { it.copy(preview = bitmap, isStale = false, isRouteHidden = isHidden) }
    }

    private fun title(
        content: ShareContent, options: ShareOptions, routes: Map<Int, List<GeoPoint>>
    ): String {
        val showPlaces = ShareItem.PLACES in options.items
        return when (content.kind) {
            ShareKind.DRIVE -> places.title(content.drives, routes).takeIf { showPlaces }
                ?: context.getString(R.string.share_title_drive)
            // A name the user gave the trip usually says where it went, so it counts as a place.
            ShareKind.TRIP -> (content.customName ?: places.title(content.drives, routes)).takeIf { showPlaces }
                ?: context.getString(R.string.share_title_trip)
            ShareKind.YEAR -> context.getString(R.string.share_title_year, content.year.toString())
            ShareKind.ALL_TIME -> context.getString(R.string.share_title_all_time)
            ShareKind.FILTERED -> context.getString(R.string.share_title_filtered)
            ShareKind.STATS -> content.year?.let { context.getString(R.string.share_title_stats_year, it.toString()) }
                ?: context.getString(R.string.share_title_stats)
        }
    }

    private fun dates(content: ShareContent): String? {
        val first = content.firstDay ?: return null
        val last = content.lastDay ?: return null
        return when {
            first == last -> first.formatMedium()
            first.year == last.year -> "${first.formatMediumNoYear()} – ${last.formatMedium()}"
            else -> "${first.formatMedium()} – ${last.formatMedium()}"
        }
    }

    private fun figures(content: ShareContent, items: Set<ShareItem>): List<ShareImageModel.Figure> =
        ShareItem.entries
            .filter { it.isFigure && it in items && it in content.availableItems }
            // A summary has it in large type next to the car.
            .filterNot { it == ShareItem.DISTANCE && content.kind.isSummary }
            .take(ShareItem.MAX_FIGURES)
            .map { item ->
                val units = content.units
                val label = if (item == ShareItem.COST_PER_100) {
                    context.getString(item.labelRes, UnitFormatter.getDistanceUnit(units))
                } else {
                    context.getString(item.labelRes)
                }
                ShareImageModel.Figure(figureValue(content, item), label)
            }

    private fun chart(content: ShareContent, locale: Locale) = ShareImageModel.Chart(
        label = context.getString(
            if (content.kind == ShareKind.YEAR) R.string.share_chart_by_month else R.string.share_chart_by_year
        ),
        bars = content.distanceByPeriod.map { (period, distance) ->
            val label = if (content.kind == ShareKind.YEAR) {
                Month.of(period).getDisplayName(TextStyle.NARROW_STANDALONE, locale)
            } else {
                period.toString()
            }
            ShareImageModel.Bar(label, distance)
        }
    )

    private fun figureValue(content: ShareContent, item: ShareItem): String {
        val units = content.units
        return when (item) {
            ShareItem.DISTANCE ->
                UnitFormatter.formatDistance(content.distance, units, if (content.distance < 100) 1 else 0)
            ShareItem.DRIVES -> "%,d".format(content.drives.size)
            // Hours however many they are: "2w 3d" at the wheel would read as the length of the trip.
            ShareItem.DURATION -> if (content.durationMin < MINUTES_PER_DAY) {
                formatDuration(context.resources, content.durationMin)
            } else {
                context.getString(R.string.share_hours, content.durationMin / 60)
            }
            ShareItem.EFFICIENCY -> UnitFormatter.formatEfficiency(content.efficiency ?: 0.0, units, 0)
            ShareItem.ENERGY -> UnitFormatter.formatEnergy(content.energyKwh ?: 0.0)
            ShareItem.DC_CHARGES -> "%,d".format(content.dcCharges ?: 0)
            ShareItem.COUNTRIES -> "%,d".format(content.countries ?: 0)
            ShareItem.BATTERY -> "${content.batteryStart} → ${content.batteryEnd} %"
            ShareItem.TOP_SPEED -> UnitFormatter.formatSpeed((content.topSpeed ?: 0).toDouble(), units)
            ShareItem.COST -> UnitFormatter.formatCost(content.cost ?: 0.0, content.currencySymbol)
            ShareItem.COST_PER_100 ->
                UnitFormatter.formatCost(content.costPer100 ?: 0.0, content.currencySymbol)
            ShareItem.CHART, ShareItem.DATES, ShareItem.PLACES, ShareItem.CAR, ShareItem.APP_NAME ->
                error("$item is not a figure")
            else -> content.stats.getValue(item)
        }
    }

    // region Sharing

    fun share() {
        val state = _uiState.value
        val bitmap = state.preview ?: return
        if (!state.canShare) return
        _uiState.update { it.copy(isPreparing = true) }
        viewModelScope.launch {
            val uri = try {
                withContext(Dispatchers.IO) { write(bitmap) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not write the share image", e)
                null
            }
            _uiState.update { it.copy(isPreparing = false, fileToShare = uri, shareFailed = uri == null) }
        }
    }

    fun onShareHandled() = _uiState.update { it.copy(fileToShare = null, shareFailed = false) }

    private fun write(bitmap: Bitmap): Uri {
        val dir = File(context.cacheDir, "share_images").apply { mkdirs() }
        // Apps may still be reading the last image, so only yesterday's leftovers are removed.
        val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        dir.listFiles()?.filter { it.lastModified() < dayAgo }?.forEach { it.delete() }
        val file = File(dir, "matedroid-${System.currentTimeMillis()}.png")
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    // endregion

    private companion object {
        const val TAG = "ShareImageViewModel"
        const val MAX_PARALLEL_ROUTE_REQUESTS = 4
        const val REDRAW_EVERY = 25
        const val MINUTES_PER_DAY = 24 * 60

        fun String.toIds(): Set<Int> = split(',').mapNotNullTo(LinkedHashSet()) { it.toIntOrNull() }
    }
}
