@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package ua.kv.planner.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import ua.kv.planner.PlannerApp
import ua.kv.planner.R
import ua.kv.planner.data.Execution
import ua.kv.planner.data.Horizon
import ua.kv.planner.data.Task
import ua.kv.planner.data.TaskStatus
import ua.kv.planner.ui.Routes
import ua.kv.planner.ui.TaskActions
import ua.kv.planner.ui.components.ProgressBadge
import ua.kv.planner.ui.components.rememberExpanded
import ua.kv.planner.ui.components.taskTree
import ua.kv.planner.ui.currentLocale
import ua.kv.planner.ui.durationText
import ua.kv.planner.ui.executionLabel
import ua.kv.planner.ui.fmt
import ua.kv.planner.ui.horizonLabel
import ua.kv.planner.ui.priorityLabel
import ua.kv.planner.ui.recurrenceText
import ua.kv.planner.ui.reminderText
import ua.kv.planner.ui.statusLabel

@Composable
fun TaskDetailScreen(taskId: String, nav: NavController) {
    val data by PlannerApp.repo.data.collectAsState()
    val task = data.task(taskId)
    var confirmDelete by remember { mutableStateOf(false) }
    var quickTitle by rememberSaveable { mutableStateOf("") }
    val expanded = rememberExpanded()
    val locale = currentLocale()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (task?.horizon != Horizon.NONE && task != null) R.string.goal else R.string.task)) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (task != null) {
                        IconButton(onClick = { nav.navigate(Routes.edit(id = task.id)) }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.edit))
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (task == null) {
            Text(stringResource(R.string.task_not_found), Modifier.padding(padding).padding(24.dp))
            return@Scaffold
        }
        val children = data.children(task.id)
        val (done, total) = data.progress(task.id)

        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 48.dp)) {
            // Шлях до кореня
            val path = data.ancestors(task.id)
            if (path.isNotEmpty()) {
                item {
                    FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        path.forEach { p ->
                            Text(
                                p.title + "  ›  ",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { nav.navigate(Routes.task(p.id)) },
                            )
                        }
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = task.isDone, onCheckedChange = { TaskActions.toggle(task.id, it) })
                    Text(
                        task.title,
                        style = MaterialTheme.typography.headlineSmall,
                        textDecoration = if (task.isClosed) TextDecoration.LineThrough else null,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskStatus.entries.forEach { s ->
                        FilterChip(
                            selected = task.status == s,
                            onClick = {
                                if (s == TaskStatus.DONE) TaskActions.complete(task.id)
                                else PlannerApp.repo.setStatus(task.id, s)
                            },
                            label = { Text(statusLabel(s)) },
                        )
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    task.localDate?.let { d ->
                        val time = task.time?.let { ", $it" } ?: ""
                        InfoRow("📅", stringResource(R.string.field_date), d.fmt("EEEE, d MMMM yyyy", locale) + time)
                    }
                    task.durationMinutes?.let { InfoRow("⏱️", stringResource(R.string.field_duration), durationText(it)) }
                    InfoRow("⚡", stringResource(R.string.field_priority), priorityLabel(task.priority))
                    if (task.recurrence.isRepeating) {
                        val extra = if (task.completionCount > 0) " · " + stringResource(R.string.completed_times, task.completionCount) else ""
                        InfoRow("🔁", stringResource(R.string.field_repeat), recurrenceText(task.recurrence) + extra)
                    }
                    val exec = executionLabel(task.execution) +
                        if (task.execution != Execution.SELF && task.people.isNotBlank()) ": ${task.people}" else ""
                    InfoRow("👤", stringResource(R.string.field_execution), exec)
                    if (task.sphereIds.isNotEmpty()) {
                        InfoRow(
                            "🧩", stringResource(R.string.field_spheres),
                            task.sphereIds.mapNotNull { data.sphere(it) }.joinToString(", ") { "${it.emoji} ${it.name}" },
                        )
                    }
                    if (task.horizon != Horizon.NONE) {
                        val period = if (task.horizon == Horizon.QUARTER) "Q${task.goalQuarter} ${task.goalYear}" else "${task.goalYear}"
                        InfoRow("🎯", stringResource(R.string.field_goal), horizonLabel(task.horizon) + " · " + period)
                    }
                    if (task.reminders.isNotEmpty()) {
                        InfoRow("🔔", stringResource(R.string.field_reminders), task.reminders.map { reminderText(it) }.joinToString("\n"))
                    }
                    if (task.notes.isNotBlank()) InfoRow("📝", stringResource(R.string.field_notes), task.notes)
                    if (task.risks.isNotBlank()) InfoRow("⚠️", stringResource(R.string.field_risks), task.risks)
                    if (task.resources.isNotBlank()) InfoRow("🧰", stringResource(R.string.field_resources), task.resources)
                }
            }
            item { HorizontalDivider() }
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.subtasks),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (total > 0) ProgressBadge(done, total)
                    }
                    if (total > 0) {
                        LinearProgressIndicator(
                            progress = { done.toFloat() / total },
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        )
                    }
                }
            }
            taskTree("c", children, data, expanded, { nav.navigate(Routes.task(it.id)) })
            item {
                val add = {
                    val title = quickTitle.trim()
                    if (title.isNotEmpty()) {
                        PlannerApp.repo.upsertTask(
                            Task(
                                parentId = task.id,
                                title = title,
                                sphereIds = task.sphereIds,
                                priority = task.priority,
                            )
                        )
                        quickTitle = ""
                    }
                }
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = quickTitle,
                        onValueChange = { quickTitle = it },
                        placeholder = { Text(stringResource(R.string.quick_subtask)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { add() }),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = add) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_subtask)) }
                }
                TextButton(
                    onClick = { nav.navigate(Routes.edit(parent = task.id)) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) { Text(stringResource(R.string.add_subtask_detailed)) }
            }
        }
    }

    if (confirmDelete && task != null) {
        val count = data.descendantIds(task.id).size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = {
                Text(
                    if (count > 0) stringResource(R.string.delete_text_with_children, task.title, count)
                    else stringResource(R.string.delete_text, task.title)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    nav.popBackStack()
                    PlannerApp.repo.deleteTask(task.id)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun InfoRow(icon: String, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(icon, modifier = Modifier.width(28.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Normal)
        }
    }
}
