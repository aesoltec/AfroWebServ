package com.aesoltec.afrowebserv.ui.antennes

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aesoltec.afrowebserv.data.network.GeoAntennaPoint
import com.aesoltec.afrowebserv.data.network.LinkBudgetParams
import com.aesoltec.afrowebserv.data.network.PtPLinkCalculator
import com.aesoltec.afrowebserv.data.network.PtPLinkResult
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class PointingToolTab(val label: String) {
    COMPASS("Boussole"),
    CALCULATOR("Calculateur PtP")
}

@Composable
fun PtPCompassAndCalculatorCard(
    isScreenVisible: Boolean,
    onApplyAzimuthLabel: (String) -> Unit,
    onLinkResultChanged: (PtPLinkResult?) -> Unit = {},
    onTargetAzimuthChanged: (Double?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current

    var activeTab by remember { mutableStateOf(PointingToolTab.COMPASS) }
    var targetAzimuthDeg by remember { mutableStateOf<Double?>(null) }
    var manualTargetText by remember { mutableStateOf("") }

    // PtP / PtMP calculator inputs
    var siteACoordsText by remember { mutableStateOf("") }
    var siteAAltText by remember { mutableStateOf("0") }
    var siteAMastText by remember { mutableStateOf("12") }
    var siteBCoordsText by remember { mutableStateOf("") }
    var siteBAltText by remember { mutableStateOf("0") }
    var siteBMastText by remember { mutableStateOf("8") }
    var selectedFreqGhz by remember { mutableDoubleStateOf(5.5) }
    var showBudgetInputs by remember { mutableStateOf(false) }
    var txPowerText by remember { mutableStateOf("20") }
    var txGainText by remember { mutableStateOf("23") }
    var rxGainText by remember { mutableStateOf("23") }
    var cableLossText by remember { mutableStateOf("1") }
    var gpsStatusMessage by remember { mutableStateOf<String?>(null) }
    var gpsTargetSite by remember { mutableStateOf("A") }

    // Live sensor compass state
    var headingDeg by remember { mutableStateOf<Double?>(null) }
    var sensorAvailable by remember { mutableStateOf(true) }

    val displayRotation = view.display?.rotation ?: Surface.ROTATION_0

    DisposableEffect(isScreenVisible, displayRotation) {
        if (!isScreenVisible) {
            return@DisposableEffect onDispose {}
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        if (sensorManager == null) {
            sensorAvailable = false
            return@DisposableEffect onDispose {}
        }

        val rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (rotSensor == null && (accelSensor == null || magSensor == null)) {
            sensorAvailable = false
            return@DisposableEffect onDispose {}
        }
        sensorAvailable = true

        val rotMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        val accelValues = FloatArray(3)
        val magValues = FloatArray(3)
        var hasAccel = false
        var hasMag = false
        var lastHeading: Double? = headingDeg

        fun pushMatrix(matrix: FloatArray) {
            val (axisX, axisY) = when (displayRotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(matrix, axisX, axisY, remappedMatrix)
            SensorManager.getOrientation(remappedMatrix, orientation)
            val rawDeg = PtPLinkCalculator.normalizeHeadingDeg(Math.toDegrees(orientation[0].toDouble()))
            val smoothed = PtPLinkCalculator.smoothHeadingDeg(lastHeading, rawDeg, alpha = 0.22)
            lastHeading = smoothed
            headingDeg = smoothed
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        pushMatrix(rotMatrix)
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, accelValues, 0, minOf(event.values.size, 3))
                        hasAccel = true
                        if (hasMag && SensorManager.getRotationMatrix(rotMatrix, null, accelValues, magValues)) {
                            pushMatrix(rotMatrix)
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, magValues, 0, minOf(event.values.size, 3))
                        hasMag = true
                        if (hasAccel && SensorManager.getRotationMatrix(rotMatrix, null, accelValues, magValues)) {
                            pushMatrix(rotMatrix)
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (rotSensor != null) {
            sensorManager.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            accelSensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
            magSensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    fun applyLastKnownGps(target: String) {
        val loc = readBestLastKnownLocation(context)
        if (loc == null) {
            gpsStatusMessage = "Position GPS indisponible pour le moment. Saisissez les coordonnées (lat, lon) manuellement."
            return
        }
        val coords = String.format(Locale.US, "%.6f, %.6f", loc.latitude, loc.longitude)
        val alt = if (loc.hasAltitude()) loc.altitude.roundToInt().toString() else null
        if (target == "A") {
            siteACoordsText = coords
            if (alt != null) siteAAltText = alt
        } else {
            siteBCoordsText = coords
            if (alt != null) siteBAltText = alt
        }
        val accLabel = if (loc.hasAccuracy()) " (±${loc.accuracy.roundToInt()} m)" else ""
        gpsStatusMessage = "Site $target rempli depuis le GPS : $coords$accLabel"
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            applyLastKnownGps(gpsTargetSite)
        } else {
            gpsStatusMessage = "Permission localisation refusée. Saisissez les coordonnées GPS manuellement."
        }
    }

    fun requestGpsFor(target: String) {
        gpsTargetSite = target
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCourse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCourse) {
            applyLastKnownGps(target)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    val siteAPair = remember(siteACoordsText) { PtPLinkCalculator.parseCoordinatePair(siteACoordsText) }
    val siteBPair = remember(siteBCoordsText) { PtPLinkCalculator.parseCoordinatePair(siteBCoordsText) }

    val linkResult: PtPLinkResult? = remember(
        siteAPair, siteBPair, siteAAltText, siteAMastText, siteBAltText, siteBMastText,
        selectedFreqGhz, txPowerText, txGainText, rxGainText, cableLossText
    ) {
        if (siteAPair == null || siteBPair == null) return@remember null
        val pointA = GeoAntennaPoint(
            latDeg = siteAPair.first,
            lonDeg = siteAPair.second,
            groundAltitudeM = siteAAltText.replace(",", ".").toDoubleOrNull() ?: 0.0,
            mastHeightM = siteAMastText.replace(",", ".").toDoubleOrNull() ?: 10.0
        )
        val pointB = GeoAntennaPoint(
            latDeg = siteBPair.first,
            lonDeg = siteBPair.second,
            groundAltitudeM = siteBAltText.replace(",", ".").toDoubleOrNull() ?: 0.0,
            mastHeightM = siteBMastText.replace(",", ".").toDoubleOrNull() ?: 10.0
        )
        val budget = LinkBudgetParams(
            frequencyGhz = selectedFreqGhz,
            txPowerDbm = txPowerText.replace(",", ".").toDoubleOrNull() ?: 20.0,
            txGainDbi = txGainText.replace(",", ".").toDoubleOrNull() ?: 23.0,
            rxGainDbi = rxGainText.replace(",", ".").toDoubleOrNull() ?: 23.0,
            cableLossDb = cableLossText.replace(",", ".").toDoubleOrNull() ?: 1.0
        )
        PtPLinkCalculator.calculate(pointA, pointB, budget)
    }

    LaunchedEffect(linkResult) {
        onLinkResultChanged(linkResult)
    }
    LaunchedEffect(targetAzimuthDeg) {
        onTargetAzimuthChanged(targetAzimuthDeg)
    }

    val palette = LocalAfroPalette.current

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(palette.cardBorderWidth, if (palette.isAmoledSunlight) palette.outline else AfroOutline),
        modifier = modifier.testTag("card_ptp_compass_calculator")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.infoContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (activeTab == PointingToolTab.COMPASS) Icons.Default.Explore else Icons.Default.Straighten,
                        contentDescription = null,
                        tint = palette.info
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pointage PtP / PtMP & Boussole",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.textInk
                    )
                    Text(
                        text = "Azimut capteurs · GPS · Tilt · Zone de Fresnel",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PointingToolTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        leadingIcon = {
                            Icon(
                                imageVector = if (tab == PointingToolTab.COMPASS) Icons.Default.Explore else Icons.Default.Straighten,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(tab.label, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenPrimary,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag(if (tab == PointingToolTab.COMPASS) "chip_tab_compass" else "chip_tab_ptp_calc")
                    )
                }
            }

            if (activeTab == PointingToolTab.COMPASS) {
                LiveCompassPanel(
                    headingDeg = headingDeg,
                    sensorAvailable = sensorAvailable,
                    targetAzimuthDeg = targetAzimuthDeg,
                    manualTargetText = manualTargetText,
                    onManualTargetChange = { text ->
                        manualTargetText = text
                        val parsed = text.replace(",", ".").toDoubleOrNull()
                        if (parsed != null) {
                            targetAzimuthDeg = PtPLinkCalculator.normalizeHeadingDeg(parsed)
                        } else if (text.isBlank()) {
                            targetAzimuthDeg = null
                        }
                    },
                    onSaveCurrentHeading = {
                        val h = headingDeg ?: return@LiveCompassPanel
                        val cardinal = PtPLinkCalculator.cardinalForAzimuth(h)
                        onApplyAzimuthLabel(String.format(Locale.US, "%.0f° %s", h, cardinal))
                    },
                    onOpenCalculator = { activeTab = PointingToolTab.CALCULATOR }
                )
            } else {
                PtPCalculatorPanel(
                    siteACoordsText = siteACoordsText,
                    onSiteACoordsChange = { siteACoordsText = it },
                    siteAAltText = siteAAltText,
                    onSiteAAltChange = { siteAAltText = it },
                    siteAMastText = siteAMastText,
                    onSiteAMastChange = { siteAMastText = it },
                    siteBCoordsText = siteBCoordsText,
                    onSiteBCoordsChange = { siteBCoordsText = it },
                    siteBAltText = siteBAltText,
                    onSiteBAltChange = { siteBAltText = it },
                    siteBMastText = siteBMastText,
                    onSiteBMastChange = { siteBMastText = it },
                    selectedFreqGhz = selectedFreqGhz,
                    onSelectFreqGhz = { selectedFreqGhz = it },
                    showBudgetInputs = showBudgetInputs,
                    onToggleBudget = { showBudgetInputs = !showBudgetInputs },
                    txPowerText = txPowerText,
                    onTxPowerChange = { txPowerText = it },
                    txGainText = txGainText,
                    onTxGainChange = { txGainText = it },
                    rxGainText = rxGainText,
                    onRxGainChange = { rxGainText = it },
                    cableLossText = cableLossText,
                    onCableLossChange = { cableLossText = it },
                    gpsStatusMessage = gpsStatusMessage,
                    linkResult = linkResult,
                    onRequestGpsA = { requestGpsFor("A") },
                    onRequestGpsB = { requestGpsFor("B") },
                    onLockAzimuthOnCompass = { result ->
                        targetAzimuthDeg = result.forwardAzimuthDeg
                        manualTargetText = String.format(Locale.US, "%.1f", result.forwardAzimuthDeg)
                        onApplyAzimuthLabel(
                            String.format(
                                Locale.US,
                                "%.1f° %s · Tilt %+.1f° (%s)",
                                result.forwardAzimuthDeg,
                                result.cardinalDirection,
                                result.elevationTiltDeg,
                                result.formattedDistance
                            )
                        )
                        activeTab = PointingToolTab.COMPASS
                    }
                )
            }
        }
    }
}

@Composable
private fun LiveCompassPanel(
    headingDeg: Double?,
    sensorAvailable: Boolean,
    targetAzimuthDeg: Double?,
    manualTargetText: String,
    onManualTargetChange: (String) -> Unit,
    onSaveCurrentHeading: () -> Unit,
    onOpenCalculator: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!sensorAvailable) {
            Surface(
                color = AfroErrorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Aucun capteur magnétomètre détecté sur cet appareil. Utilisez le calculateur PtP pour obtenir l'azimut et le tilt.",
                    color = AfroError,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }
        } else {
            val delta = if (headingDeg != null && targetAzimuthDeg != null) {
                PtPLinkCalculator.angularDeltaDeg(headingDeg, targetAzimuthDeg)
            } else {
                null
            }
            val isAligned = delta != null && abs(delta) <= 3.0

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF0E2920), Color(0xFF163D2F))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                CompassDialCanvas(
                    headingDeg = headingDeg ?: 0.0,
                    targetAzimuthDeg = targetAzimuthDeg,
                    isAligned = isAligned,
                    modifier = Modifier.size(190.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (headingDeg != null) {
                            String.format(Locale.US, "%.0f° %s", headingDeg, PtPLinkCalculator.cardinalForAzimuth(headingDeg))
                        } else {
                            "Calibration…"
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp,
                        color = AfroGreenDark
                    )
                    Text(
                        text = "Cap magnétique en direct",
                        style = MaterialTheme.typography.bodySmall,
                        color = AfroTextMuted
                    )
                }

                if (delta != null) {
                    Surface(
                        color = if (isAligned) AfroSuccessContainer else AfroGoldContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        val text = when {
                            isAligned -> "ALIGNÉ (±3°)"
                            delta > 0 -> String.format(Locale.US, "Droite +%.0f°", delta)
                            else -> String.format(Locale.US, "Gauche %.0f°", delta)
                        }
                        Text(
                            text = text,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (isAligned) AfroSuccess else AfroGoldDark,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = manualTargetText,
                onValueChange = onManualTargetChange,
                label = { Text("Azimut cible (°)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                placeholder = { Text("0 à 359", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_compass_target_azimuth")
            )
            OutlinedButton(
                onClick = onSaveCurrentHeading,
                enabled = headingDeg != null,
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .testTag("btn_capture_heading_azimuth")
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Capturer")
            }
        }

        if (targetAzimuthDeg == null) {
            OutlinedButton(
                onClick = onOpenCalculator,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Calculer l'azimut & tilt depuis 2 coordonnées GPS")
            }
        }
    }
}

@Composable
private fun CompassDialCanvas(
    headingDeg: Double,
    targetAzimuthDeg: Double?,
    isAligned: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = minOf(size.width, size.height) * 0.43f

        // Outer ring
        drawCircle(
            color = Color.White.copy(alpha = 0.14f),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 3f)
        )
        drawCircle(
            color = if (isAligned) AfroSuccess.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f),
            radius = radius - 6f,
            center = Offset(cx, cy)
        )

        // Dial ticks rotated opposite to device heading so North points to magnetic North
        for (deg in 0 until 360 step 15) {
            val relRad = Math.toRadians(deg - headingDeg - 90.0)
            val isCardinal = deg % 90 == 0
            val innerR = if (isCardinal) radius - 16f else if (deg % 45 == 0) radius - 11f else radius - 7f
            drawLine(
                color = if (deg == 0) Color(0xFFFF6B6B) else Color.White.copy(alpha = if (isCardinal) 0.9f else 0.35f),
                start = Offset(cx + (innerR * cos(relRad)).toFloat(), cy + (innerR * sin(relRad)).toFloat()),
                end = Offset(cx + (radius * cos(relRad)).toFloat(), cy + (radius * sin(relRad)).toFloat()),
                strokeWidth = if (isCardinal) 4f else 2f,
                cap = StrokeCap.Round
            )
        }

        // Cardinal letters
        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = radius * 0.20f
            isFakeBoldText = true
        }
        val labels = listOf(0 to "N", 90 to "E", 180 to "S", 270 to "O")
        labels.forEach { (deg, txt) ->
            val relRad = Math.toRadians(deg - headingDeg - 90.0)
            val rTxt = radius * 0.72f
            paint.color = if (deg == 0) android.graphics.Color.rgb(255, 118, 118) else android.graphics.Color.WHITE
            drawContext.canvas.nativeCanvas.drawText(
                txt,
                cx + (rTxt * cos(relRad)).toFloat(),
                cy + (rTxt * sin(relRad)).toFloat() + (paint.textSize * 0.35f),
                paint
            )
        }

        // Target azimuth wedge & beacon
        if (targetAzimuthDeg != null) {
            val targetRad = Math.toRadians(targetAzimuthDeg - headingDeg - 90.0)
            val tip = Offset(
                cx + ((radius - 6f) * cos(targetRad)).toFloat(),
                cy + ((radius - 6f) * sin(targetRad)).toFloat()
            )
            val targetColor = if (isAligned) AfroSuccess else Color(0xFFFFD54F)
            drawLine(
                color = targetColor,
                start = Offset(cx, cy),
                end = tip,
                strokeWidth = 6f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = targetColor,
                radius = 10f,
                center = tip
            )
        }

        // Fixed device heading reticle (top 12 o'clock)
        val pointer = Path().apply {
            moveTo(cx, cy - radius - 10f)
            lineTo(cx - 10f, cy - radius + 6f)
            lineTo(cx + 10f, cy - radius + 6f)
            close()
        }
        drawPath(pointer, color = Color(0xFF4ADE80))

        // Center hub
        drawCircle(color = Color.White, radius = 6f, center = Offset(cx, cy))
    }
}

@Composable
private fun PtPCalculatorPanel(
    siteACoordsText: String,
    onSiteACoordsChange: (String) -> Unit,
    siteAAltText: String,
    onSiteAAltChange: (String) -> Unit,
    siteAMastText: String,
    onSiteAMastChange: (String) -> Unit,
    siteBCoordsText: String,
    onSiteBCoordsChange: (String) -> Unit,
    siteBAltText: String,
    onSiteBAltChange: (String) -> Unit,
    siteBMastText: String,
    onSiteBMastChange: (String) -> Unit,
    selectedFreqGhz: Double,
    onSelectFreqGhz: (Double) -> Unit,
    showBudgetInputs: Boolean,
    onToggleBudget: () -> Unit,
    txPowerText: String,
    onTxPowerChange: (String) -> Unit,
    txGainText: String,
    onTxGainChange: (String) -> Unit,
    rxGainText: String,
    onRxGainChange: (String) -> Unit,
    cableLossText: String,
    onCableLossChange: (String) -> Unit,
    gpsStatusMessage: String?,
    linkResult: PtPLinkResult?,
    onRequestGpsA: () -> Unit,
    onRequestGpsB: () -> Unit,
    onLockAzimuthOnCompass: (PtPLinkResult) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Bande radio :",
            style = MaterialTheme.typography.labelLarge,
            color = AfroTextInk
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PtPLinkCalculator.COMMON_BANDS_GHZ.forEach { (label, ghz) ->
                val selected = abs(selectedFreqGhz - ghz) < 0.05
                FilterChip(
                    selected = selected,
                    onClick = { onSelectFreqGhz(ghz) },
                    label = { Text(label, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AfroGreenPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // Site A
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = siteACoordsText,
                onValueChange = onSiteACoordsChange,
                label = { Text("Site A (lat, lon)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                placeholder = { Text("6.1319, 1.2228", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_ptp_site_a")
            )
            OutlinedButton(
                onClick = onRequestGpsA,
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .testTag("btn_ptp_gps_a")
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Utiliser GPS Site A", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("GPS")
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = siteAAltText,
                onValueChange = onSiteAAltChange,
                label = { Text("Alt. sol A (m)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = siteAMastText,
                onValueChange = onSiteAMastChange,
                label = { Text("Mât A (m)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }

        // Site B
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = siteBCoordsText,
                onValueChange = onSiteBCoordsChange,
                label = { Text("Site B / Cible (lat, lon)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                placeholder = { Text("6.1725, 1.2314", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_ptp_site_b")
            )
            OutlinedButton(
                onClick = onRequestGpsB,
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .testTag("btn_ptp_gps_b")
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Utiliser GPS Site B", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("GPS")
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = siteBAltText,
                onValueChange = onSiteBAltChange,
                label = { Text("Alt. sol B (m)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = siteBMastText,
                onValueChange = onSiteBMastChange,
                label = { Text("Mât B (m)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }

        if (gpsStatusMessage != null) {
            Surface(
                color = AfroInfoContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = gpsStatusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = AfroInfo,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Optional link budget inputs
        OutlinedButton(
            onClick = onToggleBudget,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (showBudgetInputs) "Masquer paramètres bilan radio" else "Ajuster puissance Tx & gains dBi")
        }

        AnimatedVisibility(visible = showBudgetInputs) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = txPowerText,
                    onValueChange = onTxPowerChange,
                    label = { Text("Tx dBm", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = txGainText,
                    onValueChange = onTxGainChange,
                    label = { Text("Gain A", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = rxGainText,
                    onValueChange = onRxGainChange,
                    label = { Text("Gain B", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = cableLossText,
                    onValueChange = onCableLossChange,
                    label = { Text("Pertes", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (linkResult != null) {
            Surface(
                color = AfroGreenContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CalcMetricBox("Distance", linkResult.formattedDistance, Modifier.weight(1f))
                        CalcMetricBox("Azimut A→B", linkResult.formattedAzimuthSummary, Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CalcMetricBox(
                            "Azimut B→A",
                            String.format(Locale.US, "%.1f° %s", linkResult.reverseAzimuthDeg, PtPLinkCalculator.cardinalForAzimuth(linkResult.reverseAzimuthDeg)),
                            Modifier.weight(1f)
                        )
                        CalcMetricBox(
                            "Tilt (élévation)",
                            String.format(Locale.US, "%+.2f° / %+.2f°", linkResult.elevationTiltDeg, linkResult.reverseTiltDeg),
                            Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CalcMetricBox(
                            "Fresnel F1 / 60%",
                            String.format(Locale.US, "%.1f m / %.1f m", linkResult.fresnelRadiusMidM, linkResult.fresnelClearance60M),
                            Modifier.weight(1f)
                        )
                        CalcMetricBox(
                            "Courbure + dégag.",
                            String.format(Locale.US, "+%.2f m (req. %.1f m)", linkResult.earthBulgeMidM, linkResult.requiredObstacleClearanceM),
                            Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CalcMetricBox(
                            "FSPL (${String.format(Locale.US, "%.1f", linkResult.frequencyGhz)} GHz)",
                            String.format(Locale.US, "%.1f dB", linkResult.fsplDb),
                            Modifier.weight(1f)
                        )
                        CalcMetricBox(
                            "RSSI estimé",
                            String.format(Locale.US, "%.1f dBm", linkResult.estimatedRssiDbm),
                            Modifier.weight(1f)
                        )
                    }

                    FresnelProfileCanvas(
                        result = linkResult,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                    )

                    Button(
                        onClick = { onLockAzimuthOnCompass(linkResult) },
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_lock_ptp_azimuth")
                    ) {
                        Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verrouiller sur boussole & journal d'azimut")
                    }
                }
            }
        } else {
            Text(
                text = "Saisissez ou collez deux coordonnées GPS (ex. depuis une carte : 6.1319, 1.2228) pour calculer la distance, l'azimut, l'inclinaison et la zone de Fresnel.",
                style = MaterialTheme.typography.bodySmall,
                color = AfroTextMuted
            )
        }
    }
}

@Composable
private fun CalcMetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalAfroPalette.current
    Surface(
        color = palette.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(palette.cardBorderWidth, palette.outline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = if (palette.isAmoledSunlight) palette.primary else AfroGreenDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FresnelProfileCanvas(
    result: PtPLinkResult,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0E2920))
    ) {
        val padX = 28f
        val leftX = padX
        val rightX = size.width - padX
        val midX = (leftX + rightX) / 2f
        val baselineY = size.height * 0.78f

        val topY = size.height * 0.22f
        val aY = (baselineY - ((result.heightAM / maxOf(result.heightAM, result.heightBM, 10.0)) * (baselineY - topY))).toFloat()
        val bY = (baselineY - ((result.heightBM / maxOf(result.heightAM, result.heightBM, 10.0)) * (baselineY - topY))).toFloat()
        val midY = (aY + bY) / 2f

        // Earth bulge curve
        val bulgePx = ((result.earthBulgeMidM / maxOf(result.fresnelRadiusMidM, result.earthBulgeMidM, 5.0)) * 18f).toFloat().coerceIn(2f, 22f)
        val earthPath = Path().apply {
            moveTo(0f, baselineY + 4f)
            quadraticTo(midX, baselineY - bulgePx, size.width, baselineY + 4f)
        }
        drawPath(earthPath, color = Color(0xFF8D6E63), style = Stroke(width = 3f))

        // Towers
        drawLine(Color.White, Offset(leftX, baselineY), Offset(leftX, aY), strokeWidth = 4f, cap = StrokeCap.Round)
        drawLine(Color.White, Offset(rightX, baselineY), Offset(rightX, bY), strokeWidth = 4f, cap = StrokeCap.Round)

        // 100% Fresnel envelope
        val fresnelHalfPx = (size.height * 0.24f).coerceIn(14f, 34f)
        val f1Path = Path().apply {
            moveTo(leftX, aY)
            quadraticTo(midX, midY - fresnelHalfPx, rightX, bY)
            quadraticTo(midX, midY + fresnelHalfPx, leftX, aY)
            close()
        }
        drawPath(f1Path, color = Color(0xFF38BDF8).copy(alpha = 0.22f))
        drawPath(f1Path, color = Color(0xFF38BDF8).copy(alpha = 0.65f), style = Stroke(width = 2f))

        // 60% Fresnel clearance dashed line
        val f60Path = Path().apply {
            moveTo(leftX, aY)
            quadraticTo(midX, midY + fresnelHalfPx * 0.6f, rightX, bY)
        }
        drawPath(
            f60Path,
            color = AfroGoldSecondary,
            style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        )

        // Line of sight
        drawLine(Color(0xFF4ADE80), Offset(leftX, aY), Offset(rightX, bY), strokeWidth = 3f, cap = StrokeCap.Round)

        // Endpoints
        drawCircle(Color(0xFF4ADE80), radius = 5f, center = Offset(leftX, aY))
        drawCircle(Color(0xFF4ADE80), radius = 5f, center = Offset(rightX, bY))
    }
}

@SuppressLint("MissingPermission")
private fun readBestLastKnownLocation(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    )
    return providers.mapNotNull { provider ->
        runCatching {
            if (lm.isProviderEnabled(provider)) lm.getLastKnownLocation(provider) else null
        }.getOrNull()
    }.maxByOrNull { it.time }
}
