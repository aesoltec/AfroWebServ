package com.aesoltec.afrowebserv.ui.antennes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.AlignmentLogEntry
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette

@Composable
internal fun AlignmentLogCard(
    entry: AlignmentLogEntry,
    onDelete: () -> Unit
) {
    val palette = LocalAfroPalette.current
    val badgeBg = when {
        entry.rssiDbm >= -55 -> palette.successContainer
        entry.rssiDbm >= -68 -> palette.primaryContainer
        entry.rssiDbm >= -78 -> palette.secondaryContainer
        else -> palette.errorContainer
    }
    val badgeFg = when {
        entry.rssiDbm >= -55 -> palette.success
        entry.rssiDbm >= -68 -> palette.primary
        entry.rssiDbm >= -78 -> palette.secondary
        else -> palette.error
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(palette.cardBorderWidth, palette.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(10.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${entry.rssiDbm}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = badgeFg
                    )
                    Text(
                        text = "dBm",
                        fontSize = 10.sp,
                        color = badgeFg
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.targetName.ifBlank { entry.sourceLabel },
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = AfroTextInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.azimuthLabel.isNotBlank()) {
                        Surface(color = AfroInfoContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = entry.azimuthLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = AfroInfo,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                val metaParts = buildList {
                    add(entry.formattedTime())
                    entry.snrDb?.let { add("SNR ${it}dB") }
                    entry.ccqPercent?.let { add("CCQ $it%") }
                    add("Pic ${entry.peakRssiDbm} dBm")
                }
                Text(
                    text = metaParts.joinToString(" · "),
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = AfroTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (entry.note.isNotBlank()) {
                    Text(
                        text = entry.note,
                        fontSize = 12.sp,
                        color = AfroTextInk
                    )
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Supprimer cette mesure",
                    tint = AfroTextMuted
                )
            }
        }
    }
}
