@file:OptIn(ExperimentalMaterial3Api::class)

package ua.kv.planner.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ua.kv.planner.PlannerApp
import ua.kv.planner.R
import ua.kv.planner.data.Horizon
import ua.kv.planner.data.PlannerData
import ua.kv.planner.data.Task
import ua.kv.planner.data.sortedForList
import ua.kv.planner.ui.components.EmptyState
import ua.kv.planner.ui.components.SectionHeader
import ua.kv.planner.ui.components.rememberExpanded
import ua.kv.planner.ui.components.taskTree

/** Частка виконаних листків у всьому дереві цілі (0..1). */
fun treeCompletion(data: PlannerData, id: String): Float {
    val desc = data.descendantIds(id).mapNotNull { data.task(it) }.filter { it.status != ua.kv.planner.data.TaskStatus.CANCELLED }
    val leaves = desc.filter { d -> desc.none { it.parentId == d.id } }
    if (leaves.isEmpty()) return if (data.task(id)?.isDone == true) 1f else 0f
    return leaves.count { it.isDone }.toFloat() / leaves.size
}

@Composable
fun GoalsScreen(
    modifier: Modifier,
    year: Int,
    period: Int,
    onYear: (Int) -> Unit,
    onPeriod: (Int) -> Unit,
    onOpen: (String) -> Unit,
) {
    val data by PlannerApp.repo.data.collectAsState()
    val expanded = rememberExpanded()

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onYear(year - 1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null) }
            Text(
                year.toString(),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onYear(year + 1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            val labels = listOf(stringResource(R.string.horizon_year), "Q1", "Q2", "Q3", "Q4")
            labels.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = period == i,
                    onClick = { onPeriod(i) },
                    shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                    icon = {},
                ) { Text(label, maxLines = 1) }
            }
        }

        val goals: List<Task> = data.tasks.filter {
            it.goalYear == year && (
                if (period == 0) it.horizon == Horizon.YEAR
                else it.horizon == Horizon.QUARTER && it.goalQuarter == period
                )
        }.sortedForList()
        val yearGoals = if (period != 0) data.tasks.filter { it.goalYear == year && it.horizon == Horizon.YEAR } else emptyList()

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (goals.isEmpty()) item { EmptyState(stringResource(R.string.empty_goals)) }
            goals.forEach { g ->
                item(key = "p${g.id}") {
                    val pct = treeCompletion(data, g.id)
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                        LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth())
                        Text(
                            stringResource(R.string.goal_progress, (pct * 100).toInt()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                taskTree("g${g.id}", listOf(g), data, expanded, { onOpen(it.id) })
            }
            if (yearGoals.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.year_goals_context, year)) }
                taskTree("y", yearGoals.sortedForList(), data, expanded, { onOpen(it.id) })
            }
        }
    }
}
