package com.crispvanelabs.diemleaf

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Today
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crispvanelabs.diemleaf.core.datastore.ThemeMode
import com.crispvanelabs.diemleaf.core.datastore.ThemePreferencesRepository
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTheme
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.feature.agenda.AgendaScreen
import com.crispvanelabs.diemleaf.feature.agenda.IntegratedListScreen
import com.crispvanelabs.diemleaf.feature.agenda.PinnedListScreen
import com.crispvanelabs.diemleaf.feature.calendar.CalendarEventEditorSheet
import com.crispvanelabs.diemleaf.feature.calendar.CalendarScreen
import com.crispvanelabs.diemleaf.feature.quickadd.QuickAddBottomSheet
import com.crispvanelabs.diemleaf.feature.reminders.RemindersScreen
import com.crispvanelabs.diemleaf.feature.settings.SettingsScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var themePreferences: ThemePreferencesRepository

    @Inject
    lateinit var vaultSyncEngine: MarkdownVaultSyncEngine

    override fun onStart() {
        super.onStart()
        vaultSyncEngine.startLiveSync()
    }

    override fun onStop() {
        vaultSyncEngine.stopLiveSync()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by themePreferences.themeMode.collectAsStateWithLifecycle(
                initialValue = ThemeMode.SYSTEM,
            )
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
                DiemleafAppShell()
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
    SETTINGS,
}

@Composable
private fun DiemleafAppShell() {
    var activeTab by rememberSaveable { mutableStateOf(PrimaryTab.CALENDAR) }
    var activeOverlay by rememberSaveable { mutableStateOf(TopOverlayView.NONE) }
    var showQuickAdd by rememberSaveable { mutableStateOf(false) }
    var editingCalendarEventId by rememberSaveable { mutableStateOf<String?>(null) }

    val showTodayInTopRow = activeTab == PrimaryTab.REMINDERS || activeTab == PrimaryTab.INTEGRATED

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
                DiemleafTopRow(
                    isPinnedSelected = activeOverlay == TopOverlayView.PINNED,
                    showTodayButton = showTodayInTopRow,
                    isTodaySelected = activeOverlay == TopOverlayView.TODAY,
                    isSettingsSelected = activeOverlay == TopOverlayView.SETTINGS,
                    onPinnedClick = {
                        activeOverlay = if (activeOverlay == TopOverlayView.PINNED) {
                            TopOverlayView.NONE
                        } else {
                            TopOverlayView.PINNED
                        }
                    },
                    onTodayClick = {
                        activeOverlay = if (activeOverlay == TopOverlayView.TODAY) {
                            TopOverlayView.NONE
                        } else {
                            TopOverlayView.TODAY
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
            },
            floatingActionButton = {
                if (activeOverlay != TopOverlayView.SETTINGS) {
                    FloatingActionButton(onClick = { showQuickAdd = true }) {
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
                    )
                    TopOverlayView.TODAY -> AgendaScreen(
                        onOpenCalendarEvent = { editingCalendarEventId = it },
                    )
                    TopOverlayView.SETTINGS -> SettingsScreen()
                    TopOverlayView.NONE -> when (activeTab) {
                        PrimaryTab.CALENDAR -> CalendarScreen(
                            onOpenCalendarEvent = { editingCalendarEventId = it },
                        )
                        PrimaryTab.REMINDERS -> RemindersScreen()
                        PrimaryTab.INTEGRATED -> IntegratedListScreen(
                            onOpenCalendarEvent = { editingCalendarEventId = it },
                        )
                    }
                }
            }
        }
    }

    if (showQuickAdd) {
        QuickAddBottomSheet(onDismiss = { showQuickAdd = false })
    }

    editingCalendarEventId?.let { eventId ->
        CalendarEventEditorSheet(
            eventId = eventId,
            onDismiss = { editingCalendarEventId = null },
        )
    }
}

/**
 * Top action row (80dp content height matching Material 3 NavigationBar):
 * - Left corner: Pinned (Star symbol) on Calendar, Reminders, and Integrated
 * - Next to Pinned: Today on Reminders and Integrated
 * - Right corner: Settings
 */
@Composable
private fun DiemleafTopRow(
    isPinnedSelected: Boolean,
    showTodayButton: Boolean,
    isTodaySelected: Boolean,
    isSettingsSelected: Boolean,
    onPinnedClick: () -> Unit,
    onTodayClick: () -> Unit,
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
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TopRowActionButton(
                label = stringResource(R.string.nav_pinned),
                icon = if (isPinnedSelected) Icons.Filled.Star else Icons.Outlined.StarOutline,
                selected = isPinnedSelected,
                onClick = onPinnedClick,
            )

            if (showTodayButton) {
                TopRowActionButton(
                    label = stringResource(R.string.nav_today),
                    icon = Icons.Outlined.Today,
                    selected = isTodaySelected,
                    onClick = onTodayClick,
                )
            }

            Spacer(modifier = Modifier.weight(1f))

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
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .sizeIn(minWidth = 64.dp, minHeight = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
            )
        }
    }
}
