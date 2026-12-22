package ua.worktime.tracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import ua.worktime.tracker.MainViewModel
import ua.worktime.tracker.R
import ua.worktime.tracker.StopResult
import ua.worktime.tracker.data.AppData
import ua.worktime.tracker.data.Shift
import ua.worktime.tracker.data.Str
import java.time.LocalDate

enum class Tab {
    HOME, JOURNAL, REPORT, SETTINGS;

    fun title(L: Str): String = when (this) {
        HOME -> L.tabHome
        JOURNAL -> L.tabJournal
        REPORT -> L.tabReport
        SETTINGS -> L.tabSettings
    }

    @Composable
    fun icon(): Painter = when (this) {
        HOME -> rememberVectorPainter(Icons.Filled.Home)
        JOURNAL -> rememberVectorPainter(Icons.Filled.DateRange)
        REPORT -> painterResource(R.drawable.ic_chart)
        SETTINGS -> rememberVectorPainter(Icons.Filled.Settings)
    }
}

/** Стан відкритого редактора зміни. fromTimer — зміна із забутого таймера: після збереження його треба зняти. */
data class EditorState(val shift: Shift, val isNew: Boolean, val fromTimer: Boolean = false)

@Composable
fun App(vm: MainViewModel = viewModel()) {
    val data by vm.data.collectAsStateWithLifecycle()
    val L = Str.of(data.settings.language)
    WorkTimeTheme(data.settings.theme) {
        CompositionLocalProvider(LocalStr provides L) { AppContent(vm, data, L) }
    }
}

@Composable
private fun AppContent(vm: MainViewModel, data: AppData, L: Str) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var editor by remember { mutableStateOf<EditorState?>(null) }
    var sheetDay by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun toast(msg: String, onUndo: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(
                msg,
                actionLabel = if (onUndo != null) L.undo else null,
                duration = if (onUndo != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (r == SnackbarResult.ActionPerformed) onUndo?.invoke()
        }
    }

    fun standardShift(date: LocalDate) = Shift(
        date = date,
        start = data.settings.defaultStart,
        end = data.settings.defaultEnd,
        breakMin = data.settings.defaultBreakMin,
        rateId = data.rates.firstOrNull()?.id ?: "",
    )

    BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon(), null) },
                        label = { Text(t.title(L), maxLines = 1, softWrap = false) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Yellow, selectedIconColor = Ink),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                Tab.HOME -> HomeScreen(
                    data = data,
                    onStart = vm::startTimer,
                    onPause = vm::togglePause,
                    onStop = {
                        when (val r = vm.stopTimer()) {
                            is StopResult.Saved -> toast(L.shiftSaved)
                            is StopResult.Review -> {
                                editor = EditorState(r.shift, isNew = true, fromTimer = true)
                                toast(L.shiftOver)
                            }
                            StopResult.TooShort -> toast(L.shiftTooShort)
                        }
                    },
                    onCancel = { vm.cancelTimer(); toast(L.timerCancelled) },
                    onAddStandard = {
                        val s = standardShift(LocalDate.now())
                        vm.saveShift(s)
                        toast(L.shiftSaved) { vm.deleteShift(s.id) }
                    },
                    onAddManual = { editor = EditorState(standardShift(LocalDate.now()), true) },
                    onEdit = { editor = EditorState(it, false) },
                )
                Tab.JOURNAL -> JournalScreen(data = data, onDay = { sheetDay = it })
                Tab.REPORT -> ReportScreen(data = data, toast = { toast(it) })
                Tab.SETTINGS -> SettingsScreen(
                    data = data,
                    onSaveRate = vm::saveRate,
                    onDeleteRate = { id ->
                        val used = vm.deleteRate(id)
                        if (used > 0) toast(L.rateInUse(used))
                    },
                    onSaveSettings = { vm.saveSettings(it); toast(L.settingsSaved) },
                    onApply = vm::saveSettings,
                    backup = vm::backup,
                    onRestore = { vm.restore(it); toast(Str.of(it.settings.language).restored) },
                    toast = { toast(it) },
                )
            }
        }
    }

    sheetDay?.let { day ->
        DaySheet(
            data = data,
            day = day,
            onDismiss = { sheetDay = null },
            onAdd = { sheetDay = null; editor = EditorState(standardShift(day), true) },
            onEdit = { sheetDay = null; editor = EditorState(it, false) },
            onMark = { vm.setMark(day, it) },
        )
    }

    editor?.let { st ->
        ShiftEditorDialog(
            initial = st.shift,
            isNew = st.isNew,
            data = data,
            onDismiss = { editor = null },
            onSave = {
                if (st.fromTimer) vm.cancelTimer()
                vm.saveShift(it)
                editor = null
                toast(L.saved)
            },
            onDelete = {
                vm.deleteShift(it.id)
                editor = null
                toast(L.shiftDeleted) { vm.saveShift(it) }
            },
        )
    }
}
