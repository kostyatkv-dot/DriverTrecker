package ua.kv.planner.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ua.kv.planner.PlannerApp
import ua.kv.planner.R
import ua.kv.planner.data.Horizon
import ua.kv.planner.data.sortedForList
import ua.kv.planner.ui.agenda
import ua.kv.planner.ui.components.EmptyState
import ua.kv.planner.ui.components.SectionHeader
import ua.kv.planner.ui.components.rememberExpanded
import ua.kv.planner.ui.components.taskTree
import ua.kv.planner.ui.currentLocale
import ua.kv.planner.ui.fmt
import ua.kv.planner.ui.overdue
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@Composable
fun ListsScreen(modifier: Modifier, onOpen: (String) -> Unit) {
    val data by PlannerApp.repo.data.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    val expanded = rememberExpanded()
    val locale = currentLocale()
    val today = LocalDate.now()

    val tabs = listOf(R.string.list_today, R.string.list_week, R.string.list_month, R.string.list_all)

    Column(modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            tabs.forEachIndexed { i, res ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(res)) })
            }
        }
        Row(Modifier.padding(horizontal = 12.dp)) {
            FilterChip(
                selected = showDone,
                onClick = { showDone = !showDone },
                label = { Text(stringResource(R.string.show_done)) },
            )
        }

        val (from, to) = when (tab) {
            0 -> today to today
            1 -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { it to it.plusDays(6) }
            2 -> today.withDayOfMonth(1).let { it to it.plusMonths(1).minusDays(1) }
            else -> today to today
        }
        val open: (ua.kv.planner.data.Task) -> Unit = { onOpen(it.id) }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (tab == 3) {
                val roots = data.tasks.filter { it.parentId == null && it.horizon == Horizon.NONE && (showDone || !it.isClosed) }
                    .sortedForList()
                if (roots.isEmpty()) item { EmptyState(stringResource(R.string.empty_tasks)) }
                taskTree("all", roots, data, expanded, open, showClosed = showDone)
            } else {
                val late = overdue(data, today)
                if (late.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.overdue)) }
                    taskTree("late", late, data, expanded, open, showClosed = showDone, showPath = true, showDate = true)
                }
                val days = agenda(data, from, to, includeClosed = showDone)
                if (days.isEmpty() && late.isEmpty()) item { EmptyState(stringResource(R.string.empty_period)) }
                for ((day, tasks) in days) {
                    item(key = "h$day") {
                        SectionHeader(
                            if (day == today) stringResource(R.string.today) + " · " + day.fmt("EEEE, d MMMM", locale)
                            else day.fmt("EEEE, d MMMM", locale).replaceFirstChar { it.titlecase(locale) }
                        )
                    }
                    taskTree("d$day", tasks, data, expanded, open, showClosed = showDone, showPath = true)
                }
            }
        }
    }
}
