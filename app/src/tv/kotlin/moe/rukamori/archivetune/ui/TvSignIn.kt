package moe.rukamori.archivetune.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.auth.YouTubeLoginRepository
import moe.rukamori.archivetune.ui.tv.auth.TvAuthServer
import moe.rukamori.archivetune.ui.tv.auth.TvQrCodeView
import moe.rukamori.archivetune.ui.tv.components.TvButton
import moe.rukamori.archivetune.ui.tv.components.TvDialog
import moe.rukamori.archivetune.ui.tv.theme.TvGlass
import moe.rukamori.archivetune.ui.tv.theme.TvType

@Composable
internal fun TvSignInDialog(
    loginRepository: YouTubeLoginRepository,
    onSignedIn: () -> Unit,
    onDismiss: () -> Unit,
) {
    var serverAddress by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf("Starting local sign-in server...") }
    var isWorking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val started = TvAuthServer.start { rawCookie ->
            scope.launch {
                isWorking = true
                statusText = "Signing in to YouTube Music..."
                val result = loginRepository.completeLogin(
                    cookie = rawCookie,
                    visitorData = null,
                    dataSyncId = null,
                )
                result.onSuccess { session ->
                    statusText = "Signed in as ${session.accountName}"
                    onSignedIn()
                }.onFailure { err ->
                    isWorking = false
                    statusText = err.message ?: "Sign-in failed. Try again."
                }
            }
        }
        if (started != null) {
            val (port, ip) = started
            serverAddress = "http://$ip:$port"
            statusText = "Scan the QR code with your phone on the same Wi-Fi network."
        } else {
            statusText = "Connect to Wi-Fi or Ethernet, or use Android Settings -> Account."
        }
    }

    DisposableEffect(Unit) {
        onDispose { TvAuthServer.stop() }
    }

    TvDialog(
        title = "Sign in to JusPlayer TV",
        message = statusText,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            serverAddress?.let { url ->
                Spacer(Modifier.height(6.dp))
                TvQrCodeView(content = url, size = 180.dp)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = url,
                    style = TvType.Caption,
                    color = TvGlass.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(14.dp))
            TvButton(
                text = if (isWorking) "Signing in..." else "Cancel",
                enabled = !isWorking,
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
