package com.aesoltec.afrowebserv.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePreferencesTest {

    @Test
    fun fromStored_defaultsToLightOnUnknownOrNull() {
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromStored(null))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromStored("UNKNOWN_MODE"))
        assertEquals(AppThemeMode.AMOLED_SUNLIGHT, AppThemeMode.fromStored("AMOLED_SUNLIGHT"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStored("SYSTEM"))
    }

    @Test
    fun resolveIsDarkAndAmoled_handlesAllModes() {
        assertFalse(AppThemeMode.resolveIsDark(AppThemeMode.LIGHT, systemIsDark = true))
        assertFalse(AppThemeMode.resolveIsAmoled(AppThemeMode.LIGHT))

        assertTrue(AppThemeMode.resolveIsDark(AppThemeMode.SYSTEM, systemIsDark = true))
        assertFalse(AppThemeMode.resolveIsDark(AppThemeMode.SYSTEM, systemIsDark = false))
        assertFalse(AppThemeMode.resolveIsAmoled(AppThemeMode.SYSTEM))

        assertTrue(AppThemeMode.resolveIsDark(AppThemeMode.AMOLED_SUNLIGHT, systemIsDark = false))
        assertTrue(AppThemeMode.resolveIsAmoled(AppThemeMode.AMOLED_SUNLIGHT))
    }
}
