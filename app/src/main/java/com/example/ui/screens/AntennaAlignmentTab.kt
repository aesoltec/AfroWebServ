package com.example.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface as AndroidSurface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AntennaEntity
import com.example.ui.components.StatusPill
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Gold100
import com.example.ui.theme.Gold700
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.RoseStatus
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun AntennaAlignmentTab(
    selectedAntenna: AntennaEntity?,
    onSaveSignal: (id: Long, dbm: Int?, noise: Int?, ccq: Int?) -> Unit,
    onSelectTargetAntenna: (AntennaEntity?) -> Unit,
    allAntennas: List<AntennaEntity>,
) {
    val context = LocalContext.current
    val sensorManager = remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }

    var hasSensors by remember { mutableStateOf(true) }
    var azimuthDeg by remember { mutableFloatStateOf(0f) }
    var pitchDeg by remember { mutableFloatStateOf(0f) }
    var hasReading by remember { mutableStateOf(false) }

    var targetAzimuthInput by remember(selectedAntenna?.id) {
        mutableStateOf(selectedAntenna?.azimuthDeg?.toInt()?.toString() ?: "90")
    }
    var targetTiltInput by remember(selectedAntenna?.id) {
        mutableStateOf(selectedAntenna?.tiltDeg?.toString()?.removeSuffix(".0") ?: "0")
    }

    // RF Link Budget calculator state
    var distanceKm by remember { mutableStateOf("3.5") }
    var freqMhz by remember(selectedAntenna?.id) { mutableStateOf((selectedAntenna?.frequencyMhz ?: 5500).toString()) }
    var txPowerDbm by remember { mutableStateOf("23") }
    var txGainDbi by remember { mutableStateOf("23") }
    var rxGainDbi by remember { mutableStateOf("23") }
    var noiseFloorInput by remember { mutableStateOf("-95") }

    DisposableEffect(sensorManager) {
        val rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val mag = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (rotSensor == null && (accel == null || mag == null)) {
            hasSensors = false
            return@DisposableEffect onDispose {}
        }

        val rotMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasMag = false

        fun updateOrientation() {
            val rotation = context.getSystemService(DisplayManager::class.java)
                ?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: AndroidSurface.ROTATION_0
            val (axisX, axisY) = when (rotation) {
                AndroidSurface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                AndroidSurface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                AndroidSurface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(rotMatrix, axisX, axisY, remappedMatrix)
            SensorManager.getOrientation(remappedMatrix, orientation)
            val az = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
            val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
            azimuthDeg = az
            pitchDeg = pitch
            hasReading = true
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        updateOrientation()
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, gravity, 0, 3)
                        hasGravity = true
                        if (hasMag && SensorManager.getRotationMatrix(rotMatrix, null, gravity, geomagnetic)) {
                            updateOrientation()
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                        hasMag = true
                        if (hasGravity && SensorManager.getRotationMatrix(rotMatrix, null, gravity, geomagnetic)) {
                            updateOrientation()
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (rotSensor != null) {
            sensorManager.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            accel?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
            mag?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    val targetAz = targetAzimuthInput.toFloatOrNull()?.let { ((it % 360f) + 360f) % 360f } ?: 0f
    val targetTilt = targetTiltInput.toFloatOrNull() ?: 0f
    val deltaAz = ((targetAz - azimuthDeg + 540f) % 360f) - 180f
    val isAligned = hasReading && abs(deltaAz) <= 5f && abs(pitchDeg - targetTilt) <= 3f

    // RF calculations
    val dKm = distanceKm.toDoubleOrNull()?.coerceAtLeast(0.01) ?: 1.0
    val fMhz = freqMhz.toDoubleOrNull()?.coerceAtLeast(100.0) ?: 5500.0
    val fGhz = fMhz / 1000.0
    val txP = txPowerDbm.toDoubleOrNull() ?: 23.0
    val gTx = txGainDbi.toDoubleOrNull() ?: 23.0
    val gRx = rxGainDbi.toDoubleOrNull() ?: 23.0
    val noise = noiseFloorInput.toDoubleOrNull() ?: -95.0
    val fsplDb = 20.0 * log10(dKm) + 20.0 * log10(fMhz) + 32.44
    val rxEstDbm = txP + gTx + gRx - fsplDb
    val snrDb = rxEstDbm - noise
    val fresnelRadiusM = 17.32 * sqrt(dKm / (4.0 * fGhz))

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (allAntennas.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Nœud cible :", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            allAntennas.take(4).forEach { a ->
                                FilterChip(
                                    selected = selectedAntenna?.id == a.id,
                                    onClick = { onSelectTargetAntenna(a) },
                                    label = { Text(a.name, maxLines = 1) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Compass & Elevation Alignment Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Explore, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Boussole & Inclinaison", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        }
                        StatusPill(
                            label = when {
                                !hasSensors -> "Sans capteur"
                                !hasReading -> "Calibration…"
                                isAligned -> "Aligné !"
                                else -> "Ajuster"
                            },
                            color = when {
                                !hasSensors -> RoseStatus
                                isAligned -> Emerald700
                                else -> Gold700
                            },
                            containerColor = when {
                                !hasSensors -> RoseContainer
                                isAligned -> Emerald100
                                else -> Gold100
                            },
                        )
                    }

                    if (!hasSensors) {
                        Surface(color = Gold100, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Info, null, tint = Gold700, modifier = Modifier.size(18.dp))
                                Text(
                                    "Aucun magnétomètre / capteur d’orientation détecté sur cet appareil. Utilisez le calculateur RF ci-dessous pour préparer vos cibles.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Gold700,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Azimuth Compass Dial
                        val primaryColor = MaterialTheme.colorScheme.primary
                        val outlineColor = MaterialTheme.colorScheme.outlineVariant
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(148.dp)) {
                            Canvas(Modifier.fillMaxSize()) {
                                val c = Offset(size.width / 2f, size.height / 2f)
                                val r = size.minDimension / 2f - 10f
                                drawCircle(color = outlineColor, radius = r, center = c, style = Stroke(width = 6f))
                                // Target bearing marker
                                val tRad = (targetAz - 90f) * PI / 180.0
                                val tEnd = Offset(c.x + (r * cos(tRad)).toFloat(), c.y + (r * sin(tRad)).toFloat())
                                drawCircle(color = Gold700, radius = 12f, center = tEnd)
                                // Current device heading needle
                                val hRad = (azimuthDeg - 90f) * PI / 180.0
                                val hEnd = Offset(c.x + ((r - 12f) * cos(hRad)).toFloat(), c.y + ((r - 12f) * sin(hRad)).toFloat())
                                drawLine(
                                    color = if (isAligned) Emerald700 else primaryColor,
                                    start = c,
                                    end = hEnd,
                                    strokeWidth = 10f,
                                    cap = StrokeCap.Round,
                                )
                                drawCircle(color = primaryColor, radius = 8f, center = c)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    if (hasReading) "${azimuthDeg.toInt()}°" else "—°",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                Text("Azimut", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        // Elevation / Tilt Indicator
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                if (hasReading) "${"%.1f".format(pitchDeg)}°" else "—°",
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (abs(pitchDeg - targetTilt) <= 3f && hasReading) Emerald700 else MaterialTheme.colorScheme.onSurface,
                            )
                            Text("Inclinaison réelle", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (hasReading) {
                                Text(
                                    when {
                                        abs(deltaAz) <= 5f -> "Azimut OK !"
                                        deltaAz > 0f -> "Tourner +${deltaAz.toInt()}° (droite)"
                                        else -> "Tourner ${deltaAz.toInt()}° (gauche)"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (abs(deltaAz) <= 5f) Emerald700 else Gold700,
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = targetAzimuthInput,
                            onValueChange = { targetAzimuthInput = it.filter(Char::isDigit) },
                            label = { Text("Azimut cible (°)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = targetTiltInput,
                            onValueChange = { targetTiltInput = it.filter { c -> c.isDigit() || c == '-' || c == '.' } },
                            label = { Text("Tilt cible (°)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // RF Link Budget & Fresnel Calculator
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Calculate, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Bilan de liaison RF & Zone de Fresnel", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(distanceKm, { distanceKm = it }, label = { Text("Distance (km)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(freqMhz, { freqMhz = it.filter(Char::isDigit) }, label = { Text("Fréq. (MHz)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(txPowerDbm, { txPowerDbm = it }, label = { Text("TX (dBm)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(txGainDbi, { txGainDbi = it }, label = { Text("Gain TX (dBi)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(rxGainDbi, { rxGainDbi = it }, label = { Text("Gain RX (dBi)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(noiseFloorInput, { noiseFloorInput = it }, label = { Text("Plancher de bruit estimé (dBm)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            RfRow("Atténuation espace libre (FSPL)", "${"%.1f".format(fsplDb)} dB", MaterialTheme.colorScheme.onSurface)
                            RfRow(
                                "Signal reçu théorique",
                                "${"%.1f".format(rxEstDbm)} dBm",
                                if (rxEstDbm >= -65) Emerald700 else if (rxEstDbm >= -75) Gold700 else RoseStatus,
                            )
                            RfRow(
                                "Rapport signal/bruit (SNR)",
                                "${"%.1f".format(snrDb)} dB",
                                if (snrDb >= 25) Emerald700 else if (snrDb >= 15) Gold700 else RoseStatus,
                            )
                            RfRow("Rayon zone de Fresnel (60 % min)", "${"%.1f".format(fresnelRadiusM)} m (dégager ${"%.1f".format(fresnelRadiusM * 0.6)} m)", InfoBlue)
                        }
                    }

                    if (selectedAntenna != null) {
                        Button(
                            onClick = {
                                onSaveSignal(
                                    selectedAntenna.id,
                                    rxEstDbm.toInt(),
                                    noise.toInt(),
                                    selectedAntenna.ccqPercent,
                                )
                            },
                            modifier = Modifier.fillMaxWidth().testTag("alignment_apply_estimate_button"),
                        ) {
                            Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Appliquer l’estimation à ${selectedAntenna.name}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RfRow(label: String, value: String, valueColor: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = valueColor)
    }
}
