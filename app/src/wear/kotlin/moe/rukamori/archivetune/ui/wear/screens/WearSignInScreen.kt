// Phone-pairing sign-in, as TV does it: scan the code, paste the cookie on
// the phone page, the watch completes login by itself.
package moe.rukamori.archivetune.ui.wear.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.auth.CapturedSession
import moe.rukamori.archivetune.auth.WebSessionMode
import moe.rukamori.archivetune.ui.MainViewModel
import moe.rukamori.archivetune.ui.wear.auth.WearAuthServer
import moe.rukamori.archivetune.ui.wear.auth.WearQrCodeView
import moe.rukamori.archivetune.ui.wear.player.Header
import moe.rukamori.archivetune.ui.wear.player.Hint
import moe.rukamori.archivetune.ui.wear.theme.WearCanvasBrush

/** Bare-cookie login, the TV pairing way — the session is all a cookie gives us. */
private fun MainViewModel.onSignedInWear(cookie: String, onComplete: (Boolean) -> Unit = {}) {
    val session = CapturedSession(
        cookie = cookie.trim(),
        pageId = null,
        dataSyncId = null,
        authUser = null,
        visitorData = null,
        clientVersion = null,
        loggedIn = true,
    )
    onWebSession(session, WebSessionMode.SIGN_IN, onComplete)
}

@Composable
fun WearSignInScreen(
    viewModel: MainViewModel,
    onSignedIn: () -> Unit,
) {
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    var url by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Waiting for your phone…") }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        scope.launch {
            WearAuthServer.start { cookie ->
                scope.launch(Dispatchers.Main) {
                    status = "Signing in…"
                    viewModel.onSignedInWear(cookie) { success ->
                        status = if (success) "Signed in" else "Sign-in failed — check the cookie and try again."
                        if (success) onSignedIn()
                    }
                }
            }?.let { (port, ip) -> url = "http://$ip:$port/" }
            if (url == null) status = "Couldn't start the sign-in server (no network?)."
        }
        onDispose { WearAuthServer.stop() }
    }

    LaunchedEffect(signedIn) {
        if (signedIn) onSignedIn()
    }

    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            item(key = "header") { Header("Sign in") }
            item(key = "qr") {
                val link = url
                if (link != null) {
                    WearQrCodeView(content = link, size = 146.dp)
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(40.dp))
                }
            }
            item(key = "steps") {
                Hint("Connect your phone to the same Wi-Fi as this watch, scan the code, and follow the steps there. This watch signs in by itself.")
            }
            url?.let { link ->
                item(key = "url") {
                    Text(text = link, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center)
                }
            }
            item(key = "status") { Hint(status) }
        }
    }
}
