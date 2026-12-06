package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.model.ClientProfileData
import com.example.ui.profile.CustomerProfileScreen
import com.example.ui.theme.NetGuardTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CustomerProfileScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun profileShowsUpdateButtonInsteadOfCreateButton() {
        showProfile()

        composeTestRule.onNodeWithText("Mettre à jour le compte").assertIsDisplayed()
        composeTestRule.onNodeWithText("Créer mon compte").assertDoesNotExist()
    }

    @Test
    fun profileBackButtonReturnsToDashboard() {
        var backRequested = false
        showProfile(onBack = { backRequested = true })

        composeTestRule.onNodeWithTag("profile_back_button").performClick()

        assertTrue(backRequested)
    }

    private fun showProfile(onBack: () -> Unit = {}) {
        composeTestRule.setContent {
            NetGuardTheme {
                CustomerProfileScreen(
                    initialProfile = ClientProfileData(
                        clientName = "Client Test",
                        phone = "+237600000000",
                        clientCode = "NG-TEST",
                        supervisedSsid = "WiFi-Test"
                    ),
                    googleAccountEmail = null,
                    isUpdating = false,
                    backendErrorMessage = null,
                    onUpdate = {},
                    onBack = onBack
                )
            }
        }
    }
}
