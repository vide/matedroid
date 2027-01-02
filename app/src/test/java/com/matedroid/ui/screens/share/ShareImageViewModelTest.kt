package com.matedroid.ui.screens.share

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.matedroid.data.api.models.CarData
import com.matedroid.data.api.models.CarDetails
import com.matedroid.data.api.models.DriveData
import com.matedroid.data.local.AppSettings
import com.matedroid.data.local.SettingsDataStore
import com.matedroid.data.local.dao.AggregateDao
import com.matedroid.data.local.dao.ChargeSummaryDao
import com.matedroid.data.local.dao.DriveSummaryDao
import com.matedroid.data.local.dao.GeocodeCacheDao
import com.matedroid.data.local.entity.DriveSummary
import com.matedroid.data.repository.ApiResult
import com.matedroid.data.repository.StatsRepository
import com.matedroid.data.repository.TeslamateRepository
import com.matedroid.domain.DriveRouteRepository
import com.matedroid.domain.UnitSystem
import com.matedroid.domain.model.BatteryChangeRecord
import com.matedroid.domain.model.CarStats
import com.matedroid.domain.model.QuickStats
import com.matedroid.domain.model.StreakRecord
import com.matedroid.domain.model.YearFilter
import com.matedroid.domain.share.ShareFormat
import com.matedroid.domain.share.ShareItem
import com.matedroid.domain.share.ShareKind
import com.matedroid.domain.share.ShareOptions
import com.matedroid.domain.share.ShareOptionsStore
import com.matedroid.domain.share.shareDrive
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ShareImageViewModelTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val api = mockk<TeslamateRepository>()
    private val routes = mockk<DriveRouteRepository>()
    private val driveDao = mockk<DriveSummaryDao>()
    private val chargeDao = mockk<ChargeSummaryDao>()
    private val aggregateDao = mockk<AggregateDao>()
    private val geocodeDao = mockk<GeocodeCacheDao>()
    private val stats = mockk<StatsRepository>()
    private val settings = mockk<SettingsDataStore>()
    private val store = mockk<ShareOptionsStore>(relaxUnitFun = true)
    private val renderer = mockk<ShareImageRenderer>()
    private val drawn = mutableListOf<ShareImageModel>()

    private val route = listOf(GeoPoint(39.47, -0.37), GeoPoint(40.41, -3.70))

    /** Process-wide, and other tests leave it in miles. */
    @Before
    fun useKilometres() {
        UnitSystem.isImperial = false
    }

    private fun viewModel(
        kind: ShareKind,
        synced: List<DriveSummary>,
        driveIds: String = "",
        year: Int = -1,
        options: ShareOptions = ShareOptions(),
        car: ApiResult<CarData> =
            ApiResult.Success(CarData(carId = 1, carDetails = CarDetails(model = "3")))
    ): ShareImageViewModel {
        coEvery { driveDao.getAllForCar(1) } returns synced
        coEvery { chargeDao.getAllForCar(1) } returns emptyList()
        coEvery { aggregateDao.getDcChargeIdsWithFallback(1, any()) } returns emptyList()
        coEvery { aggregateDao.getDriveAggregatesForCar(1) } returns emptyList()
        coEvery { geocodeDao.getAll() } returns emptyList()
        coEvery { api.getCar(1) } returns car
        every { settings.carImageOverrides } returns flowOf(emptyMap())
        coEvery { api.getCarStatus(1) } returns ApiResult.Error("offline")
        every { settings.settings } returns flowOf(AppSettings())
        every { store.options(kind) } returns flowOf(options)
        coEvery { renderer.render(capture(drawn)) } answers {
            Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        }
        val handle = SavedStateHandle(
            mapOf("carId" to 1, "kind" to kind, "driveIds" to driveIds, "chargeIds" to "", "year" to year)
        )
        return ShareImageViewModel(
            context, handle, api, routes, driveDao, chargeDao, aggregateDao, geocodeDao, stats,
            settings, store, renderer
        )
    }

    /** The work hops between real background threads and the main looper. */
    private fun waitFor(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "timed out" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    @Test
    fun `a year is a summary with the car and needs no routes`() {
        val vm = viewModel(
            ShareKind.YEAR,
            listOf(shareDrive(1, "2026-01-29"), shareDrive(2, "2026-12-31"), shareDrive(3, "2025-12-31")),
            year = 2026
        )
        waitFor { vm.uiState.value.canShare }

        val model = drawn.last()
        assertEquals("My 2026", model.title)
        assertEquals("704 km", model.car?.headline)
        assertNotNull(model.car?.image)
        assertFalse("704 km" in model.figures.map { it.value })
        assertEquals(12, model.chart?.bars?.size)
        assertEquals(352.0, model.chart!!.bars.last().value, 0.001)
        assertFalse(vm.uiState.value.hasMap)
        assertFalse(ShareItem.PLACES in vm.uiState.value.availableItems)
        coVerify(exactly = 0) { routes.getCachedRoutes(any(), any()) }
    }

    private fun carStats(filter: YearFilter) = CarStats(
        carId = 1, yearFilter = filter, deepStats = null, syncProgress = null,
        quickStats = QuickStats(
            totalDrives = 1, totalDistanceKm = 352.0, totalEnergyConsumedKwh = 55.0, avgEfficiencyWhKm = 156.0,
            maxSpeedKmh = 121, avgDriveMinutes = null, totalDrivingDays = 1, totalCharges = 0,
            totalEnergyAddedKwh = 0.0, totalCost = null, avgCostPerKwh = null, avgChargeMinutes = null,
            longestDrive = shareDrive(1), fastestDrive = shareDrive(1), mostEfficientDrive = null,
            leastEfficientDrive = null, biggestCharge = null, mostExpensiveCharge = null,
            mostExpensivePerKwhCharge = null, firstDriveDate = null, firstChargeDate = null, busiestDay = null,
            mostDistanceDay = null, maxDistanceBetweenCharges = null, longestGapWithoutCharging = null,
            longestGapWithoutDriving = null, longestDrivingStreak = StreakRecord(9, "2026-06-01", "2026-06-09"),
            biggestBatteryGainCharge = null,
            biggestBatteryDrainDrive = BatteryChangeRecord(63, 82, 19, 1, "2026-06-14", false)
        )
    )

    @Test
    fun `stats show the records of the chosen year`() {
        coEvery { stats.getStats(1, YearFilter.Year(2026)) } returns carStats(YearFilter.Year(2026))
        val vm = viewModel(
            ShareKind.STATS, listOf(shareDrive(1), shareDrive(2, "2025-12-31")), year = 2026,
            options = ShareOptions(items = ShareItem.defaultsFor(ShareKind.STATS))
        )
        waitFor { vm.uiState.value.canShare }

        val model = drawn.last()
        assertEquals("My stats for 2026", model.title)
        assertEquals("352 km", model.car?.headline)
        assertEquals("MateDroid", model.appName)
        assertNull(model.chart)
        assertEquals(listOf("352.0 km", "9 days"), model.figures.map { it.value })
        assertTrue(ShareItem.BIGGEST_DRAIN in vm.uiState.value.availableItems)
        assertFalse(ShareItem.PEAK_POWER in vm.uiState.value.availableItems)
    }

    @Test
    fun `no more figures can be added than fit`() {
        val figures = ShareItem.entries.filter { it.isFigure && it != ShareItem.DISTANCE }
        val full = ShareImageUiState(
            hasMap = false,
            availableItems = ShareItem.entries.toSet(),
            options = ShareOptions(items = figures.take(ShareItem.MAX_FIGURES).toSet() + ShareItem.DISTANCE)
        )
        assertTrue(full.isFull)
        val items = full.options.items - figures.first()
        assertFalse(full.copy(options = full.options.copy(items = items)).isFull)
    }

    @Test
    fun `a summary says so when the car is unknown`() {
        val vm = viewModel(ShareKind.ALL_TIME, listOf(shareDrive(1)), car = ApiResult.Error("offline"))
        waitFor { vm.uiState.value.canShare }
        assertTrue(vm.uiState.value.isCarMissing)
        assertNull(drawn.last().car?.image)
    }

    @Test
    fun `routes that failed are reported`() {
        coEvery { routes.getCachedRoutes(1, any()) } returns mapOf(1 to route)
        coEvery { routes.fetchRoute(1, any()) } returns null
        val vm = viewModel(ShareKind.FILTERED, listOf(shareDrive(1), shareDrive(2)), driveIds = "1,2")
        waitFor { vm.uiState.value.canShare }

        assertEquals(1, vm.uiState.value.failedRoutes)
        assertEquals("704 km", drawn.last().figures.first().value)
        assertEquals("Tesla Model 3", drawn.last().overline)
    }

    @Test
    fun `the figures can be shared when every route failed`() {
        coEvery { routes.getCachedRoutes(1, any()) } returns emptyMap()
        // The picture without routes is finished first, as it is when the server is down.
        val serverGivesUp = CompletableDeferred<Unit>()
        coEvery { routes.fetchRoute(1, any()) } coAnswers {
            serverGivesUp.await()
            null
        }
        val vm = viewModel(ShareKind.DRIVE, listOf(shareDrive(1)), driveIds = "1")
        waitFor { vm.uiState.value.preview != null }
        assertFalse(vm.uiState.value.canShare)

        serverGivesUp.complete(Unit)
        waitFor { vm.uiState.value.canShare }
        assertEquals(1, vm.uiState.value.failedRoutes)
    }

    @Test
    fun `listed drives that are not synced yet come from the server`() {
        coEvery { routes.getCachedRoutes(1, any()) } returns mapOf(1 to route, 2 to route)
        coEvery { api.getDrives(1) } returns
            ApiResult.Success(listOf(DriveData(driveId = 2, startDate = "2026-06-15T10:00:00Z")))
        val vm = viewModel(ShareKind.FILTERED, listOf(shareDrive(1), shareDrive(9)), driveIds = "1,2")
        waitFor { vm.uiState.value.canShare }

        assertEquals(2, vm.uiState.value.routeCount)
    }

    @Test
    fun `changing an option is saved and blocks sharing the outdated picture`() {
        coEvery { routes.getCachedRoutes(1, any()) } returns mapOf(1 to route)
        val vm = viewModel(ShareKind.DRIVE, listOf(shareDrive(1)), driveIds = "1")
        waitFor { vm.uiState.value.canShare }
        assertEquals("Valencia → Madrid", drawn.last().title)

        vm.toggleItem(ShareItem.PLACES)
        vm.setFormat(ShareFormat.STORY)
        assertFalse(vm.uiState.value.canShare)
        waitFor { vm.uiState.value.canShare }

        assertEquals("My drive", drawn.last().title)
        assertFalse(drawn.last().showPlaces)
        assertEquals(ShareFormat.STORY, drawn.last().format)
        coVerify { store.save(ShareKind.DRIVE, match { it.format == ShareFormat.STORY && ShareItem.PLACES !in it.items }) }
    }

    @Test
    fun `a drive too short to hide its ends is not drawn until the user allows it`() {
        val short = listOf(GeoPoint(39.47, -0.37), GeoPoint(39.475, -0.37))
        coEvery { routes.getCachedRoutes(1, any()) } returns mapOf(1 to short)
        val vm = viewModel(ShareKind.DRIVE, listOf(shareDrive(1)), driveIds = "1")
        waitFor { vm.uiState.value.canShare }
        assertTrue(vm.uiState.value.isRouteHidden)
        assertTrue(drawn.last().routes.isEmpty())

        vm.setHideRouteEnds(false)
        waitFor { vm.uiState.value.canShare }
        assertFalse(vm.uiState.value.isRouteHidden)
        assertEquals(listOf(short), drawn.last().routes)
    }

    @Test
    fun `nothing found leaves an empty state`() {
        coEvery { api.getDrives(1) } returns ApiResult.Error("offline")
        val vm = viewModel(ShareKind.DRIVE, emptyList(), driveIds = "1")
        waitFor { vm.uiState.value.isEmpty }
        assertFalse(vm.uiState.value.canShare)
    }
}
