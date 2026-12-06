package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.ui.components.ClientProfileData
import com.example.ui.registration.CustomerSignupScreen

@Composable
fun DjangoRegistrationScreen(
    initialProfile: ClientProfileData?,
    isAlreadyRegistered: Boolean,
    onCompleteRegistration: (ClientProfileData) -> Unit,
    onDismissRequest: () -> Unit,
    isRegistering: Boolean = false,
    backendErrorMessage: String? = null,
    googleAccountEmail: String? = null,
    modifier: Modifier = Modifier
) {
    CustomerSignupScreen(
        initialProfile = initialProfile,
        isAlreadyRegistered = isAlreadyRegistered,
        googleAccountEmail = googleAccountEmail,
        isRegistering = isRegistering,
        backendErrorMessage = backendErrorMessage,
        onSubmit = onCompleteRegistration,
        onCancel = onDismissRequest,
        modifier = modifier
    )
}
