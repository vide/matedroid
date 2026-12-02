package com.matedroid.ui.screens.settings.sections

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.matedroid.ui.screens.settings.ServerTestResult
import com.matedroid.ui.screens.settings.SettingsUiState
import com.matedroid.ui.screens.settings.TestResult
import com.matedroid.ui.theme.MateDroidTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The connection form is taller than a phone screen and the Test Connection button lives in
 * a pinned bar, so the result card appears below the fold. It has to be scrolled into view
 * by itself, otherwise a test looks like it did nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-normal-xhdpi")
class ConnectionSettingsScrollTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `the test result is scrolled into view when it arrives`() {
        var state by mutableStateOf(
            SettingsUiState(isLoading = false, serverUrl = "https://teslamate.example.com")
        )

        composeRule.setContent {
            MateDroidTheme {
                ConnectionSettingsContent(
                    uiState = state,
                    isOnboarding = false,
                    snackbarHostState = remember { SnackbarHostState() },
                    onNavigateBack = {},
                    onTryDemo = {},
                    onRestoreBackup = {},
                    onExitDemo = {},
                    onServerUrlChange = {},
                    onSecondaryServerUrlChange = {},
                    onApiTokenChange = {},
                    onHttpBasicAuthUsernameChange = {},
                    onHttpBasicAuthPasswordChange = {},
                    onAcceptInvalidCertsChange = {},
                    onConnectTimeoutChange = {},
                    onTestConnection = {},
                    onSave = {}
                )
            }
        }

        state = state.copy(
            testResult = TestResult(primaryResult = ServerTestResult.Success)
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("testResultCard").assertIsDisplayed()
    }
}
