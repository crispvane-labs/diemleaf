package com.crispvanelabs.diemleaf

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.dao.TagSummaryRow
import com.crispvanelabs.diemleaf.core.datastore.DiemleafTabId
import com.crispvanelabs.diemleaf.core.datastore.DiemleafUiPreferences
import com.crispvanelabs.diemleaf.core.datastore.PersistedTabFilterOverlay
import com.crispvanelabs.diemleaf.core.datastore.ShortcutPreferencesRepository
import com.crispvanelabs.diemleaf.core.datastore.ThemeMode
import com.crispvanelabs.diemleaf.core.datastore.ThemePreferencesRepository
import com.crispvanelabs.diemleaf.core.datastore.UiStatePreferencesRepository
import com.crispvanelabs.diemleaf.core.designsystem.ActiveToolbarButton
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafKeyboardDismissContainer
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafShortcutKeyMatcher
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTabToolbar
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTheme
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.TabFilterScope
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption
import com.crispvanelabs.diemleaf.core.model.shortcut.DiemleafShortcutAction
import com.crispvanelabs.diemleaf.core.scheduling.AlarmFiredReceiver
import com.crispvanelabs.diemleaf.core.scheduling.AudibleAlarmPlayer
import com.crispvanelabs.diemleaf.core.scheduling.ImmediateAlarmCoordinator
import com.crispvanelabs.diemleaf.core.scheduling.SystemClockMonitor
import com.crispvanelabs.diemleaf.feature.agenda.AgendaScreen
import com.crispvanelabs.diemleaf.feature.agenda.AgendaWindowMode
import com.crispvanelabs.diemleaf.feature.agenda.IntegratedListScreen
import com.crispvanelabs.diemleaf.feature.agenda.PinnedListScreen
import com.crispvanelabs.diemleaf.feature.agenda.TagsFullScreenPane
import com.crispvanelabs.diemleaf.feature.calendar.CalendarEventEditorSheet
import com.crispvanelabs.diemleaf.feature.calendar.CalendarScreen
import com.crispvanelabs.diemleaf.feature.quickadd.QuickAddBottomSheet
import com.crispvanelabs.diemleaf.feature.quickadd.UnscheduledListScreen
import com.crispvanelabs.diemleaf.feature.reminders.ReminderEditorSheet
import com.crispvanelabs.diemleaf.feature.reminders.RemindersScreen
import com.crispvanelabs.diemleaf.feature.settings.SettingsScreen
import com.crispvanelabs.diemleaf.feature.widgets.DiemleafWidgetDestinations
import com.crispvanelabs.diemleaf.feature.widgets.DiemleafWidgetUpdater
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainShellViewModel @Inject constructor(
    scheduleItemDao: ScheduleItemDao,
    private val uiStatePreferences: UiStatePreferencesRepository,
) : ViewModel() {
    val uiPreferences: StateFlow<DiemleafUiPreferences?> = uiStatePreferences.uiPreferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val allTagSummaries: StateFlow<List<TagSummaryRow>> = scheduleItemDao.observeAllTagSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val calendarTagSummaries: StateFlow<List<TagSummaryRow>> = scheduleItemDao.observeCalendarTagSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val reminderTagSummaries: StateFlow<List<TagSummaryRow>> = scheduleItemDao.observeReminderTagSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setActiveTab(tab: DiemleafTabId) {
        viewModelScope.launch { uiStatePreferences.setActiveTab(tab) }
    }

    fun setCalendarListView(enabled: Boolean) {
        viewModelScope.launch { uiStatePreferences.setCalendarListView(enabled) }
    }

    fun setTabSortOption(tab: DiemleafTabId, sortOption: DiemleafSortOption) {
        viewModelScope.launch { uiStatePreferences.setTabSortOption(tab, sortOption) }
    }

    fun setTabTagFilter(tab: DiemleafTabId, tag: String?) {
        viewModelScope.launch { uiStatePreferences.setTabTagFilter(tab, tag) }
    }

    fun setTabFilterOverlay(tab: DiemleafTabId, overlay: PersistedTabFilterOverlay) {
        viewModelScope.launch { uiStatePreferences.setTabFilterOverlay(tab, overlay) }
    }

    fun clearTabFilter(tab: DiemleafTabId) {
        viewModelScope.launch { uiStatePreferences.clearTabFilter(tab) }
    }

    fun setPinnedSortOption(sortOption: DiemleafSortOption) {
        viewModelScope.launch { uiStatePreferences.setPinnedSortOption(sortOption) }
    }

    fun setTagsSortOption(sortOption: DiemleafSortOption) {
        viewModelScope.launch { uiStatePreferences.setTagsSortOption(sortOption) }
    }
}

data class PendingWidgetNavigation(
    val destination: String,
    val token: Long,
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var themePreferences: ThemePreferencesRepository

    @Inject
    lateinit var shortcutPreferences: ShortcutPreferencesRepository

    @Inject
    lateinit var vaultSyncEngine: MarkdownVaultSyncEngine

    @Inject
    lateinit var systemClockMonitor: SystemClockMonitor

    @Inject
    lateinit var immediateAlarmCoordinator: ImmediateAlarmCoordinator

    private val pendingWidgetNav = MutableStateFlow<PendingWidgetNavigation?>(null)

    override fun onStart() {
        super.onStart()
        systemClockMonitor.refreshNow()
        vaultSyncEngine.startLiveSync()
        lifecycleScope.launch {
            immediateAlarmCoordinator.rescheduleAllNow()
            DiemleafWidgetUpdater.refreshAll(applicationContext)
        }
    }

    override fun onResume() {
        super.onResume()
        systemClockMonitor.refreshNow()
    }

    override fun onStop() {
        lifecycleScope.launch {
            DiemleafWidgetUpdater.refreshAll(applicationContext)
        }
        vaultSyncEngine.stopLiveSync()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(AlarmFiredReceiver.EXTRA_STOP_ACTIVE_ALARM, false)) {
            AudibleAlarmPlayer.stop()
        }
        extractWidgetNavigation(intent)
    }

    private fun extractWidgetNavigation(intent: Intent?) {
        val dest = intent?.getStringExtra(DiemleafWidgetDestinations.EXTRA_WIDGET_DESTINATION)
        if (!dest.isNullOrBlank()) {
            pendingWidgetNav.value = PendingWidgetNavigation(
                destination = dest,
                token = System.nanoTime(),
            )
            intent.removeExtra(DiemleafWidgetDestinations.EXTRA_WIDGET_DESTINATION)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (AudibleAlarmPlayer.isPlayingFlow.value &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            val audioManager = getSystemService(AudioManager::class.java)
            if (audioManager != null) {
                val direction = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                    AudioManager.ADJUST_RAISE
                } else {
                    AudioManager.ADJUST_LOWER
                }
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_ALARM,
                    direction,
                    AudioManager.FLAG_SHOW_UI,
                )
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(AlarmFiredReceiver.EXTRA_STOP_ACTIVE_ALARM, false) == true) {
            AudibleAlarmPlayer.stop()
        }
        if (savedInstanceState == null) {
            extractWidgetNavigation(intent)
        }
        enableEdgeToEdge()
        setContent {
            val themeMode by themePreferences.themeMode.collectAsStateWithLifecycle(
                initialValue = ThemeMode.SYSTEM,
            )
            val shortcuts by shortcutPreferences.shortcuts.collectAsStateWithLifecycle(
                initialValue = DiemleafShortcutAction.vanillaDefaultBindings,
            )
            val isAlarmPlaying by AudibleAlarmPlayer.isPlayingFlow.collectAsStateWithLifecycle()
            val widgetNav by pendingWidgetNav.asStateFlow().collectAsStateWithLifecycle()

            LaunchedEffect(isAlarmPlaying) {
                volumeControlStream = if (isAlarmPlaying) {
                    AudioManager.STREAM_ALARM
                } else {
                    AudioManager.USE_DEFAULT_STREAM_TYPE
                }
            }

            val isDark = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            DiemleafTheme(darkTheme = isDark) {
                DiemleafKeyboardDismissContainer(modifier = Modifier.fillMaxSize()) {
                    DiemleafAppShell(
                        isDark = isDark,
                        isAlarmPlaying = isAlarmPlaying,
                        shortcuts = shortcuts,
                        pendingWidgetNavigation = widgetNav,
                        onConsumeWidgetNavigation = { pendingWidgetNav.value = null },
                        onToggleTheme = {
                            lifecycleScope.launch {
                                val next = if (isDark) ThemeMode.LIGHT else ThemeMode.DARK
                                themePreferences.setThemeMode(next)
                                vaultSyncEngine.pushSettingsToMarkdownAsync(next)
                            }
                        },
                        onRescheduleAlarms = {
                            lifecycleScope.launch { immediateAlarmCoordinator.rescheduleAllNow() }
                        },
                    )
                }
            }
        }
    }
}

private enum class PrimaryTab(
    val tabId: DiemleafTabId,
    val labelRes: Int,
    val icon: ImageVector,
) {
    CALENDAR(DiemleafTabId.CALENDAR, R.string.nav_calendar, Icons.Outlined.CalendarMonth),
    REMINDERS(DiemleafTabId.REMINDERS, R.string.nav_reminders, Icons.Outlined.CheckCircle),
    INTEGRATED(DiemleafTabId.INTEGRATED, R.string.nav_integrated, Icons.AutoMirrored.Outlined.EventNote);

    companion object {
        fun fromId(id: DiemleafTabId): PrimaryTab = entries.first { it.tabId == id }
    }
}

private enum class FilterOverlayView {
    NONE,
    PINNED,
    TODAY,
    TOMORROW,
    NEXT_7_DAYS,
    ALL,
    UNSCHEDULED,
    TAGS,
    SETTINGS;

    fun toPersistedOrNull(): PersistedTabFilterOverlay? = when (this) {
        NONE -> PersistedTabFilterOverlay.NONE
        PINNED -> PersistedTabFilterOverlay.PINNED
        TODAY -> PersistedTabFilterOverlay.TODAY
        TOMORROW -> PersistedTabFilterOverlay.TOMORROW
        NEXT_7_DAYS -> PersistedTabFilterOverlay.NEXT_7_DAYS
        ALL -> PersistedTabFilterOverlay.ALL
        UNSCHEDULED -> PersistedTabFilterOverlay.UNSCHEDULED
        TAGS, SETTINGS -> null
    }

    companion object {
        fun fromPersisted(persisted: PersistedTabFilterOverlay): FilterOverlayView = when (persisted) {
            PersistedTabFilterOverlay.NONE -> NONE
            PersistedTabFilterOverlay.PINNED -> PINNED
            PersistedTabFilterOverlay.TODAY -> TODAY
            PersistedTabFilterOverlay.TOMORROW -> TOMORROW
            PersistedTabFilterOverlay.NEXT_7_DAYS -> NEXT_7_DAYS
            PersistedTabFilterOverlay.ALL -> ALL
            PersistedTabFilterOverlay.UNSCHEDULED -> UNSCHEDULED
        }
    }
}

@Composable
private fun DiemleafAppShell(
    isDark: Boolean,
    isAlarmPlaying: Boolean,
    shortcuts: Map<DiemleafShortcutAction, String>,
    pendingWidgetNavigation: PendingWidgetNavigation?,
    onConsumeWidgetNavigation: () -> Unit,
    onToggleTheme: () -> Unit,
    onRescheduleAlarms: () -> Unit,
    shellViewModel: MainShellViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val uiPrefsOrNull by shellViewModel.uiPreferences.collectAsStateWithLifecycle()
    val uiPrefs = uiPrefsOrNull ?: return
    val allTagSummaries by shellViewModel.allTagSummaries.collectAsStateWithLifecycle()
    val calendarTagSummaries by shellViewModel.calendarTagSummaries.collectAsStateWithLifecycle()
    val reminderTagSummaries by shellViewModel.reminderTagSummaries.collectAsStateWithLifecycle()

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> if (granted) onRescheduleAlarms() },
    )
    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val activeTab = PrimaryTab.fromId(uiPrefs.activeTab)
    val activeTabPrefs = uiPrefs.forTab(activeTab.tabId)
    var transientOverlay by rememberSaveable { mutableStateOf<FilterOverlayView?>(null) }
    val activeOverlay = transientOverlay ?: FilterOverlayView.fromPersisted(activeTabPrefs.filterOverlay)

    fun setOverlay(next: FilterOverlayView) {
        val persisted = next.toPersistedOrNull()
        if (persisted != null) {
            transientOverlay = null
            shellViewModel.setTabFilterOverlay(activeTab.tabId, persisted)
        } else {
            transientOverlay = next
        }
    }

    var activeToolbarButton by rememberSaveable { mutableStateOf(ActiveToolbarButton.NONE) }

    var showQuickAdd by rememberSaveable { mutableStateOf(false) }
    var quickAddInitialText by rememberSaveable { mutableStateOf("") }
    var quickAddSourceNoteId by rememberSaveable { mutableStateOf<String?>(null) }

    var editingCalendarEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingCalendarEventSheetTitle by rememberSaveable { mutableStateOf("Edit Calendar Event") }
    var editingReminderId by rememberSaveable { mutableStateOf<String?>(null) }

    var calendarTodayJumpSignal by rememberSaveable { mutableIntStateOf(0) }
    val calendarTagFilter = uiPrefs.calendar.selectedTagFilter
    val remindersTagFilter = uiPrefs.reminders.selectedTagFilter
    val integratedTagFilter = uiPrefs.integrated.selectedTagFilter

    val activeFilterScope = when (activeTab) {
        PrimaryTab.CALENDAR -> TabFilterScope.CALENDAR_ONLY
        PrimaryTab.REMINDERS -> TabFilterScope.REMINDERS_ONLY
        PrimaryTab.INTEGRATED -> TabFilterScope.INTEGRATED_ALL
    }
    val activeTagFilterForTab = activeTabPrefs.selectedTagFilter
    val scopedTagSummaries = when (activeTab) {
        PrimaryTab.CALENDAR -> calendarTagSummaries
        PrimaryTab.REMINDERS -> reminderTagSummaries
        PrimaryTab.INTEGRATED -> allTagSummaries
    }

    var masterSearchQuery by rememberSaveable { mutableStateOf("") }
    val activeSortOption = activeTabPrefs.sortOption

    LaunchedEffect(activeTab, activeOverlay, activeTagFilterForTab) {
        if (activeToolbarButton != ActiveToolbarButton.SEARCH &&
            activeToolbarButton != ActiveToolbarButton.SORT
        ) {
            activeToolbarButton = when {
                activeOverlay == FilterOverlayView.SETTINGS -> ActiveToolbarButton.SETTINGS
                activeOverlay != FilterOverlayView.NONE || activeTagFilterForTab != null -> ActiveToolbarButton.FILTER
                else -> ActiveToolbarButton.NONE
            }
        }
    }

    LaunchedEffect(pendingWidgetNavigation?.token) {
        val nav = pendingWidgetNavigation ?: return@LaunchedEffect
        when (nav.destination) {
            DiemleafWidgetDestinations.QUICK_ADD -> {
                quickAddInitialText = ""
                quickAddSourceNoteId = null
                showQuickAdd = true
            }
            DiemleafWidgetDestinations.CALENDAR -> {
                transientOverlay = null
                shellViewModel.setActiveTab(DiemleafTabId.CALENDAR)
                shellViewModel.setTabFilterOverlay(DiemleafTabId.CALENDAR, PersistedTabFilterOverlay.NONE)
                activeToolbarButton = ActiveToolbarButton.NONE
                showQuickAdd = false
            }
            DiemleafWidgetDestinations.REMINDERS -> {
                transientOverlay = null
                shellViewModel.setActiveTab(DiemleafTabId.REMINDERS)
                shellViewModel.setTabFilterOverlay(DiemleafTabId.REMINDERS, PersistedTabFilterOverlay.NONE)
                activeToolbarButton = ActiveToolbarButton.NONE
                showQuickAdd = false
            }
            DiemleafWidgetDestinations.INTEGRATED -> {
                transientOverlay = null
                shellViewModel.setActiveTab(DiemleafTabId.INTEGRATED)
                shellViewModel.setTabFilterOverlay(DiemleafTabId.INTEGRATED, PersistedTabFilterOverlay.NONE)
                activeToolbarButton = ActiveToolbarButton.NONE
                showQuickAdd = false
            }
            DiemleafWidgetDestinations.UNSCHEDULED -> {
                setOverlay(FilterOverlayView.UNSCHEDULED)
                activeToolbarButton = ActiveToolbarButton.FILTER
                showQuickAdd = false
            }
            DiemleafWidgetDestinations.PINNED -> {
                setOverlay(FilterOverlayView.PINNED)
                activeToolbarButton = ActiveToolbarButton.FILTER
                showQuickAdd = false
            }
            DiemleafWidgetDestinations.TODAY -> {
                setOverlay(FilterOverlayView.TODAY)
                activeToolbarButton = ActiveToolbarButton.FILTER
                showQuickAdd = false
            }
        }
        onConsumeWidgetNavigation()
    }

    var settingsInitialSection by rememberSaveable { mutableStateOf<String?>(null) }

    val quickAddBlue = if (isDark) {
        DiemleafButtonStyles.MacOsBlueDark
    } else {
        DiemleafButtonStyles.MacOsBlueLight
    }

    Scaffold(
        modifier = Modifier.onPreviewKeyEvent { keyEvent ->
            val matched = DiemleafShortcutKeyMatcher.findMatchingAction(shortcuts, keyEvent)
                ?: return@onPreviewKeyEvent false
            when (matched) {
                DiemleafShortcutAction.TAB_CALENDAR -> {
                    transientOverlay = null
                    shellViewModel.setActiveTab(DiemleafTabId.CALENDAR)
                    activeToolbarButton = ActiveToolbarButton.NONE
                }
                DiemleafShortcutAction.TAB_REMINDERS -> {
                    transientOverlay = null
                    shellViewModel.setActiveTab(DiemleafTabId.REMINDERS)
                    activeToolbarButton = ActiveToolbarButton.NONE
                }
                DiemleafShortcutAction.TAB_INTEGRATED -> {
                    transientOverlay = null
                    shellViewModel.setActiveTab(DiemleafTabId.INTEGRATED)
                    activeToolbarButton = ActiveToolbarButton.NONE
                }
                DiemleafShortcutAction.OPEN_QUICK_ADD -> {
                    quickAddInitialText = ""
                    quickAddSourceNoteId = null
                    showQuickAdd = true
                }
                DiemleafShortcutAction.FILTER_MENU -> {
                    activeToolbarButton = ActiveToolbarButton.FILTER
                }
                DiemleafShortcutAction.FILTER_TODAY -> {
                    setOverlay(FilterOverlayView.TODAY)
                    activeToolbarButton = ActiveToolbarButton.FILTER
                }
                DiemleafShortcutAction.FILTER_PINNED -> {
                    setOverlay(FilterOverlayView.PINNED)
                    activeToolbarButton = ActiveToolbarButton.FILTER
                }
                DiemleafShortcutAction.FILTER_TAGS -> {
                    setOverlay(FilterOverlayView.TAGS)
                    activeToolbarButton = ActiveToolbarButton.FILTER
                }
                DiemleafShortcutAction.FILTER_UNSCHEDULED -> {
                    setOverlay(FilterOverlayView.UNSCHEDULED)
                    activeToolbarButton = ActiveToolbarButton.FILTER
                }
                DiemleafShortcutAction.OPEN_SEARCH -> {
                    transientOverlay = null
                    activeToolbarButton = if (activeToolbarButton == ActiveToolbarButton.SEARCH) {
                        ActiveToolbarButton.NONE
                    } else {
                        ActiveToolbarButton.SEARCH
                    }
                }
                DiemleafShortcutAction.OPEN_SORT -> {
                    activeToolbarButton = ActiveToolbarButton.SORT
                }
                DiemleafShortcutAction.OPEN_SETTINGS -> {
                    settingsInitialSection = null
                    setOverlay(FilterOverlayView.SETTINGS)
                    activeToolbarButton = ActiveToolbarButton.SETTINGS
                }
                DiemleafShortcutAction.OPEN_HELP -> {
                    settingsInitialSection = "HELP"
                    setOverlay(FilterOverlayView.SETTINGS)
                    activeToolbarButton = ActiveToolbarButton.SETTINGS
                }
                DiemleafShortcutAction.TOGGLE_THEME -> {
                    onToggleTheme()
                }
                DiemleafShortcutAction.STOP_ALARM -> {
                    AudibleAlarmPlayer.stop()
                }
            }
            true
        },
        topBar = {
            Column(modifier = Modifier.statusBarsPadding()) {
                // Inside each Calendar, Reminders, and Integrated tab:
                // [Filter] • [Search] • [Sort] • [Settings] (strictly one selected/ticked/inverted at any time)
                DiemleafTabToolbar(
                    activeButton = activeToolbarButton,
                    isTodayActive = activeOverlay == FilterOverlayView.TODAY,
                    isTomorrowActive = activeOverlay == FilterOverlayView.TOMORROW,
                    showTomorrowFilter = true,
                    isNext7DaysActive = activeOverlay == FilterOverlayView.NEXT_7_DAYS,
                    showNext7DaysFilter = true,
                    isAllActive = activeOverlay == FilterOverlayView.ALL,
                    showAllFilter = activeTab == PrimaryTab.INTEGRATED || activeTab == PrimaryTab.CALENDAR,
                    isPinnedActive = activeOverlay == FilterOverlayView.PINNED,
                    activeTagFilter = activeTagFilterForTab,
                    isUnscheduledActive = activeOverlay == FilterOverlayView.UNSCHEDULED,
                    isTagsPaneActive = activeOverlay == FilterOverlayView.TAGS,
                    searchQuery = masterSearchQuery,
                    sortOption = activeSortOption,
                    onSelectActiveButton = { nextBtn ->
                        if (transientOverlay == FilterOverlayView.SETTINGS && nextBtn != ActiveToolbarButton.SETTINGS) {
                            transientOverlay = null
                        }
                        if (transientOverlay == FilterOverlayView.TAGS && nextBtn != ActiveToolbarButton.FILTER) {
                            transientOverlay = null
                        }
                        activeToolbarButton = nextBtn
                    },
                    onTodayClick = {
                        if (activeTab == PrimaryTab.CALENDAR && activeOverlay == FilterOverlayView.NONE) {
                            calendarTodayJumpSignal++
                            activeToolbarButton = ActiveToolbarButton.FILTER
                        } else if (activeTab == PrimaryTab.CALENDAR && activeOverlay != FilterOverlayView.TODAY) {
                            setOverlay(FilterOverlayView.NONE)
                            calendarTodayJumpSignal++
                            activeToolbarButton = ActiveToolbarButton.FILTER
                        } else {
                            if (activeOverlay == FilterOverlayView.TODAY) {
                                setOverlay(FilterOverlayView.NONE)
                                activeToolbarButton = ActiveToolbarButton.NONE
                            } else {
                                setOverlay(FilterOverlayView.TODAY)
                                activeToolbarButton = ActiveToolbarButton.FILTER
                            }
                        }
                    },
                    onTomorrowClick = {
                        if (activeOverlay == FilterOverlayView.TOMORROW) {
                            setOverlay(FilterOverlayView.NONE)
                            activeToolbarButton = ActiveToolbarButton.NONE
                        } else {
                            setOverlay(FilterOverlayView.TOMORROW)
                            activeToolbarButton = ActiveToolbarButton.FILTER
                        }
                    },
                    onNext7DaysClick = {
                        if (activeOverlay == FilterOverlayView.NEXT_7_DAYS) {
                            setOverlay(FilterOverlayView.NONE)
                            activeToolbarButton = ActiveToolbarButton.NONE
                        } else {
                            setOverlay(FilterOverlayView.NEXT_7_DAYS)
                            activeToolbarButton = ActiveToolbarButton.FILTER
                        }
                    },
                    onAllClick = {
                        if (activeOverlay == FilterOverlayView.ALL) {
                            setOverlay(FilterOverlayView.NONE)
                            activeToolbarButton = ActiveToolbarButton.NONE
                        } else {
                            setOverlay(FilterOverlayView.ALL)
                            activeToolbarButton = ActiveToolbarButton.FILTER
                        }
                    },
                    onPinnedClick = {
                        if (activeOverlay == FilterOverlayView.PINNED) {
                            setOverlay(FilterOverlayView.NONE)
                            activeToolbarButton = ActiveToolbarButton.NONE
                        } else {
                            setOverlay(FilterOverlayView.PINNED)
                            activeToolbarButton = ActiveToolbarButton.FILTER
                        }
                    },
                    onTagsClick = {
                        setOverlay(FilterOverlayView.TAGS)
                        activeToolbarButton = ActiveToolbarButton.FILTER
                    },
                    onUnscheduledClick = {
                        if (activeOverlay == FilterOverlayView.UNSCHEDULED) {
                            setOverlay(FilterOverlayView.NONE)
                            activeToolbarButton = ActiveToolbarButton.NONE
                        } else {
                            setOverlay(FilterOverlayView.UNSCHEDULED)
                            activeToolbarButton = ActiveToolbarButton.FILTER
                        }
                    },
                    onClearFilter = {
                        transientOverlay = null
                        shellViewModel.clearTabFilter(activeTab.tabId)
                        activeToolbarButton = ActiveToolbarButton.NONE
                    },
                    onSearchQueryChanged = { nextQuery ->
                        masterSearchQuery = nextQuery
                    },
                    onSortOptionSelected = { nextSort ->
                        shellViewModel.setTabSortOption(activeTab.tabId, nextSort)
                        activeToolbarButton = ActiveToolbarButton.SORT
                    },
                    onSettingsClick = {
                        if (activeOverlay == FilterOverlayView.SETTINGS) {
                            transientOverlay = null
                            activeToolbarButton = ActiveToolbarButton.NONE
                        } else {
                            setOverlay(FilterOverlayView.SETTINGS)
                            activeToolbarButton = ActiveToolbarButton.SETTINGS
                        }
                    },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (isAlarmPlaying) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        border = DiemleafButtonStyles.crispOutlineBorder(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = "Alarm ringing (volume buttons adjust sound)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            val stopAlarmInteraction = androidx.compose.runtime.remember {
                                androidx.compose.foundation.interaction.MutableInteractionSource()
                            }
                            val stopAlarmPressed by stopAlarmInteraction.collectIsPressedAsState()
                            val stopBg = when {
                                stopAlarmPressed && !isDark -> Color.Black
                                stopAlarmPressed && isDark -> Color.White
                                else -> MaterialTheme.colorScheme.error
                            }
                            val stopFg = when {
                                stopAlarmPressed && !isDark -> Color.White
                                stopAlarmPressed && isDark -> Color.Black
                                else -> MaterialTheme.colorScheme.onError
                            }
                            Button(
                                onClick = { AudibleAlarmPlayer.stop() },
                                interactionSource = stopAlarmInteraction,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = stopBg,
                                    contentColor = stopFg,
                                ),
                            ) {
                                Text(if (stopAlarmPressed) "✓ Stop Alarm" else "Stop Alarm")
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            DiemleafDualBottomBar(
                activeTab = activeTab,
                isLightMode = !isDark,
                quickAddBlue = quickAddBlue,
                onQuickAddClick = {
                    requestNotificationPermissionIfNeeded()
                    quickAddInitialText = ""
                    quickAddSourceNoteId = null
                    showQuickAdd = true
                },
                onSelectTab = { tab ->
                    transientOverlay = null
                    shellViewModel.setActiveTab(tab.tabId)
                    if (activeToolbarButton == ActiveToolbarButton.SETTINGS ||
                        activeToolbarButton == ActiveToolbarButton.SORT ||
                        activeToolbarButton == ActiveToolbarButton.FILTER
                    ) {
                        activeToolbarButton = ActiveToolbarButton.NONE
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (activeOverlay) {
                FilterOverlayView.SETTINGS -> SettingsScreen(
                    onBack = {
                        settingsInitialSection = null
                        transientOverlay = null
                        activeToolbarButton = ActiveToolbarButton.NONE
                    },
                    initialExpandedSection = settingsInitialSection,
                    modifier = Modifier.fillMaxSize(),
                )
                FilterOverlayView.TAGS -> TagsFullScreenPane(
                    tagSummaries = scopedTagSummaries,
                    selectedTagFilter = activeTagFilterForTab,
                    onSelectTagFilter = { picked ->
                        shellViewModel.setTabTagFilter(activeTab.tabId, picked)
                    },
                    onBack = {
                        transientOverlay = null
                        activeToolbarButton = if (activeTagFilterForTab != null) {
                            ActiveToolbarButton.FILTER
                        } else {
                            ActiveToolbarButton.NONE
                        }
                    },
                    sortOption = uiPrefs.tagsSortOption,
                    onSortOptionSelected = shellViewModel::setTagsSortOption,
                    modifier = Modifier.fillMaxSize(),
                )
                FilterOverlayView.PINNED -> PinnedListScreen(
                    onOpenCalendarEvent = {
                        editingCalendarEventSheetTitle = if (activeTab == PrimaryTab.REMINDERS) {
                            "Edit Reminder"
                        } else {
                            "Edit Calendar Event"
                        }
                        editingCalendarEventId = it
                    },
                    onOpenReminder = { editingReminderId = it },
                    searchQuery = masterSearchQuery,
                    sortOption = uiPrefs.pinnedSortOption,
                    onSortOptionSelected = shellViewModel::setPinnedSortOption,
                    scope = activeFilterScope,
                )
                FilterOverlayView.TODAY -> AgendaScreen(
                    onOpenCalendarEvent = {
                        editingCalendarEventSheetTitle = if (activeTab == PrimaryTab.REMINDERS) {
                            "Edit Reminder"
                        } else {
                            "Edit Calendar Event"
                        }
                        editingCalendarEventId = it
                    },
                    onOpenReminder = { editingReminderId = it },
                    searchQuery = masterSearchQuery,
                    sortOption = activeSortOption,
                    scope = activeFilterScope,
                    windowMode = AgendaWindowMode.TODAY,
                )
                FilterOverlayView.TOMORROW -> AgendaScreen(
                    onOpenCalendarEvent = {
                        editingCalendarEventSheetTitle = if (activeTab == PrimaryTab.REMINDERS) {
                            "Edit Reminder"
                        } else {
                            "Edit Calendar Event"
                        }
                        editingCalendarEventId = it
                    },
                    onOpenReminder = { editingReminderId = it },
                    searchQuery = masterSearchQuery,
                    sortOption = activeSortOption,
                    scope = activeFilterScope,
                    windowMode = AgendaWindowMode.TOMORROW,
                )
                FilterOverlayView.NEXT_7_DAYS -> AgendaScreen(
                    onOpenCalendarEvent = {
                        editingCalendarEventSheetTitle = if (activeTab == PrimaryTab.REMINDERS) {
                            "Edit Reminder"
                        } else {
                            "Edit Calendar Event"
                        }
                        editingCalendarEventId = it
                    },
                    onOpenReminder = { editingReminderId = it },
                    searchQuery = masterSearchQuery,
                    sortOption = activeSortOption,
                    scope = activeFilterScope,
                    windowMode = AgendaWindowMode.NEXT_7_DAYS,
                )
                FilterOverlayView.ALL -> AgendaScreen(
                    onOpenCalendarEvent = {
                        editingCalendarEventSheetTitle = if (activeTab == PrimaryTab.REMINDERS) {
                            "Edit Reminder"
                        } else {
                            "Edit Calendar Event"
                        }
                        editingCalendarEventId = it
                    },
                    onOpenReminder = { editingReminderId = it },
                    searchQuery = masterSearchQuery,
                    sortOption = activeSortOption,
                    scope = activeFilterScope,
                    windowMode = AgendaWindowMode.ALL,
                )
                FilterOverlayView.UNSCHEDULED -> UnscheduledListScreen(
                    onSendToQuickAdd = { noteId, text ->
                        quickAddSourceNoteId = noteId
                        quickAddInitialText = text
                        showQuickAdd = true
                    },
                    searchQuery = masterSearchQuery,
                    sortOption = activeSortOption,
                    scope = activeFilterScope,
                )
                FilterOverlayView.NONE -> when (activeTab) {
                    PrimaryTab.CALENDAR -> CalendarScreen(
                        onOpenCalendarEvent = {
                            editingCalendarEventSheetTitle = "Edit Calendar Event"
                            editingCalendarEventId = it
                        },
                        onOpenReminder = { editingReminderId = it },
                        todayJumpSignal = calendarTodayJumpSignal,
                        onTodayJumpConsumed = { calendarTodayJumpSignal = 0 },
                        selectedTagFilter = calendarTagFilter,
                        searchQuery = masterSearchQuery,
                        isSearchMode = activeToolbarButton == ActiveToolbarButton.SEARCH || masterSearchQuery.isNotBlank(),
                        sortOption = activeSortOption,
                        isCalendarListView = uiPrefs.isCalendarListView,
                        onCalendarListViewChanged = shellViewModel::setCalendarListView,
                    )
                    PrimaryTab.REMINDERS -> RemindersScreen(
                        onOpenReminder = { editingReminderId = it },
                        onOpenCalendarEvent = {
                            editingCalendarEventSheetTitle = "Edit Reminder"
                            editingCalendarEventId = it
                        },
                        selectedTagFilter = remindersTagFilter,
                        searchQuery = masterSearchQuery,
                        sortOption = activeSortOption,
                    )
                    PrimaryTab.INTEGRATED -> IntegratedListScreen(
                        onOpenCalendarEvent = {
                            editingCalendarEventSheetTitle = "Edit Calendar Event"
                            editingCalendarEventId = it
                        },
                        onOpenReminder = { editingReminderId = it },
                        selectedTagFilter = integratedTagFilter,
                        searchQuery = masterSearchQuery,
                        sortOption = activeSortOption,
                    )
                }
            }
        }
    }

    if (showQuickAdd) {
        QuickAddBottomSheet(
            initialText = quickAddInitialText,
            sourceUnscheduledNoteId = quickAddSourceNoteId,
            onBackToHomescreen = {
                showQuickAdd = false
                quickAddInitialText = ""
                quickAddSourceNoteId = null
                setOverlay(FilterOverlayView.NONE)
                activeToolbarButton = ActiveToolbarButton.NONE
                coroutineScope.launch { DiemleafWidgetUpdater.refreshAll(context) }
            },
            onDismiss = {
                showQuickAdd = false
                quickAddInitialText = ""
                quickAddSourceNoteId = null
                coroutineScope.launch { DiemleafWidgetUpdater.refreshAll(context) }
            },
        )
    }

    editingCalendarEventId?.let { eventId ->
        CalendarEventEditorSheet(
            eventId = eventId,
            sheetTitle = editingCalendarEventSheetTitle,
            onDismiss = {
                editingCalendarEventId = null
                editingCalendarEventSheetTitle = "Edit Calendar Event"
                coroutineScope.launch { DiemleafWidgetUpdater.refreshAll(context) }
            },
        )
    }

    editingReminderId?.let { reminderId ->
        ReminderEditorSheet(
            reminderId = reminderId,
            onDismiss = {
                editingReminderId = null
                coroutineScope.launch { DiemleafWidgetUpdater.refreshAll(context) }
            },
        )
    }
}

/**
 * Unified Dual Bottom Rows (with NO divider line between the two bottom rows):
 * - Second bottom blank row (above bottom row): centered macOS-blue "Quick Add" button
 * - Bottom row: evenly spaced [Calendar] • [Reminders] • [Integrated] tabs
 */
@Composable
private fun DiemleafDualBottomBar(
    activeTab: PrimaryTab,
    isLightMode: Boolean,
    quickAddBlue: Color,
    onQuickAddClick: () -> Unit,
    onSelectTab: (PrimaryTab) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                val quickAddInteraction = androidx.compose.runtime.remember {
                    androidx.compose.foundation.interaction.MutableInteractionSource()
                }
                val quickAddPressed by quickAddInteraction.collectIsPressedAsState()
                val quickAddBg = when {
                    quickAddPressed && isLightMode -> Color.Black
                    quickAddPressed && !isLightMode -> Color.White
                    else -> quickAddBlue
                }
                val quickAddFg = when {
                    quickAddPressed && isLightMode -> Color.White
                    quickAddPressed && !isLightMode -> Color.Black
                    else -> Color.White
                }
                Button(
                    onClick = onQuickAddClick,
                    interactionSource = quickAddInteraction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = quickAddBg,
                        contentColor = quickAddFg,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.56f)
                        .widthIn(min = 160.dp, max = 260.dp)
                        .height(48.dp),
                ) {
                    if (quickAddPressed) {
                        Text(
                            text = "✓ ",
                            color = quickAddFg,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.action_quick_add),
                        tint = quickAddFg,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            // Intentionally NO divider line between the two bottom rows

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PrimaryTab.entries.forEach { tab ->
                    val isSelected = tab == activeTab
                    BottomTabSelectableButton(
                        label = stringResource(tab.labelRes),
                        icon = tab.icon,
                        selected = isSelected,
                        isLightMode = isLightMode,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectTab(tab) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomTabSelectableButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    isLightMode: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = androidx.compose.runtime.remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isActive = selected || isPressed

    // Light Mode tapped/selected = Black background + White outline + White text
    // Dark Mode tapped/selected  = White background + Black outline + Black text
    val containerColor = when {
        isActive && isLightMode -> Color.Black
        isActive && !isLightMode -> Color.White
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        isActive && isLightMode -> Color.White
        isActive && !isLightMode -> Color.Black
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = when {
        isActive && isLightMode -> BorderStroke(1.5.dp, Color.White)
        isActive && !isLightMode -> BorderStroke(1.5.dp, Color.Black)
        else -> null
    }
    val displayLabel = if (isActive) "✓ $label" else label

    Surface(
        color = containerColor,
        border = border,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .sizeIn(minWidth = 88.dp, minHeight = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
            )
            Text(
                text = displayLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
