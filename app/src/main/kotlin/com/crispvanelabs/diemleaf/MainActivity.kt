package com.crispvanelabs.diemleaf

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTheme
import com.crispvanelabs.diemleaf.feature.agenda.AgendaPlaceholderScreen
import com.crispvanelabs.diemleaf.feature.calendar.CalendarPlaceholderScreen
import com.crispvanelabs.diemleaf.feature.quickadd.QuickAddBottomSheet
import com.crispvanelabs.diemleaf.feature.reminders.RemindersPlaceholderScreen
import com.crispvanelabs.diemleaf.feature.settings.SettingsPlaceholderScreen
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

private enum class TopDestination(
    val labelRes: Int,
    val icon: ImageVector,
) {
    TODAY(R.string.nav_today, Icons.Outlined.Today),
    CALENDAR(R.string.nav_calendar, Icons.Outlined.CalendarMonth),
    REMINDERS(R.string.nav_reminders, Icons.Outlined.CheckCircle),
    SETTINGS(R.string.nav_settings, Icons.Outlined.Settings),
}

@Composable
private fun DiemleafAppShell() {
    var currentDestination by rememberSaveable { mutableStateOf(TopDestination.TODAY) }
    var showQuickAdd by rememberSaveable { mutableStateOf(false) }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            TopDestination.entries.forEach { destination ->
                item(
                    icon = {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = stringResource(destination.labelRes),
                        )
                    },
                    label = { Text(stringResource(destination.labelRes)) },
                    selected = destination == currentDestination,
                    onClick = { currentDestination = destination },
                )
            }
        }
    ) {
        Scaffold(
            floatingActionButton = {
                if (currentDestination != TopDestination.SETTINGS) {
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
                    TopDestination.TODAY -> AgendaPlaceholderScreen()
                    TopDestination.CALENDAR -> CalendarPlaceholderScreen()
                    TopDestination.REMINDERS -> RemindersPlaceholderScreen()
                    TopDestination.SETTINGS -> SettingsPlaceholderScreen()
                }
            }
        }
    }

    if (showQuickAdd) {
        QuickAddBottomSheet(onDismiss = { showQuickAdd = false })
    }
}
