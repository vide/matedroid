package com.matedroid.domain

import android.content.Context
import com.matedroid.data.api.models.DriveData
import com.matedroid.data.api.models.DriveDetail
import com.matedroid.data.api.models.DrivePosition
import com.matedroid.data.local.AppSettings
import com.matedroid.data.local.SettingsDataStore
import com.matedroid.data.repository.ApiResult
import com.matedroid.data.repository.TeslamateRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DriveRouteRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val api = mockk<TeslamateRepository>()
    private val settings = mockk<SettingsDataStore>()
    private lateinit var routes: DriveRouteRepository

    private val drive = DriveData(driveId = 7, startDate = "2026-01-01T10:00:00Z")

    @Before
    fun setup() {
        val context = mockk<Context>()
        every { context.cacheDir } returns folder.root
        useServer("http://one")
        routes = DriveRouteRepository(context, api, settings)
    }

    private fun useServer(url: String) {
        every { settings.settings } returns flowOf(AppSettings(serverUrl = url))
    }

    private fun respondWith(vararg positions: DrivePosition) {
        val detail = mockk<DriveDetail>()
        every { detail.positions } returns positions.toList()
        coEvery { api.getDriveDetail(1, 7) } returns ApiResult.Success(detail)
    }

    @Test
    fun `a fetched route is simplified and then served from disk`() = runTest {
        respondWith(
            DrivePosition(latitude = 40.0, longitude = -5.0),
            DrivePosition(latitude = null, longitude = null),
            DrivePosition(latitude = 40.1, longitude = -5.0),
            DrivePosition(latitude = 40.2, longitude = -5.0)
        )
        assertTrue(routes.getCachedRoutes(1, listOf(drive)).isEmpty())

        val fetched = routes.fetchRoute(1, drive)

        // The middle point is on the straight line between the other two.
        assertEquals(listOf(40.0, 40.2), fetched?.map { it.latitude })
        assertEquals(mapOf(7 to fetched), routes.getCachedRoutes(1, listOf(drive)))
    }

    @Test
    fun `a failed request is not cached but a drive without positions is`() = runTest {
        coEvery { api.getDriveDetail(1, 7) } returns ApiResult.Error("boom")
        assertNull(routes.fetchRoute(1, drive))
        assertTrue(routes.getCachedRoutes(1, listOf(drive)).isEmpty())

        respondWith()
        assertEquals(emptyList<Any>(), routes.fetchRoute(1, drive))
        assertEquals(setOf(7), routes.getCachedRoutes(1, listOf(drive)).keys)
    }

    @Test
    fun `the same drive id on another server is a different drive`() = runTest {
        respondWith(DrivePosition(latitude = 40.0, longitude = -5.0))
        routes.fetchRoute(1, drive)

        useServer("http://two")

        assertTrue(routes.getCachedRoutes(1, listOf(drive)).isEmpty())
    }
}
