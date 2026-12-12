package com.crispvanelabs.diemleaf.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.diemleafVaultPrefs by preferencesDataStore(name = "diemleaf_vault")

data class VaultLocationConfig(
    val treeUriString: String?,
    val displayLabel: String,
    val themeUpdatedAtMs: Long,
)

@Singleton
class VaultPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val treeUriKey = stringPreferencesKey("vault_tree_uri")
    private val displayLabelKey = stringPreferencesKey("vault_display_label")
    private val themeUpdatedAtKey = longPreferencesKey("theme_updated_at_ms")

    val config: Flow<VaultLocationConfig> = context.diemleafVaultPrefs.data.map { prefs ->
        VaultLocationConfig(
            treeUriString = prefs[treeUriKey],
            displayLabel = prefs[displayLabelKey] ?: "Local Diemleaf Vault (Default)",
            themeUpdatedAtMs = prefs[themeUpdatedAtKey] ?: 0L,
        )
    }

    suspend fun setCustomVaultUri(uriString: String, displayLabel: String) {
        context.diemleafVaultPrefs.edit { prefs ->
            prefs[treeUriKey] = uriString
            prefs[displayLabelKey] = displayLabel
        }
    }

    suspend fun resetToDefaultLocalVault() {
        context.diemleafVaultPrefs.edit { prefs ->
            prefs.remove(treeUriKey)
            prefs[displayLabelKey] = "Local Diemleaf Vault (Default)"
        }
    }

    suspend fun setThemeUpdatedAtMs(epochMs: Long) {
        context.diemleafVaultPrefs.edit { prefs ->
            prefs[themeUpdatedAtKey] = epochMs
        }
    }
}
