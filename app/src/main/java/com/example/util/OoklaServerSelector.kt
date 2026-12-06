package com.example.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class SelectedSpeedTestTarget(
    val displayName: String,
    val isOoklaServer: Boolean,
    val downloadUrls: List<String>,
    val uploadUrl: String,
    val latencyCheckUrl: String,
    val initialPingMs: Int?
)

private data class OoklaServerCandidate(
    val sponsor: String,
    val name: String,
    val country: String,
    val uploadUrl: String,
    val lat: Double,
    val lon: Double,
    val distanceKm: Double
) {
    val baseUrl: String get() = uploadUrl.substringBeforeLast("/")
    val latencyUrl: String get() = "$baseUrl/latency.txt"
    val downloadUrls: List<String>
        get() = listOf("$baseUrl/random4000x4000.jpg", "$baseUrl/random2000x2000.jpg")
}

object OoklaServerSelector {
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"

    private val cloudflareFallback = SelectedSpeedTestTarget(
        displayName = "Serveur optimal Cloudflare (Auto)",
        isOoklaServer = false,
        downloadUrls = listOf("https://speed.cloudflare.com/__down?bytes=25000000"),
        uploadUrl = "https://speed.cloudflare.com/__up",
        latencyCheckUrl = "https://speed.cloudflare.com/__down?bytes=0",
        initialPingMs = null
    )

    suspend fun selectBestServer(
        userLat: Double? = null,
        userLon: Double? = null
    ): SelectedSpeedTestTarget = withContext(Dispatchers.IO) {
        try {
            val configXml = fetchText("https://www.speedtest.net/speedtest-config.php", 5000)
            var clientLat = userLat?.takeIf { it != 0.0 } ?: 0.0
            var clientLon = userLon?.takeIf { it != 0.0 } ?: 0.0
            var isp = ""
            if (configXml != null) {
                val (ipLat, ipLon, detectedIsp) = parseClientConfig(configXml)
                if (clientLat == 0.0 && clientLon == 0.0) {
                    clientLat = ipLat
                    clientLon = ipLon
                }
                isp = detectedIsp
            }

            val serversXml = fetchText("https://www.speedtest.net/speedtest-servers-static.php", 7000)
                ?: return@withContext cloudflareFallback

            val candidates = parseServers(serversXml, clientLat, clientLon).take(5)
            if (candidates.isEmpty()) return@withContext cloudflareFallback

            // Ping top 5 closest Ookla servers + Cloudflare in parallel
            val (ooklaBest, cfPing) = coroutineScope {
                val ooklaResults = candidates.map { candidate ->
                    async {
                        val ms = measureHttpPing(candidate.latencyUrl)
                        candidate to ms
                    }
                }
                val cfDeferred = async {
                    measureHttpPing("https://speed.cloudflare.com/__down?bytes=0")
                }
                val bestOokla = ooklaResults.awaitAll()
                    .filter { it.second != null }
                    .minByOrNull { it.second!! }
                bestOokla to cfDeferred.await()
            }

            if (ooklaBest != null) {
                val (server, pingMs) = ooklaBest
                // Use Ookla server unless Cloudflare is dramatically faster (>2x faster)
                if (cfPing == null || pingMs!! <= cfPing * 2) {
                    val ispSuffix = if (isp.isNotBlank()) " • $isp" else ""
                    return@withContext SelectedSpeedTestTarget(
                        displayName = "${server.sponsor} (${server.name})$ispSuffix",
                        isOoklaServer = true,
                        downloadUrls = server.downloadUrls,
                        uploadUrl = server.uploadUrl,
                        latencyCheckUrl = server.latencyUrl,
                        initialPingMs = pingMs
                    )
                }
            }

            cloudflareFallback.copy(initialPingMs = cfPing)
        } catch (_: Exception) {
            cloudflareFallback
        }
    }

    private fun fetchText(urlString: String, timeoutMs: Int): String? {
        return try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun measureHttpPing(urlString: String): Int? {
        return try {
            val t0 = System.currentTimeMillis()
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) (System.currentTimeMillis() - t0).toInt() else null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseClientConfig(xml: String): Triple<Double, Double, String> {
        var lat = 0.0
        var lon = 0.0
        var isp = ""
        try {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(StringReader(xml))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "client") {
                    lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: 0.0
                    lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: 0.0
                    isp = parser.getAttributeValue(null, "isp").orEmpty()
                    break
                }
                event = parser.next()
            }
        } catch (_: Exception) {
        }
        return Triple(lat, lon, isp)
    }

    private fun parseServers(xml: String, clientLat: Double, clientLon: Double): List<OoklaServerCandidate> {
        val list = mutableListOf<OoklaServerCandidate>()
        try {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(StringReader(xml))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "server") {
                    val url = parser.getAttributeValue(null, "url").orEmpty()
                    val sponsor = parser.getAttributeValue(null, "sponsor").orEmpty()
                    val name = parser.getAttributeValue(null, "name").orEmpty()
                    val country = parser.getAttributeValue(null, "country").orEmpty()
                    val slat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: 0.0
                    val slon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: 0.0
                    if (url.startsWith("http") && sponsor.isNotBlank()) {
                        val dist = haversineKm(clientLat, clientLon, slat, slon)
                        list.add(
                            OoklaServerCandidate(
                                sponsor = sponsor,
                                name = name,
                                country = country,
                                uploadUrl = url,
                                lat = slat,
                                lon = slon,
                                distanceKm = dist
                            )
                        )
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
        }
        return list.sortedBy { it.distanceKm }
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }
}
