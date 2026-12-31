package com.aesoltec.afrowebserv.data.telemetry

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FieldMetricCategory {
    const val ANTENNA_ALIGNMENT = "ANTENNA_ALIGNMENT"
    const val SPEED_TEST = "SPEED_TEST"
    const val NET_DIAG = "NET_DIAG"
    const val ROUTEROS_AUDIT = "ROUTEROS_AUDIT"
    const val SNMP_ALERT = "SNMP_ALERT"
    const val SECURITY_EVENT = "SECURITY_EVENT"

    fun labelFor(category: String): String = when (category) {
        ANTENNA_ALIGNMENT -> "Alignement RF"
        SPEED_TEST -> "Test Débit"
        NET_DIAG -> "Diagnostic IP"
        ROUTEROS_AUDIT -> "Expert RouterOS"
        SNMP_ALERT -> "Alerte SNMP"
        SECURITY_EVENT -> "Alerte LAN / Wi-Fi"
        else -> category
    }
}

object FieldSyncStatus {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
}

@Entity(tableName = "field_metrics")
data class FieldMetricEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val siteId: String,
    val siteName: String,
    val category: String,
    val targetHost: String,
    val rssiDbm: Int? = null,
    val snrDb: Int? = null,
    val ccqPercent: Int? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val latencyMs: Double? = null,
    val jitterMs: Double? = null,
    val packetLossPct: Int? = null,
    val azimuthLabel: String = "",
    val summary: String,
    val detailsJson: String = "",
    val syncStatus: String = FieldSyncStatus.PENDING,
    val createdAtMs: Long = System.currentTimeMillis(),
    val syncedAtMs: Long? = null
) {
    fun formattedTimestamp(): String =
        SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE).format(Date(createdAtMs))
}
