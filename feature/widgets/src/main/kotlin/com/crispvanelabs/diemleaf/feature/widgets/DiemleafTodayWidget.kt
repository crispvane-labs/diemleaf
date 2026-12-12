package com.crispvanelabs.diemleaf.feature.widgets

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.datastore.UnscheduledNotesRepository
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ItemStatus
import com.crispvanelabs.diemleaf.core.model.RecurrenceExpander
import com.crispvanelabs.diemleaf.core.model.util.PlainTextSanitizer
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

object DiemleafWidgetDestinations {
    const val EXTRA_WIDGET_DESTINATION = "com.crispvanelabs.diemleaf.extra.WIDGET_DESTINATION"
    const val QUICK_ADD = "QUICK_ADD"
    const val CALENDAR = "CALENDAR"
    const val REMINDERS = "REMINDERS"
    const val INTEGRATED = "INTEGRATED"
    const val UNSCHEDULED = "UNSCHEDULED"
    const val PINNED = "PINNED"
    const val TODAY = "TODAY"
}

object DiemleafWidgetUpdater {
    suspend fun refreshAll(context: Context) {
        val appCtx = context.applicationContext
        runCatching { DiemleafQuickAddWidget().updateAll(appCtx) }
        runCatching { DiemleafCalendarWidget().updateAll(appCtx) }
        runCatching { DiemleafRemindersWidget().updateAll(appCtx) }
        runCatching { DiemleafIntegratedWidget().updateAll(appCtx) }
        runCatching { DiemleafUnscheduledWidget().updateAll(appCtx) }
        runCatching { DiemleafPinnedWidget().updateAll(appCtx) }
        runCatching { DiemleafTodayWidget().updateAll(appCtx) }
    }
}

data class WidgetRow(
    val title: String,
    val timeLabel: String,
)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DiemleafWidgetsEntryPoint {
    fun scheduleItemDao(): ScheduleItemDao
    fun unscheduledNotesRepository(): UnscheduledNotesRepository
}

private fun entryPoint(context: Context): DiemleafWidgetsEntryPoint =
    EntryPointAccessors.fromApplication(context.applicationContext, DiemleafWidgetsEntryPoint::class.java)

private fun buildWidgetLaunchIntent(context: Context, destination: String): Intent =
    Intent().apply {
        component = ComponentName(context.packageName, "com.crispvanelabs.diemleaf.MainActivity")
        action = "com.crispvanelabs.diemleaf.action.OPEN_WIDGET_$destination"
        putExtra(DiemleafWidgetDestinations.EXTRA_WIDGET_DESTINATION, destination)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }

private val MACOS_BLUE_PROVIDER = ColorProvider(Color(0xFF007AFF))
private val WHITE_TEXT_PROVIDER = ColorProvider(Color.White)

// 1. Quick Add Widget (Home Screen + Lock Screen)
class DiemleafQuickAddWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val quickAddIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.QUICK_ADD)
        provideContent {
            GlanceTheme {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .cornerRadius(18.dp)
                        .background(MACOS_BLUE_PROVIDER)
                        .clickable(actionStartActivity(quickAddIntent))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_diemleaf_widget_icon),
                            contentDescription = "Diemleaf Quick Add",
                            modifier = GlanceModifier.size(22.dp),
                        )
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Text(
                            text = "+ Quick Add",
                            style = TextStyle(
                                color = WHITE_TEXT_PROVIDER,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

// 2. Calendar View Widget (Home Screen + Lock Screen)
class DiemleafCalendarWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rows = loadUpcomingCalendarRows(context)
        val openIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.CALENDAR)
        val quickAddIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.QUICK_ADD)
        provideContent {
            GlanceTheme {
                StandardListWidgetContent(
                    headerTitle = "Diemleaf • Calendar",
                    emptyMessage = "No upcoming calendar events",
                    rows = rows,
                    openIntent = openIntent,
                    quickAddIntent = quickAddIntent,
                )
            }
        }
    }

    private suspend fun loadUpcomingCalendarRows(context: Context): List<WidgetRow> {
        val dao = entryPoint(context).scheduleItemDao()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = ZonedDateTime.of(today, LocalTime.MIN, zone).toInstant()
        val end = ZonedDateTime.of(today.plusDays(30), LocalTime.MAX, zone).toInstant()
        val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM")
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

        val items = runCatching {
            dao.observeItemsForWindow(start.toEpochMilli(), end.toEpochMilli()).first()
        }.getOrDefault(emptyList())

        return items.flatMap { details ->
            val domain = details.toDomain()
            if (domain.kind != ItemKind.EVENT && domain.kind != ItemKind.TIME_BLOCK) {
                emptyList()
            } else {
                val exceptions = details.exceptions.map { it.toDomain() }
                RecurrenceExpander.expand(domain, start, end, exceptions)
                    .filterNot { it.isCompleted }
                    .map { occ ->
                        val zdt = occ.startInstant.atZone(zone)
                        val prefix = if (zdt.toLocalDate() == today) {
                            if (occ.isAllDay) "Today" else zdt.toLocalTime().format(timeFmt)
                        } else {
                            if (occ.isAllDay) zdt.toLocalDate().format(dayFmt)
                            else "${zdt.toLocalDate().format(dayFmt)} ${zdt.toLocalTime().format(timeFmt)}"
                        }
                        occ.startInstant to WidgetRow(title = occ.title, timeLabel = prefix)
                    }
            }
        }
            .sortedBy { it.first }
            .take(5)
            .map { it.second }
    }
}

// 3. Reminders View Widget (Home Screen + Lock Screen)
class DiemleafRemindersWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rows = loadActiveReminderRows(context)
        val openIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.REMINDERS)
        val quickAddIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.QUICK_ADD)
        provideContent {
            GlanceTheme {
                StandardListWidgetContent(
                    headerTitle = "Diemleaf • Reminders",
                    emptyMessage = "No active reminders",
                    rows = rows,
                    openIntent = openIntent,
                    quickAddIntent = quickAddIntent,
                )
            }
        }
    }

    private suspend fun loadActiveReminderRows(context: Context): List<WidgetRow> {
        val dao = entryPoint(context).scheduleItemDao()
        val zone = ZoneId.systemDefault()
        val dtFmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT, FormatStyle.SHORT)
        val raw = runCatching { dao.observeActiveReminders().first() }.getOrDefault(emptyList())
        return raw.take(5).map { details ->
            val domain = details.toDomain()
            val label = domain.startInstant?.atZone(zone)?.format(dtFmt) ?: "○"
            WidgetRow(title = domain.title, timeLabel = label)
        }
    }
}

// 4. Integrated View Widget (Home Screen + Lock Screen)
class DiemleafIntegratedWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rows = loadIntegratedRows(context)
        val openIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.INTEGRATED)
        val quickAddIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.QUICK_ADD)
        provideContent {
            GlanceTheme {
                StandardListWidgetContent(
                    headerTitle = "Diemleaf • Integrated",
                    emptyMessage = "No scheduled events or reminders",
                    rows = rows,
                    openIntent = openIntent,
                    quickAddIntent = quickAddIntent,
                )
            }
        }
    }

    private suspend fun loadIntegratedRows(context: Context): List<WidgetRow> {
        val dao = entryPoint(context).scheduleItemDao()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM")
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        val raw = runCatching { dao.observeAllScheduledItems().first() }.getOrDefault(emptyList())
        return raw
            .map { it.toDomain() }
            .filter { it.status != ItemStatus.COMPLETED }
            .take(5)
            .map { domain ->
                val start = domain.startInstant
                val label = when {
                    start == null -> "Scheduled"
                    else -> {
                        val zdt = start.atZone(zone)
                        if (zdt.toLocalDate() == today) {
                            if (domain.isAllDay) "Today" else zdt.toLocalTime().format(timeFmt)
                        } else {
                            if (domain.isAllDay) zdt.toLocalDate().format(dayFmt)
                            else "${zdt.toLocalDate().format(dayFmt)} ${zdt.toLocalTime().format(timeFmt)}"
                        }
                    }
                }
                WidgetRow(title = domain.title, timeLabel = label)
            }
    }
}

// 5. Unscheduled View Widget (Home Screen + Lock Screen)
class DiemleafUnscheduledWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rows = loadUnscheduledRows(context)
        val openIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.UNSCHEDULED)
        val quickAddIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.QUICK_ADD)
        provideContent {
            GlanceTheme {
                StandardListWidgetContent(
                    headerTitle = "Diemleaf • Unscheduled",
                    emptyMessage = "No unscheduled notes",
                    rows = rows,
                    openIntent = openIntent,
                    quickAddIntent = quickAddIntent,
                )
            }
        }
    }

    private suspend fun loadUnscheduledRows(context: Context): List<WidgetRow> {
        val repo = entryPoint(context).unscheduledNotesRepository()
        val notes = runCatching { repo.notes.first() }.getOrDefault(emptyList())
        return notes.take(5).map { note ->
            WidgetRow(title = note.text, timeLabel = "•")
        }
    }
}

// 6. Pinned View Widget (Home Screen + Lock Screen)
class DiemleafPinnedWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rows = loadPinnedRows(context)
        val openIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.PINNED)
        val quickAddIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.QUICK_ADD)
        provideContent {
            GlanceTheme {
                StandardListWidgetContent(
                    headerTitle = "Diemleaf • Pinned",
                    emptyMessage = "No pinned events or reminders",
                    rows = rows,
                    openIntent = openIntent,
                    quickAddIntent = quickAddIntent,
                )
            }
        }
    }

    private suspend fun loadPinnedRows(context: Context): List<WidgetRow> {
        val dao = entryPoint(context).scheduleItemDao()
        val zone = ZoneId.systemDefault()
        val dtFmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT, FormatStyle.SHORT)
        val raw = runCatching { dao.observePinnedItems().first() }.getOrDefault(emptyList())
        return raw
            .map { it.toDomain() }
            .filter { it.status != ItemStatus.COMPLETED }
            .take(5)
            .map { domain ->
                val label = domain.startInstant?.atZone(zone)?.format(dtFmt) ?: "Pinned"
                WidgetRow(title = PlainTextSanitizer.sanitize(domain.title), timeLabel = label)
            }
    }
}

// Companion Today Widget (upgraded to Home Screen + Lock Screen)
class DiemleafTodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rows = loadTodayRows(context.applicationContext)
        val openIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.TODAY)
        val quickAddIntent = buildWidgetLaunchIntent(context, DiemleafWidgetDestinations.QUICK_ADD)
        provideContent {
            GlanceTheme {
                StandardListWidgetContent(
                    headerTitle = "Diemleaf • Today",
                    emptyMessage = "Your day is clear",
                    rows = rows,
                    openIntent = openIntent,
                    quickAddIntent = quickAddIntent,
                )
            }
        }
    }

    private suspend fun loadTodayRows(context: Context): List<WidgetRow> {
        val dao = entryPoint(context).scheduleItemDao()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = ZonedDateTime.of(today, LocalTime.MIN, zone).toInstant()
        val end = ZonedDateTime.of(today, LocalTime.MAX, zone).toInstant()
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

        val items = runCatching {
            dao.observeItemsForWindow(start.toEpochMilli(), end.toEpochMilli()).first()
        }.getOrDefault(emptyList())

        return items.flatMap { details ->
            val domain = details.toDomain()
            val exceptions = details.exceptions.map { it.toDomain() }
            RecurrenceExpander.expand(domain, start, end, exceptions)
                .filterNot { it.isCompleted }
                .map { occ ->
                    val label = if (occ.isAllDay) {
                        "All day"
                    } else {
                        occ.startInstant.atZone(zone).toLocalTime().format(timeFmt)
                    }
                    occ.startInstant to WidgetRow(title = occ.title, timeLabel = label)
                }
        }
            .sortedBy { it.first }
            .take(5)
            .map { it.second }
    }
}

@Composable
private fun StandardListWidgetContent(
    headerTitle: String,
    emptyMessage: String,
    rows: List<WidgetRow>,
    openIntent: Intent,
    quickAddIntent: Intent,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(16.dp)
            .background(GlanceTheme.colors.surface)
            .clickable(actionStartActivity(openIntent))
            .padding(14.dp),
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_diemleaf_widget_icon),
                contentDescription = "Diemleaf",
                modifier = GlanceModifier.size(22.dp),
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Text(
                text = headerTitle,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
            )
            Box(
                modifier = GlanceModifier
                    .cornerRadius(10.dp)
                    .background(MACOS_BLUE_PROVIDER)
                    .clickable(actionStartActivity(quickAddIntent))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+",
                    style = TextStyle(
                        color = WHITE_TEXT_PROVIDER,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    ),
                )
            }
        }
        Spacer(modifier = GlanceModifier.height(8.dp))

        if (rows.isEmpty()) {
            Text(
                text = emptyMessage,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp),
            )
        } else {
            rows.forEach { row ->
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                ) {
                    Text(
                        text = PlainTextSanitizer.sanitize("${row.timeLabel}  ${row.title}"),
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

class DiemleafQuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiemleafQuickAddWidget()
}

class DiemleafCalendarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiemleafCalendarWidget()
}

class DiemleafRemindersWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiemleafRemindersWidget()
}

class DiemleafIntegratedWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiemleafIntegratedWidget()
}

class DiemleafUnscheduledWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiemleafUnscheduledWidget()
}

class DiemleafPinnedWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiemleafPinnedWidget()
}

class DiemleafTodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiemleafTodayWidget()
}
