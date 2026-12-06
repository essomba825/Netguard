package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.api.ClientRegistrationRequest
import com.example.api.DjangoApiClient
import com.example.api.TelemetryHeartbeatRequest
import com.example.data.AppDatabase
import com.example.data.NetworkRepository
import com.example.data.OutageLog
import com.example.data.SpeedTestRecord
import com.example.data.TechnicianTicket
import com.example.model.ClientProfileData
import com.example.model.ConnectivityState
import com.example.model.NetworkFaultType
import com.example.model.RouterHardwareModel
import com.example.util.LocationUtils
import com.example.util.NetGuardOverlayManager
import com.example.util.NetworkStateEngine
import com.example.util.OutageNotificationManager
import com.example.util.WifiDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

// ============================================================================
// RealNetworkProbeResult — résultat d'une série de probes réseau réels
// ============================================================================

data class RealNetworkProbeResult(
    val isConnected: Boolean,
    val connectionType: String,
    val ipAddressStatus: String,
    /**
     * Latence médiane réellement mesurée en ms sur plusieurs probes TCP.
     * Null si aucun probe n'a réussi (réseau inaccessible).
     */
    val latencyMs: Int?,
    /**
     * Jitter calculé comme la moyenne des écarts absolus (MAD) entre
     * latences consécutives réussies. Null si moins de 2 probes réussis.
     */
    val jitterMs: Int?,
    /**
     * Pourcentage réel de paquets perdus : (probes échoués / total) * 100.
     */
    val packetLossPct: Double,
    val detectedFault: NetworkFaultType
)

// ============================================================================
// NetworkUiState — état UI unique, source de vérité pour le Dashboard
// ============================================================================

data class NetworkUiState(
    val isLiveMode: Boolean = true,
    val liveConnectionType: String = "Wi-Fi (Détection Réelle)",
    val liveIpStatus: String = "Ligne Active (GSM/Wi-Fi)",
    val faultType: NetworkFaultType = NetworkFaultType.NONE_ONLINE,

    /**
     * État de connectivité réel détecté par NetworkCallback + métriques.
     * C'est la SOURCE DE VÉRITÉ pour le Dashboard, le Modem 3D, les notifications.
     * Tous les composants visuels DOIVENT dériver de ce champ.
     */
    val networkConnectivityState: ConnectivityState = ConnectivityState.UNKNOWN,

    val isMonitoringActive: Boolean = true,

    /**
     * Latence médiane réellement mesurée en ms.
     * Null = état initial "pas encore mesuré" ou réseau indisponible.
     * Ne jamais afficher une ancienne valeur comme actuelle en mode offline.
     */
    val latencyMs: Int = 0,

    /**
     * Jitter (MAD des latences successives) en ms.
     * 0 = état initial "pas encore mesuré".
     */
    val jitterMs: Int = 0,

    /**
     * Pourcentage de paquets perdus (0.0 à 100.0).
     */
    val packetLossPct: Double = 0.0,

    /**
     * Vrai si les métriques actuelles ne sont pas fiables (réseau perdu).
     * Quand true, l'UI affiche "—" au lieu des dernières valeurs connues.
     */
    val metricsUnavailable: Boolean = false,

    val downloadSpeedMbps: Double = 0.0,
    val uploadSpeedMbps: Double = 0.0,
    val isRunningSpeedTest: Boolean = false,
    val speedTestProgress: Float = 0f,
    val currentSpeedPhase: String = "Prêt",

    /**
     * Historique des latences réellement mesurées.
     * Démarre vide — alimenté progressivement par les mesures réelles.
     */
    val pingHistory: List<Int> = emptyList(),

    /**
     * Indique si au moins une mesure réseau réelle a été effectuée.
     * Permet de distinguer "0 ms" (bon réseau) de "pas encore mesuré".
     */
    val hasFirstMeasurement: Boolean = false,

    val selectedModemId: String = "livebox",
    val activeModemModel: RouterHardwareModel = RouterHardwareModel.createModelForFault("livebox", NetworkFaultType.NONE_ONLINE),
    val showOutagePopup: Boolean = false,
    val outagePopupMessage: String = "",
    val outageTimestampFormatted: String = "",
    val activeTicketCreated: TechnicianTicket? = null,
    val showIncidentReportDialog: Boolean = false,
    val showChannelSelectionDialog: Boolean = false,
    val selectedReportTicket: TechnicianTicket? = null,
    val userNotificationMessage: String? = null,
    val clientProfile: ClientProfileData? = null,
    val showDjangoRegistrationDialog: Boolean = false,
    val isRegisteredWithDjango: Boolean = false,
    val isRegistering: Boolean = false,
    val registrationErrorMessage: String? = null,
    val lastDjangoHeartbeatStatus: String = "Attente Sync",
    val djangoHeartbeatCount: Int = 0,
    val monitoredWifiList: List<String> = emptyList(),

    /**
     * Type de transport réseau physique (Wi-Fi Supervisé, Autre Wi-Fi, Permission Manquante, Données Mobiles, Hors Ligne).
     */
    val transportType: com.example.util.NetworkTransportType = com.example.util.NetworkTransportType.OFFLINE,

    /**
     * SSID Wi-Fi réellement connecté, lu depuis WifiDetector.
     * Null = pas encore lu ou pas connecté en Wi-Fi.
     * "SSID indisponible" = Wi-Fi actif mais permission non accordée.
     */
    val connectedSsid: String? = null,

    /**
     * SSID supervisé configuré manuellement par l'utilisateur lors de l'inscription.
     * Persiste même si le téléphone n'est pas connecté à ce réseau.
     * Distinct de connectedSsid.
     */
    val supervisedSsid: String = "",

    val currentWifiSsid: String = "Non Connecté",
    val isCurrentWifiSupervised: Boolean = true,
    val wifiSignalLevelPct: Int = 0,
    val wifiFrequencyBand: String = "N/A",
    val speedTestSamples: List<Float> = emptyList(),
    val selectedSpeedTestServer: String = "Sélection automatique du meilleur serveur...",
    val speedTestStage: String = "IDLE" // IDLE, PING, DOWNLOAD, UPLOAD, FINISHED
) {
    /** Libellé détaillé de la connexion pour le Hero Status Card */
    val activeSsidDisplay: String get() = when {
        !connectedSsid.isNullOrBlank() && connectedSsid != "SSID indisponible" -> connectedSsid
        supervisedSsid.isNotBlank() -> supervisedSsid
        else -> "Wi-Fi"
    }

    val connectionTransportDetail: String get() = when (transportType) {
        com.example.util.NetworkTransportType.WIFI_SUPERVISED ->
            "Connecté au réseau Wi-Fi supervisé \"$activeSsidDisplay\""
        com.example.util.NetworkTransportType.WIFI_OTHER ->
            if (supervisedSsid.isNotBlank()) "Connecté à \"$connectedSsid\" (Wi-Fi supervisé \"$supervisedSsid\" non connecté)"
            else "Connecté au réseau Wi-Fi \"$connectedSsid\""
        com.example.util.NetworkTransportType.WIFI_PERMISSION_REQ ->
            "Connecté au réseau Wi-Fi supervisé \"$activeSsidDisplay\""
        com.example.util.NetworkTransportType.MOBILE_DATA ->
            if (supervisedSsid.isNotBlank()) "Connecté via Données Mobiles (4G/5G) — Wi-Fi supervisé \"$supervisedSsid\" non connecté"
            else "Connecté via Données Mobiles (GSM / 4G / 5G)"
        com.example.util.NetworkTransportType.OFFLINE ->
            if (supervisedSsid.isNotBlank()) "Aucune connexion active (Wi-Fi \"$supervisedSsid\" hors de portée)"
            else "Aucune connexion réseau disponible (Wi-Fi ni Données Mobiles)"
    }
}

// ============================================================================
// NetworkMonitorViewModel
// ============================================================================

class NetworkMonitorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: NetworkRepository

    val allOutages: StateFlow<List<OutageLog>>
    val allSpeedTests: StateFlow<List<SpeedTestRecord>>
    val allTickets: StateFlow<List<TechnicianTicket>>

    private val _uiState = MutableStateFlow(NetworkUiState())
    val uiState: StateFlow<NetworkUiState> = _uiState.asStateFlow()

    private var pingJob: Job? = null
    private var networkCallbackJob: Job? = null
    private var pendingSimulatedFaultJob: Job? = null

    // ── Debounce / hysteresis pour l'état DEGRADED ───────────────────────────
    // On ne bascule en DEGRADED qu'après N mesures consécutives au-dessus du seuil.
    // On revient à ONLINE dès que les métriques redeviennent normales.
    private var consecutiveDegradedCount = 0
    private var degradedSinceMillis: Long? = null
    private val DEGRADED_THRESHOLD_COUNT = 3  // Nombre de cycles consécutifs pour basculer en DEGRADED

    // ── Cooldown pour les notifications overlay ───────────────────────────────
    // L'overlay ne doit pas être affiché plus d'une fois par état actif.

    init {
        val database = AppDatabase.getDatabase(application)
        repository = NetworkRepository(database.networkDao())

        allOutages = repository.allOutages.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
        allSpeedTests = repository.allSpeedTests.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
        allTickets = repository.allTickets.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        // ── Charger le profil sauvegardé ─────────────────────────────────────
        val prefs = application.getSharedPreferences("netguard_prefs", Context.MODE_PRIVATE)
        val isRegistered     = prefs.getBoolean("django_registered", false)
        val savedName        = prefs.getString("client_name", "") ?: ""
        val savedCity        = prefs.getString("city", "Douala") ?: "Douala"
        val savedNeighborhood= prefs.getString("neighborhood", "Akwa") ?: "Akwa"
        val savedPhone       = prefs.getString("phone", "") ?: ""
        val savedLat         = prefs.getFloat("latitude", 4.0511f).toDouble()
        val savedLng         = prefs.getFloat("longitude", 9.7679f).toDouble()
        val savedCode        = prefs.getString("client_code", "") ?: LocationUtils.generateUniqueClientCode()
        val savedUrl         = prefs.getString("django_url", BuildConfig.NETGUARD_BACKEND_URL) ?: BuildConfig.NETGUARD_BACKEND_URL
        // CORRECTION BUG SSID : Lire le SSID supervisé configuré manuellement
        val savedSsid        = prefs.getString("supervised_ssid", "") ?: ""

        val profile = if (savedName.isNotBlank()) {
            ClientProfileData(
                clientName       = savedName,
                city             = savedCity,
                neighborhood     = savedNeighborhood,
                phone            = savedPhone,
                latitude         = savedLat,
                longitude        = savedLng,
                clientCode       = savedCode,
                djangoBackendUrl = savedUrl,
                supervisedSsid   = savedSsid
            )
        } else null

        val detectedWifi = WifiDetector.getConnectedWifiInfo(application)

        // Le SSID supervisé est celui sauvegardé en premier (choix utilisateur).
        // Si vide, on utilise le SSID détecté actuellement si disponible.
        val effectiveSupervisedSsid = when {
            savedSsid.isNotBlank() -> savedSsid
            detectedWifi.isWifiConnected &&
                detectedWifi.ssid != "SSID indisponible" -> detectedWifi.ssid
            else -> ""
        }

        val wifiList   = listOf(effectiveSupervisedSsid).filter { it.isNotBlank() }
        val savedModemId = prefs.getString("selected_modem_id", "livebox") ?: "livebox"

        val currentSsid  = if (detectedWifi.isWifiConnected) detectedWifi.ssid else "Données Mobiles / GSM"
        val isSupervised = wifiList.contains(currentSsid) || !detectedWifi.isWifiConnected

        // Lire l'état réseau initial de façon synchrone (avant le premier callback)
        val measuredInitialConnectivity = NetworkStateEngine.getCurrentConnectivityState(application)
        val initialConnectivity = if (measuredInitialConnectivity == ConnectivityState.OFFLINE ||
            measuredInitialConnectivity == ConnectivityState.NO_INTERNET) {
            ConnectivityState.CONNECTING
        } else measuredInitialConnectivity
        val initialTransport    = NetworkStateEngine.getNetworkTransportType(application, effectiveSupervisedSsid)
        val initialModemModel   = RouterHardwareModel.createModelForConnectivityState(savedModemId, initialConnectivity)

        _uiState.update {
            it.copy(
                clientProfile              = profile,
                isRegisteredWithDjango     = isRegistered,
                showDjangoRegistrationDialog = !isRegistered,
                monitoredWifiList          = wifiList,
                selectedModemId            = savedModemId,
                networkConnectivityState   = initialConnectivity,
                transportType              = initialTransport,
                activeModemModel           = initialModemModel,
                currentWifiSsid            = currentSsid,
                connectedSsid              = if (detectedWifi.isWifiConnected) detectedWifi.ssid else null,
                supervisedSsid             = effectiveSupervisedSsid,
                isCurrentWifiSupervised    = isSupervised,
                wifiSignalLevelPct         = detectedWifi.signalLevelPct,
                wifiFrequencyBand          = detectedWifi.frequencyBand,
                metricsUnavailable         = !initialConnectivity.hasInternet
            )
        }

        startNetworkCallbackMonitoring()
        startContinuousMonitoring()
    }

    // ── Désenregistrer le NetworkCallback à la destruction du ViewModel ──────
    override fun onCleared() {
        super.onCleared()
        networkCallbackJob?.cancel()
        pingJob?.cancel()
        pendingSimulatedFaultJob?.cancel()
    }

    // =========================================================================
    // NetworkCallback réactif — réagit immédiatement aux changements réseau
    // =========================================================================

    /**
     * Écoute les changements réseau via [NetworkStateEngine] et met à jour
     * [NetworkUiState.networkConnectivityState] immédiatement.
     *
     * Ce mécanisme est DISTINCT du polling (startContinuousMonitoring) qui mesure
     * les métriques. Le NetworkCallback détecte les transitions réseau en temps réel.
     */
    private fun startNetworkCallbackMonitoring() {
        networkCallbackJob?.cancel()
        networkCallbackJob = viewModelScope.launch {
            NetworkStateEngine.observeConnectivity(getApplication())
                .collect { newConnectivity ->
                    val currentState  = _uiState.value
                    val previousConnectivity = currentState.networkConnectivityState

                    // Éviter de traiter des transitions identiques
                    if (newConnectivity == previousConnectivity) return@collect

                    val modemModel = RouterHardwareModel.createModelForConnectivityState(
                        currentState.selectedModemId, newConnectivity
                    )

                    // Métriques : invalider si internet est perdu
                    val metricsUnavailable = !newConnectivity.hasInternet

                    // Réinitialiser le compteur debounce DEGRADED lors d'un changement d'état
                    if (newConnectivity != ConnectivityState.ONLINE &&
                        newConnectivity != ConnectivityState.DEGRADED) {
                        consecutiveDegradedCount = 0
                        degradedSinceMillis = null
                    }

                    val transport = NetworkStateEngine.getNetworkTransportType(
                        getApplication(), currentState.supervisedSsid
                    )

                    // Mettre à jour l'UI immédiatement
                    _uiState.update {
                        it.copy(
                            networkConnectivityState = newConnectivity,
                            transportType            = transport,
                            activeModemModel         = modemModel,
                            metricsUnavailable       = metricsUnavailable,
                            // Conserver la carte de panne pour le popup si on est
                            // en panne mais mettre faultType à NONE_ONLINE quand ONLINE
                            faultType = if (newConnectivity == ConnectivityState.ONLINE ||
                                           newConnectivity == ConnectivityState.CONNECTING) {
                                NetworkFaultType.NONE_ONLINE
                            } else {
                                it.faultType
                            }
                        )
                    }

                    // Notifier selon la transition réelle
                    handleConnectivityTransition(
                        previous = previousConnectivity,
                        current  = newConnectivity
                    )
                }
        }
    }

    /**
     * Gère les transitions entre états de connectivité.
     * Envoie les notifications appropriées selon la gravité et le cooldown.
     */
    private fun handleConnectivityTransition(
        previous: ConnectivityState,
        current: ConnectivityState
    ) {
        val ssid = _uiState.value.supervisedSsid.takeIf { it.isNotBlank() }
            ?: _uiState.value.connectedSsid

        // Déléguer la logique de notification au gestionnaire (cooldown inclus)
        OutageNotificationManager.notifyConnectivityChange(
            context  = getApplication(),
            state    = current,
            ssid     = ssid,
            latencyMs = if (current == ConnectivityState.DEGRADED)
                _uiState.value.latencyMs else null
        )

        when (current) {
            ConnectivityState.OFFLINE, ConnectivityState.NO_INTERNET -> {
                val timeFormatted = SimpleDateFormat("HH:mm:ss - d MMMM yyyy", Locale.FRENCH).format(Date())

                // Message utilisateur contextualisé — séparer OFFLINE et NO_INTERNET
                val popupMessage = when (current) {
                    ConnectivityState.OFFLINE ->
                        "Connexion perdue à $timeFormatted.\n\nAucun réseau disponible. Vérifiez votre Wi-Fi ou vos données mobiles."
                    ConnectivityState.NO_INTERNET ->
                        "Pas d'accès Internet à $timeFormatted.\n\nWi-Fi connecté mais Internet indisponible. Le problème vient probablement de votre opérateur (WAN)."
                    else -> ""
                }

                // L'overlay n'est affiché que lors d'une transition vers une panne
                // et uniquement si ce n'est pas la même panne que la précédente
                _uiState.update {
                    it.copy(
                        showOutagePopup          = popupMessage.isNotBlank(),
                        outagePopupMessage       = popupMessage,
                        outageTimestampFormatted = timeFormatted
                    )
                }

                // Enregistrer l'événement en Room même si le backend est inaccessible
                viewModelScope.launch {
                    repository.logOutage(
                        OutageLog(
                            type        = current.name,
                            title       = current.heroTitle,
                            description = popupMessage,
                            durationSeconds = 0, // Sera mis à jour lors de la restauration
                            ispName     = _uiState.value.activeModemModel.provider
                        )
                    )
                }
            }

            ConnectivityState.ONLINE -> {
                OutageNotificationManager.clearAllOutageNotifications(getApplication())
                NetGuardOverlayManager.hideSystemOverlay(getApplication())

                // Message de restauration uniquement si on sort d'une panne
                val restorationMsg = if (previous == ConnectivityState.OFFLINE ||
                    previous == ConnectivityState.NO_INTERNET) {
                    "Connexion rétablie — nouvelle mesure en cours..."
                } else null

                _uiState.update {
                    it.copy(
                        showOutagePopup          = false,
                        hasFirstMeasurement      = false, // Forcer une nouvelle mesure
                        metricsUnavailable       = false,
                        userNotificationMessage  = restorationMsg
                    )
                }
            }

            ConnectivityState.CONNECTING -> {
                _uiState.update {
                    it.copy(showOutagePopup = false)
                }
            }

            else -> {}
        }
    }

    // =========================================================================
    // Registration
    // =========================================================================

    /** Reconcile the local setup screen with the profile status returned by Django after Google login. */
    fun syncGoogleCustomerProfile(
        profileComplete: Boolean,
        clientCode: String?,
        fullName: String,
        phone: String,
        region: String
    ) {
        val prefs = getApplication<Application>().getSharedPreferences("netguard_prefs", Context.MODE_PRIVATE)
        if (!profileComplete) {
            prefs.edit().putBoolean("django_registered", false).apply()
            _uiState.update {
                it.copy(
                    isRegisteredWithDjango = false,
                    showDjangoRegistrationDialog = true
                )
            }
            return
        }

        val existing = _uiState.value.clientProfile
        val regionParts = region.split(',', limit = 2).map { it.trim() }
        val resolvedClientCode = clientCode?.takeIf { it.isNotBlank() }
            ?: existing?.clientCode.orEmpty()
        val profile = existing?.copy(
            clientName = existing.clientName.ifBlank { fullName },
            city = existing.city.ifBlank { regionParts.firstOrNull().orEmpty() },
            neighborhood = existing.neighborhood.ifBlank { regionParts.getOrNull(1).orEmpty() },
            phone = existing.phone.ifBlank { phone },
            clientCode = resolvedClientCode
        ) ?: ClientProfileData(
            clientName = fullName,
            city = regionParts.firstOrNull().orEmpty(),
            neighborhood = regionParts.getOrNull(1).orEmpty(),
            phone = phone,
            latitude = 0.0,
            longitude = 0.0,
            clientCode = resolvedClientCode,
            djangoBackendUrl = prefs.getString("django_url", BuildConfig.NETGUARD_BACKEND_URL)
                ?: BuildConfig.NETGUARD_BACKEND_URL
        )

        prefs.edit()
            .putBoolean("django_registered", true)
            .putString("client_code", resolvedClientCode)
            .apply()
        _uiState.update {
            it.copy(
                clientProfile = profile,
                isRegisteredWithDjango = true,
                showDjangoRegistrationDialog = false
            )
        }
    }

    fun showRegistrationDialog() {
        _uiState.update { it.copy(showDjangoRegistrationDialog = true) }
    }

    fun dismissRegistrationDialog() {
        _uiState.update { it.copy(showDjangoRegistrationDialog = false) }
    }

    fun saveClientRegistration(profile: ClientProfileData) {
        val prefs = getApplication<Application>().getSharedPreferences("netguard_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("client_name", profile.clientName)
            .putString("city", profile.city)
            .putString("neighborhood", profile.neighborhood)
            .putString("phone", profile.phone)
            .putFloat("latitude", profile.latitude.toFloat())
            .putFloat("longitude", profile.longitude.toFloat())
            .putString("client_code", profile.clientCode)
            .putString("django_url", profile.djangoBackendUrl)
            .putString("supervised_ssid", profile.supervisedSsid)
            .putStringSet("monitored_wifi_set", setOf(profile.supervisedSsid))
            .apply()

        // Démarrer immédiatement le service de surveillance en arrière-plan
        com.example.service.NetworkMonitorService.start(getApplication())

        _uiState.update {
            it.copy(
                clientProfile           = profile,
                supervisedSsid          = profile.supervisedSsid,
                monitoredWifiList       = listOf(profile.supervisedSsid).filter { s -> s.isNotBlank() },
                isRegistering           = true,
                registrationErrorMessage = null,
                userNotificationMessage = "Connexion au serveur Django en cours..."
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val service  = DjangoApiClient.getService(profile.djangoBackendUrl)
                val response = service.registerClient(
                    ClientRegistrationRequest(
                        client_code           = profile.clientCode,
                        client_name           = profile.clientName,
                        city                  = profile.city,
                        neighborhood          = profile.neighborhood,
                        phone                 = profile.phone,
                        latitude              = profile.latitude,
                        longitude             = profile.longitude,
                        device_model          = android.os.Build.MODEL ?: "Android App",
                        monitored_wifi_ssids  = listOf(profile.supervisedSsid)
                    ),
                    authorization = prefs.getString("django_access_token", null)?.let { "Bearer $it" }
                )

                if (response.isSuccessful) {
                    prefs.edit().putBoolean("django_registered", true).apply()
                    _uiState.update {
                        it.copy(
                            isRegisteredWithDjango   = true,
                            isRegistering            = false,
                            registrationErrorMessage = null,
                            showDjangoRegistrationDialog = false,
                            lastDjangoHeartbeatStatus = "Inscrit sur Django ✓ (${response.code()})",
                            userNotificationMessage  = "Abonné ${profile.clientCode} enregistré avec succès !"
                        )
                    }
                    sendPeriodicDjangoHeartbeat()
                } else {
                    val errorBody = response.errorBody()?.string()?.take(200) ?: "Aucun détail"
                    _uiState.update {
                        it.copy(
                            isRegisteredWithDjango   = false,
                            isRegistering            = false,
                            showDjangoRegistrationDialog = true,
                            registrationErrorMessage = "Erreur serveur ${response.code()} : $errorBody\n\nVérifiez l'URL et les logs du backend.",
                            lastDjangoHeartbeatStatus = "Erreur Django ${response.code()}",
                            userNotificationMessage  = "Erreur serveur ${response.code()} : $errorBody"
                        )
                    }
                }
            } catch (e: java.net.ConnectException) {
                _uiState.update {
                    it.copy(
                        isRegisteredWithDjango   = false,
                        isRegistering            = false,
                        showDjangoRegistrationDialog = true,
                        registrationErrorMessage = "Impossible de joindre le serveur : ${profile.djangoBackendUrl}\n\n" +
                            "• Vérifiez que Django est démarré\n" +
                            "• Émulateur : utilisez http://10.0.2.2:8000\n" +
                            "• Appareil physique : http://IP_DU_PC:8000\n" +
                            "• Vérifiez le pare-feu",
                        lastDjangoHeartbeatStatus = "Backend inaccessible",
                        userNotificationMessage  = "Impossible de joindre le serveur : ${profile.djangoBackendUrl}"
                    )
                }
            } catch (e: java.net.SocketTimeoutException) {
                _uiState.update {
                    it.copy(
                        isRegisteredWithDjango   = false,
                        isRegistering            = false,
                        showDjangoRegistrationDialog = true,
                        registrationErrorMessage = "Délai d'attente dépassé (10s). Le serveur ne répond pas.",
                        lastDjangoHeartbeatStatus = "Timeout Django",
                        userNotificationMessage  = "Délai d'attente dépassé."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRegisteredWithDjango   = false,
                        isRegistering            = false,
                        showDjangoRegistrationDialog = true,
                        registrationErrorMessage = "Erreur réseau : ${e.localizedMessage ?: e.javaClass.simpleName}",
                        lastDjangoHeartbeatStatus = "Erreur réseau",
                        userNotificationMessage  = "Erreur réseau : ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    // =========================================================================
    // Heartbeat Django — respecte l'état réseau réel
    // =========================================================================

    private fun sendPeriodicDjangoHeartbeat() {
        val state   = _uiState.value
        val profile = state.clientProfile ?: return
        if (!state.isRegisteredWithDjango) return

        val connectivity = state.networkConnectivityState

        // Si le réseau est totalement perdu, ne pas envoyer un heartbeat "healthy" fictif.
        // L'event a déjà été loggé localement en Room par handleConnectivityTransition.
        if (connectivity == ConnectivityState.OFFLINE) {
            _uiState.update {
                it.copy(lastDjangoHeartbeatStatus = "Sync Django en attente (Hors ligne)")
            }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val service  = DjangoApiClient.getService(profile.djangoBackendUrl)
                val response = service.sendHeartbeat(
                    TelemetryHeartbeatRequest(
                        client_code          = profile.clientCode,
                        client_name          = profile.clientName,
                        is_online            = connectivity.hasInternet,
                        fault_type           = when (connectivity) {
                            ConnectivityState.ONLINE      -> "NONE_ONLINE"
                            ConnectivityState.DEGRADED    -> "DEGRADED"
                            ConnectivityState.NO_INTERNET -> "NO_INTERNET"
                            ConnectivityState.OFFLINE     -> "OFFLINE"
                            ConnectivityState.CONNECTING  -> "CONNECTING"
                            ConnectivityState.UNKNOWN     -> "UNKNOWN"
                        },
                        connection_type      = state.currentWifiSsid,
                        latency_ms           = if (state.metricsUnavailable) -1L else state.latencyMs.toLong(),
                        signal_strength_pct  = state.wifiSignalLevelPct,
                        ip_address           = state.liveIpStatus
                    )
                )

                if (response.isSuccessful) {
                    val newCount = state.djangoHeartbeatCount + 1
                    _uiState.update {
                        it.copy(
                            lastDjangoHeartbeatStatus = "Django Sync OK ✓ (HB #$newCount)",
                            djangoHeartbeatCount      = newCount
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(lastDjangoHeartbeatStatus = "Django API Erreur ${response.code()}")
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(lastDjangoHeartbeatStatus = "Sync Django En Attente (Offline)")
                }
            }
        }
    }

    // =========================================================================
    // Live Mode toggle
    // =========================================================================

    fun toggleLiveMode(enableLive: Boolean) {
        _uiState.update {
            it.copy(
                isLiveMode = enableLive,
                userNotificationMessage = if (enableLive)
                    "Passage en Mode Direct Réel" else "Passage en Mode Simulation Démo"
            )
        }
    }

    // =========================================================================
    // Polling continu — métriques de latence + qualité réseau
    // =========================================================================

    /**
     * Polling toutes les 3 secondes pour mesurer les métriques réseau réelles.
     *
     * IMPORTANT : Ce polling ne remplace pas le NetworkCallback.
     * Le NetworkCallback gère les transitions d'état IMMÉDIATEMENT.
     * Ce polling ajoute les métriques (latence, jitter, perte) et gère DEGRADED.
     *
     * L'état DEGRADED est déterminé ici (après N mesures consécutives),
     * car il nécessite des métriques de latence que le NetworkCallback ne fournit pas.
     */
    private fun startContinuousMonitoring() {
        pingJob?.cancel()
        pingJob = viewModelScope.launch {
            var iterationCounter = 0
            while (true) {
                delay(3000)
                iterationCounter++

                // Heartbeat Django toutes les 3 itérations (~9 secondes)
                if (iterationCounter % 3 == 0) {
                    sendPeriodicDjangoHeartbeat()
                }

                if (!_uiState.value.isMonitoringActive) continue

                if (_uiState.value.isLiveMode) {
                    performLiveMeasurement()
                } else {
                    performSimulatedMeasurement()
                }
            }
        }
    }

    /**
     * Mesure réelle des métriques réseau.
     *
     * Lit l'état de connectivité ACTUEL depuis NetworkUiState
     * (déjà mis à jour par le NetworkCallback).
     * Si le réseau est perdu, on ne tente pas de mesurer.
     */
    private suspend fun performLiveMeasurement() {
        val currentConnectivity = _uiState.value.networkConnectivityState

        // Si offline ou no_internet, invalider les métriques et ne pas sonder
        if (currentConnectivity == ConnectivityState.OFFLINE ||
            currentConnectivity == ConnectivityState.NO_INTERNET) {
            consecutiveDegradedCount = 0
            _uiState.update {
                it.copy(metricsUnavailable = true)
            }
            return
        }

        // Si CONNECTING ou UNKNOWN, attendre
        if (currentConnectivity == ConnectivityState.CONNECTING ||
            currentConnectivity == ConnectivityState.UNKNOWN) {
            return
        }

        val result       = measureRealNetworkMetrics()
        val detectedWifi = WifiDetector.getConnectedWifiInfo(getApplication())

        val newLatency = result.latencyMs
        val history    = if (newLatency != null) {
            (_uiState.value.pingHistory + newLatency).takeLast(20)
        } else {
            _uiState.value.pingHistory
        }

        val currentSsid  = if (detectedWifi.isWifiConnected) detectedWifi.ssid else "Données Mobiles / GSM"
        val isSupervised = _uiState.value.monitoredWifiList.contains(currentSsid) || !detectedWifi.isWifiConnected

        // ── Logique DEGRADED avec debounce ────────────────────────────────────
        // On ne bascule en DEGRADED qu'après DEGRADED_THRESHOLD_COUNT mesures consécutives
        // dépassant les seuils. Ceci évite les faux positifs sur un seul pic de latence.
        val isDegradedMeasurement = result.detectedFault == NetworkFaultType.FIBER_SIGNAL_LOW ||
                result.detectedFault == NetworkFaultType.WIFI_INTERFERENCE

        if (isDegradedMeasurement) {
            if (consecutiveDegradedCount == 0) degradedSinceMillis = System.currentTimeMillis()
            consecutiveDegradedCount++
        } else {
            // Réinitialiser le compteur dès qu'une mesure est normale
            consecutiveDegradedCount = 0
            degradedSinceMillis = null
        }

        // Calculer le nouvel état réseau basé sur les métriques
        val previousConnectivity = _uiState.value.networkConnectivityState
        val metricsBasedConnectivity = when {
            // Toujours respecter les états détectés par NetworkCallback pour les pannes majeures
            previousConnectivity == ConnectivityState.OFFLINE ||
            previousConnectivity == ConnectivityState.NO_INTERNET ||
            previousConnectivity == ConnectivityState.CONNECTING -> previousConnectivity

            // DEGRADED uniquement après N mesures consécutives
            isDegradedMeasurement && consecutiveDegradedCount >= DEGRADED_THRESHOLD_COUNT &&
                System.currentTimeMillis() - (degradedSinceMillis ?: System.currentTimeMillis()) >= 8_000L ->
                ConnectivityState.DEGRADED

            // Retour à ONLINE si les métriques sont normales
            !isDegradedMeasurement && previousConnectivity == ConnectivityState.DEGRADED ->
                ConnectivityState.ONLINE

            else -> previousConnectivity
        }

        // Si on bascule pour la première fois en DEGRADED, notifier
        if (metricsBasedConnectivity == ConnectivityState.DEGRADED &&
            previousConnectivity != ConnectivityState.DEGRADED) {
            OutageNotificationManager.notifyConnectivityChange(
                context   = getApplication(),
                state     = ConnectivityState.DEGRADED,
                ssid      = _uiState.value.supervisedSsid.takeIf { it.isNotBlank() },
                latencyMs = newLatency
            )
        }

        // Si on sort de DEGRADED vers ONLINE, notifier la restauration
        if (metricsBasedConnectivity == ConnectivityState.ONLINE &&
            previousConnectivity == ConnectivityState.DEGRADED) {
            OutageNotificationManager.notifyConnectivityChange(
                context   = getApplication(),
                state     = ConnectivityState.ONLINE,
                ssid      = _uiState.value.supervisedSsid.takeIf { it.isNotBlank() }
            )
        }

        // Mettre à jour le modem si l'état de connectivité a changé
        val updatedModemModel = if (metricsBasedConnectivity != previousConnectivity) {
            RouterHardwareModel.createModelForConnectivityState(
                _uiState.value.selectedModemId, metricsBasedConnectivity
            )
        } else {
            _uiState.value.activeModemModel
        }

        val transport = NetworkStateEngine.getNetworkTransportType(
            getApplication(), _uiState.value.supervisedSsid
        )

        _uiState.update {
            it.copy(
                liveConnectionType       = result.connectionType,
                liveIpStatus             = result.ipAddressStatus,
                networkConnectivityState = metricsBasedConnectivity,
                transportType            = transport,
                activeModemModel         = updatedModemModel,
                faultType                = if (metricsBasedConnectivity == ConnectivityState.ONLINE && it.isLiveMode) {
                    NetworkFaultType.NONE_ONLINE
                } else {
                    it.faultType
                },
                metricsUnavailable       = false,
                // Métriques uniquement si une mesure a réussi
                latencyMs    = if (newLatency != null) newLatency else it.latencyMs,
                jitterMs     = if (result.jitterMs != null) result.jitterMs else it.jitterMs,
                packetLossPct = result.packetLossPct,
                pingHistory  = history,
                hasFirstMeasurement = it.hasFirstMeasurement || newLatency != null,
                connectedSsid    = if (detectedWifi.isWifiConnected) detectedWifi.ssid else null,
                currentWifiSsid  = currentSsid,
                isCurrentWifiSupervised = isSupervised,
                wifiSignalLevelPct      = detectedWifi.signalLevelPct,
                wifiFrequencyBand       = detectedWifi.frequencyBand
            )
        }
    }

    private fun performSimulatedMeasurement() {
        if (_uiState.value.networkConnectivityState == ConnectivityState.ONLINE) {
            val nextPing = (15 + Random.nextInt(-4, 6)).coerceAtLeast(10)
            val history  = (_uiState.value.pingHistory + nextPing).takeLast(20)
            _uiState.update {
                it.copy(
                    latencyMs           = nextPing,
                    jitterMs            = Random.nextInt(1, 4),
                    packetLossPct       = 0.0,
                    pingHistory         = history,
                    hasFirstMeasurement = true,
                    metricsUnavailable  = false
                )
            }
        }
    }

    // =========================================================================
    // Mesure réelle des métriques réseau
    // =========================================================================

    /**
     * Effectue 10 probes TCP vers 8.8.8.8:53 et retourne les métriques calculées.
     *
     * Latence : médiane des probes réussis.
     * Jitter  : MAD (Mean Absolute Deviation) des latences consécutives.
     * Packet loss : (probes échoués / total) * 100.
     *
     * Ces seuils déclenchent DEGRADED après [DEGRADED_THRESHOLD_COUNT] cycles :
     * - Latence médiane > 220ms
     * - Packet loss > 20%
     */
    private suspend fun measureRealNetworkMetrics(): RealNetworkProbeResult = withContext(Dispatchers.IO) {
        val detectedWifi  = WifiDetector.getConnectedWifiInfoAsync(getApplication())
        val currentSsid   = if (detectedWifi.isWifiConnected) detectedWifi.ssid else ""
        val supervisedSsid = _uiState.value.supervisedSsid
        val ssidUnavailable = currentSsid.isBlank() || currentSsid == "SSID indisponible"

        if (!detectedWifi.isWifiConnected) {
            val profile   = _uiState.value.clientProfile
            val isAtHome  = false // Localisation gérée séparément pour éviter blocage IO
            if (supervisedSsid.isNotBlank() && isAtHome) {
                return@withContext RealNetworkProbeResult(
                    isConnected   = false,
                    connectionType = "GSM/Déconnecté",
                    ipAddressStatus = "Wi-Fi Domicile Perdu ($supervisedSsid)",
                    latencyMs     = null,
                    jitterMs      = null,
                    packetLossPct = 100.0,
                    detectedFault = NetworkFaultType.POWER_OUTAGE
                )
            } else {
                return@withContext RealNetworkProbeResult(
                    isConnected   = true,
                    connectionType = "Réseau Mobile GSM/4G",
                    ipAddressStatus = "GSM Actif (Hors Domicile)",
                    latencyMs     = null,
                    jitterMs      = null,
                    packetLossPct = 0.0,
                    detectedFault = NetworkFaultType.NONE_ONLINE
                )
            }
        }

        if (supervisedSsid.isNotBlank() && currentSsid != supervisedSsid && !ssidUnavailable) {
            return@withContext RealNetworkProbeResult(
                isConnected   = true,
                connectionType = "Wi-Fi ($currentSsid)",
                ipAddressStatus = "Wi-Fi Externe Connecté",
                latencyMs     = null,
                jitterMs      = null,
                packetLossPct = 0.0,
                detectedFault = NetworkFaultType.NONE_ONLINE
            )
        }

        val connType = "Wi-Fi ($currentSsid)"

        // ── 10 probes TCP ────────────────────────────────────────────────────
        val totalProbes     = 10
        val successLatencies = mutableListOf<Int>()
        var failCount       = 0

        for (i in 1..totalProbes) {
            val start   = System.currentTimeMillis()
            var success = false
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("8.8.8.8", 53), 2000)
                    success = true
                }
            } catch (e: Exception) {
                success = false
            }
            val elapsed = (System.currentTimeMillis() - start).toInt()
            if (success) successLatencies.add(elapsed) else failCount++
        }

        val packetLossPct = (failCount.toDouble() / totalProbes.toDouble()) * 100.0

        if (successLatencies.isEmpty()) {
            return@withContext RealNetworkProbeResult(
                isConnected   = false,
                connectionType = connType,
                ipAddressStatus = "$connType (Rupture WAN Internet)",
                latencyMs     = null,
                jitterMs      = null,
                packetLossPct = 100.0,
                detectedFault = NetworkFaultType.ISP_OUTAGE
            )
        }

        val sortedLatencies = successLatencies.sorted()
        val medianLatency   = if (sortedLatencies.size % 2 == 0) {
            (sortedLatencies[sortedLatencies.size / 2 - 1] + sortedLatencies[sortedLatencies.size / 2]) / 2
        } else {
            sortedLatencies[sortedLatencies.size / 2]
        }

        val jitterMs: Int? = if (successLatencies.size >= 2) {
            val deltas = successLatencies.zipWithNext { a, b -> abs(b - a) }
            deltas.sum() / deltas.size
        } else null

        // Vérification HTTP
        var httpSuccess = false
        try {
            val url  = URL("https://www.google.com")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 2000
            conn.readTimeout    = 2000
            conn.requestMethod  = "HEAD"
            httpSuccess = conn.responseCode in 200..399
            conn.disconnect()
        } catch (e: Exception) {
            httpSuccess = false
        }

        if (!httpSuccess) {
            return@withContext RealNetworkProbeResult(
                isConnected   = true,
                connectionType = connType,
                ipAddressStatus = "$connType (IP Valide - Erreur DNS/HTTP)",
                latencyMs     = medianLatency,
                jitterMs      = jitterMs,
                packetLossPct = packetLossPct,
                detectedFault = NetworkFaultType.DNS_SERVER_DOWN
            )
        }

        // ── Évaluation qualité ────────────────────────────────────────────────
        val fault = when {
            medianLatency > 220 || packetLossPct > 20.0 -> NetworkFaultType.FIBER_SIGNAL_LOW
            packetLossPct > 5.0                          -> NetworkFaultType.WIFI_INTERFERENCE
            else                                         -> NetworkFaultType.NONE_ONLINE
        }

        RealNetworkProbeResult(
            isConnected   = true,
            connectionType = connType,
            ipAddressStatus = "$connType (Opérationnel)",
            latencyMs     = medianLatency,
            jitterMs      = jitterMs,
            packetLossPct = packetLossPct,
            detectedFault = fault
        )
    }

    // =========================================================================
    // Commandes UI
    // =========================================================================

    fun selectModem(modemId: String) {
        val prefs = getApplication<Application>().getSharedPreferences("netguard_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("selected_modem_id", modemId).apply()
        _uiState.update { state ->
            val updatedModel = RouterHardwareModel.createModelForConnectivityState(
                modemId, state.networkConnectivityState
            )
            state.copy(
                selectedModemId = modemId,
                activeModemModel = updatedModel
            )
        }
    }

    /**
     * Déclenche manuellement un type de panne (simulation / menu de test).
     * NE simule jamais une panne pour masquer l'état réel.
     */
    fun triggerSimulatedFault(faultType: NetworkFaultType) {
        pendingSimulatedFaultJob?.cancel()
        if (faultType != NetworkFaultType.NONE_ONLINE) {
            _uiState.update {
                it.copy(
                    showOutagePopup = false,
                    userNotificationMessage = "Vérification de « ${faultType.title} » en cours (8 secondes)…"
                )
            }
            pendingSimulatedFaultJob = viewModelScope.launch {
                delay(8_000L)
                applySimulatedFault(faultType)
            }
            return
        }
        applySimulatedFault(faultType)
    }

    private fun applySimulatedFault(faultType: NetworkFaultType) {
        val timeFormatted = SimpleDateFormat("HH:mm:ss - d MMMM yyyy", Locale.FRENCH).format(Date())
        val updatedModel  = RouterHardwareModel.createModelForFault(_uiState.value.selectedModemId, faultType)

        val message = when (faultType) {
            NetworkFaultType.ISP_OUTAGE ->
                "ATTENTION : Rupture de fibre optique externe détectée à $timeFormatted."
            NetworkFaultType.POWER_OUTAGE ->
                "ALERTE : Coupure de courant du modem détectée à $timeFormatted."
            NetworkFaultType.FIBER_SIGNAL_LOW ->
                "AVERTISSEMENT : Atténuation importante du signal optique détectée à $timeFormatted."
            NetworkFaultType.DNS_SERVER_DOWN ->
                "INCIDENT IP : Panne des serveurs DNS à $timeFormatted."
            NetworkFaultType.WIFI_INTERFERENCE ->
                "PERFORMANCE : Interférences hertziennes détectées à $timeFormatted."
            NetworkFaultType.DHCP_POOL_EXHAUSTED ->
                "RÉSEAU LOCAL : Plage d'adresses IP DHCP saturée à $timeFormatted."
            NetworkFaultType.MODEM_OVERHEAT ->
                "SÉCURITÉ MATÉRIELLE : Surchauffe critique à $timeFormatted."
            NetworkFaultType.ETHERNET_CABLE_FAULT ->
                "CONNECTIQUE : Port LAN bridé à 10 Mbps à $timeFormatted."
            NetworkFaultType.NONE_ONLINE -> ""
        }

        if (faultType != NetworkFaultType.NONE_ONLINE) {
            val (latency, packetLoss) = when (faultType) {
                NetworkFaultType.ISP_OUTAGE, NetworkFaultType.POWER_OUTAGE,
                NetworkFaultType.DNS_SERVER_DOWN -> 999 to 100.0
                NetworkFaultType.FIBER_SIGNAL_LOW -> 185 to 12.5
                NetworkFaultType.WIFI_INTERFERENCE -> 145 to 18.0
                NetworkFaultType.MODEM_OVERHEAT -> 350 to 30.0
                NetworkFaultType.DHCP_POOL_EXHAUSTED -> 28 to 0.0
                NetworkFaultType.ETHERNET_CABLE_FAULT -> 22 to 0.0
                else -> 0 to 0.0
            }

            viewModelScope.launch {
                repository.logOutage(
                    OutageLog(
                        type            = faultType.name,
                        title           = faultType.title,
                        description     = message,
                        durationSeconds = Random.nextLong(120, 1800),
                        ispName         = updatedModel.provider
                    )
                )
            }

            OutageNotificationManager.showOutageSystemNotification(
                context = getApplication(),
                faultType = faultType,
                modemName = updatedModel.name
            )

            _uiState.update {
                it.copy(
                    faultType                = faultType,
                    latencyMs                = latency,
                    packetLossPct            = packetLoss,
                    activeModemModel         = updatedModel,
                    showOutagePopup          = true,
                    outagePopupMessage       = message,
                    outageTimestampFormatted = timeFormatted
                )
            }
        } else {
            // Restauration manuelle
            OutageNotificationManager.clearAllOutageNotifications(getApplication())
            NetGuardOverlayManager.hideSystemOverlay(getApplication())

            val connectivity = _uiState.value.networkConnectivityState
            val restoredModem = RouterHardwareModel.createModelForConnectivityState(
                _uiState.value.selectedModemId, connectivity
            )

            _uiState.update {
                it.copy(
                    faultType           = NetworkFaultType.NONE_ONLINE,
                    latencyMs           = 0,
                    jitterMs            = 0,
                    packetLossPct       = 0.0,
                    hasFirstMeasurement = false,
                    metricsUnavailable  = false,
                    activeModemModel    = restoredModem,
                    showOutagePopup     = false,
                    userNotificationMessage = "Réseau rétabli — nouvelle mesure en cours..."
                )
            }
        }
    }

    fun dismissPopup() {
        _uiState.update { it.copy(showOutagePopup = false) }
    }

    fun openChannelSelection() {
        _uiState.update { it.copy(showChannelSelectionDialog = true) }
    }

    fun closeChannelSelection() {
        _uiState.update { it.copy(showChannelSelectionDialog = false) }
    }

    fun reportTicketToTechnicians() {
        val currentFault  = _uiState.value.faultType
        val ticketNumber  = "TKT-" + System.currentTimeMillis().toString().takeLast(5)
        val faultName     = currentFault.title
        val modemName     = _uiState.value.activeModemModel.name

        val newTicket = TechnicianTicket(
            ticketNumber = ticketNumber,
            faultType    = faultName,
            status       = "EN_ATTENTE",
            description  = "Signalement automatique NetGuard : $faultName. Une anomalie de connexion a été détectée. Merci de vérifier la ligne et de confirmer la prise en charge.",
            modemModel   = modemName
        )

        viewModelScope.launch {
            repository.createTechnicianTicket(newTicket)
        }

        _uiState.update {
            it.copy(
                showOutagePopup        = false,
                activeTicketCreated    = newTicket,
                showIncidentReportDialog = true,
                selectedReportTicket   = newTicket,
                userNotificationMessage = "Ticket $ticketNumber créé !"
            )
        }
    }

    fun openIncidentReport(ticket: TechnicianTicket? = null) {
        _uiState.update {
            it.copy(
                showIncidentReportDialog = true,
                selectedReportTicket     = ticket ?: it.activeTicketCreated
            )
        }
    }

    fun updateTicketStatus(ticketId: Long, newStatus: String) {
        viewModelScope.launch {
            repository.updateTicketStatus(ticketId, newStatus)
            _uiState.update {
                it.copy(userNotificationMessage = "Statut mis à jour : $newStatus")
            }
        }
    }

    fun closeIncidentReport() {
        _uiState.update { it.copy(showIncidentReportDialog = false) }
    }

    fun clearNotificationMessage() {
        _uiState.update { it.copy(userNotificationMessage = null) }
    }

    fun selectSpeedTestServer(serverName: String) {
        _uiState.update { it.copy(selectedSpeedTestServer = serverName) }
    }

    // =========================================================================
    // Speed Test (inchangé — logique de mesure réelle conservée)
    // =========================================================================

    fun startSpeedTest() {
        if (_uiState.value.isRunningSpeedTest) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRunningSpeedTest   = true,
                    speedTestProgress    = 0f,
                    speedTestStage       = "PING",
                    currentSpeedPhase    = "Recherche du meilleur serveur proche...",
                    speedTestSamples     = emptyList(),
                    downloadSpeedMbps    = 0.0,
                    uploadSpeedMbps      = 0.0
                )
            }

            // 0. Sélection automatique du meilleur serveur Ookla/Cloudflare selon la position
            val profile = _uiState.value.clientProfile
            val target = com.example.util.OoklaServerSelector.selectBestServer(
                userLat = profile?.latitude,
                userLon = profile?.longitude
            )

            _uiState.update {
                it.copy(
                    selectedSpeedTestServer = target.displayName,
                    currentSpeedPhase = "Analyse du Ping (${target.displayName})..."
                )
            }

            // 1. Ping (6 probes sur le serveur sélectionné, exclusion du 1er cold-start)
            val pingMeasurements = mutableListOf<Int>()
            target.initialPingMs?.let { pingMeasurements.add(it) }
            for (i in 1..5) {
                val elapsed = withContext(Dispatchers.IO) {
                    val start = System.currentTimeMillis()
                    try {
                        val conn = (URL(target.latencyCheckUrl).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 2500
                            readTimeout = 2500
                            requestMethod = "GET"
                            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                        }
                        val code = conn.responseCode
                        conn.disconnect()
                        if (code in 200..299) (System.currentTimeMillis() - start).toInt() else null
                    } catch (_: Exception) {
                        null
                    }
                }
                if (elapsed != null) pingMeasurements.add(elapsed)

                _uiState.update {
                    it.copy(
                        speedTestProgress = 0.03f + (i * 0.03f),
                        latencyMs = elapsed ?: it.latencyMs
                    )
                }
            }

            val stablePings = if (pingMeasurements.size > 2) pingMeasurements.drop(1) else pingMeasurements
            val testPing = if (stablePings.isNotEmpty()) stablePings.min() else 999
            val testJitter: Int = if (stablePings.size >= 2) {
                val deltas = stablePings.zipWithNext { a, b -> abs(b - a) }
                deltas.sum() / deltas.size
            } else 0

            _uiState.update {
                it.copy(
                    speedTestProgress   = 0.20f,
                    latencyMs           = testPing,
                    jitterMs            = testJitter,
                    hasFirstMeasurement = true,
                    speedTestStage      = "DOWNLOAD",
                    currentSpeedPhase   = "Mesure du débit descendant (Download)..."
                )
            }

            // 2. Download (4 connexions parallèles, warm-up 1.5s + 5.5s utiles, moyenne tronquée style Ookla)
            val dlWarmupMs = 1500L
            val dlTotalMs = 7000L
            val dlSamples = mutableListOf<Float>()
            val dlIntervalSamples = mutableListOf<Double>()
            val bytesReadTotal = java.util.concurrent.atomic.AtomicLong(0)
            val dlStartTime = System.currentTimeMillis()

            coroutineScope {
                val jobs = List(4) { idx ->
                    launch(Dispatchers.IO) {
                        val baseDlUrl = target.downloadUrls[idx % target.downloadUrls.size]
                        while (System.currentTimeMillis() - dlStartTime < dlTotalMs) {
                            try {
                                val reqUrl = if (target.isOoklaServer) {
                                    "$baseDlUrl?x=${System.currentTimeMillis()}_$idx"
                                } else baseDlUrl
                                val url = URL(reqUrl)
                                val conn = url.openConnection() as HttpURLConnection
                                conn.connectTimeout = 4000
                                conn.readTimeout = 4000
                                conn.requestMethod = "GET"
                                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                                conn.connect()
                                if (conn.responseCode in 200..299) {
                                    conn.inputStream.use { input ->
                                        val buffer = ByteArray(65536)
                                        var bytesRead = input.read(buffer)
                                        while (bytesRead != -1) {
                                            bytesReadTotal.addAndGet(bytesRead.toLong())
                                            if (System.currentTimeMillis() - dlStartTime >= dlTotalMs) break
                                            bytesRead = input.read(buffer)
                                        }
                                    }
                                }
                                conn.disconnect()
                            } catch (_: Exception) {
                                break
                            }
                        }
                    }
                }

                launch {
                    var elapsed = 0L
                    var prevBytes = 0L
                    var prevTime = dlStartTime
                    while (elapsed < dlTotalMs && jobs.any { it.isActive }) {
                        delay(250)
                        val now = System.currentTimeMillis()
                        elapsed = now - dlStartTime
                        val curBytes = bytesReadTotal.get()
                        val dtSec = ((now - prevTime).coerceAtLeast(1)) / 1000.0
                        val instMbps = ((curBytes - prevBytes) * 8.0) / dtSec / 1_000_000.0
                        prevBytes = curBytes
                        prevTime = now

                        if (elapsed >= dlWarmupMs) {
                            dlIntervalSamples.add(instMbps)
                        }
                        dlSamples.add(instMbps.toFloat())
                        _uiState.update { state ->
                            state.copy(
                                speedTestProgress = 0.20f + ((elapsed.toFloat() / dlTotalMs) * 0.45f).coerceIn(0f, 0.45f),
                                downloadSpeedMbps = String.format(Locale.US, "%.1f", instMbps).toDouble(),
                                speedTestSamples = dlSamples.toList()
                            )
                        }
                    }
                }
            }

            val finalDl = computeOoklaTrimmedMean(
                samples = dlIntervalSamples,
                fallbackBytes = bytesReadTotal.get(),
                fallbackElapsedMs = (System.currentTimeMillis() - dlStartTime).coerceAtLeast(1)
            )

            _uiState.update {
                it.copy(
                    speedTestProgress = 0.65f,
                    downloadSpeedMbps = String.format(Locale.US, "%.1f", finalDl).toDouble(),
                    speedTestStage    = "UPLOAD",
                    currentSpeedPhase = "Mesure du débit montant (Upload)...",
                    speedTestSamples  = emptyList()
                )
            }

            // 3. Upload (4 connexions, blocs fixes 256 Ko acquittés par le serveur, warm-up 1.5s + 5.5s utiles)
            val ulWarmupMs = 1500L
            val ulTotalMs = 7000L
            val ulSamples = mutableListOf<Float>()
            val ulIntervalSamples = mutableListOf<Double>()
            val bytesWrittenTotal = java.util.concurrent.atomic.AtomicLong(0)
            val ulStartTime = System.currentTimeMillis()
            val fixedPayload = ByteArray(262144)

            coroutineScope {
                val jobs = List(4) {
                    launch(Dispatchers.IO) {
                        while (System.currentTimeMillis() - ulStartTime < ulTotalMs) {
                            try {
                                val url = URL(target.uploadUrl)
                                val conn = url.openConnection() as HttpURLConnection
                                conn.connectTimeout = 4000
                                conn.readTimeout = 4000
                                conn.doOutput = true
                                conn.requestMethod = "POST"
                                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                                conn.setRequestProperty("Content-Type", "application/octet-stream")
                                conn.setFixedLengthStreamingMode(fixedPayload.size)
                                conn.connect()
                                conn.outputStream.use { output ->
                                    output.write(fixedPayload)
                                    output.flush()
                                }
                                if (conn.responseCode in 200..299) {
                                    bytesWrittenTotal.addAndGet(fixedPayload.size.toLong())
                                }
                                conn.disconnect()
                            } catch (_: Exception) {
                                break
                            }
                        }
                    }
                }

                launch {
                    var elapsed = 0L
                    var prevBytes = 0L
                    var prevTime = ulStartTime
                    while (elapsed < ulTotalMs && jobs.any { it.isActive }) {
                        delay(250)
                        val now = System.currentTimeMillis()
                        elapsed = now - ulStartTime
                        val curBytes = bytesWrittenTotal.get()
                        val dtSec = ((now - prevTime).coerceAtLeast(1)) / 1000.0
                        val instMbps = ((curBytes - prevBytes) * 8.0) / dtSec / 1_000_000.0
                        prevBytes = curBytes
                        prevTime = now

                        if (elapsed >= ulWarmupMs) {
                            ulIntervalSamples.add(instMbps)
                        }
                        ulSamples.add(instMbps.toFloat())
                        _uiState.update { state ->
                            state.copy(
                                speedTestProgress = 0.65f + ((elapsed.toFloat() / ulTotalMs) * 0.34f).coerceIn(0f, 0.34f),
                                uploadSpeedMbps = String.format(Locale.US, "%.1f", instMbps).toDouble(),
                                speedTestSamples = ulSamples.toList()
                            )
                        }
                    }
                }
            }

            val finalUl = computeOoklaTrimmedMean(
                samples = ulIntervalSamples,
                fallbackBytes = bytesWrittenTotal.get(),
                fallbackElapsedMs = (System.currentTimeMillis() - ulStartTime).coerceAtLeast(1)
            )

            val record = SpeedTestRecord(
                downloadMbps  = String.format(Locale.US, "%.1f", finalDl).toDouble(),
                uploadMbps    = String.format(Locale.US, "%.1f", finalUl).toDouble(),
                latencyMs     = testPing,
                jitterMs      = testJitter,
                packetLossPct = _uiState.value.packetLossPct
            )
            repository.addSpeedTest(record)

            _uiState.update {
                it.copy(
                    isRunningSpeedTest = false,
                    speedTestProgress  = 1.0f,
                    downloadSpeedMbps  = String.format(Locale.US, "%.1f", finalDl).toDouble(),
                    uploadSpeedMbps    = String.format(Locale.US, "%.1f", finalUl).toDouble(),
                    speedTestStage     = "FINISHED",
                    currentSpeedPhase  = "Test terminé !"
                )
            }
        }
    }

    /**
     * Moyenne tronquée style Ookla Speedtest :
     * exclut les 15% les plus bas et les 10% les plus hauts des tranches post-warmup.
     */
    private fun computeOoklaTrimmedMean(
        samples: List<Double>,
        fallbackBytes: Long,
        fallbackElapsedMs: Long
    ): Double {
        val nonZero = samples.filter { it > 0.0 }.sorted()
        if (nonZero.size >= 4) {
            val lo = (nonZero.size * 0.15).toInt()
            val hi = (nonZero.size * 0.90).toInt().coerceAtLeast(lo + 1)
            return nonZero.subList(lo, hi).average()
        }
        if (nonZero.isNotEmpty()) return nonZero.average()
        return (fallbackBytes * 8.0) / (fallbackElapsedMs / 1000.0) / 1_000_000.0
    }
}
