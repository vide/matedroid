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
import com.matedroid.data.repository.TeslamateRepository
import com.matedroid.domain.DriveRouteRepository
import com.matedroid.domain.UnitSystem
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
        every { store.options } returns flowOf(options)
        coEvery { renderer.render(capture(drawn)) } answers {
            Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        }
        val handle = SavedStateHandle(
            mapOf("carId" to 1, "kind" to kind, "driveIds" to driveIds, "chargeIds" to "", "year" to year)
        )
        return ShareImageViewModel(
            context, handle, api, routes, driveDao, chargeDao, aggregateDao, geocodeDao, settings, store, renderer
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
        coVerify { store.save(match { it.format == ShareFormat.STORY && ShareItem.PLACES !in it.items }) }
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
