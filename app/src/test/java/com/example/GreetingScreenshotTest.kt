package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.example.ui.NetworkUiState
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.NetGuardTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [34])
class GreetingScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Screenshot test du Dashboard dans son état initial (aucune mesure).
   * Vérifie que le Dashboard s'affiche sans crash avec hasFirstMeasurement = false.
   */
  @Test
  fun dashboard_initial_state_screenshot() {
    val initialState = NetworkUiState(
        hasFirstMeasurement = false,
        latencyMs = 0,
        jitterMs = 0,
        packetLossPct = 0.0,
        pingHistory = emptyList(),
        connectedSsid = null
    )
    composeTestRule.setContent {
      NetGuardTheme {
        DashboardScreen(
            uiState = initialState,
            onNavigateToSpeedTest = {},
            onNavigateToModem3D = {},
            onReportTechnician = {}
        )
      }
    }

    composeTestRule.onRoot().captureRoboImage(
        filePath = "src/test/screenshots/dashboard_initial.png"
    )
  }
}
