package ua.kv.planner.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ua.kv.planner.PlannerApp
import ua.kv.planner.R
import ua.kv.planner.data.Task
import ua.kv.planner.data.sortedForList
import ua.kv.planner.ui.components.EmptyState
import ua.kv.planner.ui.components.rememberExpanded
import ua.kv.planner.ui.components.taskTree

const val NO_SPHERE = "__none__"

@Composable
fun SpheresScreen(
    modifier: Modifier,
    selected: String?,
    onSelect: (String?) -> Unit,
    onOpen: (String) -> Unit,
    onManage: () -> Unit,
) {
    val data by PlannerApp.repo.data.collectAsState()
    val spheres = data.spheres.sortedBy { it.order }
    var showDone by rememberSaveable { mutableStateOf(false) }
    val expanded = rememberExpanded()

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text(stringResource(R.string.overview)) })
            spheres.forEach { s ->
                FilterChip(
                    selected = selected == s.id,
                    onClick = { onSelect(s.id) },
                    label = { Text("${s.emoji} ${s.name}") },
                )
            }
            FilterChip(
                selected = selected == NO_SPHERE,
                onClick = { onSelect(NO_SPHERE) },
                label = { Text(stringResource(R.string.no_sphere)) },
            )
            AssistChip(
                onClick = onManage,
                label = { Text(stringResource(R.string.manage)) },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
            )
        }

        if (selected == null) {
            if (spheres.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyState(stringResource(R.string.no_spheres_yet))
                    Button(onClick = onManage) { Text(stringResource(R.string.add_spheres)) }
                }
                return@Column
            }
            LazyColumn(contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 96.dp)) {
                items(spheres, key = { it.id }) { s ->
                    val inSphere = data.tasks.filter { s.id in it.sphereIds }
                    val done = inSphere.count { it.isDone }
                    val active = inSphere.count { !it.isClosed }
                    Card(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onSelect(s.id) },
                        colors = CardDefaults.cardColors(containerColor = Color(s.color).copy(alpha = 0.16f)),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(s.emoji, style = MaterialTheme.typography.headlineMedium)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(R.string.sphere_stats, active, done),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (inSphere.isNotEmpty()) {
                                    LinearProgressIndicator(
                                        progress = { done.toFloat() / (done + active).coerceAtLeast(1) },
                                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                        color = Color(s.color),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Row(Modifier.padding(horizontal = 12.dp)) {
                FilterChip(selected = showDone, onClick = { showDone = !showDone }, label = { Text(stringResource(R.string.show_done)) })
            }
            val roots: List<Task> = if (selected == NO_SPHERE) {
                data.tasks.filter { it.sphereIds.isEmpty() && it.parentId == null }
            } else {
                // Корені гілок сфери: завдання сфери, батько якого до сфери не належить.
                data.tasks.filter { t ->
                    selected in t.sphereIds && (data.task(t.parentId)?.sphereIds?.contains(selected) != true)
                }
            }.filter { showDone || !it.isClosed }.sortedForList()

            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                if (roots.isEmpty()) item { EmptyState(stringResource(R.string.empty_tasks)) }
                taskTree("s", roots, data, expanded, { onOpen(it.id) }, showClosed = showDone, showPath = true, showDate = true)
            }
        }
    }
}
