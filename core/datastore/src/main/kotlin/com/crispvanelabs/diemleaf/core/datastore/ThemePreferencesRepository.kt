package com.crispvanelabs.diemleaf.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

private val Context.diemleafPreferences by preferencesDataStore(name = "diemleaf_settings")

@Singleton
class ThemePreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val themeModeKey = stringPreferencesKey("theme_mode")

    val themeMode: Flow<ThemeMode> = context.diemleafPreferences.data.map { prefs ->
        val raw = prefs[themeModeKey]
        runCatching { if (raw != null) ThemeMode.valueOf(raw) else ThemeMode.SYSTEM }
            .getOrDefault(ThemeMode.SYSTEM)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.diemleafPreferences.edit { prefs ->
            prefs[themeModeKey] = mode.name
        }
    }
}
