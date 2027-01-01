package com.aesoltec.afrowebserv.ui.theme

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(val label: String, val subtitle: String) {
    LIGHT(
        label = "Clair",
        subtitle = "Thème émeraude standard sur fond clair"
    ),
    SYSTEM(
        label = "Système",
        subtitle = "Suit le mode clair/sombre d'Android"
    ),
    AMOLED_SUNLIGHT(
        label = "AMOLED Soleil",
        subtitle = "Noir pur #000000, contraste maximal plein soleil"
    );

    companion object {
        fun fromStored(value: String?): AppThemeMode =
            entries.firstOrNull { it.name == value } ?: LIGHT

        fun resolveIsDark(mode: AppThemeMode, systemIsDark: Boolean): Boolean = when (mode) {
            LIGHT -> false
            SYSTEM -> systemIsDark
            AMOLED_SUNLIGHT -> true
        }

        fun resolveIsAmoled(mode: AppThemeMode): Boolean =
            mode == AMOLED_SUNLIGHT
    }
}

/**
 * Contrôleur réactif et persistant du thème de l'application (avec mode AMOLED plein soleil).
 */
object ThemeController {
    private const val PREFS_NAME = "afro_theme_prefs"
    private const val KEY_THEME_MODE = "app_theme_mode"

    private val _modeFlow = MutableStateFlow(AppThemeMode.LIGHT)
    val modeFlow: StateFlow<AppThemeMode> = _modeFlow.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_THEME_MODE, AppThemeMode.LIGHT.name)
            _modeFlow.value = AppThemeMode.fromStored(raw)
            initialized = true
        }
    }

    fun setMode(context: Context, mode: AppThemeMode) {
        _modeFlow.value = mode
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .apply()
    }

    fun toggleAmoledSunlight(context: Context): AppThemeMode {
        val next = if (_modeFlow.value == AppThemeMode.AMOLED_SUNLIGHT) {
            AppThemeMode.LIGHT
        } else {
            AppThemeMode.AMOLED_SUNLIGHT
        }
        setMode(context, next)
        return next
    }
}
