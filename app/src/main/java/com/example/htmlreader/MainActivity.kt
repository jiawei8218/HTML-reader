package com.example.htmlreader

import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
            MaterialTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    ReaderApp()
                }
            }
        }
    }
}

@Composable
private fun ReaderApp(vm: ReaderViewModel = viewModel()) {
    var opened by remember { mutableStateOf<DocEntry?>(null) }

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
