package ua.kv.planner.ui

import kotlinx.coroutines.flow.MutableStateFlow
import ua.kv.planner.PlannerApp
import ua.kv.planner.data.TaskStatus

/** Події між екранами: відкрити завдання з нагадування, запит щодо батьківського завдання. */
object UiEvents {
    val openTask = MutableStateFlow<String?>(null)
    val parentPrompt = MutableStateFlow<String?>(null)
    /** Відкрити екран нового завдання на цю дату (з віджета). */
    val newTaskDate = MutableStateFlow<String?>(null)
}

object TaskActions {
    /** Виконати завдання; якщо всі підзавдання батька виконані — запропонувати закрити батька. */
    fun complete(id: String) {
        val parent = PlannerApp.repo.completeTask(id)
        if (parent != null) UiEvents.parentPrompt.value = parent
    }

    fun toggle(id: String, checked: Boolean) {
        if (checked) complete(id) else PlannerApp.repo.setStatus(id, TaskStatus.TODO)
    }
}
