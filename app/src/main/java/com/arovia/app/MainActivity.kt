package com.arovia.app

import android.graphics.Color as AColor
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arovia.app.util.CrashLog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arovia.app.ui.AroviaRoot
import com.arovia.app.ui.components.PastelBackdrop
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import com.arovia.app.ui.theme.AroviaTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private val pendingRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT),
        )
        pendingRoute.value = intent?.getStringExtra("route")
        setContent {
            val prefs by vm.prefs.collectAsStateWithLifecycle()
            AroviaTheme(mode = prefs.theme, simple = prefs.simpleMode, textSize = prefs.textSize) {
                Box(Modifier.fillMaxSize()) {
                    PastelBackdrop()
                    AroviaRoot(vm, pendingRoute)
                }
                var crash by remember { mutableStateOf(CrashLog.read(this@MainActivity)) }
                val clip = LocalClipboardManager.current
                crash?.let { trace ->
                    AlertDialog(
                        onDismissRequest = { },
                        title = { Text("Arovia closed unexpectedly last time") },
                        text = {
                            Text(
                                trace, fontSize = 11.sp, lineHeight = 14.sp,
                                modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                            )
                        },
                        confirmButton = { TextButton(onClick = { CrashLog.clear(this@MainActivity); crash = null }) { Text("Close") } },
                        dismissButton = { TextButton(onClick = { clip.setText(AnnotatedString(trace)) }) { Text("Copy error") } },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingRoute.value = intent.getStringExtra("route")
    }

    override fun onResume() {
        super.onResume()
        vm.refreshHealth(force = false)
    }
}
