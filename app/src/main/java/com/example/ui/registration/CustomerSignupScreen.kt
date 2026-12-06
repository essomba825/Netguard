package com.example.ui.registration

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.model.ClientProfileData
import com.example.ui.theme.NetCardBorder
import com.example.ui.theme.NetCardSurface
import com.example.ui.theme.NetDarkBackground
import com.example.ui.theme.NetOnlineGreen
import com.example.ui.theme.NetSecondaryBlue
import com.example.ui.theme.NetTextMuted
import com.example.ui.theme.NetTextPrimary
import com.example.ui.theme.NetTextSecondary
import com.example.ui.theme.NetWarningAmber
import com.example.util.LocationUtils
import com.example.util.WifiDetector

private enum class PermissionPurpose { WIFI_NAME, LOCATION }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CustomerSignupScreen(
    initialProfile: ClientProfileData?,
    isAlreadyRegistered: Boolean,
    googleAccountEmail: String?,
    isRegistering: Boolean,
    backendErrorMessage: String?,
    onSubmit: (ClientProfileData) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fullName by remember { mutableStateOf(initialProfile?.clientName.orEmpty()) }
    var phone by remember { mutableStateOf(initialProfile?.phone.orEmpty()) }
    var city by remember { mutableStateOf(initialProfile?.city.orEmpty()) }
    var neighborhood by remember { mutableStateOf(initialProfile?.neighborhood.orEmpty()) }
    var latitude by remember { mutableStateOf(initialProfile?.latitude?.takeIf { it != 0.0 }) }
    var longitude by remember { mutableStateOf(initialProfile?.longitude?.takeIf { it != 0.0 }) }
    var wifiInfo by remember { mutableStateOf(WifiDetector.getConnectedWifiInfo(context)) }
    val detectedSsid = wifiInfo.ssid.takeIf { wifiInfo.isWifiConnected && it != "SSID indisponible" }.orEmpty()
    var supervisedSsid by remember {
        mutableStateOf(initialProfile?.supervisedSsid?.takeIf { it.isNotBlank() } ?: detectedSsid)
    }
    var manualWifiEntry by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var permissionPurpose by remember { mutableStateOf(PermissionPurpose.WIFI_NAME) }
    var systemLocationEnabled by remember { mutableStateOf(WifiDetector.isSystemLocationEnabled(context)) }
    // Track whether we already auto-requested permission on launch
    var autoPermissionRequested by remember { mutableStateOf(false) }

    fun refreshWifi() {
        systemLocationEnabled = WifiDetector.isSystemLocationEnabled(context)
        scope.launch {
            val latest = WifiDetector.getConnectedWifiInfoAsync(context)
            wifiInfo = latest
            val ssid = latest.ssid
            if (latest.isWifiConnected && ssid.isNotBlank() && ssid != "SSID indisponible" && !manualWifiEntry) {
                supervisedSsid = ssid
            }
        }
    }

    fun captureLocation() {
        val point = LocationUtils.getCurrentLocation(context)
        if (point.latitude != 0.0 && point.longitude != 0.0) {
            latitude = point.latitude
            longitude = point.longitude
            if (city.isBlank() || neighborhood.isBlank()) {
                scope.launch {
                    val address = withContext(Dispatchers.IO) {
                        LocationUtils.getAddressFromLocation(context, point.latitude, point.longitude)
                    }
                    if (city.isBlank() && address.city.isNotBlank()) {
                        city = address.city
                    }
                    if (neighborhood.isBlank() && address.neighborhood.isNotBlank()) {
                        neighborhood = address.neighborhood
                    }
                }
            }
        }
    }

    // Helper: check if precise location permission is granted (required by Android to read Wi-Fi SSID)
    fun isLocationGranted(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    // Build the list of permissions to request (location + NEARBY_WIFI_DEVICES on API 33+)
    fun buildWifiPermissions(): Array<String> = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
    }.toTypedArray()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locationGranted) {
            when (permissionPurpose) {
                PermissionPurpose.WIFI_NAME -> {
                    refreshWifi()
                    captureLocation() // profite de la permission pour aussi capturer la position
                }
                PermissionPurpose.LOCATION -> captureLocation()
            }
        } else if (permissionPurpose == PermissionPurpose.WIFI_NAME) {
            manualWifiEntry = true
        }
    }

    val wifiSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshWifi()
        captureLocation()
    }

    val locationSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshWifi()
        captureLocation()
    }

    fun requestPermission(purpose: PermissionPurpose) {
        permissionPurpose = purpose
        if (purpose == PermissionPurpose.WIFI_NAME) manualWifiEntry = false
        if (isLocationGranted()) {
            if (purpose == PermissionPurpose.WIFI_NAME) {
                refreshWifi()
                captureLocation()
            } else {
                captureLocation()
            }
        } else {
            permissionLauncher.launch(buildWifiPermissions())
        }
    }

    // ── Auto-request permission on first composition ──────────────────────────
    // Triggered once when the screen opens: requests location + wifi permission
    // so the user sees the permission dialog immediately and the SSID appears auto.
    LaunchedEffect(Unit) {
        if (!autoPermissionRequested) {
            autoPermissionRequested = true
            if (isLocationGranted()) {
                // Already granted: refresh wifi + location silently
                refreshWifi()
                captureLocation()
            } else {
                // Ask for permission right away (purpose = WIFI_NAME so it also refreshes wifi)
                permissionPurpose = PermissionPurpose.WIFI_NAME
                permissionLauncher.launch(buildWifiPermissions())
            }
        }
    }

    val phoneDigits = phone.count { it.isDigit() }
    Scaffold(
        modifier = modifier.fillMaxSize().testTag("django_registration_screen"),
        containerColor = NetDarkBackground,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (isAlreadyRegistered) {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = NetTextPrimary)
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            if (isAlreadyRegistered) "Profil client" else "Créer votre espace client",
                            color = NetTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        )
                        Text("Quelques informations pour protéger votre Wi‑Fi", color = NetTextSecondary, fontSize = 12.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NetDarkBackground)
            )
        },
        bottomBar = {
            Surface(color = NetDarkBackground, shadowElevation = 12.dp) {
                Button(
                    onClick = {
                        formError = when {
                            fullName.isBlank() -> "Indiquez le nom du titulaire."
                            phoneDigits < 6 -> "Indiquez un numéro de téléphone valide."
                            city.isBlank() || neighborhood.isBlank() -> "Indiquez la ville et le quartier de l'installation."
                            supervisedSsid.isBlank() -> "Sélectionnez ou saisissez le Wi‑Fi à superviser."
                            else -> null
                        }
                        if (formError == null) {
                            onSubmit(
                                ClientProfileData(
                                    clientName = fullName.trim(),
                                    city = city.trim(),
                                    neighborhood = neighborhood.trim(),
                                    phone = phone.trim(),
                                    latitude = latitude ?: 0.0,
                                    longitude = longitude ?: 0.0,
                                    clientCode = initialProfile?.clientCode?.takeIf { it.isNotBlank() }
                                        ?: LocationUtils.generateUniqueClientCode(),
                                    djangoBackendUrl = BuildConfig.NETGUARD_BACKEND_URL,
                                    supervisedSsid = supervisedSsid.trim()
                                )
                            )
                        }
                    },
                    enabled = !isRegistering,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
                        .height(54.dp).testTag("registration_screen_next_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NetSecondaryBlue)
                ) {
                    if (isRegistering) CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                    else Text("Créer mon compte", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
    ) { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ── Compte Google ─────────────────────────────────────────────────
            if (!googleAccountEmail.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NetCardSurface,
                    border = BorderStroke(1.dp, NetCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Compte Google", color = NetTextMuted, fontSize = 12.sp)
                        Text(googleAccountEmail, color = NetTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // ── Vos coordonnées ───────────────────────────────────────────────
            SectionCard(title = "Vos coordonnées") {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    modifier = Modifier.fillMaxWidth().testTag("screen_input_client_name"),
                    label = { Text("Nom du titulaire") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = signupFieldColors()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { value -> phone = value.filter { it.isDigit() || it in "+-() " }.take(20) },
                    modifier = Modifier.fillMaxWidth().testTag("screen_input_phone"),
                    label = { Text("Téléphone de contact") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = signupFieldColors()
                )
            }

            // ── Adresse de l'installation ─────────────────────────────────────
            SectionCard(title = "Adresse de l'installation") {
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    modifier = Modifier.fillMaxWidth().testTag("screen_input_city"),
                    label = { Text("Ville") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = signupFieldColors()
                )
                OutlinedTextField(
                    value = neighborhood,
                    onValueChange = { neighborhood = it },
                    modifier = Modifier.fillMaxWidth().testTag("screen_input_neighborhood"),
                    label = { Text("Quartier") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = signupFieldColors()
                )

                // GPS row — affiché avec état
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = when {
                            latitude != null && longitude != null -> NetOnlineGreen
                            !isLocationGranted() -> NetWarningAmber
                            else -> NetTextMuted
                        }
                    )
                    Text(
                        text = when {
                            latitude != null && longitude != null ->
                                "GPS : %.4f, %.4f".format(latitude, longitude)
                            !isLocationGranted() ->
                                "Autorisation GPS requise — appuyez sur Autoriser"
                            else ->
                                "Position GPS facultative"
                        },
                        color = NetTextSecondary,
                        modifier = Modifier.weight(1f),
                        fontSize = 12.sp
                    )
                    OutlinedButton(onClick = { requestPermission(PermissionPurpose.LOCATION) }) {
                        Text(
                            if (latitude != null && longitude != null) "Actualiser"
                            else if (!isLocationGranted()) "Autoriser"
                            else "Ajouter"
                        )
                    }
                }
            }

            // ── Wi-Fi à superviser ────────────────────────────────────────────
            SectionCard(title = "Wi‑Fi à superviser") {

                // État détecté automatiquement → affichage vert
                if (!manualWifiEntry && supervisedSsid.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = NetOnlineGreen.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, NetOnlineGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NetOnlineGreen)
                            Spacer(Modifier.size(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(supervisedSsid, color = NetTextPrimary, fontWeight = FontWeight.Bold)
                                Text(
                                    if (wifiInfo.isWifiConnected && wifiInfo.ssid == supervisedSsid)
                                        "Wi‑Fi détecté automatiquement ✓"
                                    else
                                        "Wi‑Fi sélectionné pour la supervision",
                                    color = NetOnlineGreen,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { requestPermission(PermissionPurpose.WIFI_NAME) }) { Text("Actualiser") }
                        OutlinedButton(onClick = { manualWifiEntry = true }) { Text("Autre Wi‑Fi") }
                    }

                } else {
                    // Pas de SSID détecté → expliquer et proposer actions
                    when {
                        !isLocationGranted() -> {
                            // Permission exacte non encore accordée
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = NetWarningAmber.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, NetWarningAmber.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "⚡ Autorisez la localisation exacte dans le dialog pour détecter le Wi‑Fi automatiquement.",
                                    Modifier.padding(12.dp),
                                    color = NetWarningAmber,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                        !systemLocationEnabled -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = NetWarningAmber.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, NetWarningAmber.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "📍 La localisation du téléphone (GPS) est désactivée. Activez-la pour que Android affiche le nom du Wi‑Fi et votre adresse.",
                                        color = NetWarningAmber,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp
                                    )
                                    OutlinedButton(onClick = {
                                        locationSettingsLauncher.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                    }) {
                                        Text("Activer la localisation")
                                    }
                                }
                            }
                        }
                        !wifiInfo.isWifiConnected -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = NetWarningAmber.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, NetWarningAmber.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Aucun Wi‑Fi actif. Connectez le téléphone au Wi‑Fi de la box, puis appuyez sur Détecter.",
                                    Modifier.padding(12.dp),
                                    color = NetWarningAmber,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                        wifiInfo.ssid == "SSID indisponible" -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = NetWarningAmber.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, NetWarningAmber.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Wi‑Fi connecté mais le nom est masqué par Android. Appuyez sur Détecter pour réessayer.",
                                    Modifier.padding(12.dp),
                                    color = NetWarningAmber,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }

                    if (manualWifiEntry) {
                        OutlinedTextField(
                            value = supervisedSsid,
                            onValueChange = { supervisedSsid = it; manualWifiEntry = true },
                            modifier = Modifier.fillMaxWidth().testTag("screen_input_supervised_ssid"),
                            label = { Text("Nom du Wi‑Fi de la box") },
                            leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = signupFieldColors()
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { requestPermission(PermissionPurpose.WIFI_NAME) }) {
                            Text("Détecter le Wi‑Fi")
                        }
                        OutlinedButton(onClick = {
                            manualWifiEntry = false
                            wifiSettingsLauncher.launch(Intent(Settings.ACTION_WIFI_SETTINGS))
                        }) { Text("Réglages Wi‑Fi") }
                    }
                    OutlinedButton(onClick = { manualWifiEntry = true }) { Text("Saisir manuellement") }

                    // Si connecté et ssid lisible mais supervisedSsid vide : propose bouton direct
                    if (wifiInfo.isWifiConnected && wifiInfo.ssid != "SSID indisponible") {
                        OutlinedButton(onClick = {
                            supervisedSsid = wifiInfo.ssid
                            manualWifiEntry = false
                        }) { Text("Utiliser « ${wifiInfo.ssid} »") }
                    }
                }
            }

            formError?.let { InlineMessage(it, NetWarningAmber) }
            backendErrorMessage?.let { InlineMessage(it, Color(0xFFFF8A80)) }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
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
private fun InlineMessage(message: String, color: Color) {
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
private fun signupFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = NetSecondaryBlue,
    unfocusedBorderColor = NetCardBorder,
    focusedTextColor = NetTextPrimary,
    unfocusedTextColor = NetTextPrimary,
    cursorColor = NetSecondaryBlue
)
