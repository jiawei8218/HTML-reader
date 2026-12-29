package com.example.htmlreader

import android.app.Activity
import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.DEBUG) {
            // 电脑上 chrome://inspect 就能调试注入脚本，M0 阶段非常重要
            WebView.setWebContentsDebuggingEnabled(true)
        }
        enableEdgeToEdge()
        setContent {
            ReaderApp()
        }
    }
}

@Composable
private fun ReaderApp(vm: ReaderViewModel = viewModel()) {
    var opened by remember { mutableStateOf<DocEntry?>(null) }

    // 应用外壳的深浅色跟着阅读主题走：用户在页面里选了深色，
    // 顶栏和书库也一起变，不然白顶栏配黑正文会很割裂
    val dark = vm.theme.isDark(isSystemInDarkTheme())
    val view = LocalView.current
    if (!view.isInEditMode) {
        // 状态栏图标颜色要跟着主题反着来，否则深色主题下时间看不见
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Surface(color = MaterialTheme.colorScheme.background) {
            val pickFolder = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                if (uri != null) vm.useFolder(uri)
            }

            val current = opened
            if (current == null) {
                LibraryScreen(
                    vm = vm,
                    onPickFolder = { pickFolder.launch(null) },
                    onOpen = { opened = it },
                )
            } else {
                ReaderScreen(doc = current, vm = vm, onBack = { opened = null })
            }
        }
    }
}
