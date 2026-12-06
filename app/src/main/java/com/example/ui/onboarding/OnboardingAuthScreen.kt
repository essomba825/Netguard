package com.example.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.google.firebase.auth.FirebaseUser
import com.example.R
import com.example.auth.onGoogleSignInClicked

// ─── Palette NetGuard Pro ─────────────────────────────────────────────────────
private val NgNavy        = Color(0xFF0A1628)
private val NgNavyMid     = Color(0xFF0D1E38)
private val NgBlue        = Color(0xFF1A5FB4)
private val NgBlueBright  = Color(0xFF4A9EFF)
private val NgGreen       = Color(0xFF22C55E)
private val NgSurface     = Color(0xFF162035)
private val NgBorder      = Color(0xFF1E3A5F)
private val NgTextPrimary = Color(0xFFF0F6FF)
private val NgTextMuted   = Color(0xFF7A9AB5)
private val NgGoogleBg    = Color(0xFFFFFFFF)
private val NgGoogleText  = Color(0xFF1F1F1F)

@Composable
fun OnboardingAuthScreen(
    onAuthSuccess: (FirebaseUser) -> Unit,
    onBackToDiscovery: () -> Unit,
    onContinueWithoutGoogle: () -> Unit
) {
    BackHandler(onBack = onBackToDiscovery)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Subtle pulse on the logo
    val infiniteTransition = rememberInfiniteTransition(label = "logo_pulse")
    val logoScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_pulse_scale"
    )

    // ── Google sign-in action (shared between top column and bottom bar) ──────
    val doGoogleSignIn: () -> Unit = {
        if (!isLoading) {
            isLoading = true
            errorMessage = null
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess(it)
                },
                onAuthError = { msg ->
                    isLoading = false
                    errorMessage = msg
                },
                scope = scope,
                onAuthCancelled = { reason ->
                    isLoading = false
                    errorMessage = buildString {
                        append("Google a interrompu l'autorisation.")
                        if (!reason.isNullOrBlank()) append(" Détail : $reason.")
                        append(" Vérifie que le fournisseur Google est actif dans Firebase Authentication.")
                    }
                }
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = NgNavy,
        // ── STICKY BOTTOM BAR — toujours visible ──────────────────────────
        bottomBar = {
            Surface(
                color = NgNavy,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, NgBorder.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Error banner (remonté ici quand il y en a un)
                    if (errorMessage != null) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF3B0A0A)),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_error_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFFCDD2)
                                )
                            }
                        }
                    }

                    // ── Bouton Google (toujours visible) ──────────────────
                    Surface(
                        onClick = doGoogleSignIn,
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("google_sign_in_button"),
                        shape = RoundedCornerShape(16.dp),
                        color = NgGoogleBg,
                        border = BorderStroke(1.dp, Color(0xFFDADCE0)),
                        shadowElevation = 2.dp
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = NgBlue,
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_google_logo),
                                        contentDescription = "Google",
                                        tint = Color.Unspecified,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = stringResource(R.string.auth_google_button),
                                        color = NgGoogleText,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        letterSpacing = 0.1.sp
                                    )
                                }
                            }
                        }
                    }

                    // ── Liens secondaires en ligne ────────────────────────
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onBackToDiscovery,
                            enabled = !isLoading,
                            modifier = Modifier.testTag("auth_revisit_discovery_button")
                        ) {
                            Text(
                                text = stringResource(R.string.auth_revisit_discovery),
                                color = NgTextMuted,
                                fontSize = 13.sp
                            )
                        }
                        TextButton(
                            onClick = onContinueWithoutGoogle,
                            enabled = !isLoading,
                            modifier = Modifier.testTag("continue_without_google_button")
                        ) {
                            Text(
                                text = "Continuer sans Google",
                                color = NgTextMuted,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to NgNavy,
                            0.35f to NgNavyMid,
                            0.7f to NgNavy,
                            1.0f to Color(0xFF060E1D)
                        )
                    )
                )
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // ── Top bar ──────────────────────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onBackToDiscovery,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("auth_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = NgTextMuted
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = NgSurface,
                        border = BorderStroke(1.dp, NgBorder)
                    ) {
                        Text(
                            text = stringResource(R.string.step_indicator_format, 1, 3),
                            style = MaterialTheme.typography.labelMedium,
                            color = NgBlueBright,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                // ── Hero : logo + nom + sous-titre ───────────────────────
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Surface(
                            modifier = Modifier.size(130.dp),
                            shape = CircleShape,
                            color = NgBlue.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, NgBlueBright.copy(alpha = 0.25f))
                        ) {}
                        Surface(
                            modifier = Modifier.size(110.dp),
                            shape = CircleShape,
                            color = NgBlue.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, NgBlueBright.copy(alpha = 0.4f))
                        ) {}
                        Box(
                            modifier = Modifier
                                .size(90.dp)
                                .scale(logoScale)
                                .clip(RoundedCornerShape(22.dp))
                                .background(NgNavy),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.netguard_icon_improved),
                                contentDescription = "NetGuard Pro",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(90.dp)
                                    .clip(RoundedCornerShape(22.dp))
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "NetGuard Pro",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = NgTextPrimary,
                            letterSpacing = 0.3.sp
                        )
                        Text(
                            text = stringResource(R.string.auth_badge).uppercase(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NgBlueBright,
                            letterSpacing = 2.sp
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.auth_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = NgTextPrimary,
                            textAlign = TextAlign.Center,
                            lineHeight = 30.sp
                        )
                        Text(
                            text = stringResource(R.string.auth_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NgTextMuted,
                            textAlign = TextAlign.Center,
                            lineHeight = 22.sp
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                // ── Benefits card ────────────────────────────────────────
                Card(
                    colors = CardDefaults.cardColors(containerColor = NgSurface),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, NgBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        AuthBenefitRow(
                            text = stringResource(R.string.auth_benefit_1),
                            accentColor = NgBlueBright
                        )
                        Box(Modifier.fillMaxWidth().height(1.dp).background(NgBorder))
                        AuthBenefitRow(
                            text = stringResource(R.string.auth_benefit_2),
                            accentColor = NgGreen
                        )
                        Box(Modifier.fillMaxWidth().height(1.dp).background(NgBorder))
                        AuthBenefitRow(
                            text = stringResource(R.string.auth_benefit_3),
                            accentColor = NgBlueBright
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

// ── Benefit row ───────────────────────────────────────────────────────────────
@Composable
private fun AuthBenefitRow(text: String, accentColor: Color = Color(0xFF4A9EFF)) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            modifier = Modifier.size(32.dp),
            shape = CircleShape,
            color = accentColor.copy(alpha = 0.15f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFCDD8E8),
            lineHeight = 20.sp,
            modifier = Modifier.weight(1f)
        )
    }
}
