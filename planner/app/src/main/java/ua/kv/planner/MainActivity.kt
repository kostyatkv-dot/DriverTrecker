package ua.kv.planner

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import ua.kv.planner.ui.PlannerRoot
import ua.kv.planner.ui.UiEvents
import ua.kv.planner.ui.theme.PlannerTheme

class MainActivity : AppCompatActivity() {

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        val settings = PlannerApp.settings
        if (Build.VERSION.SDK_INT >= 33 && !settings.notificationsAsked) {
            settings.notificationsAsked = true
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val dark = isSystemInDarkTheme()
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            PlannerTheme(dark = dark) {
                PlannerRoot()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ua.kv.planner.sync.SyncScheduler.requestSoon(this, delaySeconds = 0)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent?.getStringExtra(EXTRA_TASK_ID)?.let { UiEvents.openTask.value = it }
        intent?.getStringExtra(EXTRA_NEW_TASK_DATE)?.let { UiEvents.newTaskDate.value = it }
    }

    companion object {
        const val EXTRA_TASK_ID = "openTaskId"
        const val EXTRA_NEW_TASK_DATE = "newTaskDate"
    }
}
