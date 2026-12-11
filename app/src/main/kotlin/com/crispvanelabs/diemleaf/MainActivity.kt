package com.crispvanelabs.diemleaf

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTheme
import com.crispvanelabs.diemleaf.feature.agenda.AgendaScreen
import com.crispvanelabs.diemleaf.feature.agenda.IntegratedListScreen
import com.crispvanelabs.diemleaf.feature.agenda.PinnedListScreen
import com.crispvanelabs.diemleaf.feature.calendar.CalendarScreen
import com.crispvanelabs.diemleaf.feature.quickadd.QuickAddBottomSheet
import com.crispvanelabs.diemleaf.feature.reminders.RemindersScreen
import com.crispvanelabs.diemleaf.feature.settings.SettingsScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DiemleafTheme {
                DiemleafAppShell()
            }
        }
    }
}

private enum class AppDestination(
    val labelRes: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val showInBottomBar: Boolean = true,
) {
    CALENDAR(R.string.nav_calendar, Icons.Outlined.CalendarMonth),
    REMINDERS(R.string.nav_reminders, Icons.Outlined.CheckCircle),
    INTEGRATED(R.string.nav_integrated, Icons.AutoMirrored.Outlined.EventNote),
    PINNED(R.string.nav_pinned, Icons.Outlined.StarOutline, Icons.Filled.Star),
    TODAY(R.string.nav_today, Icons.Outlined.Today),
    SETTINGS(R.string.nav_settings, Icons.Outlined.Settings, showInBottomBar = false),
}

@Composable
private fun DiemleafAppShell() {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.TODAY) }
    var showQuickAdd by rememberSaveable { mutableStateOf(false) }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            AppDestination.entries
                .filter { it.showInBottomBar }
                .forEach { destination ->
                    val isSelected = destination == currentDestination
                    item(
                        icon = {
                            Icon(
                                imageVector = if (isSelected) destination.selectedIcon else destination.icon,
                                contentDescription = stringResource(destination.labelRes),
                            )
                        },
                        label = { Text(stringResource(destination.labelRes)) },
                        selected = isSelected,
                        onClick = { currentDestination = destination },
                    )
                }
        }
    ) {
        Scaffold(
            topBar = {
                DiemleafTopRow(
                    isSettingsSelected = currentDestination == AppDestination.SETTINGS,
                    onSettingsClick = { currentDestination = AppDestination.SETTINGS },
                )
            },
            floatingActionButton = {
                if (currentDestination != AppDestination.SETTINGS) {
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
                when (currentDestination) {
                    AppDestination.TODAY -> AgendaScreen()
                    AppDestination.CALENDAR -> CalendarScreen()
                    AppDestination.REMINDERS -> RemindersScreen()
                    AppDestination.INTEGRATED -> IntegratedListScreen()
                    AppDestination.PINNED -> PinnedListScreen()
                    AppDestination.SETTINGS -> SettingsScreen()
                }
            }
        }
    }

    if (showQuickAdd) {
        QuickAddBottomSheet(onDismiss = { showQuickAdd = false })
    }
}

/**
 * Identically sized blank top row (80dp content height matching Material 3 NavigationBar)
 * with the Settings button anchored cleanly in the top-left corner.
 */
@Composable
private fun DiemleafTopRow(
    isSettingsSelected: Boolean,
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
            horizontalArrangement = Arrangement.Start,
        ) {
            val containerColor = if (isSettingsSelected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
            val contentColor = if (isSettingsSelected) {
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
                    .clickable(onClick = onSettingsClick),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.nav_settings),
                        tint = contentColor,
                    )
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.labelMedium,
                        color = contentColor,
                    )
                }
            }
        }
    }
}
