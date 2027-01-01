package com.crispvanelabs.diemleaf.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class DiemleafTabId {
    CALENDAR,
    REMINDERS,
    INTEGRATED,
}

enum class PersistedTabFilterOverlay {
    NONE,
    PINNED,
    TODAY,
    TOMORROW,
    NEXT_7_DAYS,
    ALL,
    UNSCHEDULED,
}

data class TabUiPreferences(
    val sortOption: DiemleafSortOption = DiemleafSortOption.OLDEST_TO_NEWEST,
    val selectedTagFilter: String? = null,
    val filterOverlay: PersistedTabFilterOverlay = PersistedTabFilterOverlay.NONE,
)

data class DiemleafUiPreferences(
    val activeTab: DiemleafTabId = DiemleafTabId.CALENDAR,
    val isCalendarListView: Boolean = false,
    val calendar: TabUiPreferences = TabUiPreferences(),
    val reminders: TabUiPreferences = TabUiPreferences(),
    val integrated: TabUiPreferences = TabUiPreferences(),
    val pinnedSortOption: DiemleafSortOption = DiemleafSortOption.OLDEST_TO_NEWEST,
    val tagsSortOption: DiemleafSortOption = DiemleafSortOption.A_TO_Z,
) {
    fun forTab(tab: DiemleafTabId): TabUiPreferences = when (tab) {
        DiemleafTabId.CALENDAR -> calendar
        DiemleafTabId.REMINDERS -> reminders
        DiemleafTabId.INTEGRATED -> integrated
    }
}

internal object DiemleafUiPreferenceParser {
    fun parseTab(raw: String?): DiemleafTabId =
        runCatching { if (raw != null) DiemleafTabId.valueOf(raw) else DiemleafTabId.CALENDAR }
            .getOrDefault(DiemleafTabId.CALENDAR)

    fun parseSort(raw: String?, default: DiemleafSortOption): DiemleafSortOption =
        runCatching { if (raw != null) DiemleafSortOption.valueOf(raw) else default }
            .getOrDefault(default)

    fun parseOverlay(raw: String?): PersistedTabFilterOverlay =
        runCatching {
            if (raw != null) PersistedTabFilterOverlay.valueOf(raw) else PersistedTabFilterOverlay.NONE
        }.getOrDefault(PersistedTabFilterOverlay.NONE)

    fun normalizeTag(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() }
}

private val Context.diemleafUiStateDataStore by preferencesDataStore(name = "diemleaf_ui_state")

@Singleton
class UiStatePreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val activeTabKey = stringPreferencesKey("active_tab")
    private val calendarListViewKey = booleanPreferencesKey("calendar_list_view")

    private val calendarSortKey = stringPreferencesKey("calendar_sort")
    private val remindersSortKey = stringPreferencesKey("reminders_sort")
    private val integratedSortKey = stringPreferencesKey("integrated_sort")

    private val calendarTagKey = stringPreferencesKey("calendar_tag")
    private val remindersTagKey = stringPreferencesKey("reminders_tag")
    private val integratedTagKey = stringPreferencesKey("integrated_tag")

    private val calendarOverlayKey = stringPreferencesKey("calendar_overlay")
    private val remindersOverlayKey = stringPreferencesKey("reminders_overlay")
    private val integratedOverlayKey = stringPreferencesKey("integrated_overlay")

    private val pinnedSortKey = stringPreferencesKey("pinned_sort")
    private val tagsSortKey = stringPreferencesKey("tags_sort")

    val uiPreferences: Flow<DiemleafUiPreferences> = context.diemleafUiStateDataStore.data.map { prefs ->
        DiemleafUiPreferences(
            activeTab = DiemleafUiPreferenceParser.parseTab(prefs[activeTabKey]),
            isCalendarListView = prefs[calendarListViewKey] ?: false,
            calendar = TabUiPreferences(
                sortOption = DiemleafUiPreferenceParser.parseSort(
                    prefs[calendarSortKey],
                    DiemleafSortOption.OLDEST_TO_NEWEST,
                ),
                selectedTagFilter = DiemleafUiPreferenceParser.normalizeTag(prefs[calendarTagKey]),
                filterOverlay = DiemleafUiPreferenceParser.parseOverlay(prefs[calendarOverlayKey]),
            ),
            reminders = TabUiPreferences(
                sortOption = DiemleafUiPreferenceParser.parseSort(
                    prefs[remindersSortKey],
                    DiemleafSortOption.OLDEST_TO_NEWEST,
                ),
                selectedTagFilter = DiemleafUiPreferenceParser.normalizeTag(prefs[remindersTagKey]),
                filterOverlay = DiemleafUiPreferenceParser.parseOverlay(prefs[remindersOverlayKey]),
            ),
            integrated = TabUiPreferences(
                sortOption = DiemleafUiPreferenceParser.parseSort(
                    prefs[integratedSortKey],
                    DiemleafSortOption.OLDEST_TO_NEWEST,
                ),
                selectedTagFilter = DiemleafUiPreferenceParser.normalizeTag(prefs[integratedTagKey]),
                filterOverlay = DiemleafUiPreferenceParser.parseOverlay(prefs[integratedOverlayKey]),
            ),
            pinnedSortOption = DiemleafUiPreferenceParser.parseSort(
                prefs[pinnedSortKey],
                DiemleafSortOption.OLDEST_TO_NEWEST,
            ),
            tagsSortOption = DiemleafUiPreferenceParser.parseSort(
                prefs[tagsSortKey],
                DiemleafSortOption.A_TO_Z,
            ),
        )
    }

    suspend fun setActiveTab(tab: DiemleafTabId) {
        context.diemleafUiStateDataStore.edit { prefs ->
            prefs[activeTabKey] = tab.name
        }
    }

    suspend fun setCalendarListView(enabled: Boolean) {
        context.diemleafUiStateDataStore.edit { prefs ->
            prefs[calendarListViewKey] = enabled
        }
    }

    suspend fun setTabSortOption(tab: DiemleafTabId, sortOption: DiemleafSortOption) {
        context.diemleafUiStateDataStore.edit { prefs ->
            prefs[sortKeyFor(tab)] = sortOption.name
        }
    }

    suspend fun setTabTagFilter(tab: DiemleafTabId, tag: String?) {
        val clean = DiemleafUiPreferenceParser.normalizeTag(tag)
        context.diemleafUiStateDataStore.edit { prefs ->
            val key = tagKeyFor(tab)
            if (clean == null) prefs.remove(key) else prefs[key] = clean
        }
    }

    suspend fun setTabFilterOverlay(tab: DiemleafTabId, overlay: PersistedTabFilterOverlay) {
        context.diemleafUiStateDataStore.edit { prefs ->
            prefs[overlayKeyFor(tab)] = overlay.name
        }
    }

    suspend fun clearTabFilter(tab: DiemleafTabId) {
        context.diemleafUiStateDataStore.edit { prefs ->
            prefs[overlayKeyFor(tab)] = PersistedTabFilterOverlay.NONE.name
            prefs.remove(tagKeyFor(tab))
        }
    }

    suspend fun setPinnedSortOption(sortOption: DiemleafSortOption) {
        context.diemleafUiStateDataStore.edit { prefs ->
            prefs[pinnedSortKey] = sortOption.name
        }
    }

    suspend fun setTagsSortOption(sortOption: DiemleafSortOption) {
        context.diemleafUiStateDataStore.edit { prefs ->
            prefs[tagsSortKey] = sortOption.name
        }
    }

    private fun sortKeyFor(tab: DiemleafTabId): Preferences.Key<String> = when (tab) {
        DiemleafTabId.CALENDAR -> calendarSortKey
        DiemleafTabId.REMINDERS -> remindersSortKey
        DiemleafTabId.INTEGRATED -> integratedSortKey
    }

    private fun tagKeyFor(tab: DiemleafTabId): Preferences.Key<String> = when (tab) {
        DiemleafTabId.CALENDAR -> calendarTagKey
        DiemleafTabId.REMINDERS -> remindersTagKey
        DiemleafTabId.INTEGRATED -> integratedTagKey
    }

    private fun overlayKeyFor(tab: DiemleafTabId): Preferences.Key<String> = when (tab) {
        DiemleafTabId.CALENDAR -> calendarOverlayKey
        DiemleafTabId.REMINDERS -> remindersOverlayKey
        DiemleafTabId.INTEGRATED -> integratedOverlayKey
    }
}
