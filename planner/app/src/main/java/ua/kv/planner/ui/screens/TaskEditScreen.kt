@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package ua.kv.planner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import ua.kv.planner.PlannerApp
import ua.kv.planner.R
import ua.kv.planner.data.Execution
import ua.kv.planner.data.Frequency
import ua.kv.planner.data.Horizon
import ua.kv.planner.data.PlannerRepository
import ua.kv.planner.data.Priority
import ua.kv.planner.data.Recurrence
import ua.kv.planner.data.Reminder
import ua.kv.planner.data.ReminderType
import ua.kv.planner.data.Task
import ua.kv.planner.data.TaskStatus
import ua.kv.planner.data.parseDate
import ua.kv.planner.ui.Routes
import ua.kv.planner.ui.components.DatePickDialog
import ua.kv.planner.ui.components.TimePickDialog
import ua.kv.planner.ui.currentLocale
import ua.kv.planner.ui.dayShort
import ua.kv.planner.ui.durationText
import ua.kv.planner.ui.executionLabel
import ua.kv.planner.ui.fmt
import ua.kv.planner.ui.frequencyLabel
import ua.kv.planner.ui.horizonLabel
import ua.kv.planner.ui.priorityLabel
import ua.kv.planner.ui.reminderText
import ua.kv.planner.ui.statusLabel
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private val TaskSaver = Saver<Task, String>(
    save = { PlannerRepository.json.encodeToString(Task.serializer(), it) },
    restore = { PlannerRepository.json.decodeFromString(Task.serializer(), it) },
)

@Composable
fun TaskEditScreen(
    nav: NavController,
    taskId: String?,
    parentId: String?,
    date: String?,
    sphereId: String?,
    horizon: Horizon?,
    year: Int?,
    quarter: Int?,
) {
    val data by PlannerApp.repo.data.collectAsState()
    val isNew = taskId == null || data.task(taskId) == null
    var draft by rememberSaveable(stateSaver = TaskSaver) {
        val snapshot = PlannerApp.repo.current
        val existing = snapshot.task(taskId)
        val parent = snapshot.task(parentId)
        mutableStateOf(
            existing ?: Task(
                parentId = parentId,
                date = date,
                sphereIds = when {
                    parent != null -> parent.sphereIds
                    sphereId != null && snapshot.sphere(sphereId) != null -> listOf(sphereId)
                    else -> emptyList()
                },
                priority = parent?.priority ?: Priority.MEDIUM,
                horizon = horizon ?: Horizon.NONE,
                goalYear = year,
                goalQuarter = quarter,
            )
        )
    }
    var titleError by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    val locale = currentLocale()
    val parentTask = data.task(draft.parentId)

    fun save() {
        if (draft.title.isBlank()) {
            titleError = true
            return
        }
        PlannerApp.repo.upsertTask(draft.copy(title = draft.title.trim()))
        nav.popBackStack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (isNew) R.string.new_task else R.string.edit_task)) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { save() }) {
                        Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.save))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            if (parentTask != null) {
                Text(
                    stringResource(R.string.subtask_of, parentTask.title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            OutlinedTextField(
                value = draft.title,
                onValueChange = { draft = draft.copy(title = it); titleError = false },
                label = { Text(stringResource(R.string.field_title)) },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text(stringResource(R.string.title_required)) }
                } else null,
                modifier = Modifier.fillMaxWidth(),
            )

            // ── Сфери
            Section(stringResource(R.string.field_spheres))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                data.spheres.sortedBy { it.order }.forEach { s ->
                    val sel = s.id in draft.sphereIds
                    FilterChip(
                        selected = sel,
                        onClick = {
                            draft = draft.copy(sphereIds = if (sel) draft.sphereIds - s.id else draft.sphereIds + s.id)
                        },
                        label = { Text("${s.emoji} ${s.name}") },
                    )
                }
                AssistChip(onClick = { nav.navigate(Routes.SPHERES) }, label = { Text(stringResource(R.string.manage_spheres)) })
            }

            // ── Дата і час
            Section(stringResource(R.string.field_date))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { dialog = "date" }) {
                    Text(draft.localDate?.fmt("EEE, d MMM yyyy", locale) ?: stringResource(R.string.no_date))
                }
                if (draft.date != null) {
                    IconButton(onClick = {
                        draft = draft.copy(date = null, time = null, recurrence = Recurrence())
                    }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear)) }
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { dialog = "time" }, enabled = draft.date != null) {
                    Text(draft.time ?: stringResource(R.string.no_time))
                }
                if (draft.time != null) {
                    IconButton(onClick = { draft = draft.copy(time = null) }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear))
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val today = LocalDate.now()
                AssistChip(onClick = { draft = draft.copy(date = today.toString()) }, label = { Text(stringResource(R.string.today)) })
                AssistChip(onClick = { draft = draft.copy(date = today.plusDays(1).toString()) }, label = { Text(stringResource(R.string.tomorrow)) })
                AssistChip(onClick = { draft = draft.copy(date = today.plusWeeks(1).toString()) }, label = { Text(stringResource(R.string.in_a_week)) })
            }

            // ── Тривалість
            Section(stringResource(R.string.field_duration))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15, 30, 45, 60, 90, 120, 180, 240).forEach { m ->
                    FilterChip(
                        selected = draft.durationMinutes == m,
                        onClick = { draft = draft.copy(durationMinutes = if (draft.durationMinutes == m) null else m) },
                        label = { Text(durationText(m)) },
                    )
                }
            }
            OutlinedTextField(
                value = draft.durationMinutes?.toString() ?: "",
                onValueChange = { v -> draft = draft.copy(durationMinutes = v.filter { it.isDigit() }.take(5).toIntOrNull()) },
                label = { Text(stringResource(R.string.duration_minutes)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // ── Пріоритет
            Section(stringResource(R.string.field_priority))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Priority.entries.forEach { p ->
                    FilterChip(selected = draft.priority == p, onClick = { draft = draft.copy(priority = p) }, label = { Text(priorityLabel(p)) })
                }
            }

            // ── Статус
            Section(stringResource(R.string.field_status))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TaskStatus.entries.forEach { s ->
                    FilterChip(
                        selected = draft.status == s,
                        onClick = {
                            draft = draft.copy(
                                status = s,
                                completedAt = if (s == TaskStatus.DONE) System.currentTimeMillis() else null,
                            )
                        },
                        label = { Text(statusLabel(s)) },
                    )
                }
            }

            // ── Повторення
            Section(stringResource(R.string.field_repeat))
            RecurrenceEditor(
                value = draft.recurrence,
                onChange = { r ->
                    draft = draft.copy(
                        recurrence = r,
                        date = if (r.isRepeating && draft.date == null) LocalDate.now().toString() else draft.date,
                    )
                },
                startDate = draft.localDate,
                onPickUntil = { dialog = "until" },
            )

            // ── Виконання
            Section(stringResource(R.string.field_execution))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Execution.entries.forEach { e ->
                    FilterChip(selected = draft.execution == e, onClick = { draft = draft.copy(execution = e) }, label = { Text(executionLabel(e)) })
                }
            }
            if (draft.execution != Execution.SELF) {
                OutlinedTextField(
                    value = draft.people,
                    onValueChange = { draft = draft.copy(people = it) },
                    label = { Text(stringResource(R.string.field_people)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // ── Нагадування
            Section(stringResource(R.string.field_reminders))
            draft.reminders.forEach { rem ->
                InputChip(
                    selected = false,
                    onClick = {},
                    label = { Text(reminderText(rem)) },
                    trailingIcon = {
                        IconButton(onClick = { draft = draft.copy(reminders = draft.reminders - rem) }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.delete))
                        }
                    },
                )
            }
            if (draft.date == null) {
                Text(
                    stringResource(R.string.reminders_need_date),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val presets = listOf(0, 15, 60, 24 * 60)
                presets.forEach { m ->
                    val exists = draft.reminders.any { it.type == ReminderType.BEFORE_START && it.minutesBefore == m }
                    AssistChip(
                        enabled = draft.date != null && !exists,
                        onClick = { draft = draft.copy(reminders = draft.reminders + Reminder(minutesBefore = m)) },
                        label = { Text(reminderText(Reminder(minutesBefore = m))) },
                    )
                }
                AssistChip(
                    enabled = draft.date != null,
                    onClick = { dialog = "customBefore" },
                    label = { Text(stringResource(R.string.rem_custom_before)) },
                )
                AssistChip(onClick = { dialog = "absolute" }, label = { Text(stringResource(R.string.rem_custom_time)) })
            }

            // ── Ризики, ресурси, нотатки
            Section(stringResource(R.string.field_details))
            OutlinedTextField(
                value = draft.risks,
                onValueChange = { draft = draft.copy(risks = it) },
                label = { Text(stringResource(R.string.field_risks)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.resources,
                onValueChange = { draft = draft.copy(resources = it) },
                label = { Text(stringResource(R.string.field_resources)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            OutlinedTextField(
                value = draft.notes,
                onValueChange = { draft = draft.copy(notes = it) },
                label = { Text(stringResource(R.string.field_notes)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )

            // ── Ціль
            Section(stringResource(R.string.field_goal))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Horizon.entries.forEach { h ->
                    FilterChip(
                        selected = draft.horizon == h,
                        onClick = {
                            val now = LocalDate.now()
                            draft = draft.copy(
                                horizon = h,
                                goalYear = if (h == Horizon.NONE) null else draft.goalYear ?: now.year,
                                goalQuarter = if (h == Horizon.QUARTER) draft.goalQuarter ?: ((now.monthValue - 1) / 3 + 1) else null,
                            )
                        },
                        label = { Text(horizonLabel(h)) },
                    )
                }
            }
            if (draft.horizon != Horizon.NONE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val y = draft.goalYear ?: LocalDate.now().year
                    TextButton(onClick = { draft = draft.copy(goalYear = y - 1) }) { Text("−") }
                    Text(y.toString(), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { draft = draft.copy(goalYear = y + 1) }) { Text("+") }
                    if (draft.horizon == Horizon.QUARTER) {
                        Spacer(Modifier.width(8.dp))
                        (1..4).forEach { q ->
                            FilterChip(
                                selected = draft.goalQuarter == q,
                                onClick = { draft = draft.copy(goalQuarter = q) },
                                label = { Text("Q$q") },
                                modifier = Modifier.padding(end = 4.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Button(onClick = { save() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save)) }
            Spacer(Modifier.height(48.dp))
        }
    }

    when (dialog) {
        "date" -> DatePickDialog(draft.localDate, onDismiss = { dialog = null }) { draft = draft.copy(date = it.toString()) }
        "time" -> TimePickDialog(draft.localTime, onDismiss = { dialog = null }) { draft = draft.copy(time = "%02d:%02d".format(it.hour, it.minute)) }
        "until" -> DatePickDialog(parseDate(draft.recurrence.until) ?: draft.localDate, onDismiss = { dialog = null }) {
            draft = draft.copy(recurrence = draft.recurrence.copy(until = it.toString()))
        }
        "customBefore" -> CustomBeforeDialog(onDismiss = { dialog = null }) { minutes ->
            draft = draft.copy(reminders = draft.reminders + Reminder(minutesBefore = minutes))
        }
        "absolute" -> AbsoluteReminderDialog(initialDate = draft.localDate, onDismiss = { dialog = null }) { rem ->
            draft = draft.copy(reminders = draft.reminders + rem)
        }
    }
}

@Composable
private fun Section(title: String) {
    HorizontalDivider(Modifier.padding(top = 16.dp, bottom = 8.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun RecurrenceEditor(
    value: Recurrence,
    onChange: (Recurrence) -> Unit,
    startDate: LocalDate?,
    onPickUntil: () -> Unit,
) {
    val locale = currentLocale()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Frequency.entries.forEach { f ->
            FilterChip(
                selected = value.frequency == f,
                onClick = {
                    onChange(
                        value.copy(
                            frequency = f,
                            daysOfWeek = if (f == Frequency.WEEKLY && value.daysOfWeek.isEmpty())
                                listOf((startDate ?: LocalDate.now()).dayOfWeek.value) else value.daysOfWeek,
                        )
                    )
                },
                label = { Text(frequencyLabel(f)) },
            )
        }
    }
    if (!value.isRepeating) return

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.repeat_every))
        TextButton(onClick = { onChange(value.copy(interval = (value.interval - 1).coerceAtLeast(1))) }) { Text("−") }
        Text(value.interval.toString(), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { onChange(value.copy(interval = (value.interval + 1).coerceAtMost(99))) }) { Text("+") }
        Text(
            stringResource(
                when (value.frequency) {
                    Frequency.DAILY -> R.string.unit_days
                    Frequency.WEEKLY -> R.string.unit_weeks
                    Frequency.MONTHLY -> R.string.unit_months
                    else -> R.string.unit_years
                }
            )
        )
    }
    if (value.frequency == Frequency.WEEKLY) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..7).forEach { d ->
                val sel = d in value.daysOfWeek
                FilterChip(
                    selected = sel,
                    onClick = {
                        val days = if (sel) value.daysOfWeek - d else value.daysOfWeek + d
                        if (days.isNotEmpty()) onChange(value.copy(daysOfWeek = days.sorted()))
                    },
                    label = { Text(dayShort(d, locale)) },
                )
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onPickUntil) {
            Text(
                parseDate(value.until)?.let { stringResource(R.string.until_date, it.fmt("d MMM yyyy", locale)) }
                    ?: stringResource(R.string.repeat_forever)
            )
        }
        if (value.until != null) {
            IconButton(onClick = { onChange(value.copy(until = null)) }) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear))
            }
        }
    }
}

@Composable
private fun CustomBeforeDialog(onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var amount by remember { mutableStateOf("30") }
    var unit by remember { mutableIntStateOf(0) } // 0 хв, 1 год, 2 дні
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rem_custom_before)) },
        text = {
            Column {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { v -> amount = v.filter { it.isDigit() }.take(4) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(R.string.unit_minutes, R.string.unit_hours, R.string.unit_days).forEachIndexed { i, res ->
                        FilterChip(selected = unit == i, onClick = { unit = i }, label = { Text(stringResource(res)) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = amount.toIntOrNull() ?: 0
                onConfirm(n * when (unit) { 0 -> 1; 1 -> 60; else -> 24 * 60 })
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun AbsoluteReminderDialog(initialDate: LocalDate?, onDismiss: () -> Unit, onConfirm: (Reminder) -> Unit) {
    var date by remember { mutableStateOf(initialDate ?: LocalDate.now()) }
    var time by remember { mutableStateOf(LocalTime.of(9, 0)) }
    var freq by remember { mutableStateOf(Frequency.NONE) }
    var picker by remember { mutableStateOf<String?>(null) }
    val locale = currentLocale()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rem_custom_time)) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picker = "d" }) { Text(date.fmt("d MMM yyyy", locale)) }
                    OutlinedButton(onClick = { picker = "t" }) { Text("%02d:%02d".format(time.hour, time.minute)) }
                }
                Text(stringResource(R.string.field_repeat), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Frequency.entries.forEach { f ->
                        FilterChip(selected = freq == f, onClick = { freq = f }, label = { Text(frequencyLabel(f)) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(
                    Reminder(
                        type = ReminderType.AT_DATE_TIME,
                        dateTime = LocalDateTime.of(date, time).toString(),
                        repeat = Recurrence(frequency = freq),
                    )
                )
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    when (picker) {
        "d" -> DatePickDialog(date, onDismiss = { picker = null }) { date = it }
        "t" -> TimePickDialog(time, onDismiss = { picker = null }) { time = it }
    }
}
