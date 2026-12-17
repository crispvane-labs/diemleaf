package com.crispvanelabs.diemleaf.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.crispvanelabs.diemleaf.core.model.shortcut.DiemleafShortcutAction
import com.crispvanelabs.diemleaf.core.model.shortcut.ShortcutKeyCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.diemleafShortcutPreferences by preferencesDataStore(name = "diemleaf_shortcuts")

/**
 * Local-first, zero-PII DataStore repository for user-customizable shortcut keys.
 *
 * Vanilla installation / first startup default: NO shortcut keys are assigned to any action.
 */
@Singleton
class ShortcutPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private fun keyFor(action: DiemleafShortcutAction) =
        stringPreferencesKey("shortcut_${action.id}")

    /**
     * Emits only actions that currently have a non-blank assigned shortcut key.
     * On vanilla installation / first startup, this map is empty (every action unassigned).
     */
    val shortcuts: Flow<Map<DiemleafShortcutAction, String>> =
        context.diemleafShortcutPreferences.data.map { prefs ->
            buildMap {
                DiemleafShortcutAction.entries.forEach { action ->
                    val raw = prefs[keyFor(action)].orEmpty()
                    val normalized = ShortcutKeyCodec.normalize(raw)
                    if (normalized.isNotEmpty()) {
                        put(action, normalized)
                    }
                }
            }
        }

    /**
     * Assigns a normalized shortcut to [action]. If another action already holds the same
     * shortcut, that previous assignment is automatically cleared to prevent ambiguous conflicts.
     * Passing blank clears [action]'s shortcut.
     */
    suspend fun setShortcut(action: DiemleafShortcutAction, rawShortcut: String) {
        val normalized = ShortcutKeyCodec.normalize(rawShortcut)
        context.diemleafShortcutPreferences.edit { prefs ->
            if (normalized.isEmpty()) {
                prefs.remove(keyFor(action))
            } else {
                // Remove duplicate binding from any other action
                DiemleafShortcutAction.entries.forEach { other ->
                    if (other != action) {
                        val existing = ShortcutKeyCodec.normalize(prefs[keyFor(other)].orEmpty())
                        if (existing.equals(normalized, ignoreCase = true)) {
                            prefs.remove(keyFor(other))
                        }
                    }
                }
                prefs[keyFor(action)] = normalized
            }
        }
    }

    suspend fun clearShortcut(action: DiemleafShortcutAction) {
        context.diemleafShortcutPreferences.edit { prefs ->
            prefs.remove(keyFor(action))
        }
    }

    /**
     * Resets all shortcut keys back to vanilla installation default (no shortcut keys assigned).
     */
    suspend fun clearAllShortcuts() {
        context.diemleafShortcutPreferences.edit { prefs ->
            prefs.clear()
        }
    }
}
