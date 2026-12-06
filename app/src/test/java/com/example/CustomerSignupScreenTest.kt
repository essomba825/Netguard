package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.model.ClientProfileData
import com.example.ui.registration.CustomerSignupScreen
import com.example.ui.theme.NetGuardTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CustomerSignupScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun newAccountShowsCreateButton() {
        showCustomerForm()

        composeTestRule.onNodeWithText("Créer mon compte").assertIsDisplayed()
    }

    private fun showCustomerForm() {
        composeTestRule.setContent {
            NetGuardTheme {
                CustomerSignupScreen(
                    initialProfile = ClientProfileData(clientCode = "NG-TEST"),
                    isAlreadyRegistered = false,
                    googleAccountEmail = null,
                    isRegistering = false,
                    backendErrorMessage = null,
                    onSubmit = {},
                    onCancel = {}
                )
            }
        }
    }
}
