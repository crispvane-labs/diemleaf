package com.crispvanelabs.diemleaf.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.diemleafUnscheduledPrefs by preferencesDataStore(name = "diemleaf_unscheduled")

data class UnscheduledDraftNote(
    val id: String,
    val text: String,
    val createdAtMs: Long,
    val targetKind: String = "REMINDER", // "EVENT" or "REMINDER"
)

data class UnscheduledNotesSnapshot(
    val notes: List<UnscheduledDraftNote>,
    val updatedAtMs: Long,
)

@Singleton
class UnscheduledNotesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val payloadKey = stringPreferencesKey("unscheduled_notes_tsv")
    private val updatedAtKey = longPreferencesKey("unscheduled_updated_at_ms")

    val snapshot: Flow<UnscheduledNotesSnapshot> = context.diemleafUnscheduledPrefs.data.map { prefs ->
        val raw = prefs[payloadKey].orEmpty()
        UnscheduledNotesSnapshot(
            notes = decode(raw),
            updatedAtMs = prefs[updatedAtKey] ?: 0L,
        )
    }

    val notes: Flow<List<UnscheduledDraftNote>> = snapshot.map { it.notes }

    suspend fun addNote(text: String, targetKind: String = "REMINDER"): UnscheduledDraftNote? {
        val cleaned = text.replace("\r", " ").replace("\n", " ").trim()
        if (cleaned.isEmpty()) return null
        val normalizedKind = if (targetKind.equals("EVENT", ignoreCase = true)) "EVENT" else "REMINDER"
        val nowMs = Instant.now().toEpochMilli()
        val created = UnscheduledDraftNote(
            id = UUID.randomUUID().toString().replace("-", "").take(10),
            text = cleaned,
            createdAtMs = nowMs,
            targetKind = normalizedKind,
        )
        context.diemleafUnscheduledPrefs.edit { prefs ->
            val existing = decode(prefs[payloadKey].orEmpty())
            val updated = listOf(created) + existing
            prefs[payloadKey] = encode(updated)
            prefs[updatedAtKey] = nowMs
        }
        return created
    }

    suspend fun removeNote(noteId: String) {
        val nowMs = Instant.now().toEpochMilli()
        context.diemleafUnscheduledPrefs.edit { prefs ->
            val existing = decode(prefs[payloadKey].orEmpty())
            val updated = existing.filterNot { it.id == noteId }
            prefs[payloadKey] = encode(updated)
            prefs[updatedAtKey] = nowMs
        }
    }

    suspend fun replaceAllFromSync(notes: List<UnscheduledDraftNote>, updatedAtMs: Long) {
        context.diemleafUnscheduledPrefs.edit { prefs ->
            prefs[payloadKey] = encode(notes)
            prefs[updatedAtKey] = updatedAtMs
        }
    }

    private fun encode(notes: List<UnscheduledDraftNote>): String =
        notes.joinToString("\n") { note ->
            val safeText = note.text.replace("\t", " ").replace("\n", " ").trim()
            val normalizedKind = if (note.targetKind.equals("EVENT", ignoreCase = true)) "EVENT" else "REMINDER"
            "${note.id}\t${note.createdAtMs}\t$normalizedKind\t$safeText"
        }

    private fun decode(raw: String): List<UnscheduledDraftNote> {
        if (raw.isBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val parts = line.split("\t", limit = 4)
            if (parts.size < 3) return@mapNotNull null
            val id = parts[0].trim()
            val createdMs = parts[1].trim().toLongOrNull() ?: 0L
            val (kind, text) = if (parts.size >= 4 && (parts[2] == "EVENT" || parts[2] == "REMINDER")) {
                parts[2] to parts[3].trim()
            } else {
                "REMINDER" to parts.drop(2).joinToString("\t").trim()
            }
            if (id.isEmpty() || text.isEmpty()) null
            else UnscheduledDraftNote(id = id, text = text, createdAtMs = createdMs, targetKind = kind)
        }
    }
}
