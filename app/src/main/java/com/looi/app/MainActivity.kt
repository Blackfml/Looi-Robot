package com.looi.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.looi.app.alarm.NotificationHelper
import com.looi.app.ui.LooiApp
import com.looi.app.ui.LooiTheme
import com.looi.app.viewmodel.LooiViewModel

class MainActivity : ComponentActivity() {
    private var pendingTab by mutableStateOf<String?>(null)
    private var pendingReminder by mutableStateOf<String?>(null)
    private var pendingOpenChat by mutableStateOf(false)
    private val vm: LooiViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannels(this)
        captureIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            LooiTheme {
                val settings by vm.settings.collectAsStateWithLifecycle()
                DisposableEffect(settings.keepScreenOn) {
                    if (settings.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    onDispose { }
                }
                DisposableEffect(settings.fullscreen) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    if (settings.fullscreen) {
                        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        controller.hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        controller.show(WindowInsetsCompat.Type.systemBars())
                    }
                    onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
                }
                LooiApp(
                    vm = vm,
                    openTabRequest = pendingTab,
                    onOpenTabHandled = { pendingTab = null },
                    reminderRequest = pendingReminder,
                    onReminderHandled = { pendingReminder = null },
                    openChatRequest = pendingOpenChat,
                    onOpenChatHandled = { pendingOpenChat = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIntent(intent)
    }

    private fun captureIntent(intent: Intent?) {
        val tab = intent?.getStringExtra("open_tab")
        if (!tab.isNullOrBlank()) pendingTab = tab
        val reminder = intent?.getStringExtra("reminder_text")
        if (!reminder.isNullOrBlank()) pendingReminder = reminder
        if (intent?.getBooleanExtra("open_chat", false) == true) pendingOpenChat = true
    }

    override fun onDestroy() {
        if (isFinishing) runCatching { vm.shutdown() }
        super.onDestroy()
    }
}
