package ua.kv.planner.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ua.kv.planner.data.Execution
import ua.kv.planner.data.PlannerData
import ua.kv.planner.data.Priority
import ua.kv.planner.data.Task
import ua.kv.planner.data.TaskStatus
import ua.kv.planner.ui.TaskActions
import ua.kv.planner.ui.durationText
import ua.kv.planner.ui.priorityColor
import ua.kv.planner.ui.statusLabel

/** Стан розгорнутих гілок дерева (id → розгорнуто). */
@Composable
fun rememberExpanded(): SnapshotStateMap<String, Boolean> =
    rememberSaveable(saver = expandedSaver) { mutableStateMapOf<String, Boolean>() }

private val expandedSaver = androidx.compose.runtime.saveable.Saver<SnapshotStateMap<String, Boolean>, List<String>>(
    save = { m -> m.filterValues { it }.keys.toList() },
    restore = { list -> mutableStateMapOf<String, Boolean>().apply { list.forEach { put(it, true) } } },
)

data class TreeNode(val task: Task, val depth: Int)

/** Розгортає дерево в плоский список з урахуванням розгорнутих гілок. */
fun flattenTree(
    roots: List<Task>,
    data: PlannerData,
    expanded: Map<String, Boolean>,
    showClosed: Boolean = true,
    startDepth: Int = 0,
): List<TreeNode> {
    val out = mutableListOf<TreeNode>()
    fun walk(t: Task, depth: Int, seen: Set<String>) {
        if (t.id in seen) return
        out += TreeNode(t, depth)
        if (expanded[t.id] == true) {
            data.children(t.id).filter { showClosed || !it.isClosed }.forEach { walk(it, depth + 1, seen + t.id) }
        }
    }
    roots.forEach { walk(it, startDepth, emptySet()) }
    return out
}

fun LazyListScope.taskTree(
    keyPrefix: String,
    roots: List<Task>,
    data: PlannerData,
    expanded: SnapshotStateMap<String, Boolean>,
    onOpen: (Task) -> Unit,
    showClosed: Boolean = true,
    showPath: Boolean = false,
    showDate: Boolean = false,
) {
    val nodes = flattenTree(roots, data, expanded, showClosed)
    nodes.forEachIndexed { index, node ->
        item(key = "$keyPrefix|$index|${node.task.id}") {
            TaskRow(
                task = node.task,
                data = data,
                depth = node.depth,
                expanded = expanded[node.task.id] == true,
                onToggleExpand = { expanded[node.task.id] = !(expanded[node.task.id] ?: false) },
                onOpen = { onOpen(node.task) },
                showPath = showPath && node.depth == 0,
                showDate = showDate,
            )
        }
    }
}

@Composable
fun TaskRow(
    task: Task,
    data: PlannerData,
    depth: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpen: () -> Unit,
    showPath: Boolean = false,
    showDate: Boolean = false,
) {
    val (done, total) = data.progress(task.id)
    val closed = task.isClosed
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = (8 + depth * 20).dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            if (total > 0) {
                IconButton(onClick = onToggleExpand, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                    )
                }
            }
        }
        Checkbox(
            checked = task.isDone,
            onCheckedChange = { TaskActions.toggle(task.id, it) },
        )
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            if (showPath) {
                val path = data.ancestors(task.id)
                if (path.isNotEmpty()) {
                    Text(
                        path.joinToString(" › ") { it.title },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                task.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (depth == 0) FontWeight.Medium else FontWeight.Normal,
                textDecoration = if (closed) TextDecoration.LineThrough else null,
                color = if (closed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TaskMetaLine(task, data, done, total, showDate)
        }
        if (task.priority >= Priority.HIGH && !closed) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(priorityColor(task.priority)))
        }
    }
}

@Composable
private fun TaskMetaLine(task: Task, data: PlannerData, done: Int, total: Int, showDate: Boolean) {
    val parts = mutableListOf<String>()
    if (showDate) task.date?.let { parts += it }
    task.time?.let { parts += it }
    task.durationMinutes?.let { parts += durationText(it) }
    if (task.recurrence.isRepeating) parts += "🔁"
    if (task.reminders.isNotEmpty()) parts += "🔔"
    if (task.execution != Execution.SELF) parts += "👥"
    if (task.status == TaskStatus.IN_PROGRESS || task.status == TaskStatus.WAITING) parts += statusLabel(task.status)
    val emojis = task.sphereIds.mapNotNull { data.sphere(it)?.emoji }.joinToString("")
    if (parts.isEmpty() && total == 0 && emojis.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (total > 0) ProgressBadge(done, total)
        if (parts.isNotEmpty()) {
            Text(
                parts.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (emojis.isNotEmpty()) Text(emojis, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun ProgressBadge(done: Int, total: Int) {
    val complete = total > 0 && done == total
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (complete) Color(0xFF43A047) else MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            "$done/$total",
            style = MaterialTheme.typography.labelSmall,
            color = if (complete) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🗂️", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ColorDot(color: Color, size: Int = 12) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color))
}
