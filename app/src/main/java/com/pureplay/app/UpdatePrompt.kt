package com.pureplay.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.pureplay.engine.*
import com.pureplay.player.*
import kotlinx.coroutines.*

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import com.pureplay.updater.*
import java.io.File

@Composable
fun UpdatePrompt(lib: Library, checks: Int) {
    val context = LocalContext.current
    val client = remember { Updates(context) }
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf<Release?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    var running by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(checks, lib.endpoint) {
        if (lib.endpoint.isNotEmpty()) {
            try {
                release = client.check(lib.endpoint,BuildConfig.VERSION_CODE)
                if (checks > 0 && release == null) lib.message = "PurePlay is up to date"
            } catch (_: Exception) {
                if (checks > 0) lib.message = "Couldn’t read the update feed. Check the address and connection."
            }
        }
    }
    fun install() {
        runCatching { context.startActivity(client.installer(requireNotNull(apk))) }
            .onFailure { error = "Couldn’t start Android’s installer." }
    }
    val permission = rememberLauncherForActivityResult(StartActivityForResult()) {
        if (client.canInstall()) install()
        else error = "Allow installs from PurePlay to continue."
    }
    release?.let { info ->
        fun later() { if (!info.forced && !running) { release = null; apk = null; error = null } }
        AlertDialog(onDismissRequest = ::later, title = { Text("PurePlay ${info.name} is ready") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(info.date,fontWeight = FontWeight.Bold)
                    Text(info.changelog)
                    if (info.forced) Text("This release is required to continue.")
                    if (running) {
                        val fraction = progress
                        if (fraction == null) LinearProgressIndicator()
                        else {
                            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                            Text("${(fraction*100).toInt()}%")
                        }
                    }
                    error?.let { Text(it,color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = !running,onClick = {
                    running = true
                    error = null
                    scope.launch {
                        try {
                            if (apk?.exists() != true) apk = client.download(info) { progress = it }
                            if (client.canInstall()) install() else permission.launch(client.permission())
                        } catch (_: Exception) {
                            error = "Download or verification failed. Check your connection and the release signing key."
                        } finally { running = false }
                    }
                }) { Text(if (apk == null) "Update Now" else "Install") }
            },
            dismissButton = { if (!info.forced) TextButton(enabled = !running,onClick = ::later) { Text("Later") } }
        )
    }
}
