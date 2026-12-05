package ua.kv.planner.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ua.kv.planner.MainActivity
import ua.kv.planner.PlannerApp
import ua.kv.planner.R
import ua.kv.planner.data.Task
import ua.kv.planner.ui.TaskActions
import ua.kv.planner.ui.agenda
import ua.kv.planner.ui.overdue
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val TaskIdKey = ActionParameters.Key<String>("taskId")

/** Віджет «Сьогодні»: прострочені та сьогоднішні завдання, чекбокси, кнопка «+». */
class TodayWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            GlanceTheme { WidgetContent(context) }
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val LARGE = DpSize(220.dp, 180.dp)
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        fun refresh(context: Context, onDone: () -> Unit = {}) {
            val app = context.applicationContext
            scope.launch {
                try {
                    TodayWidget().updateAll(app)
                } catch (_: Exception) {
                } finally {
                    onDone()
                }
            }
        }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskIdKey] ?: return
        TaskActions.complete(id)
        TodayWidget().update(context, glanceId)
    }
}

@Composable
private fun WidgetContent(context: Context) {
    val data by PlannerApp.repo.data.collectAsState()
    val size = LocalSize.current
    val today = LocalDate.now()
    val locale = context.resources.configuration.locales[0]

    val late = overdue(data, today)
    val todays = agenda(data, today, today)[today].orEmpty()
    val lateIds = late.map { it.id }.toSet()
    val open = (late + todays.filter { !it.isDone }).distinctBy { it.id }
    val doneCount = todays.count { it.isDone }
    val large = size.width >= TodayWidget.LARGE.width && size.height >= TodayWidget.LARGE.height

    val newTask = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_NEW_TASK_DATE, today.toString())
        setData(Uri.parse("planner://new/$today"))
    }
    val openApp = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        setData(Uri.parse("planner://open/today"))
    }

    Column(
        GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(10.dp)
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight().clickable(actionStartActivity(openApp))) {
                Text(
                    context.getString(R.string.today),
                    style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                )
                Text(
                    today.format(DateTimeFormatter.ofPattern("EEE, d MMM", locale)),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                )
            }
            Box(
                GlanceModifier
                    .size(36.dp)
                    .cornerRadius(18.dp)
                    .background(GlanceTheme.colors.primary)
                    .clickable(actionStartActivity(newTask)),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", style = TextStyle(color = GlanceTheme.colors.onPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold))
            }
        }
        Spacer(GlanceModifier.height(6.dp))

        if (open.isEmpty()) {
            Text(
                context.getString(if (doneCount > 0) R.string.widget_all_done else R.string.widget_empty),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
            )
        } else if (!large) {
            Text(
                context.getString(R.string.widget_open_count, open.size),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            )
            TaskLine(context, open.first(), open.first().id in lateIds, locale)
        } else {
            LazyColumn(GlanceModifier.defaultWeight()) {
                items(open, itemId = { it.id.hashCode().toLong() }) { t ->
                    TaskLine(context, t, t.id in lateIds, locale)
                }
            }
        }
        if (doneCount > 0 && large) {
            Text(
                context.getString(R.string.widget_done_count, doneCount, todays.size),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
            )
        }
    }
}

@Composable
private fun TaskLine(context: Context, t: Task, isLate: Boolean, locale: java.util.Locale) {
    val meta = buildList {
        if (isLate) {
            add(context.getString(R.string.overdue))
            t.localDate?.let { add(it.format(DateTimeFormatter.ofPattern("d MMM", locale))) }
        }
        t.time?.let { add(it) }
        val (done, total) = PlannerApp.repo.current.progress(t.id)
        if (total > 0) add("$done/$total")
    }.joinToString(" · ")
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        CheckBox(
            checked = false,
            onCheckedChange = actionRunCallback<CompleteTaskAction>(actionParametersOf(TaskIdKey to t.id)),
        )
        Column(GlanceModifier.defaultWeight()) {
            Text(
                t.title,
                maxLines = 2,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
            )
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    maxLines = 1,
                    style = TextStyle(
                        color = if (isLate) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 11.sp,
                    ),
                )
            }
        }
    }
}
