package com.example.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.model.ClientProfileData
import com.example.ui.theme.NetCardBorder
import com.example.ui.theme.NetCardSurface
import com.example.ui.theme.NetDarkBackground
import com.example.ui.theme.NetSecondaryBlue
import com.example.ui.theme.NetTextMuted
import com.example.ui.theme.NetTextPrimary
import com.example.ui.theme.NetTextSecondary
import com.example.ui.theme.NetWarningAmber

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CustomerProfileScreen(
    initialProfile: ClientProfileData,
    googleAccountEmail: String?,
    isUpdating: Boolean,
    backendErrorMessage: String?,
    onUpdate: (ClientProfileData) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var fullName by remember { mutableStateOf(initialProfile.clientName) }
    var phone by remember { mutableStateOf(initialProfile.phone) }
    var city by remember { mutableStateOf(initialProfile.city) }
    var neighborhood by remember { mutableStateOf(initialProfile.neighborhood) }
    var latitude by remember { mutableStateOf(initialProfile.latitude.toString()) }
    var longitude by remember { mutableStateOf(initialProfile.longitude.toString()) }
    var supervisedSsid by remember { mutableStateOf(initialProfile.supervisedSsid) }
    var formError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize().testTag("customer_profile_screen"),
        containerColor = NetDarkBackground,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("profile_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Retour",
                            tint = NetTextPrimary
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            "Profil client",
                            color = NetTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        )
                        Text(
                            "Modifiez les informations de votre compte",
                            color = NetTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NetDarkBackground)
            )
        },
        bottomBar = {
            Surface(color = NetDarkBackground, shadowElevation = 12.dp) {
                Button(
                    onClick = {
                        val parsedLatitude = latitude.toDoubleOrNull()
                        val parsedLongitude = longitude.toDoubleOrNull()
                        formError = when {
                            fullName.isBlank() -> "Indiquez le nom du titulaire."
                            phone.count { it.isDigit() } < 6 -> "Indiquez un numéro de téléphone valide."
                            city.isBlank() || neighborhood.isBlank() -> "Indiquez la ville et le quartier de l'installation."
                            parsedLatitude == null || parsedLongitude == null -> "Indiquez des coordonnées GPS valides."
                            parsedLatitude !in -90.0..90.0 || parsedLongitude !in -180.0..180.0 ->
                                "Les coordonnées GPS sont hors limites."
                            supervisedSsid.isBlank() -> "Indiquez le Wi‑Fi à superviser."
                            else -> null
                        }
                        if (formError == null) {
                            onUpdate(
                                initialProfile.copy(
                                    clientName = fullName.trim(),
                                    phone = phone.trim(),
                                    city = city.trim(),
                                    neighborhood = neighborhood.trim(),
                                    latitude = parsedLatitude!!,
                                    longitude = parsedLongitude!!,
                                    djangoBackendUrl = initialProfile.djangoBackendUrl.ifBlank {
                                        BuildConfig.NETGUARD_BACKEND_URL
                                    },
                                    supervisedSsid = supervisedSsid.trim()
                                )
                            )
                        }
                    },
                    enabled = !isUpdating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .height(54.dp)
                        .testTag("profile_update_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NetSecondaryBlue)
                ) {
                    if (isUpdating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            "Mettre à jour le compte",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!googleAccountEmail.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NetCardSurface,
                    border = BorderStroke(1.dp, NetCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Compte Google", color = NetTextMuted, fontSize = 12.sp)
                        Text(
                            googleAccountEmail,
                            color = NetTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (initialProfile.clientCode.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NetSecondaryBlue.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, NetSecondaryBlue.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Code client", color = NetTextMuted, fontSize = 12.sp)
                        Text(
                            initialProfile.clientCode,
                            color = NetTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            ProfileSection(title = "Coordonnées du titulaire") {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    modifier = Modifier.fillMaxWidth().testTag("profile_input_client_name"),
                    label = { Text("Nom du titulaire") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = profileFieldColors()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { value ->
                        phone = value.filter { it.isDigit() || it in "+-() " }.take(20)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("profile_input_phone"),
                    label = { Text("Téléphone de contact") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = profileFieldColors()
                )
            }

            ProfileSection(title = "Adresse de l'installation") {
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    modifier = Modifier.fillMaxWidth().testTag("profile_input_city"),
                    label = { Text("Ville") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = profileFieldColors()
                )
                OutlinedTextField(
                    value = neighborhood,
                    onValueChange = { neighborhood = it },
                    modifier = Modifier.fillMaxWidth().testTag("profile_input_neighborhood"),
                    label = { Text("Quartier") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = profileFieldColors()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = latitude,
                        onValueChange = { latitude = it },
                        modifier = Modifier.weight(1f).testTag("profile_input_latitude"),
                        label = { Text("Latitude") },
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = profileFieldColors()
                    )
                    OutlinedTextField(
                        value = longitude,
                        onValueChange = { longitude = it },
                        modifier = Modifier.weight(1f).testTag("profile_input_longitude"),
                        label = { Text("Longitude") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = profileFieldColors()
                    )
                }
            }

            ProfileSection(title = "Wi‑Fi supervisé") {
                OutlinedTextField(
                    value = supervisedSsid,
                    onValueChange = { supervisedSsid = it },
                    modifier = Modifier.fillMaxWidth().testTag("profile_input_supervised_ssid"),
                    label = { Text("Nom du Wi‑Fi de la box") },
                    leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = profileFieldColors()
                )
            }

            formError?.let { ProfileMessage(it, NetWarningAmber) }
            backendErrorMessage?.let { ProfileMessage(it, Color(0xFFFF8A80)) }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ProfileSection(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = NetCardSurface),
        border = BorderStroke(1.dp, NetCardBorder)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = NetTextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            content()
        }
    }
}

@Composable
private fun ProfileMessage(message: String, color: Color) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.6f))
    ) {
        Text(message, Modifier.padding(12.dp), color = color, fontSize = 12.sp)
    }
}

@Composable
private fun profileFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = NetSecondaryBlue,
    unfocusedBorderColor = NetCardBorder,
    focusedTextColor = NetTextPrimary,
    unfocusedTextColor = NetTextPrimary,
    cursorColor = NetSecondaryBlue
)
