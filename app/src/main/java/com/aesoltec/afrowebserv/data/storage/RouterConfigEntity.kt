package com.aesoltec.afrowebserv.data.storage

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local Room representation of a managed router configuration.
 * Passwords are NEVER persisted in plaintext; [encryptedPassword] stores either
 * an empty string (if no password is set) or a Keystore AES-256-GCM payload ("ENC1:...").
 */
@Entity(
    tableName = "router_configs",
    indices = [
        Index(value = ["host"]),
        Index(value = ["updatedAtMs"])
    ]
)
data class RouterConfigEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 8728,
    val username: String = "admin",
    val encryptedPassword: String = "",
    val hotspotName: String = "AES WIFI ZONE",
    val dnsName: String = "wifi.zone",
    val currency: String = "FCFA",
    val useTls: Boolean = false,
    val tlsPinSha256: String = "",
    val isDefaultPassword: Boolean = false,
    val notes: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)
