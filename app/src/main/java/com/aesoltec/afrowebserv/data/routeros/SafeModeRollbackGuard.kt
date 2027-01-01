package com.aesoltec.afrowebserv.data.routeros

import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RollbackCheckpoint(
    val backupName: String,
    val schedulerName: String,
    val delayMinutes: Int,
    val armedAtMs: Long = System.currentTimeMillis()
)

/**
 * Provides an automatic rollback safety net for critical RouterOS changes:
 * saves a temporary backup checkpoint and schedules an automatic restore after [delayMinutes]
 * unless the technician explicitly confirms connectivity and disarms the scheduler.
 */
object SafeModeRollbackGuard {
    const val DEFAULT_DELAY_MINUTES = 3
    private const val MIN_DELAY_MINUTES = 2
    private const val MAX_DELAY_MINUTES = 15
    private const val SCHEDULER_PREFIX = "afro-rollback-"

    private val CRITICAL_MARKERS = listOf(
        "/ip/firewall", "/ip firewall",
        "/ip/address", "/ip address",
        "/ip/route", "/ip route",
        "/ip/service", "/ip service",
        "/interface/vlan", "/interface vlan",
        "/interface/bridge", "/interface bridge",
        "/user", "/system/reset"
    )

    fun isCriticalScript(rawScript: String): Boolean {
        val lower = rawScript.lowercase(Locale.ROOT)
        return CRITICAL_MARKERS.any { lower.contains(it) } ||
            Regex("""\bremove\b""").containsMatchIn(lower)
    }

    fun newCheckpoint(delayMinutes: Int = DEFAULT_DELAY_MINUTES): RollbackCheckpoint {
        val clamped = delayMinutes.coerceIn(MIN_DELAY_MINUTES, MAX_DELAY_MINUTES)
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        return RollbackCheckpoint(
            backupName = "afro-safe-$stamp",
            schedulerName = "$SCHEDULER_PREFIX$stamp",
            delayMinutes = clamped
        )
    }

    fun buildArmRollbackScript(checkpoint: RollbackCheckpoint): String {
        val mins = checkpoint.delayMinutes.coerceIn(MIN_DELAY_MINUTES, MAX_DELAY_MINUTES)
        val safeBackup = checkpoint.backupName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val safeSched = checkpoint.schedulerName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return buildString {
            append("/system backup save name=").append(safeBackup).append('\n')
            append("/system scheduler add name=").append(safeSched)
            append(" interval=00:").append(mins.toString().padStart(2, '0')).append(":00")
            append(" start-time=startup")
            append(" comment=\"AfroWebServ Auto-Rollback\"")
            append(" on-event=\"/system backup load name=").append(safeBackup)
            append(".backup password=\\\"\\\"\"")
        }
    }

    fun buildDisarmRollbackScript(checkpoint: RollbackCheckpoint): String {
        val safeBackup = checkpoint.backupName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val safeSched = checkpoint.schedulerName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return buildString {
            append("/system scheduler remove [find name=\"").append(safeSched).append("\"]\n")
            append("/file remove [find name=\"").append(safeBackup).append(".backup\"]")
        }
    }

    suspend fun armRollback(
        site: MikhmonSite,
        delayMinutes: Int = DEFAULT_DELAY_MINUTES
    ): Pair<RollbackCheckpoint?, String> = withContext(Dispatchers.IO) {
        val checkpoint = newCheckpoint(delayMinutes)
        val client = RouterOsApiClient.forSite(site, timeoutMs = 4500)
        if (!client.connectAndLogin(site.user, site.pass)) {
            client.close()
            return@withContext null to "Impossible d'armer l'auto-rollback : routeur inaccessible."
        }
        try {
            val (backupOk, backupMsg) = client.executeRawSentence(
                listOf("/system/backup/save", "=name=${checkpoint.backupName}")
            )
            if (!backupOk) {
                return@withContext null to "Échec de la sauvegarde de sécurité avant script : $backupMsg"
            }
            val intervalStr = "00:${checkpoint.delayMinutes.toString().padStart(2, '0')}:00"
            val onEvent = "/system scheduler remove [find name=\"${checkpoint.schedulerName}\"]; " +
                "/system backup load name=${checkpoint.backupName}.backup password=\"\""
            val (schedOk, schedMsg) = client.executeRawSentence(
                listOf(
                    "/system/scheduler/add",
                    "=name=${checkpoint.schedulerName}",
                    "=interval=$intervalStr",
                    "=comment=AfroWebServ Auto-Rollback",
                    "=on-event=$onEvent"
                )
            )
            if (!schedOk) {
                return@withContext null to "Échec de programmation du scheduler d'auto-rollback : $schedMsg"
            }
            checkpoint to "Auto-rollback armé (+${checkpoint.delayMinutes} min) · checkpoint ${checkpoint.backupName}.backup"
        } catch (e: Exception) {
            null to "Erreur auto-rollback : ${e.message}"
        } finally {
            client.close()
        }
    }

    suspend fun disarmRollback(
        site: MikhmonSite,
        checkpoint: RollbackCheckpoint
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val client = RouterOsApiClient.forSite(site, timeoutMs = 4500)
        if (!client.connectAndLogin(site.user, site.pass)) {
            client.close()
            return@withContext false to "Impossible de désarmer : routeur inaccessible (le rollback reste armé)."
        }
        try {
            val schedRows = client.queryMaps("/system/scheduler/print")
            schedRows.firstOrNull { it["name"] == checkpoint.schedulerName }?.get(".id")?.let { id ->
                client.executeRawSentence(listOf("/system/scheduler/remove", "=.id=$id"))
            }
            val fileRows = client.queryMaps("/file/print")
            fileRows.firstOrNull { it["name"] == "${checkpoint.backupName}.backup" }?.get(".id")?.let { id ->
                client.executeRawSentence(listOf("/file/remove", "=.id=$id"))
            }
            true to "Modifications confirmées — auto-rollback annulé et checkpoint nettoyé."
        } catch (e: Exception) {
            false to "Erreur lors de l'annulation du rollback : ${e.message}"
        } finally {
            client.close()
        }
    }
}
