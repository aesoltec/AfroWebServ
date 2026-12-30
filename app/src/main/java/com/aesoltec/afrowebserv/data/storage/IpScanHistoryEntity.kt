package com.aesoltec.afrowebserv.data.storage

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * Summary header of an IP / DHCP / Port subnet scan session stored locally in Room.
 */
@Entity(
    tableName = "ip_scan_sessions",
    indices = [
        Index(value = ["scannedAtMs"]),
        Index(value = ["subnetCidr"])
    ]
)
data class IpScanSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val startIp: String,
    val endIp: String,
    val subnetCidr: String = "",
    val gatewayIp: String = "",
    val authorizedDhcpServer: String = "",
    val hostCount: Int = 0,
    val mikrotikCount: Int = 0,
    val rogueDhcpCount: Int = 0,
    val capableDhcpCount: Int = 0,
    val extendedPortScan: Boolean = false,
    val arpRestricted: Boolean = false,
    val durationMs: Long = 0L,
    val summary: String = "",
    val scannedAtMs: Long = System.currentTimeMillis()
)

/**
 * Individual discovered host belonging to an [IpScanSessionEntity].
 * Automatically removed when its parent session is deleted via CASCADE foreign key.
 */
@Entity(
    tableName = "ip_scan_hosts",
    foreignKeys = [
        ForeignKey(
            entity = IpScanSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["ipAddress"]),
        Index(value = ["macAddress"]),
        Index(value = ["dhcpStatus"])
    ]
)
data class IpScanHostEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sessionId: Long,
    val ipAddress: String,
    val hostName: String = "",
    val macAddress: String = "",
    val vendor: String = "",
    val osGuess: String = "",
    val deviceType: String = "UNKNOWN",
    val dhcpStatus: String = "NONE",
    val dhcpNote: String = "",
    val openPortsCsv: String = "",
    val latencyMs: Double? = null,
    val packetLossPct: Int = 0,
    val ttl: Int = 0,
    val signalDbm: Int? = null,
    val isMikroTik: Boolean = false,
    val isGateway: Boolean = false,
    val isLocalDevice: Boolean = false,
    val mndpInfo: String = "",
    val upnpInfo: String = ""
)

data class IpScanSessionWithHosts(
    @Embedded val session: IpScanSessionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "sessionId"
    )
    val hosts: List<IpScanHostEntity>
)
