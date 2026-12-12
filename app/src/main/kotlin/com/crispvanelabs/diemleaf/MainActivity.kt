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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.crispvanelabs.diemleaf.core.datastore.ThemeMode
import com.crispvanelabs.diemleaf.core.datastore.ThemePreferencesRepository
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTabToolbar
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTheme
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption
import com.crispvanelabs.diemleaf.core.scheduling.AlarmFiredReceiver
import com.crispvanelabs.diemleaf.core.scheduling.AudibleAlarmPlayer
import com.crispvanelabs.diemleaf.core.scheduling.ImmediateAlarmCoordinator
import com.crispvanelabs.diemleaf.core.scheduling.SystemClockMonitor
import com.crispvanelabs.diemleaf.feature.agenda.AgendaScreen
import com.crispvanelabs.diemleaf.feature.agenda.IntegratedListScreen
import com.crispvanelabs.diemleaf.feature.agenda.PinnedListScreen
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
) : ViewModel() {
    val availableTags: StateFlow<List<String>> = scheduleItemDao.observeAllTagNames()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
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
                DiemleafAppShell(
                    isDark = isDark,
                    isAlarmPlaying = isAlarmPlaying,
                    pendingWidgetNavigation = widgetNav,
                    onConsumeWidgetNavigation = { pendingWidgetNav.value = null },
                    onRescheduleAlarms = {
                        lifecycleScope.launch { immediateAlarmCoordinator.rescheduleAllNow() }
                    },
                )
            }
        }
    }
}

private enum class PrimaryTab(
    val labelRes: Int,
    val icon: ImageVector,
) {
    CALENDAR(R.string.nav_calendar, Icons.Outlined.CalendarMonth),
    REMINDERS(R.string.nav_reminders, Icons.Outlined.CheckCircle),
    INTEGRATED(R.string.nav_integrated, Icons.AutoMirrored.Outlined.EventNote),
}

private enum class FilterOverlayView {
    NONE,
    PINNED,
    TODAY,
    UNSCHEDULED,
    SETTINGS,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiemleafAppShell(
    isDark: Boolean,
    isAlarmPlaying: Boolean,
    pendingWidgetNavigation: PendingWidgetNavigation?,
    onConsumeWidgetNavigation: () -> Unit,
    onRescheduleAlarms: () -> Unit,
    shellViewModel: MainShellViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val availableTags by shellViewModel.availableTags.collectAsStateWithLifecycle()

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> if (granted) onRescheduleAlarms() },
    )
    LaunchedEffect(Unit) {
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

    var activeTab by rememberSaveable { mutableStateOf(PrimaryTab.CALENDAR) }
    var activeOverlay by rememberSaveable { mutableStateOf(FilterOverlayView.NONE) }

    var showQuickAdd by rememberSaveable { mutableStateOf(false) }
    var quickAddInitialText by rememberSaveable { mutableStateOf("") }
    var quickAddSourceNoteId by rememberSaveable { mutableStateOf<String?>(null) }

    var editingCalendarEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingReminderId by rememberSaveable { mutableStateOf<String?>(null) }

    var calendarTodayJumpSignal by rememberSaveable { mutableIntStateOf(0) }
    var showTagsDialog by rememberSaveable { mutableStateOf(false) }
    var selectedTagFilter by rememberSaveable { mutableStateOf<String?>(null) }

    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var masterSearchQuery by rememberSaveable { mutableStateOf("") }
    var activeSortOption by rememberSaveable { mutableStateOf(DiemleafSortOption.OLDEST_TO_NEWEST) }

    LaunchedEffect(pendingWidgetNavigation?.token) {
        val nav = pendingWidgetNavigation ?: return@LaunchedEffect
        when (nav.destination) {
            DiemleafWidgetDestinations.QUICK_ADD -> {
                quickAddInitialText = ""
                quickAddSourceNoteId = null
                showQuickAdd = true
            }
            DiemleafWidgetDestinations.CALENDAR -> {
                activeTab = PrimaryTab.CALENDAR
                activeOverlay = FilterOverlayView.NONE
                showQuickAdd = false
            }
            DiemleafWidgetDestinations.REMINDERS -> {
                activeTab = PrimaryTab.REMINDERS
                activeOverlay = FilterOverlayView.NONE
                showQuickAdd = false
            }
            DiemleafWidgetDestinations.INTEGRATED -> {
                activeTab = PrimaryTab.INTEGRATED
                activeOverlay = FilterOverlayView.NONE
                showQuickAdd = false
            }
            DiemleafWidgetDestinations.UNSCHEDULED -> {
                activeOverlay = FilterOverlayView.UNSCHEDULED
                showQuickAdd = false
            }
            DiemleafWidgetDestinations.PINNED -> {
                activeOverlay = FilterOverlayView.PINNED
                showQuickAdd = false
            }
            DiemleafWidgetDestinations.TODAY -> {
                activeOverlay = FilterOverlayView.TODAY
                showQuickAdd = false
            }
        }
        onConsumeWidgetNavigation()
    }

    val quickAddBlue = if (isDark) {
        DiemleafButtonStyles.MacOsBlueDark
    } else {
        DiemleafButtonStyles.MacOsBlueLight
    }

    Scaffold(
        topBar = {
            Column {
                // Top Row: top-left Settings button (Today, Pinned, Tags, Unscheduled moved nested inside Filter)
                DiemleafTopRow(
                    isSettingsSelected = activeOverlay == FilterOverlayView.SETTINGS,
                    onSettingsClick = {
                        activeOverlay = if (activeOverlay == FilterOverlayView.SETTINGS) {
                            FilterOverlayView.NONE
                        } else {
                            FilterOverlayView.SETTINGS
                        }
                    },
                    onBackFromSettings = {
                        activeOverlay = FilterOverlayView.NONE
                    },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (isAlarmPlaying) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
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
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = "Alarm ringing (volume buttons adjust sound)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                            Button(
                                onClick = { AudibleAlarmPlayer.stop() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                ),
                            ) {
                                Text("Stop Alarm")
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            DiemleafDualBottomBar(
                activeTab = activeTab,
                isTabRowFocused = activeOverlay == FilterOverlayView.NONE,
                quickAddBlue = quickAddBlue,
                onQuickAddClick = {
                    quickAddInitialText = ""
                    quickAddSourceNoteId = null
                    showQuickAdd = true
                },
                onSelectTab = { tab ->
                    activeTab = tab
                    activeOverlay = FilterOverlayView.NONE
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (activeOverlay == FilterOverlayView.SETTINGS) {
                SettingsScreen(modifier = Modifier.fillMaxSize())
            } else {
                // Inside each Calendar, Reminders, and Integrated tab (plus active Filter views):
                // [Filter (Today, Pinned, Tags, Unscheduled)] • [Search (Tockslip + Sheafmark Boolean)] • [Sort]
                DiemleafTabToolbar(
                    isTodayActive = activeOverlay == FilterOverlayView.TODAY,
                    isPinnedActive = activeOverlay == FilterOverlayView.PINNED,
                    activeTagFilter = selectedTagFilter,
                    isUnscheduledActive = activeOverlay == FilterOverlayView.UNSCHEDULED,
                    isSearchExpanded = isSearchExpanded,
                    searchQuery = masterSearchQuery,
                    sortOption = activeSortOption,
                    onTodayClick = {
                        if (activeTab == PrimaryTab.CALENDAR && activeOverlay == FilterOverlayView.NONE) {
                            calendarTodayJumpSignal++
                        } else if (activeTab == PrimaryTab.CALENDAR && activeOverlay != FilterOverlayView.TODAY) {
                            activeOverlay = FilterOverlayView.NONE
                            calendarTodayJumpSignal++
                        } else {
                            activeOverlay = if (activeOverlay == FilterOverlayView.TODAY) {
                                FilterOverlayView.NONE
                            } else {
                                FilterOverlayView.TODAY
                            }
                        }
                    },
                    onPinnedClick = {
                        activeOverlay = if (activeOverlay == FilterOverlayView.PINNED) {
                            FilterOverlayView.NONE
                        } else {
                            FilterOverlayView.PINNED
                        }
                    },
                    onTagsClick = {
                        if (activeOverlay != FilterOverlayView.NONE) {
                            activeOverlay = FilterOverlayView.NONE
                        }
                        showTagsDialog = true
                    },
                    onUnscheduledClick = {
                        activeOverlay = if (activeOverlay == FilterOverlayView.UNSCHEDULED) {
                            FilterOverlayView.NONE
                        } else {
                            FilterOverlayView.UNSCHEDULED
                        }
                    },
                    onClearFilter = {
                        activeOverlay = FilterOverlayView.NONE
                        selectedTagFilter = null
                    },
                    onToggleSearchExpanded = {
                        isSearchExpanded = !isSearchExpanded
                    },
                    onSearchQueryChanged = { nextQuery ->
                        masterSearchQuery = nextQuery
                    },
                    onSortOptionSelected = { nextSort ->
                        activeSortOption = nextSort
                    },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Box(modifier = Modifier.fillMaxSize()) {
                    when (activeOverlay) {
                        FilterOverlayView.PINNED -> PinnedListScreen(
                            onOpenCalendarEvent = { editingCalendarEventId = it },
                            onOpenReminder = { editingReminderId = it },
                            searchQuery = masterSearchQuery,
                            sortOption = activeSortOption,
                        )
                        FilterOverlayView.TODAY -> AgendaScreen(
                            onOpenCalendarEvent = { editingCalendarEventId = it },
                            onOpenReminder = { editingReminderId = it },
                            searchQuery = masterSearchQuery,
                            sortOption = activeSortOption,
                        )
                        FilterOverlayView.UNSCHEDULED -> UnscheduledListScreen(
                            onSendToQuickAdd = { noteId, text ->
                                quickAddSourceNoteId = noteId
                                quickAddInitialText = text
                                showQuickAdd = true
                            },
                            searchQuery = masterSearchQuery,
                            sortOption = activeSortOption,
                        )
                        FilterOverlayView.SETTINGS -> Unit
                        FilterOverlayView.NONE -> when (activeTab) {
                            PrimaryTab.CALENDAR -> CalendarScreen(
                                onOpenCalendarEvent = { editingCalendarEventId = it },
                                onOpenReminder = { editingReminderId = it },
                                todayJumpSignal = calendarTodayJumpSignal,
                                selectedTagFilter = selectedTagFilter,
                                searchQuery = masterSearchQuery,
                                sortOption = activeSortOption,
                            )
                            PrimaryTab.REMINDERS -> RemindersScreen(
                                onOpenReminder = { editingReminderId = it },
                                onOpenCalendarEvent = { editingCalendarEventId = it },
                                selectedTagFilter = selectedTagFilter,
                                searchQuery = masterSearchQuery,
                                sortOption = activeSortOption,
                            )
                            PrimaryTab.INTEGRATED -> IntegratedListScreen(
                                onOpenCalendarEvent = { editingCalendarEventId = it },
                                onOpenReminder = { editingReminderId = it },
                                selectedTagFilter = selectedTagFilter,
                                searchQuery = masterSearchQuery,
                                sortOption = activeSortOption,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTagsDialog) {
        AlertDialog(
            onDismissRequest = { showTagsDialog = false },
            title = { Text("Filter by Tags", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                if (availableTags.isEmpty()) {
                    Text(
                        text = "No tags created yet. Open any Calendar event or Reminder to add #tags.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val allSelected = selectedTagFilter == null
                        FilterChip(
                            selected = allSelected,
                            onClick = {
                                selectedTagFilter = null
                                showTagsDialog = false
                            },
                            colors = DiemleafButtonStyles.tagFilterChipColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(if (allSelected) 2.dp else 1.dp),
                            modifier = Modifier.heightIn(min = 44.dp),
                            label = {
                                Text(
                                    text = if (allSelected) "✓ All tags" else "All tags",
                                    fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                        )
                        availableTags.forEach { tag ->
                            val isSelected = selectedTagFilter == tag
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedTagFilter = if (isSelected) null else tag
                                    showTagsDialog = false
                                },
                                colors = DiemleafButtonStyles.tagFilterChipColors(),
                                border = DiemleafButtonStyles.crispOutlineBorder(if (isSelected) 2.dp else 1.dp),
                                modifier = Modifier.heightIn(min = 44.dp),
                                label = {
                                    Text(
                                        text = if (isSelected) "✓ #$tag" else "#$tag",
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = { showTagsDialog = false },
                    colors = DiemleafButtonStyles.outlinedActionColors(),
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text("Done")
                }
            },
        )
    }

    if (showQuickAdd) {
        QuickAddBottomSheet(
            initialText = quickAddInitialText,
            sourceUnscheduledNoteId = quickAddSourceNoteId,
            onBackToHomescreen = {
                showQuickAdd = false
                quickAddInitialText = ""
                quickAddSourceNoteId = null
                activeOverlay = FilterOverlayView.NONE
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
            onDismiss = {
                editingCalendarEventId = null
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
 * Top bar row (72dp content height) with top-left Settings button
 * (Today, Pinned, Tags, and Unscheduled are now nested inside the Filter button inside each tab).
 */
@Composable
private fun DiemleafTopRow(
    isSettingsSelected: Boolean,
    onSettingsClick: () -> Unit,
    onBackFromSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(72.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TopRowActionButton(
                label = stringResource(R.string.nav_settings),
                icon = Icons.Outlined.Settings,
                selected = isSettingsSelected,
                onClick = onSettingsClick,
            )

            if (isSettingsSelected) {
                OutlinedButton(
                    onClick = onBackFromSettings,
                    colors = DiemleafButtonStyles.outlinedActionColors(),
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text("Back")
                }
            }
        }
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
    isTabRowFocused: Boolean,
    quickAddBlue: Color,
    onQuickAddClick: () -> Unit,
    onSelectTab: (PrimaryTab) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Button(
                    onClick = onQuickAddClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = quickAddBlue,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = Color.White,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_quick_add),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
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
                    val isSelected = isTabRowFocused && tab == activeTab
                    TopRowActionButton(
                        label = stringResource(tab.labelRes),
                        icon = tab.icon,
                        selected = isSelected,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectTab(tab) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TopRowActionButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    iconTintOverride: Color? = null,
    onClick: () -> Unit,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val displayLabel = if (selected) "✓ $label" else label

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .sizeIn(minWidth = 88.dp, minHeight = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTintOverride ?: contentColor,
            )
            Text(
                text = displayLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
