package com.aesoltec.afrowebserv.data.network

import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoAntennaPoint(
    val latDeg: Double,
    val lonDeg: Double,
    val groundAltitudeM: Double = 0.0,
    val mastHeightM: Double = 10.0
) {
    val totalHeightM: Double
        get() = groundAltitudeM + mastHeightM
}

data class LinkBudgetParams(
    val frequencyGhz: Double = 5.5,
    val txPowerDbm: Double = 20.0,
    val txGainDbi: Double = 23.0,
    val rxGainDbi: Double = 23.0,
    val cableLossDb: Double = 1.0
)

data class PtPLinkResult(
    val distanceKm: Double,
    val distanceMeters: Double,
    val forwardAzimuthDeg: Double,
    val reverseAzimuthDeg: Double,
    val cardinalDirection: String,
    val elevationTiltDeg: Double,
    val reverseTiltDeg: Double,
    val fresnelRadiusMidM: Double,
    val fresnelClearance60M: Double,
    val earthBulgeMidM: Double,
    val requiredObstacleClearanceM: Double,
    val fsplDb: Double,
    val estimatedRssiDbm: Double,
    val frequencyGhz: Double,
    val heightAM: Double,
    val heightBM: Double
) {
    val formattedDistance: String
        get() = if (distanceKm < 1.0) {
            String.format(Locale.US, "%.0f m", distanceMeters)
        } else {
            String.format(Locale.US, "%.2f km", distanceKm)
        }

    val formattedAzimuthSummary: String
        get() = String.format(Locale.US, "%.1f° %s", forwardAzimuthDeg, cardinalDirection)
}

/**
 * Calculateur géométrique et RF hors-ligne pour liaisons PtP / PtMP multi-marques.
 * Inclut la correction de courbure terrestre standard (k = 4/3), la 1ère zone de Fresnel,
 * la perte en espace libre (FSPL) et le bilan de liaison estimé.
 */
object PtPLinkCalculator {

    private const val EARTH_RADIUS_KM = 6371.0088
    private const val EFFECTIVE_EARTH_RADIUS_KM = EARTH_RADIUS_KM * (4.0 / 3.0) // k = 4/3 standard RF

    private val CARDINALS_16 = listOf(
        "N", "NNE", "NE", "ENE",
        "E", "ESE", "SE", "SSE",
        "S", "SSO", "SO", "OSO",
        "O", "ONO", "NO", "NNO"
    )

    val COMMON_BANDS_GHZ = listOf(
        "2.4 GHz" to 2.437,
        "5 GHz" to 5.500,
        "6 GHz" to 6.175,
        "24 GHz" to 24.100,
        "60 GHz" to 60.480
    )

    fun calculate(
        siteA: GeoAntennaPoint,
        siteB: GeoAntennaPoint,
        budget: LinkBudgetParams = LinkBudgetParams()
    ): PtPLinkResult? {
        if (!isValidLatLon(siteA.latDeg, siteA.lonDeg) || !isValidLatLon(siteB.latDeg, siteB.lonDeg)) {
            return null
        }
        val freqGhz = budget.frequencyGhz.coerceIn(0.4, 90.0)

        val lat1 = Math.toRadians(siteA.latDeg)
        val lon1 = Math.toRadians(siteA.lonDeg)
        val lat2 = Math.toRadians(siteB.latDeg)
        val lon2 = Math.toRadians(siteB.lonDeg)

        val dLat = lat2 - lat1
        val dLon = lon2 - lon1

        // Haversine great-circle distance
        val sinDLat = sin(dLat / 2.0)
        val sinDLon = sin(dLon / 2.0)
        val h = sinDLat * sinDLat + cos(lat1) * cos(lat2) * sinDLon * sinDLon
        val centralAngle = 2.0 * asin(sqrt(h.coerceIn(0.0, 1.0)))
        val distanceKm = EARTH_RADIUS_KM * centralAngle
        val distanceMeters = distanceKm * 1000.0

        // Forward and reverse azimuths (0..360)
        val fwdAz = initialBearingDeg(lat1, lon1, lat2, lon2)
        val revAz = if (distanceMeters < 1.0) {
            normalizeHeadingDeg(fwdAz + 180.0)
        } else {
            initialBearingDeg(lat2, lon2, lat1, lon1)
        }

        // Earth bulge at midpoint with k = 4/3 (in meters)
        val earthBulgeMidM = (distanceKm * distanceKm) / (8.0 * EFFECTIVE_EARTH_RADIUS_KM) * 1000.0

        // Elevation tilt including effective Earth curvature drop at target distance
        val hA = siteA.totalHeightM
        val hB = siteB.totalHeightM
        val curvatureDropM = (distanceKm * distanceKm) / (2.0 * EFFECTIVE_EARTH_RADIUS_KM) * 1000.0

        val tiltA = if (distanceMeters < 1.0) {
            0.0
        } else {
            Math.toDegrees(atan2((hB - hA) - curvatureDropM, distanceMeters))
        }
        val tiltB = if (distanceMeters < 1.0) {
            0.0
        } else {
            Math.toDegrees(atan2((hA - hB) - curvatureDropM, distanceMeters))
        }

        // 1st Fresnel zone radius at midpoint: F1(m) = 8.656 * sqrt(d_km / f_GHz)
        val fresnelRadiusMidM = 8.65617 * sqrt(distanceKm.coerceAtLeast(0.0) / freqGhz)
        val fresnelClearance60M = fresnelRadiusMidM * 0.6
        val requiredClearanceM = fresnelClearance60M + earthBulgeMidM

        // Free-Space Path Loss (FSPL): 92.45 + 20*log10(d_km) + 20*log10(f_GHz)
        val safeDistKm = distanceKm.coerceAtLeast(0.001)
        val fsplDb = 92.4478 + 20.0 * log10(safeDistKm) + 20.0 * log10(freqGhz)
        val estimatedRssiDbm = budget.txPowerDbm + budget.txGainDbi + budget.rxGainDbi - fsplDb - budget.cableLossDb

        return PtPLinkResult(
            distanceKm = distanceKm,
            distanceMeters = distanceMeters,
            forwardAzimuthDeg = fwdAz,
            reverseAzimuthDeg = revAz,
            cardinalDirection = cardinalForAzimuth(fwdAz),
            elevationTiltDeg = tiltA,
            reverseTiltDeg = tiltB,
            fresnelRadiusMidM = fresnelRadiusMidM,
            fresnelClearance60M = fresnelClearance60M,
            earthBulgeMidM = earthBulgeMidM,
            requiredObstacleClearanceM = requiredClearanceM,
            fsplDb = fsplDb,
            estimatedRssiDbm = estimatedRssiDbm,
            frequencyGhz = freqGhz,
            heightAM = hA,
            heightBM = hB
        )
    }

    private fun initialBearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLon = lon2 - lon1
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return normalizeHeadingDeg(Math.toDegrees(atan2(y, x)))
    }

    fun normalizeHeadingDeg(deg: Double): Double {
        val mod = deg % 360.0
        return if (mod < 0.0) mod + 360.0 else mod
    }

    /**
     * Retourne l'écart angulaire signé dans [-180, +180].
     * Positif = tourner à droite (sens horaire), négatif = tourner à gauche.
     */
    fun angularDeltaDeg(currentHeadingDeg: Double, targetAzimuthDeg: Double): Double {
        var delta = (targetAzimuthDeg - currentHeadingDeg) % 360.0
        if (delta > 180.0) delta -= 360.0
        if (delta < -180.0) delta += 360.0
        return delta
    }

    fun cardinalForAzimuth(azimuthDeg: Double): String {
        val normalized = normalizeHeadingDeg(azimuthDeg)
        val idx = (((normalized + 11.25) % 360.0) / 22.5).toInt().coerceIn(0, 15)
        return CARDINALS_16[idx]
    }

    fun isValidLatLon(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0

    /**
     * Analyse une coordonnée GPS saisie manuellement ou collée depuis une carte
     * (ex. `6.1319, 1.2228` ou `6.1319;1.2228` ou `6,1319 / 1,2228`).
     */
    fun parseCoordinatePair(raw: String): Pair<Double, Double>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val cleaned = trimmed.replace(";", " ").replace("/", " ")
        val parts = if (cleaned.contains(",")) {
            val commaSplit = cleaned.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (commaSplit.size == 2) {
                commaSplit
            } else {
                // Handle European decimal commas like "6,1319 1,2228"
                cleaned.replace(",", ".").split(Regex("""\s+""")).filter { it.isNotEmpty() }
            }
        } else {
            cleaned.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        }
        if (parts.size != 2) return null
        val lat = parts[0].toDoubleOrNull() ?: return null
        val lon = parts[1].toDoubleOrNull() ?: return null
        return if (isValidLatLon(lat, lon)) lat to lon else null
    }

    /**
     * Lissage circulaire d'un angle (évite le saut brusque entre 359° et 0°).
     */
    fun smoothHeadingDeg(previousDeg: Double?, newDeg: Double, alpha: Double = 0.22): Double {
        val target = normalizeHeadingDeg(newDeg)
        val prev = previousDeg ?: return target
        val delta = angularDeltaDeg(prev, target)
        return normalizeHeadingDeg(prev + delta * alpha.coerceIn(0.05, 1.0))
    }
}
