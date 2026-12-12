package com.crispvanelabs.diemleaf.feature.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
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
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.model.RecurrenceExpander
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

data class WidgetRow(
    val title: String,
    val timeLabel: String,
)

class DiemleafTodayWidget : GlanceAppWidget() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun scheduleItemDao(): ScheduleItemDao
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rows = loadTodayRows(context.applicationContext)
        provideContent {
            GlanceTheme {
                TodayWidgetContent(rows = rows)
            }
        }
    }

    private suspend fun loadTodayRows(context: Context): List<WidgetRow> {
        val entryPoint = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val dao = entryPoint.scheduleItemDao()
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
private fun TodayWidgetContent(rows: List<WidgetRow>) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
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
                text = "Diemleaf • Today",
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
        Spacer(modifier = GlanceModifier.height(8.dp))

        if (rows.isEmpty()) {
            Text(
                text = "Your day is clear",
                style = TextStyle(color = GlanceTheme.colors.onSurface),
            )
        } else {
            rows.forEach { row ->
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                ) {
                    Text(
                        text = "${row.timeLabel}  ${row.title}",
                        style = TextStyle(color = GlanceTheme.colors.onSurface),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

class DiemleafTodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DiemleafTodayWidget()
}
