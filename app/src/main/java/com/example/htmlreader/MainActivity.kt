package com.example.htmlreader

import android.app.Activity
import android.net.Uri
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
    // 保存路径和根目录 URI，进程被回收重建、折叠配置恢复后仍能回到正在读的那篇文档
    var openedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var openedRoot by rememberSaveable { mutableStateOf<String?>(null) }

    val current = openedPath?.let { p ->
        // 书库列表里能查到就用最新的标题；查不到（例如文档内链跳到列表外的文件）再兜底构造
        vm.docs.firstOrNull { it.path == p && (openedRoot == null || it.rootUri.toString() == openedRoot) }
            ?: openedRoot?.let { r ->
                DocEntry(
                    name = p.substringAfterLast('/'),
                    path = p,
                    title = "",
                    rootUri = Uri.parse(r),
                )
            }
    }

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

    HtmlReaderTheme(dark = dark) {
        Surface(color = MaterialTheme.colorScheme.background) {
            val pickFolder = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                if (uri != null) vm.useFolder(uri)
            }

            if (current == null) {
                LibraryScreen(
                    vm = vm,
                    onPickFolder = { pickFolder.launch(null) },
                    onOpen = { doc ->
                        openedPath = doc.path
                        openedRoot = doc.rootUri.toString()
                    },
                )
            } else {
                ReaderScreen(
                    doc = current,
                    vm = vm,
                    onBack = { openedPath = null },
                    onOpenDoc = { relPath ->
                        val rootStr = current.rootUri.toString()
                        val target = vm.docs.firstOrNull {
                            it.path == relPath && it.rootUri.toString() == rootStr
                        } ?: DocEntry(
                            name = relPath.substringAfterLast('/'),
                            path = relPath,
                            title = "",
                            rootUri = current.rootUri,
                        )
                        openedPath = target.path
                    },
                )
            }
        }
    }
}
