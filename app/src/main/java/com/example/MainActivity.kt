package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.api.DjangoApiClient
import com.example.api.GoogleLoginRequest
import com.example.ui.MainScreen
import com.example.ui.NetworkMonitorViewModel
import com.example.ui.onboarding.OnboardingAuthScreen
import com.example.ui.onboarding.OnboardingDiscoveryScreen
import com.example.ui.onboarding.theme.NetGuardOnboardingTheme
import com.example.ui.theme.NetGuardTheme
import com.example.service.NetworkMonitorService
import com.example.util.OutageNotificationManager
import com.example.util.NetGuardOverlayManager
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val viewModel: NetworkMonitorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Create Notification Channel for System Alerts
        OutageNotificationManager.createNotificationChannel(this)
        OutageNotificationManager.clearAllOutageNotifications(this)
        NetGuardOverlayManager.hideSystemOverlay(this)
        NetworkMonitorService.startIfConfigured(this)

        setContent {
            NetGuardTheme {
                NetGuardAppEntry(viewModelProvider = { viewModel })
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun NetGuardAppEntry(viewModelProvider: () -> NetworkMonitorViewModel) {
    val context = LocalContext.current
    val firebaseConfigured = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }
    var stage by rememberSaveable { mutableIntStateOf(0) }
    var authFlowStarted by rememberSaveable { mutableStateOf(false) }
    var continueWithoutGoogle by rememberSaveable { mutableStateOf(false) }
    var signedInUser by remember { mutableStateOf<FirebaseUser?>(null) }
    var backendSessionReady by rememberSaveable { mutableStateOf(false) }
    var backendSessionError by rememberSaveable { mutableStateOf<String?>(null) }
    var backendRetry by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    if (continueWithoutGoogle) {
        MainScreen(
            viewModel = viewModelProvider(),
            onSignOut = { continueWithoutGoogle = false }
        )
        return
    }

    if (!firebaseConfigured) {
        EntryScreens(
            stage = stage,
            onStageChange = { stage = it },
            onAuthSuccess = {},
            onContinueWithoutGoogle = { continueWithoutGoogle = true }
        )
        return
    }

    val auth = remember { FirebaseAuth.getInstance() }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    // Firebase may retain a previous session, but it must not skip onboarding or
    // launch a Google account flow before the user explicitly reaches sign-in.
    val user = if (authFlowStarted) currentUser ?: signedInUser else null
    LaunchedEffect(user?.uid, backendRetry) {
        if (user == null) {
            backendSessionReady = false
            backendSessionError = null
        } else {
            backendSessionReady = false
            backendSessionError = null
            try {
                val firebaseIdToken = user.getIdToken(false).await().token
                    ?: error("Firebase n'a pas fourni de jeton d'identification.")
                val response = withContext(Dispatchers.IO) {
                    DjangoApiClient.getService().googleLogin(GoogleLoginRequest(firebaseIdToken))
                }
                if (!response.isSuccessful) {
                    val details = response.errorBody()?.string()?.take(250).orEmpty()
                    error("Django a refusé la connexion (${response.code()})${if (details.isNotBlank()) " : $details" else "."}")
                }
                val session = response.body() ?: error("Réponse Django vide.")
                context.getSharedPreferences("netguard_prefs", android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putString("django_access_token", session.access)
                    .putString("django_refresh_token", session.refresh)
                    .putString("django_email", session.user.email)
                    .apply()
                viewModelProvider().syncGoogleCustomerProfile(
                    profileComplete = session.profile_complete,
                    clientCode = session.client_code,
                    fullName = session.user.full_name.ifBlank { user.displayName.orEmpty() },
                    phone = session.user.phone_number.ifBlank { user.phoneNumber.orEmpty() },
                    region = session.user.region
                )
                backendSessionReady = true
            } catch (e: Exception) {
                backendSessionError = e.localizedMessage ?: "Impossible de joindre le backend Django."
            }
        }
    }

    if (user == null) {
        EntryScreens(
            stage = stage,
            onStageChange = { stage = it },
            onAuthSuccess = {
                signedInUser = it
                authFlowStarted = true
            },
            onContinueWithoutGoogle = { continueWithoutGoogle = true }
        )
    } else if (!backendSessionReady) {
        BackendSessionScreen(
            error = backendSessionError,
            onRetry = { backendRetry++ },
            onSignOut = {
                context.getSharedPreferences("netguard_prefs", android.content.Context.MODE_PRIVATE)
                    .edit().remove("django_access_token").remove("django_refresh_token").apply()
                signOut(
                    credentialManager = credentialManager,
                    scope = scope,
                    onSignOutComplete = { signedInUser = null }
                )
            }
        )
    } else {
        MainScreen(
            viewModel = viewModelProvider(),
            googleDisplayName = user.displayName,
            googlePhoneNumber = user.phoneNumber,
            googleEmail = user.email,
            onSignOut = {
                signOut(
                    credentialManager = credentialManager,
                    scope = scope,
                    onSignOutComplete = { signedInUser = null }
                )
            }
        )
    }
}

@androidx.compose.runtime.Composable
private fun BackendSessionScreen(error: String?, onRetry: () -> Unit, onSignOut: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (error == null) {
            CircularProgressIndicator()
            Text("Connexion sécurisée à NetGuard…", style = MaterialTheme.typography.bodyLarge)
        } else {
            Text("Connexion Django impossible", style = MaterialTheme.typography.titleMedium)
            Text(error, style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onRetry) { Text("Réessayer") }
            Button(onClick = onSignOut) { Text("Changer de compte") }
        }
    }
}

@androidx.compose.runtime.Composable
private fun EntryScreens(
    stage: Int,
    onStageChange: (Int) -> Unit,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onContinueWithoutGoogle: () -> Unit
) {
    NetGuardOnboardingTheme {
        AnimatedContent(targetState = stage, label = "netguard_entry_onboarding") { currentStage ->
            if (currentStage == 0) {
                OnboardingDiscoveryScreen(onContinueToAuth = { onStageChange(1) })
            } else {
                OnboardingAuthScreen(
                    onAuthSuccess = onAuthSuccess,
                    onBackToDiscovery = { onStageChange(0) },
                    onContinueWithoutGoogle = onContinueWithoutGoogle
                )
            }
        }
    }
}


