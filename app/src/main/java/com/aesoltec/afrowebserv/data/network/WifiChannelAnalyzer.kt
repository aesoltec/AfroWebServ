package com.aesoltec.afrowebserv.data.network

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

data class ChannelCongestionMetric(
    val channel: Int,
    val band: WifiBand,
    val frequencyMhz: Int,
    val coChannelCount: Int,
    val overlappingCount: Int,
    val strongestRssiDbm: Int?,
    val congestionScore: Float, // 0f (libre) -> 100f (saturé)
    val isDfs: Boolean = false,
    val isRecommendedStandard: Boolean = false
) {
    val ratingLabel: String
        get() = when {
            congestionScore < 20f -> "Libre"
            congestionScore < 45f -> "Bon"
            congestionScore < 70f -> "Chargé"
            else -> "Saturé"
        }
}

data class WifiChannelAnalysisReport(
    val band: WifiBand,
    val channelMetrics: List<ChannelCongestionMetric>,
    val bestPrimaryChannel: Int?,
    val bestPrimaryScore: Float,
    val bestDfsChannel: Int?,
    val bestDfsScore: Float?,
    val currentChannel: Int?,
    val currentChannelScore: Float?,
    val apCountInBand: Int,
    val recommendationText: String
)

/**
 * Analyseur spectral universel des canaux Wi-Fi (2,4 / 5 / 6 GHz) — `INNOV-16`.
 * 100 % indépendant du constructeur (fonctionne avec tout point d'accès standard 802.11).
 * Calcule le score de congestion pondéré par la puissance RSSI et le chevauchement spectral
 * (20 / 40 / 80 / 160 MHz) afin de recommander le canal le moins encombré.
 */
object WifiChannelAnalyzer {

    val CHANNELS_24 = (1..13).toList()
    val NON_OVERLAPPING_24 = setOf(1, 6, 11)

    val CHANNELS_5_NON_DFS = listOf(36, 40, 44, 48, 149, 153, 157, 161, 165)
    val CHANNELS_5_DFS = listOf(52, 56, 60, 64, 100, 104, 108, 112, 116, 120, 124, 128, 132, 136, 140, 144)
    val CHANNELS_5_ALL = (CHANNELS_5_NON_DFS + CHANNELS_5_DFS).sorted()

    val CHANNELS_6_PSC = listOf(5, 21, 37, 53, 69, 85, 101, 117, 133, 149, 165, 181, 197, 213, 229)

    fun analyze(
        accessPoints: List<WifiAccessPointItem>,
        band: WifiBand,
        connectedInfo: ConnectedWifiInfo? = null,
        excludeConnectedAp: Boolean = true
    ): WifiChannelAnalysisReport {
        val targetBand = if (band == WifiBand.ALL) {
            resolveDefaultBand(accessPoints, connectedInfo)
        } else {
            band
        }

        val bandAps = accessPoints.filter { it.band == targetBand && it.channel > 0 }
        val connectedBssid = connectedInfo?.bssid?.uppercase().orEmpty()
        val interferingAps = if (excludeConnectedAp) {
            bandAps.filterNot { ap ->
                ap.isConnected || (connectedBssid.isNotEmpty() && ap.bssid.equals(connectedBssid, ignoreCase = true))
            }
        } else {
            bandAps
        }

        val candidateChannels = when (targetBand) {
            WifiBand.BAND_24 -> CHANNELS_24
            WifiBand.BAND_5 -> CHANNELS_5_ALL
            WifiBand.BAND_6 -> (CHANNELS_6_PSC + bandAps.map { it.channel }).distinct().sorted()
            WifiBand.ALL -> CHANNELS_24
        }

        val metrics = candidateChannels.map { ch ->
            val centerFreq = channelToFrequencyMhz(targetBand, ch)
            var coChannel = 0
            var overlapping = 0
            var strongest: Int? = null
            var interferencePower = 0.0

            interferingAps.forEach { ap ->
                val apFreq = if (ap.frequencyMhz > 0) ap.frequencyMhz else channelToFrequencyMhz(targetBand, ap.channel)
                val halfWidthMhz = (ap.channelWidthMhz.coerceAtLeast(20) / 2.0)
                val overlap = spectralOverlapWeight(centerFreq.toDouble(), apFreq.toDouble(), halfWidthMhz, targetBand)
                if (ap.channel == ch) {
                    coChannel++
                    overlapping++
                    strongest = if (strongest == null) ap.rssiDbm else max(strongest!!, ap.rssiDbm)
                    interferencePower += rssiToInterferenceUnits(ap.rssiDbm) * 1.15
                } else if (overlap > 0.04) {
                    overlapping++
                    strongest = if (strongest == null) ap.rssiDbm else max(strongest!!, ap.rssiDbm)
                    // Adjacent-channel interference penalty is slightly harsher on 2.4 GHz
                    val aciFactor = if (targetBand == WifiBand.BAND_24) 1.0 else 0.9
                    interferencePower += rssiToInterferenceUnits(ap.rssiDbm) * overlap * aciFactor
                }
            }

            // Compress raw RF interference sum into intuitive 0..100 score
            // Reference: ~1 strong AP at -45 dBm yields ~65; 2+ strong overlapping APs approach 90-100
            val score = if (interferencePower <= 0.0) {
                0f
            } else {
                val normalized = (1.0 - kotlin.math.exp(-interferencePower / 180.0)) * 100.0
                normalized.toFloat().coerceIn(1f, 100f)
            }

            val isDfs = targetBand == WifiBand.BAND_5 && ch in CHANNELS_5_DFS
            val isRecommendedStd = when (targetBand) {
                WifiBand.BAND_24 -> ch in NON_OVERLAPPING_24
                WifiBand.BAND_5 -> ch in CHANNELS_5_NON_DFS
                WifiBand.BAND_6 -> ch in CHANNELS_6_PSC
                WifiBand.ALL -> false
            }

            ChannelCongestionMetric(
                channel = ch,
                band = targetBand,
                frequencyMhz = centerFreq,
                coChannelCount = coChannel,
                overlappingCount = overlapping,
                strongestRssiDbm = strongest,
                congestionScore = score,
                isDfs = isDfs,
                isRecommendedStandard = isRecommendedStd
            )
        }

        val primaryCandidates = when (targetBand) {
            WifiBand.BAND_24 -> metrics.filter { it.isRecommendedStandard }
            WifiBand.BAND_5 -> metrics.filter { !it.isDfs }
            WifiBand.BAND_6 -> metrics.filter { it.isRecommendedStandard }.ifEmpty { metrics }
            WifiBand.ALL -> metrics
        }

        val bestPrimary = primaryCandidates.minWithOrNull(
            compareBy<ChannelCongestionMetric> { it.congestionScore }
                .thenBy { it.coChannelCount }
                .thenBy { it.overlappingCount }
                .thenBy { it.channel }
        )

        val bestDfs = if (targetBand == WifiBand.BAND_5) {
            metrics.filter { it.isDfs }.minWithOrNull(
                compareBy<ChannelCongestionMetric> { it.congestionScore }
                    .thenBy { it.coChannelCount }
                    .thenBy { it.channel }
            )
        } else null

        val currentCh = connectedInfo?.takeIf {
            it.isConnected && it.channel > 0 && WifiRealtimeScanner.frequencyToBand(it.frequencyMhz) == targetBand
        }?.channel
        val currentScore = currentCh?.let { ch -> metrics.firstOrNull { it.channel == ch }?.congestionScore }

        val recommendation = buildRecommendationText(
            band = targetBand,
            apCount = interferingAps.size,
            bestPrimary = bestPrimary,
            bestDfs = bestDfs,
            currentCh = currentCh,
            currentScore = currentScore
        )

        return WifiChannelAnalysisReport(
            band = targetBand,
            channelMetrics = metrics,
            bestPrimaryChannel = bestPrimary?.channel,
            bestPrimaryScore = bestPrimary?.congestionScore ?: 0f,
            bestDfsChannel = bestDfs?.channel,
            bestDfsScore = bestDfs?.congestionScore,
            currentChannel = currentCh,
            currentChannelScore = currentScore,
            apCountInBand = bandAps.size,
            recommendationText = recommendation
        )
    }

    fun resolveDefaultBand(
        accessPoints: List<WifiAccessPointItem>,
        connectedInfo: ConnectedWifiInfo?
    ): WifiBand {
        if (connectedInfo != null && connectedInfo.isConnected && connectedInfo.frequencyMhz > 0) {
            return WifiRealtimeScanner.frequencyToBand(connectedInfo.frequencyMhz)
        }
        return when {
            accessPoints.any { it.band == WifiBand.BAND_24 } -> WifiBand.BAND_24
            accessPoints.any { it.band == WifiBand.BAND_5 } -> WifiBand.BAND_5
            accessPoints.any { it.band == WifiBand.BAND_6 } -> WifiBand.BAND_6
            else -> WifiBand.BAND_24
        }
    }

    fun channelToFrequencyMhz(band: WifiBand, channel: Int): Int = when (band) {
        WifiBand.BAND_24 -> if (channel == 14) 2484 else 2407 + channel * 5
        WifiBand.BAND_5 -> 5000 + channel * 5
        WifiBand.BAND_6 -> 5950 + channel * 5
        WifiBand.ALL -> 2407 + channel * 5
    }

    /**
     * Normalized overlap weight in [0, 1] using raised-cosine / Gaussian falloff across channel bandwidth.
     */
    internal fun spectralOverlapWeight(
        targetFreqMhz: Double,
        apFreqMhz: Double,
        apHalfWidthMhz: Double,
        band: WifiBand
    ): Double {
        val dist = abs(targetFreqMhz - apFreqMhz)
        val effectiveHalf = if (band == WifiBand.BAND_24) {
            // 802.11b/g/n 20 MHz occupies ~22 MHz total mask (+-11 MHz); 40 MHz occupies +-20 MHz
            max(11.0, apHalfWidthMhz + 1.0)
        } else {
            max(10.0, apHalfWidthMhz)
        }
        // On 2.4 GHz, partial overlap extends slightly beyond half-width due to spectral mask skirts
        val cutoff = if (band == WifiBand.BAND_24) effectiveHalf * 1.15 else effectiveHalf
        if (dist >= cutoff) return 0.0
        val normalized = dist / cutoff
        return (1.0 - normalized * normalized).coerceIn(0.0, 1.0)
    }

    /**
     * Converts RSSI (dBm) into linear interference weight so nearby strong APs dominate distant weak ones.
     */
    internal fun rssiToInterferenceUnits(rssiDbm: Int): Double {
        val clamped = rssiDbm.coerceIn(-100, -25)
        // Maps -95 dBm -> ~1.5, -75 dBm -> ~17, -60 dBm -> ~100, -45 dBm -> ~562 (capped slightly for stability)
        val linear = 10.0.pow((clamped + 100) / 20.0)
        return linear.coerceIn(0.5, 420.0)
    }

    private fun buildRecommendationText(
        band: WifiBand,
        apCount: Int,
        bestPrimary: ChannelCongestionMetric?,
        bestDfs: ChannelCongestionMetric?,
        currentCh: Int?,
        currentScore: Float?
    ): String {
        if (bestPrimary == null) {
            return "Aucun canal analysable sur la bande ${band.label}."
        }
        if (apCount == 0) {
            return "Aucun réseau concurrent détecté sur ${band.label} : canal ${bestPrimary.channel} recommandé."
        }
        val base = if (currentCh != null && currentScore != null && currentCh != bestPrimary.channel) {
            val improvement = (currentScore - bestPrimary.congestionScore).toInt()
            if (improvement >= 10) {
                "Passer du canal $currentCh au canal ${bestPrimary.channel} (${bestPrimary.ratingLabel.lowercase()}) réduit l'encombrement estimé de $improvement pts."
            } else {
                "Votre canal actuel ($currentCh) est déjà proche de l'optimal ; canal ${bestPrimary.channel} reste le plus propre."
            }
        } else {
            val stdNote = when (band) {
                WifiBand.BAND_24 -> " (non-chevauchant 1/6/11)"
                WifiBand.BAND_5 -> " (non-DFS)"
                WifiBand.BAND_6 -> " (PSC)"
                WifiBand.ALL -> ""
            }
            "Canal optimal ${band.label} : CH ${bestPrimary.channel}$stdNote — congestion ${bestPrimary.congestionScore.toInt()}% (${bestPrimary.ratingLabel})."
        }

        val dfsSuffix = if (bestDfs != null && bestDfs.congestionScore + 15f < bestPrimary.congestionScore) {
            " Alternative DFS encore plus libre : CH ${bestDfs.channel} (${bestDfs.congestionScore.toInt()}%)."
        } else {
            ""
        }
        return base + dfsSuffix
    }
}
