package com.matedroid.ui.screens.settings

import android.content.Context
import androidx.work.WorkManager
import com.matedroid.data.api.models.GlobalSettings
import com.matedroid.data.api.models.GlobalSettingsData
import com.matedroid.data.api.models.TeslamateUrls
import com.matedroid.data.local.AppSettings
import com.matedroid.data.local.SettingsDataStore
import com.matedroid.data.repository.ApiResult
import com.matedroid.data.repository.TeslamateRepository
import com.matedroid.data.repository.SentryStateRepository
import com.matedroid.data.repository.TpmsStateRepository
import com.matedroid.notification.SentryNotificationManager
import com.matedroid.data.sync.SyncManager
import com.matedroid.domain.ConnectionTimeout
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var settingsDataStore: SettingsDataStore
    private lateinit var repository: TeslamateRepository
    private lateinit var syncManager: SyncManager
    private lateinit var tpmsStateRepository: TpmsStateRepository
    private lateinit var sentryStateRepository: SentryStateRepository
    private lateinit var sentryNotificationManager: SentryNotificationManager
    private lateinit var workManager: WorkManager
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = mockk(relaxed = true)
        // Error strings are now resources; return their English values so the
        // assertions below keep testing the user-visible messages.
        every { context.getString(com.matedroid.R.string.settings_error_server_url_required) } returns
            "Server URL is required"
        every { context.getString(com.matedroid.R.string.settings_error_url_scheme) } returns
            "URL must start with http:// or https://"
        every { context.getString(com.matedroid.R.string.settings_error_primary_not_tested) } returns
            "Primary URL not tested"
        every { context.getString(com.matedroid.R.string.settings_error_secondary_url_scheme) } returns
            "Secondary URL must start with http:// or https://"
        every { context.getString(com.matedroid.R.string.settings_error_save_failed) } returns
            "Failed to save settings"
        settingsDataStore = mockk()
        repository = mockk()
        syncManager = mockk()
        tpmsStateRepository = mockk(relaxed = true)
        sentryStateRepository = mockk(relaxed = true)
        sentryNotificationManager = mockk(relaxed = true)
        workManager = mockk(relaxed = true)

        every { settingsDataStore.settings } returns flowOf(AppSettings())

        // Mock WorkManager.getInstance() via the Companion object (WorkManager 2.10+
        // removed @JvmStatic, so mockkStatic(WorkManager::class) no longer intercepts).
        mockkObject(WorkManager.Companion)
        every { WorkManager.getInstance(any()) } returns workManager

        // Saving the connection settings kicks the charging check, which logs.
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any(), any()) } returns 0
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    private fun createViewModel(): SettingsViewModel {
        return SettingsViewModel(context, settingsDataStore, repository, syncManager, tpmsStateRepository, sentryStateRepository, sentryNotificationManager)
    }

    @Test
    fun `initial state loads settings from datastore`() = runTest {
        val savedSettings = AppSettings(
            serverUrl = "https://test.com",
            secondaryServerUrl = "https://backup.test.com",
            apiToken = "token123",
            acceptInvalidCerts = true
        )
        every { settingsDataStore.settings } returns flowOf(savedSettings)

        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("https://test.com", viewModel.uiState.value.serverUrl)
        assertEquals("https://backup.test.com", viewModel.uiState.value.secondaryServerUrl)
        assertEquals("token123", viewModel.uiState.value.apiToken)
        assertTrue(viewModel.uiState.value.acceptInvalidCerts)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `updateServerUrl updates state`() = runTest {
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateServerUrl("https://new-server.com")

        assertEquals("https://new-server.com", viewModel.uiState.value.serverUrl)
    }

    @Test
    fun `updateSecondaryServerUrl updates state`() = runTest {
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateSecondaryServerUrl("https://secondary.com")

        assertEquals("https://secondary.com", viewModel.uiState.value.secondaryServerUrl)
    }

    @Test
    fun `updateApiToken updates state`() = runTest {
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateApiToken("new-token")

        assertEquals("new-token", viewModel.uiState.value.apiToken)
    }

    @Test
    fun `testConnection fails with blank url`() = runTest {
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateServerUrl("")
        viewModel.testConnection()
        testDispatcher.scheduler.advanceUntilIdle()

        val result = viewModel.uiState.value.testResult
        assertNotNull(result)
        assertTrue(result!!.primaryResult is ServerTestResult.Failure)
        assertEquals("Server URL is required", (result.primaryResult as ServerTestResult.Failure).message)
    }

    @Test
    fun `testConnection fails with invalid url scheme`() = runTest {
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateServerUrl("ftp://invalid.com")
        viewModel.testConnection()
        testDispatcher.scheduler.advanceUntilIdle()

        val result = viewModel.uiState.value.testResult
        assertNotNull(result)
        assertTrue(result!!.primaryResult is ServerTestResult.Failure)
        assertEquals("URL must start with http:// or https://", (result.primaryResult as ServerTestResult.Failure).message)
    }

    @Test
    fun `testConnection succeeds with valid url`() = runTest {
        coEvery { repository.testConnection(any(), any(), any(), any()) } returns ApiResult.Success(Unit)
        // Mock global settings fetch (called after successful connection)
        coEvery { repository.getGlobalSettings() } returns ApiResult.Success(GlobalSettingsData(settings = GlobalSettings(teslamateUrls = TeslamateUrls(baseUrl = "https://teslamate.example.com"))))
        coEvery { settingsDataStore.saveTeslamateBaseUrl(any()) } returns Unit

        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateServerUrl("https://valid.com")
        viewModel.testConnection()
        testDispatcher.scheduler.advanceUntilIdle()

        val result = viewModel.uiState.value.testResult
        assertNotNull(result)
        assertTrue(result!!.primaryResult is ServerTestResult.Success)
        assertNull(result.secondaryResult) // No secondary URL configured
    }

    @Test
    fun `testConnection tests both servers when secondary is configured`() = runTest {
        coEvery { repository.testConnection("https://primary.com", any(), any(), any()) } returns ApiResult.Success(Unit)
        coEvery { repository.testConnection("https://secondary.com", any(), any(), any()) } returns ApiResult.Success(Unit)
        // Mock global settings fetch (called after successful connection)
        coEvery { repository.getGlobalSettings() } returns ApiResult.Success(GlobalSettingsData(settings = GlobalSettings(teslamateUrls = TeslamateUrls(baseUrl = "https://teslamate.example.com"))))
        coEvery { settingsDataStore.saveTeslamateBaseUrl(any()) } returns Unit

        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateServerUrl("https://primary.com")
        viewModel.updateSecondaryServerUrl("https://secondary.com")
        viewModel.testConnection()
        testDispatcher.scheduler.advanceUntilIdle()

        val result = viewModel.uiState.value.testResult
        assertNotNull(result)
        assertTrue(result!!.primaryResult is ServerTestResult.Success)
        assertNotNull(result.secondaryResult)
        assertTrue(result.secondaryResult is ServerTestResult.Success)
    }

    @Test
    fun `testConnection shows both results when primary fails and secondary succeeds`() = runTest {
        coEvery { repository.testConnection("https://primary.com", any(), any(), any()) } returns ApiResult.Error("Connection refused")
        coEvery { repository.testConnection("https://secondary.com", any(), any(), any()) } returns ApiResult.Success(Unit)

        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateServerUrl("https://primary.com")
        viewModel.updateSecondaryServerUrl("https://secondary.com")
        viewModel.testConnection()
        testDispatcher.scheduler.advanceUntilIdle()

        val result = viewModel.uiState.value.testResult
        assertNotNull(result)
        assertTrue(result!!.primaryResult is ServerTestResult.Failure)
        assertEquals("Connection refused", (result.primaryResult as ServerTestResult.Failure).message)
        assertNotNull(result.secondaryResult)
        assertTrue(result.secondaryResult is ServerTestResult.Success)
        assertTrue(result.hasAnySuccess)
        assertFalse(result.isFullySuccessful)
    }

    @Test
    fun `testConnection shows failure when api returns error`() = runTest {
        coEvery { repository.testConnection(any(), any(), any(), any()) } returns ApiResult.Error("Connection refused")

        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateServerUrl("https://unreachable.com")
        viewModel.testConnection()
        testDispatcher.scheduler.advanceUntilIdle()

        val result = viewModel.uiState.value.testResult
        assertNotNull(result)
        assertTrue(result!!.primaryResult is ServerTestResult.Failure)
        assertEquals("Connection refused", (result.primaryResult as ServerTestResult.Failure).message)
    }

    @Test
    fun `saveSettings calls datastore with all fields and triggers callback`() = runTest {
        coEvery { settingsDataStore.saveSettings(any(), any(), any(), any(), any(), any(), any()) } returns Unit
        coEvery { settingsDataStore.setClientCertAlias(any()) } returns Unit

        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateServerUrl("https://saved.com")
        viewModel.updateSecondaryServerUrl("https://backup.com")
        viewModel.updateApiToken("saved-token")
        viewModel.updateAcceptInvalidCerts(true)

        var callbackCalled = false
        viewModel.saveSettings { callbackCalled = true }
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify {
            settingsDataStore.saveSettings(
                "https://saved.com",
                "https://backup.com",
                "saved-token",
                "",
                "",
                true,
                "EUR"
            )
        }
        assertTrue(callbackCalled)
    }

    @Test
    fun `updateConnectTimeoutSeconds saves immediately so Test Connection uses it`() = runTest {
        coEvery { settingsDataStore.saveConnectTimeoutSeconds(any()) } returns Unit
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateConnectTimeoutSeconds(10)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(10, viewModel.uiState.value.connectTimeoutSeconds)
        coVerify { settingsDataStore.saveConnectTimeoutSeconds(10) }
    }

    @Test
    fun `initial state loads the connect timeout from datastore`() = runTest {
        every { settingsDataStore.settings } returns flowOf(AppSettings(connectTimeoutSeconds = 3))

        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.connectTimeoutSeconds)
    }

    @Test
    fun `connect timeout defaults to automatic`() = runTest {
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(ConnectionTimeout.AUTO, viewModel.uiState.value.connectTimeoutSeconds)
    }

    @Test
    fun `testConnection resolves the timeout from the form, not the saved settings`() = runTest {
        // Stored: no fallback server, so Automatic is 5s. On screen: a fallback server has just
        // been typed but not saved, which makes Automatic 1s.
        every { settingsDataStore.settings } returns flowOf(AppSettings(serverUrl = "https://primary.com"))
        coEvery { repository.testConnection(any(), any(), any(), any()) } returns ApiResult.Success(Unit)
        coEvery { repository.getGlobalSettings() } returns ApiResult.Error("skip")
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateSecondaryServerUrl("https://secondary.com")
        viewModel.testConnection()
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify {
            repository.testConnection(
                "https://primary.com",
                false,
                ConnectionTimeout.WITH_FALLBACK_SECONDS,
                ""
            )
        }
    }

    @Test
    fun `selecting a client certificate updates state and clearing removes it`() = runTest {
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateClientCertAlias("my-cert")
        assertEquals("my-cert", viewModel.uiState.value.clientCertAlias)

        viewModel.updateClientCertAlias(null)
        assertNull(viewModel.uiState.value.clientCertAlias)
    }

    @Test
    fun `the saved client certificate is loaded into the form`() = runTest {
        every { settingsDataStore.settings } returns flowOf(AppSettings(clientCertAlias = "saved-cert"))
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("saved-cert", viewModel.uiState.value.clientCertAlias)
    }

    @Test
    fun `testConnection presents the unsaved client certificate`() = runTest {
        every { settingsDataStore.settings } returns flowOf(AppSettings(serverUrl = "https://primary.com"))
        coEvery { repository.testConnection(any(), any(), any(), any()) } returns ApiResult.Success(Unit)
        coEvery { repository.getGlobalSettings() } returns ApiResult.Error("skip")
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateClientCertAlias("unsaved-cert")
        viewModel.testConnection()
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify {
            repository.testConnection("https://primary.com", false, any(), "unsaved-cert")
        }
    }

    @Test
    fun `testConnection with a cleared certificate does not fall back to the saved one`() = runTest {
        every { settingsDataStore.settings } returns flowOf(
            AppSettings(serverUrl = "https://primary.com", clientCertAlias = "saved-cert")
        )
        coEvery { repository.testConnection(any(), any(), any(), any()) } returns ApiResult.Success(Unit)
        coEvery { repository.getGlobalSettings() } returns ApiResult.Error("skip")
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateClientCertAlias(null)
        viewModel.testConnection()
        testDispatcher.scheduler.advanceUntilIdle()

        // Blank, not null: null would make the factory use the saved alias.
        coVerify { repository.testConnection("https://primary.com", false, any(), "") }
    }

    @Test
    fun `saveSettings persists the selected client certificate`() = runTest {
        coEvery { settingsDataStore.saveSettings(any(), any(), any(), any(), any(), any(), any()) } returns Unit
        coEvery { settingsDataStore.setClientCertAlias(any()) } returns Unit
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateServerUrl("https://saved.com")
        viewModel.updateClientCertAlias("my-cert")
        viewModel.saveSettings {}
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { settingsDataStore.setClientCertAlias("my-cert") }
    }

    @Test
    fun `updateAcceptInvalidCerts updates state`() = runTest {
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.uiState.value.acceptInvalidCerts)

        viewModel.updateAcceptInvalidCerts(true)

        assertTrue(viewModel.uiState.value.acceptInvalidCerts)
    }

    @Test
    fun `saveSettings fails with blank url`() = runTest {
        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateServerUrl("")

        var callbackCalled = false
        viewModel.saveSettings { callbackCalled = true }
        testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(callbackCalled)
        assertEquals("Server URL is required", viewModel.uiState.value.error)
    }

    @Test
    fun `clearTestResult clears test result`() = runTest {
        coEvery { repository.testConnection(any(), any(), any(), any()) } returns ApiResult.Success(Unit)
        // Mock global settings fetch (called after successful connection)
        coEvery { repository.getGlobalSettings() } returns ApiResult.Success(GlobalSettingsData(settings = GlobalSettings(teslamateUrls = TeslamateUrls(baseUrl = "https://teslamate.example.com"))))
        coEvery { settingsDataStore.saveTeslamateBaseUrl(any()) } returns Unit

        viewModel = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.updateServerUrl("https://test.com")
        viewModel.testConnection()
        testDispatcher.scheduler.advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.testResult)
        assertTrue(viewModel.uiState.value.testResult!!.primaryResult is ServerTestResult.Success)

        viewModel.clearTestResult()

        assertNull(viewModel.uiState.value.testResult)
    }
}
