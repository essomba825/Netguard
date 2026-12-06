package com.example.model

/**
 * Machine d'état réseau de NetGuard.
 *
 * Ces états représentent la situation réseau réelle détectée — ils ne sont
 * jamais simulés ou inférés sans preuve technique.
 *
 * ONLINE     — Wi-Fi connecté + NET_CAPABILITY_VALIDATED présent + métriques normales
 * DEGRADED   — Internet accessible mais latence/perte élevées (après N mesures consécutives)
 * NO_INTERNET — Wi-Fi connecté mais pas de NET_CAPABILITY_VALIDATED (portail captif, WAN coupé)
 * OFFLINE    — Aucun réseau actif disponible
 * CONNECTING — Transition réseau en cours (entre OFFLINE et ONLINE)
 * UNKNOWN    — État indéterminable (au démarrage avant la première mesure)
 */
enum class ConnectivityState {
    ONLINE,
    DEGRADED,
    NO_INTERNET,
    OFFLINE,
    CONNECTING,
    UNKNOWN;

    /** Vrai si l'utilisateur a un accès Internet fonctionnel. */
    val hasInternet: Boolean get() = this == ONLINE || this == DEGRADED

    /** Vrai si la connexion a un problème quelconque. */
    val hasProblem: Boolean get() = this != ONLINE && this != UNKNOWN && this != CONNECTING

    /** Sévérité pour la logique de notification (0 = aucune, 3 = critique). */
    val notificationSeverity: Int get() = when (this) {
        ONLINE     -> 0
        DEGRADED   -> 1
        NO_INTERNET -> 2
        OFFLINE    -> 3
        CONNECTING -> 0
        UNKNOWN    -> 0
    }

    /** Libellé court affiché dans l'interface. */
    val displayLabel: String get() = when (this) {
        ONLINE      -> "EN LIGNE"
        DEGRADED    -> "CONNEXION DÉGRADÉE"
        NO_INTERNET -> "PAS D'ACCÈS INTERNET"
        OFFLINE     -> "HORS LIGNE"
        CONNECTING  -> "CONNEXION EN COURS"
        UNKNOWN     -> "ÉTAT INCONNU"
    }

    /** Message principal affiché dans le Hero Status Card. */
    val heroTitle: String get() = when (this) {
        ONLINE      -> "Réseau Opérationnel"
        DEGRADED    -> "Connexion Ralentie"
        NO_INTERNET -> "Pas d'Accès Internet"
        OFFLINE     -> "Connexion Perdue"
        CONNECTING  -> "Connexion en cours..."
        UNKNOWN     -> "Analyse en cours..."
    }

    /** Détail secondaire affiché sous le titre hero. */
    val heroSubtitle: String get() = when (this) {
        ONLINE      -> "Tous les services Internet sont accessibles."
        DEGRADED    -> "Internet accessible mais performances dégradées."
        NO_INTERNET -> "Wi-Fi connecté mais Internet inaccessible."
        OFFLINE     -> "Aucune connexion réseau détectée."
        CONNECTING  -> "Établissement de la connexion réseau..."
        UNKNOWN     -> "Première mesure en cours..."
    }
}

/**
 * Convertit un [NetworkFaultType] (type de panne spécifique) vers un [ConnectivityState]
 * générique. Utilisé pour la compatibilité avec l'ancien système de pannes simulées.
 */
fun NetworkFaultType.toConnectivityState(): ConnectivityState {
    return when (this) {
        NetworkFaultType.NONE_ONLINE          -> ConnectivityState.ONLINE
        NetworkFaultType.WIFI_INTERFERENCE    -> ConnectivityState.DEGRADED
        NetworkFaultType.FIBER_SIGNAL_LOW     -> ConnectivityState.DEGRADED
        NetworkFaultType.ETHERNET_CABLE_FAULT -> ConnectivityState.DEGRADED
        NetworkFaultType.DHCP_POOL_EXHAUSTED  -> ConnectivityState.DEGRADED
        NetworkFaultType.DNS_SERVER_DOWN      -> ConnectivityState.NO_INTERNET
        NetworkFaultType.ISP_OUTAGE           -> ConnectivityState.NO_INTERNET
        NetworkFaultType.MODEM_OVERHEAT       -> ConnectivityState.OFFLINE
        NetworkFaultType.POWER_OUTAGE         -> ConnectivityState.OFFLINE
    }
}
