@file:OptIn(ExperimentalMaterial3Api::class)

package ua.kv.planner.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ua.kv.planner.PlannerApp
import ua.kv.planner.R
import ua.kv.planner.data.Horizon
import ua.kv.planner.ui.screens.CalendarScreen
import ua.kv.planner.ui.screens.GoalsScreen
import ua.kv.planner.ui.screens.ListsScreen
import ua.kv.planner.ui.screens.SettingsScreen
import ua.kv.planner.ui.screens.SphereManageScreen
import ua.kv.planner.ui.screens.SpheresScreen
import ua.kv.planner.ui.screens.TaskDetailScreen
import ua.kv.planner.ui.screens.TaskEditScreen
import java.time.LocalDate

object Routes {
    const val MAIN = "main"
    const val SPHERES = "spheres"
    const val SETTINGS = "settings"
    fun task(id: String) = "task/$id"
    fun edit(
        id: String? = null,
        parent: String? = null,
        date: String? = null,
        sphere: String? = null,
        horizon: Horizon? = null,
        year: Int? = null,
        quarter: Int? = null,
    ): String {
        val params = listOfNotNull(
            id?.let { "id=$it" },
            parent?.let { "parent=$it" },
            date?.let { "date=$it" },
            sphere?.let { "sphere=$it" },
            horizon?.let { "horizon=${it.name}" },
            year?.let { "year=$it" },
            quarter?.let { "quarter=$it" },
        )
        return if (params.isEmpty()) "edit" else "edit?" + params.joinToString("&")
    }
}

@Composable
fun PlannerRoot() {
    val nav = rememberNavController()
    val openTask by UiEvents.openTask.collectAsState()
    val newTaskDate by UiEvents.newTaskDate.collectAsState()

    NavHost(navController = nav, startDestination = Routes.MAIN) {
        composable(Routes.MAIN) { MainScreen(nav) }
        composable(
            "task/{id}",
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            TaskDetailScreen(entry.arguments?.getString("id").orEmpty(), nav)
        }
        composable(
            "edit?id={id}&parent={parent}&date={date}&sphere={sphere}&horizon={horizon}&year={year}&quarter={quarter}",
            arguments = listOf("id", "parent", "date", "sphere", "horizon", "year", "quarter").map { name ->
                navArgument(name) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            },
        ) { entry ->
            val a = entry.arguments
            TaskEditScreen(
                nav = nav,
                taskId = a?.getString("id"),
                parentId = a?.getString("parent"),
                date = a?.getString("date"),
                sphereId = a?.getString("sphere"),
                horizon = a?.getString("horizon")?.let { runCatching { Horizon.valueOf(it) }.getOrNull() },
                year = a?.getString("year")?.toIntOrNull(),
                quarter = a?.getString("quarter")?.toIntOrNull(),
            )
        }
        composable(Routes.SPHERES) { SphereManageScreen(nav) }
        composable(Routes.SETTINGS) { SettingsScreen(nav) }
    }

    LaunchedEffect(openTask) {
        val id = openTask ?: return@LaunchedEffect
        UiEvents.openTask.value = null
        nav.navigate(Routes.task(id))
    }

    LaunchedEffect(newTaskDate) {
        val date = newTaskDate ?: return@LaunchedEffect
        UiEvents.newTaskDate.value = null
        nav.navigate(Routes.edit(date = date))
    }

    ParentCompletionDialog(nav)
}

@Composable
private fun ParentCompletionDialog(nav: NavController) {
    val promptId by UiEvents.parentPrompt.collectAsState()
    val data by PlannerApp.repo.data.collectAsState()
    val id = promptId ?: return
    val parent = data.task(id)
    if (parent == null) {
        LaunchedEffect(id) { UiEvents.parentPrompt.value = null }
        return
    }
    val (done, total) = data.progress(id)
    val close = { UiEvents.parentPrompt.value = null }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.all_done_title)) },
        text = { Text(stringResource(R.string.all_done_text, parent.title, done, total)) },
        confirmButton = {
            TextButton(onClick = {
                close()
                TaskActions.complete(id)
            }) { Text(stringResource(R.string.mark_parent_done)) }
        },
        dismissButton = {
            Column {
                TextButton(onClick = {
                    close()
                    nav.navigate(Routes.edit(parent = id))
                }) { Text(stringResource(R.string.add_subtask)) }
                TextButton(onClick = close) { Text(stringResource(R.string.later)) }
            }
        },
    )
}

private enum class MainTab(val titleRes: Int) {
    LISTS(R.string.tab_lists), CALENDAR(R.string.tab_calendar), SPHERES(R.string.tab_spheres), GOALS(R.string.tab_goals)
}

@Composable
private fun MainScreen(nav: NavController) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var calendarDate by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var selectedSphere by rememberSaveable { mutableStateOf<String?>(null) }
    val now = LocalDate.now()
    var goalYear by rememberSaveable { mutableIntStateOf(now.year) }
    // 0 = рік, 1..4 = квартал
    var goalPeriod by rememberSaveable { mutableIntStateOf((now.monthValue - 1) / 3 + 1) }
    val current = MainTab.entries[tab]

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(current.titleRes)) },
                actions = {
                    IconButton(onClick = { nav.navigate(Routes.SETTINGS) }) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = {
                            Icon(
                                when (t) {
                                    MainTab.LISTS -> Icons.AutoMirrored.Filled.List
                                    MainTab.CALENDAR -> Icons.Filled.DateRange
                                    MainTab.SPHERES -> Icons.Filled.Favorite
                                    MainTab.GOALS -> Icons.Filled.Star
                                },
                                contentDescription = null,
                            )
                        },
                        label = { Text(stringResource(t.titleRes)) },
                    )
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                nav.navigate(
                    when (current) {
                        MainTab.LISTS -> Routes.edit()
                        MainTab.CALENDAR -> Routes.edit(date = calendarDate)
                        MainTab.SPHERES -> Routes.edit(sphere = selectedSphere)
                        MainTab.GOALS -> if (goalPeriod == 0) Routes.edit(horizon = Horizon.YEAR, year = goalYear)
                        else Routes.edit(horizon = Horizon.QUARTER, year = goalYear, quarter = goalPeriod)
                    }
                )
            }) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_task)) }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        val open: (String) -> Unit = { nav.navigate(Routes.task(it)) }
        when (current) {
            MainTab.LISTS -> ListsScreen(modifier, open)
            MainTab.CALENDAR -> CalendarScreen(
                modifier,
                selected = LocalDate.parse(calendarDate),
                onSelect = { calendarDate = it.toString() },
                onOpen = open,
            )
            MainTab.SPHERES -> SpheresScreen(
                modifier,
                selected = selectedSphere,
                onSelect = { selectedSphere = it },
                onOpen = open,
                onManage = { nav.navigate(Routes.SPHERES) },
            )
            MainTab.GOALS -> GoalsScreen(
                modifier,
                year = goalYear,
                period = goalPeriod,
                onYear = { goalYear = it },
                onPeriod = { goalPeriod = it },
                onOpen = open,
            )
        }
    }
}
