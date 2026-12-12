package com.crispvanelabs.diemleaf.feature.calendar

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.CollectionDao
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.entity.CollectionEntity
import com.crispvanelabs.diemleaf.core.database.mapper.toAlertEntities
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.database.mapper.toEntity
import com.crispvanelabs.diemleaf.core.database.mapper.toSubtaskEntities
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.AlertRule
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.RecurrenceFrequency
import com.crispvanelabs.diemleaf.core.model.RecurrenceRule
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import com.crispvanelabs.diemleaf.core.nlp.PlainEnglishDurationParser
import com.crispvanelabs.diemleaf.core.scheduling.RecurrenceHorizonWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject

enum class RecurrencePreset(val label: String) {
    NONE("Does not recur"),
    DAILY("Recur everyday"),
    WEEKLY("Recur every week"),
    MONTHLY("Recur every month"),
    YEARLY("Recur every year"),
    CUSTOM("Custom recurrence"),
}

enum class CustomUnit(val singular: String, val plural: String, val freq: RecurrenceFrequency) {
    DAY("day", "days", RecurrenceFrequency.DAILY),
    WEEK("week", "weeks", RecurrenceFrequency.WEEKLY),
    MONTH("month", "months", RecurrenceFrequency.MONTHLY),
    YEAR("year", "years", RecurrenceFrequency.YEARLY),
}

enum class RecurrenceEndMode {
    NEVER,
    ON_DATE,
    AFTER_OCCURRENCES,
}

enum class MonthlySubMode {
    EACH_DAY_NUMBERS,
    ON_THE_ORDINAL,
}

enum class OrdinalPosition(val label: String, val setPos: Int) {
    FIRST("first", 1),
    SECOND("second", 2),
    THIRD("third", 3),
    FOURTH("fourth", 4),
    FIFTH("fifth", 5),
    NEXT_TO_LAST("next to last", -2),
    LAST("last", -1);

    companion object {
        fun fromSetPos(pos: Int?): OrdinalPosition =
            entries.firstOrNull { it.setPos == pos } ?: FIRST
    }
}

enum class RelativeDayUnit(val label: String, val days: Set<DayOfWeek>) {
    MONDAY("Monday", setOf(DayOfWeek.MONDAY)),
    TUESDAY("Tuesday", setOf(DayOfWeek.TUESDAY)),
    WEDNESDAY("Wednesday", setOf(DayOfWeek.WEDNESDAY)),
    THURSDAY("Thursday", setOf(DayOfWeek.THURSDAY)),
    FRIDAY("Friday", setOf(DayOfWeek.FRIDAY)),
    SATURDAY("Saturday", setOf(DayOfWeek.SATURDAY)),
    SUNDAY("Sunday", setOf(DayOfWeek.SUNDAY)),
    DAY("day", DayOfWeek.entries.toSet()),
    WEEKDAY(
        "weekday",
        setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
        ),
    ),
    WEEKEND_DAY("weekend day", setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));

    companion object {
        fun fromDaySet(set: Set<DayOfWeek>): RelativeDayUnit =
            entries.firstOrNull { it.days == set } ?: DAY
    }
}

enum class EventAlertOption(val label: String) {
    NO_ALERT("No alert"),
    SILENT_POPUP("Alert at time of event with pop up notification (non-audible alarm)"),
    AUDIBLE_ALARM("Alert at time of event with pop up notification (auto trigger audible alarm at the same time)"),
}

data class CalendarEventEditorUiState(
    val isLoaded: Boolean = false,
    val itemId: String = "",
    val title: String = "",
    val startDate: LocalDate = LocalDate.now(),
    val startTime: LocalTime = LocalTime.of(9, 0),
    val durationPlainEnglish: String = "", // Empty by default; plain English words only
    val durationRecognizedMinutes: Long? = null,
    val endDate: LocalDate = LocalDate.now(),
    val endTime: LocalTime = LocalTime.of(10, 0),
    val zoneId: ZoneId = ZoneId.systemDefault(),
    // Recurrence
    val recurrencePreset: RecurrencePreset = RecurrencePreset.NONE,
    val customIntervalText: String = "1",
    val customUnit: CustomUnit = CustomUnit.WEEK,
    val customWeekDays: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY),
    val monthlySubMode: MonthlySubMode = MonthlySubMode.EACH_DAY_NUMBERS,
    val customMonthDays: Set<Int> = setOf(1),
    val customYearMonths: Set<Int> = setOf(1),
    val yearlyUseOrdinal: Boolean = false,
    val ordinalPosition: OrdinalPosition = OrdinalPosition.FIRST,
    val relativeDayUnit: RelativeDayUnit = RelativeDayUnit.DAY,
    val endMode: RecurrenceEndMode = RecurrenceEndMode.NEVER,
    val endUntilDate: LocalDate = LocalDate.now().plusMonths(3),
    val endOccurrencesText: String = "10",
    // Alert & Tags
    val alertOption: EventAlertOption = EventAlertOption.NO_ALERT,
    val tags: List<String> = emptyList(),
    val newTagInput: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class CalendarEventEditorViewModel @Inject constructor(
    private val collectionDao: CollectionDao,
    private val scheduleItemDao: ScheduleItemDao,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CalendarEventEditorUiState())
    val uiState: StateFlow<CalendarEventEditorUiState> = _uiState.asStateFlow()

    val allKnownTags: StateFlow<List<String>> = scheduleItemDao.observeAllTagNames()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var loadedBaseItem: ScheduleItem? = null
    private var loadedCreatedAtMs: Long = 0L

    fun loadEvent(itemId: String) {
        viewModelScope.launch {
            val details = scheduleItemDao.getById(itemId) ?: return@launch
            val domain = details.toDomain()
            loadedBaseItem = domain
            loadedCreatedAtMs = details.item.createdAtMs

            val zone = domain.zoneId
            val startZdt = (domain.startInstant ?: Instant.now()).atZone(zone)
            val endZdt = (domain.endInstant ?: startZdt.plusHours(1).toInstant()).atZone(zone)

            val alertOpt = when {
                domain.alerts.isEmpty() -> EventAlertOption.NO_ALERT
                domain.alerts.any {
                    it.deliveryMode == DeliveryMode.AUDIBLE_ALARM ||
                        it.deliveryMode == DeliveryMode.HIGH_PRIORITY_ALERT
                } -> EventAlertOption.AUDIBLE_ALARM
                else -> EventAlertOption.SILENT_POPUP
            }

            val parsedRule = domain.rrule?.let { runCatching { RecurrenceRule.parse(it) }.getOrNull() }
            val preset = when {
                parsedRule == null -> RecurrencePreset.NONE
                parsedRule == RecurrenceRule(RecurrenceFrequency.DAILY) -> RecurrencePreset.DAILY
                parsedRule == RecurrenceRule(RecurrenceFrequency.WEEKLY) -> RecurrencePreset.WEEKLY
                parsedRule == RecurrenceRule(RecurrenceFrequency.MONTHLY) -> RecurrencePreset.MONTHLY
                parsedRule == RecurrenceRule(RecurrenceFrequency.YEARLY) -> RecurrencePreset.YEARLY
                else -> RecurrencePreset.CUSTOM
            }

            val unit = when (parsedRule?.frequency) {
                RecurrenceFrequency.DAILY -> CustomUnit.DAY
                RecurrenceFrequency.WEEKLY -> CustomUnit.WEEK
                RecurrenceFrequency.MONTHLY -> CustomUnit.MONTH
                RecurrenceFrequency.YEARLY -> CustomUnit.YEAR
                null -> CustomUnit.WEEK
            }

            val endMode = when {
                parsedRule?.until != null -> RecurrenceEndMode.ON_DATE
                parsedRule?.count != null -> RecurrenceEndMode.AFTER_OCCURRENCES
                else -> RecurrenceEndMode.NEVER
            }

            val hasOrdinal = parsedRule?.bySetPos != null && parsedRule.byDay.isNotEmpty()

            _uiState.value = CalendarEventEditorUiState(
                isLoaded = true,
                itemId = domain.id,
                title = domain.title,
                startDate = startZdt.toLocalDate(),
                startTime = startZdt.toLocalTime().withSecond(0).withNano(0),
                durationPlainEnglish = "", // Empty textbox by default as requested
                durationRecognizedMinutes = null,
                endDate = endZdt.toLocalDate(),
                endTime = endZdt.toLocalTime().withSecond(0).withNano(0),
                zoneId = zone,
                recurrencePreset = preset,
                customIntervalText = (parsedRule?.interval ?: 1).toString(),
                customUnit = unit,
                customWeekDays = parsedRule?.byDay?.takeIf { it.isNotEmpty() && !hasOrdinal }
                    ?: setOf(startZdt.dayOfWeek),
                monthlySubMode = if (hasOrdinal) {
                    MonthlySubMode.ON_THE_ORDINAL
                } else {
                    MonthlySubMode.EACH_DAY_NUMBERS
                },
                customMonthDays = parsedRule?.byMonthDays?.takeIf { it.isNotEmpty() }
                    ?: setOf(startZdt.dayOfMonth),
                customYearMonths = parsedRule?.byMonths?.takeIf { it.isNotEmpty() }
                    ?: setOf(startZdt.monthValue),
                yearlyUseOrdinal = hasOrdinal && unit == CustomUnit.YEAR,
                ordinalPosition = OrdinalPosition.fromSetPos(parsedRule?.bySetPos),
                relativeDayUnit = if (hasOrdinal) {
                    RelativeDayUnit.fromDaySet(parsedRule!!.byDay)
                } else {
                    RelativeDayUnit.DAY
                },
                endMode = endMode,
                endUntilDate = parsedRule?.until?.atZone(zone)?.toLocalDate()
                    ?: startZdt.toLocalDate().plusMonths(3),
                endOccurrencesText = (parsedRule?.count ?: 10).toString(),
                alertOption = alertOpt,
                tags = domain.tags,
            )
        }
    }

    fun onTitleChanged(value: String) {
        _uiState.update { it.copy(title = value, errorMessage = null) }
    }

    fun onStartDateChanged(date: LocalDate) {
        _uiState.update { state ->
            recalculateEndFromDurationOrClamp(state.copy(startDate = date))
        }
    }

    fun onStartTimeChanged(time: LocalTime) {
        _uiState.update { state ->
            recalculateEndFromDurationOrClamp(state.copy(startTime = time))
        }
    }

    fun onDurationPlainEnglishChanged(raw: String) {
        val lettersOnly = PlainEnglishDurationParser.filterPlainEnglishInput(raw)
        val parsedDuration = PlainEnglishDurationParser.parse(lettersOnly)
        _uiState.update { state ->
            if (parsedDuration != null) {
                val startZdt = ZonedDateTime.of(state.startDate, state.startTime, state.zoneId)
                val endZdt = startZdt.plus(parsedDuration)
                state.copy(
                    durationPlainEnglish = lettersOnly,
                    durationRecognizedMinutes = parsedDuration.toMinutes(),
                    endDate = endZdt.toLocalDate(),
                    endTime = endZdt.toLocalTime().withSecond(0).withNano(0),
                )
            } else {
                state.copy(
                    durationPlainEnglish = lettersOnly,
                    durationRecognizedMinutes = null,
                )
            }
        }
    }

    fun onEndDateChanged(date: LocalDate) {
        _uiState.update { it.copy(endDate = date, errorMessage = null) }
    }

    fun onEndTimeChanged(time: LocalTime) {
        _uiState.update { it.copy(endTime = time, errorMessage = null) }
    }

    fun onZoneSelected(zone: ZoneId) {
        _uiState.update { it.copy(zoneId = zone) }
    }

    fun onRecurrencePresetSelected(preset: RecurrencePreset) {
        _uiState.update { it.copy(recurrencePreset = preset) }
    }

    fun onCustomIntervalChanged(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(3)
        _uiState.update { it.copy(customIntervalText = digits) }
    }

    fun onCustomUnitSelected(unit: CustomUnit) {
        _uiState.update { it.copy(customUnit = unit) }
    }

    fun onToggleWeekDay(day: DayOfWeek) {
        _uiState.update { state ->
            val next = if (day in state.customWeekDays) {
                if (state.customWeekDays.size > 1) state.customWeekDays - day else state.customWeekDays
            } else {
                state.customWeekDays + day
            }
            state.copy(customWeekDays = next)
        }
    }

    fun onMonthlySubModeSelected(mode: MonthlySubMode) {
        _uiState.update { it.copy(monthlySubMode = mode) }
    }

    fun onToggleMonthDay(day: Int) {
        _uiState.update { state ->
            val next = if (day in state.customMonthDays) {
                if (state.customMonthDays.size > 1) state.customMonthDays - day else state.customMonthDays
            } else {
                state.customMonthDays + day
            }
            state.copy(customMonthDays = next)
        }
    }

    fun onToggleYearMonth(monthNum: Int) {
        _uiState.update { state ->
            val next = if (monthNum in state.customYearMonths) {
                if (state.customYearMonths.size > 1) state.customYearMonths - monthNum else state.customYearMonths
            } else {
                state.customYearMonths + monthNum
            }
            state.copy(customYearMonths = next)
        }
    }

    fun onYearlyUseOrdinalChanged(enabled: Boolean) {
        _uiState.update { it.copy(yearlyUseOrdinal = enabled) }
    }

    fun onOrdinalPositionSelected(ordinal: OrdinalPosition) {
        _uiState.update { it.copy(ordinalPosition = ordinal) }
    }

    fun onRelativeDayUnitSelected(unit: RelativeDayUnit) {
        _uiState.update { it.copy(relativeDayUnit = unit) }
    }

    fun onEndModeSelected(mode: RecurrenceEndMode) {
        _uiState.update { it.copy(endMode = mode) }
    }

    fun onEndUntilDateSelected(date: LocalDate) {
        _uiState.update { it.copy(endUntilDate = date, endMode = RecurrenceEndMode.ON_DATE) }
    }

    fun onEndOccurrencesChanged(raw: String) {
        val digits = raw.filter { it.isDigit() }.take(4)
        _uiState.update { it.copy(endOccurrencesText = digits, endMode = RecurrenceEndMode.AFTER_OCCURRENCES) }
    }

    fun onAlertOptionSelected(option: EventAlertOption) {
        _uiState.update { it.copy(alertOption = option) }
    }

    fun onNewTagInputChanged(raw: String) {
        _uiState.update { it.copy(newTagInput = raw) }
    }

    fun onAddTagFromInput() {
        val clean = _uiState.value.newTagInput.trim().removePrefix("#").lowercase()
        if (clean.isBlank()) return
        _uiState.update { state ->
            state.copy(
                tags = (state.tags + clean).distinct(),
                newTagInput = "",
            )
        }
    }

    fun onToggleTag(tag: String) {
        val clean = tag.trim().removePrefix("#").lowercase()
        _uiState.update { state ->
            val next = if (clean in state.tags) state.tags - clean else state.tags + clean
            state.copy(tags = next)
        }
    }

    fun onSave(onCompleted: () -> Unit) {
        val state = _uiState.value
        val base = loadedBaseItem ?: return
        val cleanTitle = state.title.trim()
        if (cleanTitle.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Title must not be empty") }
            return
        }

        val startInstant = ZonedDateTime.of(state.startDate, state.startTime, state.zoneId).toInstant()
        val endInstant = ZonedDateTime.of(state.endDate, state.endTime, state.zoneId).toInstant()
        if (endInstant.isBefore(startInstant)) {
            _uiState.update { it.copy(errorMessage = "End date/time must not precede start date/time") }
            return
        }

        val rruleString = buildRRuleString(state)
        val alerts = when (state.alertOption) {
            EventAlertOption.NO_ALERT -> emptyList()
            EventAlertOption.SILENT_POPUP -> listOf(
                AlertRule(
                    id = "${base.id}-alert-0",
                    offsetMinutes = 0,
                    deliveryMode = DeliveryMode.SILENT_POPUP,
                )
            )
            EventAlertOption.AUDIBLE_ALARM -> listOf(
                AlertRule(
                    id = "${base.id}-alert-0",
                    offsetMinutes = 0,
                    deliveryMode = DeliveryMode.AUDIBLE_ALARM,
                )
            )
        }

        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                collectionDao.insertDefaultsIfAbsent(
                    listOf(
                        CollectionEntity("inbox", "Inbox", "primary", "inbox", 0),
                        CollectionEntity("personal", "Personal", "secondary", "calendar", 1),
                    )
                )
                val updatedDomain = base.copy(
                    title = cleanTitle,
                    startInstant = startInstant,
                    endInstant = endInstant,
                    zoneId = state.zoneId,
                    isAllDay = false,
                    rrule = rruleString,
                    tags = state.tags,
                    alerts = alerts,
                )
                val nowMs = Instant.now().toEpochMilli()
                val createdMs = if (loadedCreatedAtMs > 0L) loadedCreatedAtMs else nowMs

                scheduleItemDao.upsertItemWithDetails(
                    item = updatedDomain.toEntity(createdAtMs = createdMs, updatedAtMs = nowMs),
                    subtasks = updatedDomain.toSubtaskEntities(),
                    alerts = updatedDomain.toAlertEntities(),
                    tags = updatedDomain.tags,
                )
                vaultSyncEngine.pushItemToMarkdownAsync(updatedDomain.id)
                RecurrenceHorizonWorker.enqueueImmediate(appContext)
                onCompleted()
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun onDelete(onCompleted: () -> Unit) {
        val itemId = _uiState.value.itemId
        if (itemId.isBlank() || _uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                vaultSyncEngine.deleteItemEverywhere(itemId)
                onCompleted()
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun recalculateEndFromDurationOrClamp(
        state: CalendarEventEditorUiState,
    ): CalendarEventEditorUiState {
        val parsed = PlainEnglishDurationParser.parse(state.durationPlainEnglish)
        val startZdt = ZonedDateTime.of(state.startDate, state.startTime, state.zoneId)
        return if (parsed != null) {
            val endZdt = startZdt.plus(parsed)
            state.copy(
                durationRecognizedMinutes = parsed.toMinutes(),
                endDate = endZdt.toLocalDate(),
                endTime = endZdt.toLocalTime().withSecond(0).withNano(0),
            )
        } else {
            val currentEnd = ZonedDateTime.of(state.endDate, state.endTime, state.zoneId)
            if (currentEnd.isBefore(startZdt)) {
                val bumped = startZdt.plus(Duration.ofHours(1))
                state.copy(
                    endDate = bumped.toLocalDate(),
                    endTime = bumped.toLocalTime().withSecond(0).withNano(0),
                )
            } else {
                state
            }
        }
    }

    private fun buildRRuleString(state: CalendarEventEditorUiState): String? {
        return when (state.recurrencePreset) {
            RecurrencePreset.NONE -> null
            RecurrencePreset.DAILY -> "FREQ=DAILY"
            RecurrencePreset.WEEKLY -> "FREQ=WEEKLY"
            RecurrencePreset.MONTHLY -> "FREQ=MONTHLY"
            RecurrencePreset.YEARLY -> "FREQ=YEARLY"
            RecurrencePreset.CUSTOM -> {
                val interval = state.customIntervalText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val count = if (state.endMode == RecurrenceEndMode.AFTER_OCCURRENCES) {
                    state.endOccurrencesText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                } else {
                    null
                }
                val until = if (state.endMode == RecurrenceEndMode.ON_DATE) {
                    ZonedDateTime.of(state.endUntilDate, LocalTime.of(23, 59, 59), state.zoneId).toInstant()
                } else {
                    null
                }

                val rule = when (state.customUnit) {
                    CustomUnit.DAY -> RecurrenceRule(
                        frequency = RecurrenceFrequency.DAILY,
                        interval = interval,
                        count = count,
                        until = until,
                    )
                    CustomUnit.WEEK -> RecurrenceRule(
                        frequency = RecurrenceFrequency.WEEKLY,
                        interval = interval,
                        count = count,
                        until = until,
                        byDay = state.customWeekDays,
                    )
                    CustomUnit.MONTH -> {
                        if (state.monthlySubMode == MonthlySubMode.EACH_DAY_NUMBERS) {
                            RecurrenceRule(
                                frequency = RecurrenceFrequency.MONTHLY,
                                interval = interval,
                                count = count,
                                until = until,
                                byMonthDays = state.customMonthDays,
                            )
                        } else {
                            RecurrenceRule(
                                frequency = RecurrenceFrequency.MONTHLY,
                                interval = interval,
                                count = count,
                                until = until,
                                byDay = state.relativeDayUnit.days,
                                bySetPos = state.ordinalPosition.setPos,
                            )
                        }
                    }
                    CustomUnit.YEAR -> {
                        if (state.yearlyUseOrdinal) {
                            RecurrenceRule(
                                frequency = RecurrenceFrequency.YEARLY,
                                interval = interval,
                                count = count,
                                until = until,
                                byMonths = state.customYearMonths,
                                byDay = state.relativeDayUnit.days,
                                bySetPos = state.ordinalPosition.setPos,
                            )
                        } else {
                            RecurrenceRule(
                                frequency = RecurrenceFrequency.YEARLY,
                                interval = interval,
                                count = count,
                                until = until,
                                byMonths = state.customYearMonths,
                            )
                        }
                    }
                }
                rule.toRRuleString()
            }
        }
    }
}
