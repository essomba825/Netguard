package com.example

import com.example.model.ConnectivityState
import com.example.model.NetworkFaultType
import com.example.model.toConnectivityState
import org.junit.Assert.*
import org.junit.Test

/**
 * Tests unitaires de la machine d'état réseau NetGuard.
 *
 * Ces tests couvrent :
 * 1. Les propriétés sémantiques de ConnectivityState
 * 2. Le mapping NetworkFaultType → ConnectivityState
 * 3. Les règles de notification (transitions et cooldown)
 * 4. La logique debounce DEGRADED
 *
 * NOTE sur les tests manuels (non testables sans appareil physique) :
 * - La réception réelle des callbacks NetworkCallback
 * - L'affichage visuel du modem 3D
 * - La réception des notifications système
 * - La persistance des SharedPreferences au redémarrage
 */
class NetworkStateMachineTest {

    // =========================================================================
    // 1. Propriétés sémantiques de ConnectivityState
    // =========================================================================

    @Test
    fun `ONLINE has internet and no problem`() {
        assertTrue(ConnectivityState.ONLINE.hasInternet)
        assertFalse(ConnectivityState.ONLINE.hasProblem)
        assertEquals(0, ConnectivityState.ONLINE.notificationSeverity)
    }

    @Test
    fun `DEGRADED has internet but is a problem`() {
        assertTrue(ConnectivityState.DEGRADED.hasInternet)
        assertTrue(ConnectivityState.DEGRADED.hasProblem)
        assertEquals(1, ConnectivityState.DEGRADED.notificationSeverity)
    }

    @Test
    fun `NO_INTERNET has no internet and is a problem`() {
        assertFalse(ConnectivityState.NO_INTERNET.hasInternet)
        assertTrue(ConnectivityState.NO_INTERNET.hasProblem)
        assertEquals(2, ConnectivityState.NO_INTERNET.notificationSeverity)
    }

    @Test
    fun `OFFLINE has no internet and is a problem`() {
        assertFalse(ConnectivityState.OFFLINE.hasInternet)
        assertTrue(ConnectivityState.OFFLINE.hasProblem)
        assertEquals(3, ConnectivityState.OFFLINE.notificationSeverity)
    }

    @Test
    fun `CONNECTING has no problem and no internet`() {
        assertFalse(ConnectivityState.CONNECTING.hasInternet)
        assertFalse(ConnectivityState.CONNECTING.hasProblem)
        assertEquals(0, ConnectivityState.CONNECTING.notificationSeverity)
    }

    @Test
    fun `UNKNOWN has no problem`() {
        assertFalse(ConnectivityState.UNKNOWN.hasProblem)
        assertEquals(0, ConnectivityState.UNKNOWN.notificationSeverity)
    }

    @Test
    fun `severity ordering is correct`() {
        assertTrue(
            ConnectivityState.OFFLINE.notificationSeverity >
            ConnectivityState.NO_INTERNET.notificationSeverity
        )
        assertTrue(
            ConnectivityState.NO_INTERNET.notificationSeverity >
            ConnectivityState.DEGRADED.notificationSeverity
        )
        assertTrue(
            ConnectivityState.DEGRADED.notificationSeverity >
            ConnectivityState.ONLINE.notificationSeverity
        )
    }

    // =========================================================================
    // 2. Labels et messages de l'interface
    // =========================================================================

    @Test
    fun `all states have non-blank displayLabel`() {
        ConnectivityState.values().forEach { state ->
            assertTrue(
                "displayLabel should not be blank for $state",
                state.displayLabel.isNotBlank()
            )
        }
    }

    @Test
    fun `all states have non-blank heroTitle`() {
        ConnectivityState.values().forEach { state ->
            assertTrue(
                "heroTitle should not be blank for $state",
                state.heroTitle.isNotBlank()
            )
        }
    }

    @Test
    fun `all states have non-blank heroSubtitle`() {
        ConnectivityState.values().forEach { state ->
            assertTrue(
                "heroSubtitle should not be blank for $state",
                state.heroSubtitle.isNotBlank()
            )
        }
    }

    // =========================================================================
    // 3. Mapping NetworkFaultType → ConnectivityState
    // =========================================================================

    @Test
    fun `NONE_ONLINE maps to ONLINE`() {
        assertEquals(ConnectivityState.ONLINE, NetworkFaultType.NONE_ONLINE.toConnectivityState())
    }

    @Test
    fun `ISP_OUTAGE maps to NO_INTERNET`() {
        assertEquals(ConnectivityState.NO_INTERNET, NetworkFaultType.ISP_OUTAGE.toConnectivityState())
    }

    @Test
    fun `DNS_SERVER_DOWN maps to NO_INTERNET`() {
        assertEquals(ConnectivityState.NO_INTERNET, NetworkFaultType.DNS_SERVER_DOWN.toConnectivityState())
    }

    @Test
    fun `POWER_OUTAGE maps to OFFLINE`() {
        assertEquals(ConnectivityState.OFFLINE, NetworkFaultType.POWER_OUTAGE.toConnectivityState())
    }

    @Test
    fun `MODEM_OVERHEAT maps to OFFLINE`() {
        assertEquals(ConnectivityState.OFFLINE, NetworkFaultType.MODEM_OVERHEAT.toConnectivityState())
    }

    @Test
    fun `FIBER_SIGNAL_LOW maps to DEGRADED`() {
        assertEquals(ConnectivityState.DEGRADED, NetworkFaultType.FIBER_SIGNAL_LOW.toConnectivityState())
    }

    @Test
    fun `WIFI_INTERFERENCE maps to DEGRADED`() {
        assertEquals(ConnectivityState.DEGRADED, NetworkFaultType.WIFI_INTERFERENCE.toConnectivityState())
    }

    @Test
    fun `ETHERNET_CABLE_FAULT maps to DEGRADED`() {
        assertEquals(ConnectivityState.DEGRADED, NetworkFaultType.ETHERNET_CABLE_FAULT.toConnectivityState())
    }

    @Test
    fun `DHCP_POOL_EXHAUSTED maps to DEGRADED`() {
        assertEquals(ConnectivityState.DEGRADED, NetworkFaultType.DHCP_POOL_EXHAUSTED.toConnectivityState())
    }

    @Test
    fun `all NetworkFaultTypes map to a non-UNKNOWN ConnectivityState`() {
        NetworkFaultType.values().forEach { fault ->
            val state = fault.toConnectivityState()
            assertNotEquals(
                "Fault $fault should not map to UNKNOWN",
                ConnectivityState.UNKNOWN,
                state
            )
            assertNotEquals(
                "Fault $fault should not map to CONNECTING",
                ConnectivityState.CONNECTING,
                state
            )
        }
    }

    // =========================================================================
    // 4. Règles de notification (logique pure — sans Android Context)
    // =========================================================================

    /**
     * Simule la logique de cooldown et de transition pour les notifications.
     * Reproduit la logique de OutageNotificationManager.notifyConnectivityChange()
     * de façon isolée pour être testable sans Android Context.
     */
    private fun simulateNotificationDecisions(transitions: List<ConnectivityState>): List<String> {
        val decisions = mutableListOf<String>()
        var lastState: ConnectivityState? = null
        var outageWasNotified = false

        for (newState in transitions) {
            val previousState = lastState

            // Même état — pas de notification
            if (newState == previousState) {
                decisions.add("SKIP_SAME_STATE:$newState")
                continue
            }

            when (newState) {
                ConnectivityState.OFFLINE -> {
                    outageWasNotified = true
                    decisions.add("NOTIFY_CRITICAL_OFFLINE")
                }
                ConnectivityState.NO_INTERNET -> {
                    outageWasNotified = true
                    decisions.add("NOTIFY_CRITICAL_NO_INTERNET")
                }
                ConnectivityState.DEGRADED -> {
                    decisions.add("NOTIFY_WARNING_DEGRADED")
                    // outageWasNotified reste false pour DEGRADED
                }
                ConnectivityState.ONLINE -> {
                    if (outageWasNotified &&
                        (previousState == ConnectivityState.OFFLINE ||
                         previousState == ConnectivityState.NO_INTERNET)) {
                        outageWasNotified = false
                        decisions.add("NOTIFY_RESTORED")
                    } else {
                        decisions.add("CLEAR_ONLY")
                    }
                }
                ConnectivityState.CONNECTING, ConnectivityState.UNKNOWN -> {
                    decisions.add("NO_NOTIF:$newState")
                }
            }

            lastState = newState
        }

        return decisions
    }

    @Test
    fun `ONLINE to OFFLINE sends critical notification`() {
        val decisions = simulateNotificationDecisions(
            listOf(ConnectivityState.ONLINE, ConnectivityState.OFFLINE)
        )
        assertTrue(decisions.any { it == "NOTIFY_CRITICAL_OFFLINE" })
    }

    @Test
    fun `ONLINE to NO_INTERNET sends critical notification`() {
        val decisions = simulateNotificationDecisions(
            listOf(ConnectivityState.ONLINE, ConnectivityState.NO_INTERNET)
        )
        assertTrue(decisions.any { it == "NOTIFY_CRITICAL_NO_INTERNET" })
    }

    @Test
    fun `OFFLINE repeated does not send additional notification`() {
        val decisions = simulateNotificationDecisions(
            listOf(
                ConnectivityState.ONLINE,
                ConnectivityState.OFFLINE,
                ConnectivityState.OFFLINE
            )
        )
        val criticalCount = decisions.count { it == "NOTIFY_CRITICAL_OFFLINE" }
        assertEquals("Should only notify offline once", 1, criticalCount)
        assertTrue(decisions.any { it.startsWith("SKIP_SAME_STATE") })
    }

    @Test
    fun `OFFLINE to ONLINE sends restored notification`() {
        val decisions = simulateNotificationDecisions(
            listOf(
                ConnectivityState.ONLINE,
                ConnectivityState.OFFLINE,
                ConnectivityState.ONLINE
            )
        )
        assertTrue(decisions.any { it == "NOTIFY_RESTORED" })
    }

    @Test
    fun `DEGRADED to ONLINE does NOT send restored notification`() {
        // DEGRADED ne déclenche pas outageWasNotified → pas de restauration
        val decisions = simulateNotificationDecisions(
            listOf(
                ConnectivityState.ONLINE,
                ConnectivityState.DEGRADED,
                ConnectivityState.ONLINE
            )
        )
        assertFalse("DEGRADED→ONLINE should NOT send restored notif", decisions.any { it == "NOTIFY_RESTORED" })
        assertTrue("DEGRADED→ONLINE should only clear", decisions.any { it == "CLEAR_ONLY" })
    }

    @Test
    fun `ONLINE to DEGRADED sends warning notification`() {
        val decisions = simulateNotificationDecisions(
            listOf(ConnectivityState.ONLINE, ConnectivityState.DEGRADED)
        )
        assertTrue(decisions.any { it == "NOTIFY_WARNING_DEGRADED" })
    }

    @Test
    fun `NO_INTERNET to ONLINE sends restored notification`() {
        val decisions = simulateNotificationDecisions(
            listOf(
                ConnectivityState.ONLINE,
                ConnectivityState.NO_INTERNET,
                ConnectivityState.ONLINE
            )
        )
        assertTrue(decisions.any { it == "NOTIFY_RESTORED" })
    }

    @Test
    fun `CONNECTING state generates no notification`() {
        val decisions = simulateNotificationDecisions(
            listOf(ConnectivityState.ONLINE, ConnectivityState.CONNECTING)
        )
        assertTrue(decisions.any { it.startsWith("NO_NOTIF") })
        assertFalse(decisions.any { it.startsWith("NOTIFY") })
    }

    // =========================================================================
    // 5. Logique debounce DEGRADED (reproduit le comportement du ViewModel)
    // =========================================================================

    /**
     * Simule la logique debounce du ViewModel pour l'état DEGRADED.
     * DEGRADED ne s'active qu'après N mesures consécutives dégradées.
     */
    private fun simulateDegradedDebounce(
        measurements: List<Boolean>, // true = dégradé, false = normal
        threshold: Int = 3
    ): List<ConnectivityState> {
        var consecutiveCount = 0
        var currentState = ConnectivityState.ONLINE
        val states = mutableListOf<ConnectivityState>()

        for (isDegraded in measurements) {
            if (isDegraded) {
                consecutiveCount++
            } else {
                consecutiveCount = 0
            }

            currentState = when {
                isDegraded && consecutiveCount >= threshold -> ConnectivityState.DEGRADED
                !isDegraded && currentState == ConnectivityState.DEGRADED -> ConnectivityState.ONLINE
                else -> currentState
            }

            states.add(currentState)
        }

        return states
    }

    @Test
    fun `single degraded measurement does not trigger DEGRADED state`() {
        val states = simulateDegradedDebounce(
            listOf(false, false, true, false, false)
        )
        assertTrue("Single degraded should not trigger DEGRADED", states.none { it == ConnectivityState.DEGRADED })
    }

    @Test
    fun `two consecutive degraded measurements do not trigger DEGRADED state`() {
        val states = simulateDegradedDebounce(
            listOf(false, true, true, false, false)
        )
        assertTrue("Two consecutive degraded should not trigger DEGRADED", states.none { it == ConnectivityState.DEGRADED })
    }

    @Test
    fun `three consecutive degraded measurements trigger DEGRADED state`() {
        val states = simulateDegradedDebounce(
            listOf(false, true, true, true, false)
        )
        assertTrue("Three consecutive degraded SHOULD trigger DEGRADED", states.any { it == ConnectivityState.DEGRADED })
    }

    @Test
    fun `recovery to normal resets to ONLINE`() {
        val states = simulateDegradedDebounce(
            listOf(true, true, true, false) // 3 dégradés puis retour normal
        )
        assertEquals(ConnectivityState.DEGRADED, states[2])  // Après 3 dégradés
        assertEquals(ConnectivityState.ONLINE, states[3])     // Retour à ONLINE
    }

    @Test
    fun `intermittent degradation does not trigger DEGRADED state`() {
        // true, false, true, false — jamais 3 consécutifs
        val states = simulateDegradedDebounce(
            listOf(true, false, true, false, true, false)
        )
        assertTrue("Intermittent degradation should not trigger DEGRADED",
            states.none { it == ConnectivityState.DEGRADED })
    }

    // =========================================================================
    // 6. Tests de NetworkTransportType
    // =========================================================================

    @Test
    fun `NetworkTransportType identifies wifi vs mobile data correctly`() {
        assertTrue(com.example.util.NetworkTransportType.WIFI_SUPERVISED.isWifi)
        assertTrue(com.example.util.NetworkTransportType.WIFI_OTHER.isWifi)
        assertTrue(com.example.util.NetworkTransportType.WIFI_PERMISSION_REQ.isWifi)
        assertFalse(com.example.util.NetworkTransportType.MOBILE_DATA.isWifi)

        assertTrue(com.example.util.NetworkTransportType.MOBILE_DATA.isMobileData)
        assertFalse(com.example.util.NetworkTransportType.WIFI_SUPERVISED.isMobileData)
    }

    @Test
    fun `NetworkTransportType has valid display labels`() {
        com.example.util.NetworkTransportType.values().forEach { transport ->
            assertTrue(transport.displayLabel.isNotBlank())
        }
    }
}
