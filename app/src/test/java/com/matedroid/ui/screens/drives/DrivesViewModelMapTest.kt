package com.matedroid.ui.screens.drives

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.matedroid.data.api.models.DriveData
import com.matedroid.data.api.models.DriveOdometerDetails
import com.matedroid.data.local.SettingsDataStore
import com.matedroid.data.repository.ApiResult
import com.matedroid.data.repository.TeslamateRepository
import com.matedroid.domain.DriveRouteRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.osmdroid.util.GeoPoint

@OptIn(ExperimentalCoroutinesApi::class)
class DrivesViewModelMapTest {

    private val dispatcher = StandardTestDispatcher()
    private val api = mockk<TeslamateRepository>()
    private val routes = mockk<DriveRouteRepository>()
    private val route = listOf(GeoPoint(40.0, -5.0), GeoPoint(40.1, -5.1))

    @Before
    fun setup() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(driveCount: Int): DrivesViewModel {
        val settings = mockk<SettingsDataStore>()
        every { settings.showShortDrivesCharges } returns flowOf(true)
        coEvery { api.getCarStatus(any()) } returns ApiResult.Error("offline")
        coEvery { api.getDrives(any(), any(), any()) } returns
            ApiResult.Success((1..driveCount).map { drive(it) })
        coEvery { routes.getCachedRoutes(any(), any()) } returns emptyMap()
        coEvery { routes.fetchRoute(any(), any()) } returns route
        return DrivesViewModel(
            mockk<Context>(relaxed = true), api, settings, routes, SavedStateHandle()
        )
    }

    private fun drive(id: Int, distance: Double = 5.0) = DriveData(
        driveId = id,
        durationMin = 10,
        odometerDetails = DriveOdometerDetails(distance = distance)
    )

    @Test
    fun `no route is requested until the map is shown`() = runTest(dispatcher) {
        val vm = viewModel(driveCount = 3)
        vm.setCarId(1)
        advanceUntilIdle()
        coVerify(exactly = 0) { routes.fetchRoute(any(), any()) }

        vm.onMapShown()
        advanceUntilIdle()

        assertFalse(vm.mapState.value.isLoading)
        assertEquals(3, vm.mapState.value.routes.size)
    }

    @Test
    fun `cached routes are not requested and failures are left out`() = runTest(dispatcher) {
        val vm = viewModel(driveCount = 3)
        coEvery { routes.getCachedRoutes(any(), any()) } returns mapOf(1 to route)
        coEvery { routes.fetchRoute(any(), match { it.driveId == 2 }) } returns null
        vm.setCarId(1)
        vm.onMapShown()
        advanceUntilIdle()

        coVerify(exactly = 0) { routes.fetchRoute(any(), match { it.driveId == 1 }) }
        assertEquals(2, vm.mapState.value.routes.size)
        assertEquals(3, vm.mapState.value.driveCount)
    }

    @Test
    fun `only the newest drives are requested`() = runTest(dispatcher) {
        val vm = viewModel(driveCount = DrivesViewModel.MAX_MAP_DRIVES + 50)
        vm.setCarId(1)
        vm.onMapShown()
        advanceUntilIdle()

        assertEquals(DrivesViewModel.MAX_MAP_DRIVES, vm.mapState.value.routes.size)
        assertEquals(DrivesViewModel.MAX_MAP_DRIVES + 50, vm.mapState.value.driveCount)
    }

    @Test
    fun `the map follows the distance filter`() = runTest(dispatcher) {
        val vm = viewModel(driveCount = 0)
        coEvery { api.getDrives(any(), any(), any()) } returns
            ApiResult.Success(listOf(drive(1), drive(2, distance = 50.0)))
        vm.setCarId(1)
        vm.onMapShown()
        advanceUntilIdle()
        assertEquals(2, vm.mapState.value.routes.size)

        vm.setDistanceFilter(DriveDistanceFilter.DAY_TRIP)
        advanceUntilIdle()

        assertEquals(1, vm.mapState.value.routes.size)
    }
}
