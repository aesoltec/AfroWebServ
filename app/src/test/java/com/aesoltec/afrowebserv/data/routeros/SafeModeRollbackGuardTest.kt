package com.aesoltec.afrowebserv.data.routeros

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeModeRollbackGuardTest {

    @Test
    fun isCriticalScript_detectsRiskyCommandsAndIgnoresSafeReads() {
        assertTrue(SafeModeRollbackGuard.isCriticalScript("/ip firewall filter add action=drop chain=input"))
        assertTrue(SafeModeRollbackGuard.isCriticalScript("/ip address remove 0"))
        assertTrue(SafeModeRollbackGuard.isCriticalScript("/interface vlan add name=vlan10 vlan-id=10"))
        assertFalse(SafeModeRollbackGuard.isCriticalScript("/system resource print\n/ip dns cache flush"))
    }

    @Test
    fun newCheckpoint_clampsDelayBounds() {
        assertEquals(2, SafeModeRollbackGuard.newCheckpoint(0).delayMinutes)
        assertEquals(15, SafeModeRollbackGuard.newCheckpoint(99).delayMinutes)
        assertEquals(3, SafeModeRollbackGuard.newCheckpoint().delayMinutes)
    }

    @Test
    fun buildArmAndDisarmScripts_referenceConsistentCheckpointNames() {
        val cp = RollbackCheckpoint(
            backupName = "afro-safe-20270101-120000",
            schedulerName = "afro-rollback-20270101-120000",
            delayMinutes = 4
        )
        val arm = SafeModeRollbackGuard.buildArmRollbackScript(cp)
        val disarm = SafeModeRollbackGuard.buildDisarmRollbackScript(cp)

        assertTrue(arm.contains("/system backup save name=afro-safe-20270101-120000"))
        assertTrue(arm.contains("interval=00:04:00"))
        assertTrue(arm.contains("afro-rollback-20270101-120000"))
        assertTrue(disarm.contains("/system scheduler remove [find name=\"afro-rollback-20270101-120000\"]"))
        assertTrue(disarm.contains("/file remove [find name=\"afro-safe-20270101-120000.backup\"]"))
    }
}
