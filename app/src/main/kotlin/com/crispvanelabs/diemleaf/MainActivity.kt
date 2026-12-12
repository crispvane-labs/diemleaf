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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.crispvanelabs.diemleaf.core.datastore.ThemeMode
import com.crispvanelabs.diemleaf.core.datastore.ThemePreferencesRepository
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTheme
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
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
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

private val TOP_ROW_STAR_YELLOW = Color(0xFFFFC107)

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

    override fun onStart() {
        super.onStart()
        systemClockMonitor.refreshNow()
        vaultSyncEngine.startLiveSync()
        lifecycleScope.launch {
            immediateAlarmCoordinator.rescheduleAllNow()
        }
    }

    override fun onResume() {
        super.onResume()
        systemClockMonitor.refreshNow()
    }

    override fun onStop() {
        vaultSyncEngine.stopLiveSync()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(AlarmFiredReceiver.EXTRA_STOP_ACTIVE_ALARM, false)) {
            AudibleAlarmPlayer.stop()
        }
    }

    /**
     * Ensures physical phone volume buttons adjust the live alarm volume (`STREAM_ALARM`)
     * whenever an audible alarm is ringing.
     */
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
        enableEdgeToEdge()
        setContent {
            val themeMode by themePreferences.themeMode.collectAsStateWithLifecycle(
                initialValue = ThemeMode.SYSTEM,
            )
            val isAlarmPlaying by AudibleAlarmPlayer.isPlayingFlow.collectAsStateWithLifecycle()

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
                    isAlarmPlaying = isAlarmPlaying,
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

private enum class TopOverlayView {
    NONE,
    PINNED,
    TODAY,
    UNSCHEDULED,
    SETTINGS,
}

@Composable
private fun DiemleafAppShell(
    isAlarmPlaying: Boolean,
    onRescheduleAlarms: () -> Unit,
) {
    val context = LocalContext.current

    // Prompt for POST_NOTIFICATIONS runtime permission on Android 13+ so pop-up notifications appear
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
    var activeOverlay by rememberSaveable { mutableStateOf(TopOverlayView.NONE) }

    var showQuickAdd by rememberSaveable { mutableStateOf(false) }
    var quickAddInitialText by rememberSaveable { mutableStateOf("") }
    var quickAddSourceNoteId by rememberSaveable { mutableStateOf<String?>(null) }

    var editingCalendarEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingReminderId by rememberSaveable { mutableStateOf<String?>(null) }

    var calendarTodayJumpSignal by rememberSaveable { mutableIntStateOf(0) }
    var showCalendarTagsDialog by rememberSaveable { mutableStateOf(false) }
    var isCalendarTagFilterActive by rememberSaveable { mutableStateOf(false) }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            PrimaryTab.entries.forEach { tab ->
                val isSelected = activeOverlay == TopOverlayView.NONE && tab == activeTab
                item(
                    icon = {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = stringResource(tab.labelRes),
                        )
                    },
                    label = { Text(stringResource(tab.labelRes)) },
                    selected = isSelected,
                    onClick = {
                        activeTab = tab
                        activeOverlay = TopOverlayView.NONE
                    },
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                Column {
                    DiemleafTopRow(
                        activeTab = activeTab,
                        isPinnedSelected = activeOverlay == TopOverlayView.PINNED,
                        isTodaySelected = activeOverlay == TopOverlayView.TODAY,
                        isTagsActive = showCalendarTagsDialog || isCalendarTagFilterActive,
                        isUnscheduledSelected = activeOverlay == TopOverlayView.UNSCHEDULED,
                        isSettingsSelected = activeOverlay == TopOverlayView.SETTINGS,
                        onTodayClick = {
                            if (activeTab == PrimaryTab.CALENDAR) {
                                activeOverlay = TopOverlayView.NONE
                                calendarTodayJumpSignal++
                            } else {
                                activeOverlay = if (activeOverlay == TopOverlayView.TODAY) {
                                    TopOverlayView.NONE
                                } else {
                                    TopOverlayView.TODAY
                                }
                            }
                        },
                        onPinnedClick = {
                            activeOverlay = if (activeOverlay == TopOverlayView.PINNED) {
                                TopOverlayView.NONE
                            } else {
                                TopOverlayView.PINNED
                            }
                        },
                        onTagsClick = {
                            activeOverlay = TopOverlayView.NONE
                            showCalendarTagsDialog = true
                        },
                        onUnscheduledClick = {
                            activeOverlay = if (activeOverlay == TopOverlayView.UNSCHEDULED) {
                                TopOverlayView.NONE
                            } else {
                                TopOverlayView.UNSCHEDULED
                            }
                        },
                        onSettingsClick = {
                            activeOverlay = if (activeOverlay == TopOverlayView.SETTINGS) {
                                TopOverlayView.NONE
                            } else {
                                TopOverlayView.SETTINGS
                            }
                        },
                    )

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
            floatingActionButton = {
                if (activeOverlay != TopOverlayView.SETTINGS) {
                    FloatingActionButton(
                        onClick = {
                            quickAddInitialText = ""
                            quickAddSourceNoteId = null
                            showQuickAdd = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.action_quick_add),
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (activeOverlay) {
                    TopOverlayView.PINNED -> PinnedListScreen(
                        onOpenCalendarEvent = { editingCalendarEventId = it },
                        onOpenReminder = { editingReminderId = it },
                    )
                    TopOverlayView.TODAY -> AgendaScreen(
                        onOpenCalendarEvent = { editingCalendarEventId = it },
                        onOpenReminder = { editingReminderId = it },
                    )
                    TopOverlayView.UNSCHEDULED -> UnscheduledListScreen(
                        onSendToQuickAdd = { noteId, text ->
                            quickAddSourceNoteId = noteId
                            quickAddInitialText = text
                            showQuickAdd = true
                        },
                    )
                    TopOverlayView.SETTINGS -> SettingsScreen()
                    TopOverlayView.NONE -> when (activeTab) {
                        PrimaryTab.CALENDAR -> CalendarScreen(
                            onOpenCalendarEvent = { editingCalendarEventId = it },
                            onOpenReminder = { editingReminderId = it },
                            todayJumpSignal = calendarTodayJumpSignal,
                            showTagsDialog = showCalendarTagsDialog,
                            onDismissTagsDialog = { showCalendarTagsDialog = false },
                            onActiveTagFilterChanged = { isCalendarTagFilterActive = it },
                        )
                        PrimaryTab.REMINDERS -> RemindersScreen(
                            onOpenReminder = { editingReminderId = it },
                            onOpenCalendarEvent = { editingCalendarEventId = it },
                        )
                        PrimaryTab.INTEGRATED -> IntegratedListScreen(
                            onOpenCalendarEvent = { editingCalendarEventId = it },
                            onOpenReminder = { editingReminderId = it },
                        )
                    }
                }
            }
        }
    }

    if (showQuickAdd) {
        QuickAddBottomSheet(
            initialText = quickAddInitialText,
            sourceUnscheduledNoteId = quickAddSourceNoteId,
            onDismiss = {
                showQuickAdd = false
                quickAddInitialText = ""
                quickAddSourceNoteId = null
            },
        )
    }

    editingCalendarEventId?.let { eventId ->
        CalendarEventEditorSheet(
            eventId = eventId,
            onDismiss = { editingCalendarEventId = null },
        )
    }

    editingReminderId?.let { reminderId ->
        ReminderEditorSheet(
            reminderId = reminderId,
            onDismiss = { editingReminderId = null },
        )
    }
}

/**
 * Top action row (80dp content height):
 * - Calendar tab:   [Today] (leftmost) • [Pinned ★] • [Tags] (next to Pinned) ... [Unscheduled] (next to last) • [Settings]
 * - Reminders/Int.: [Pinned ★] (leftmost) • [Today] ... [Unscheduled] (next to last) • [Settings]
 */
@Composable
private fun DiemleafTopRow(
    activeTab: PrimaryTab,
    isPinnedSelected: Boolean,
    isTodaySelected: Boolean,
    isTagsActive: Boolean,
    isUnscheduledSelected: Boolean,
    isSettingsSelected: Boolean,
    onTodayClick: () -> Unit,
    onPinnedClick: () -> Unit,
    onTagsClick: () -> Unit,
    onUnscheduledClick: () -> Unit,
    onSettingsClick: () -> Unit,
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
                .height(80.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (activeTab == PrimaryTab.CALENDAR) {
                // Leftmost corner on Calendar tab: Today
                TopRowActionButton(
                    label = stringResource(R.string.nav_today),
                    icon = Icons.Outlined.Today,
                    selected = false,
                    onClick = onTodayClick,
                )
                TopRowActionButton(
                    label = stringResource(R.string.nav_pinned),
                    icon = if (isPinnedSelected) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    selected = isPinnedSelected,
                    iconTintOverride = if (isPinnedSelected) TOP_ROW_STAR_YELLOW else null,
                    onClick = onPinnedClick,
                )
                // Next to Pinned on Calendar tab: Tags
                TopRowActionButton(
                    label = stringResource(R.string.nav_tags),
                    icon = Icons.AutoMirrored.Outlined.Label,
                    selected = isTagsActive,
                    onClick = onTagsClick,
                )
            } else {
                TopRowActionButton(
                    label = stringResource(R.string.nav_pinned),
                    icon = if (isPinnedSelected) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    selected = isPinnedSelected,
                    iconTintOverride = if (isPinnedSelected) TOP_ROW_STAR_YELLOW else null,
                    onClick = onPinnedClick,
                )
                TopRowActionButton(
                    label = stringResource(R.string.nav_today),
                    icon = Icons.Outlined.Today,
                    selected = isTodaySelected,
                    onClick = onTodayClick,
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Next to the last button on the top row: Unscheduled
            TopRowActionButton(
                label = stringResource(R.string.nav_unscheduled),
                icon = Icons.Outlined.BookmarkBorder,
                selected = isUnscheduledSelected,
                onClick = onUnscheduledClick,
            )

            // Last button on the top row: Settings
            TopRowActionButton(
                label = stringResource(R.string.nav_settings),
                icon = Icons.Outlined.Settings,
                selected = isSettingsSelected,
                onClick = onSettingsClick,
            )
        }
    }
}

@Composable
private fun TopRowActionButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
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
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .sizeIn(minWidth = 52.dp, minHeight = 54.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTintOverride ?: contentColor,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
