@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package ua.kv.planner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import ua.kv.planner.PlannerApp
import ua.kv.planner.R
import ua.kv.planner.data.Sphere
import ua.kv.planner.data.SphereSuggestion
import ua.kv.planner.data.SphereSuggestions

@Composable
fun SphereManageScreen(nav: NavController) {
    val data by PlannerApp.repo.data.collectAsState()
    val spheres = data.spheres.sortedBy { it.order }
    var editing by remember { mutableStateOf<Sphere?>(null) }
    var deleting by remember { mutableStateOf<Sphere?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.spheres_title)) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { editing = Sphere(name = "") }) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_sphere))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        ) {
            if (spheres.isEmpty()) {
                Text(
                    stringResource(R.string.spheres_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            spheres.forEachIndexed { i, s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(Color(s.color).copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center,
                    ) { Text(s.emoji) }
                    Spacer(Modifier.width(12.dp))
                    Text(s.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { PlannerApp.repo.moveSphere(s.id, -1) }, enabled = i > 0) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null)
                    }
                    IconButton(onClick = { PlannerApp.repo.moveSphere(s.id, 1) }, enabled = i < spheres.lastIndex) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                    }
                    IconButton(onClick = { editing = s }) { Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.edit)) }
                    IconButton(onClick = { deleting = s }) { Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete)) }
                }
            }
            Button(onClick = { editing = Sphere(name = "") }, modifier = Modifier.padding(vertical = 8.dp)) {
                Text(stringResource(R.string.add_sphere))
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SuggestionGroup(stringResource(R.string.suggest_typical), SphereSuggestions.typical, spheres)
            SuggestionGroup(stringResource(R.string.suggest_creative), SphereSuggestions.creative, spheres)
            Spacer(Modifier.padding(32.dp))
        }
    }

    editing?.let { s -> SphereEditDialog(s, onDismiss = { editing = null }) }

    deleting?.let { s ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_sphere_title)) },
            text = { Text(stringResource(R.string.delete_sphere_text, s.name)) },
            confirmButton = {
                TextButton(onClick = {
                    PlannerApp.repo.deleteSphere(s.id)
                    deleting = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SuggestionGroup(title: String, items: List<SphereSuggestion>, existing: List<Sphere>) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        items.forEach { sug ->
            val name = stringResource(sug.nameRes)
            val exists = existing.any { it.name.equals(name, ignoreCase = true) }
            AssistChip(
                enabled = !exists,
                onClick = { PlannerApp.repo.upsertSphere(Sphere(name = name, emoji = sug.emoji, color = sug.color)) },
                label = { Text("${sug.emoji} $name") },
                leadingIcon = if (exists) null else {
                    { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) }
                },
            )
        }
    }
}

@Composable
private fun SphereEditDialog(initial: Sphere, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var emoji by remember { mutableStateOf(initial.emoji) }
    var color by remember { mutableLongStateOf(initial.color) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.name.isEmpty()) R.string.add_sphere else R.string.edit_sphere)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.sphere_name)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = emoji,
                    onValueChange = { emoji = it.take(8) },
                    label = { Text(stringResource(R.string.sphere_emoji)) },
                    singleLine = true,
                    modifier = Modifier.padding(top = 8.dp),
                )
                FlowRow(Modifier.padding(top = 8.dp)) {
                    SphereSuggestions.emojis.forEach { e ->
                        Text(
                            e,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (e == emoji) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .clickable { emoji = e }
                                .padding(4.dp),
                        )
                    }
                }
                Text(stringResource(R.string.sphere_color), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SphereSuggestions.colors.forEach { c ->
                        Box(
                            Modifier
                                .padding(vertical = 3.dp)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(
                                    width = if (c == color) 3.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape,
                                )
                                .clickable { color = c }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    PlannerApp.repo.upsertSphere(initial.copy(name = name.trim(), emoji = emoji.ifBlank { "⭐" }, color = color))
                    onDismiss()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
