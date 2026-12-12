package moe.rukamori.archivetune.ui.wear.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import moe.rukamori.archivetune.BuildConfig
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.data.settings.AppSettings
import moe.rukamori.archivetune.ui.MainViewModel
import moe.rukamori.archivetune.ui.wear.player.Cell
import moe.rukamori.archivetune.ui.wear.player.Header
import moe.rukamori.archivetune.ui.wear.player.Hint
import moe.rukamori.archivetune.ui.wear.theme.WearType
import moe.rukamori.archivetune.ui.wear.theme.WearCanvasBrush

@Composable
fun WearSettingsScreen(
    viewModel: MainViewModel,
    onOpenSignIn: () -> Unit = {},
) {
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    val activeAccountId by viewModel.activeAccountId.collectAsStateWithLifecycle()
    val crossfadeSeconds by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
    val skipSilence by AppSettings.skipSilence.collectAsStateWithLifecycle()

    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            item(key = "header") { Header("Settings") }
            item(key = "account") {
                val email = account?.email?.takeIf { it.isNotBlank() }
                Hint(
                    when {
                        signedIn && email != null -> "Signed in as $email"
                        signedIn -> "Signed in"
                        else -> "Not signed in on this watch yet"
                    },
                )
            }
            if (!signedIn) {
                item(key = "sign-in") {
                    Cell(onClick = onOpenSignIn) {
                        Text(
                            text = "Sign in with your phone",
                            style = WearType.row,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        Text(text = "›", style = WearType.row, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                    }
                }
                item(key = "account-note") {
                    Hint("Sign-in is per device: signing in on phone or TV doesn't carry to the watch app.")
                }
            } else {
                item(key = "sign-out") {
                    Cell(onClick = { activeAccountId?.let(viewModel::removeAccount) }) {
                        Text(
                            text = "Sign out",
                            style = WearType.row,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            item(key = "crossfade") {
                Cell(onClick = { AppSettings.setCrossfadeSeconds(if (crossfadeSeconds > 0) 0 else 6) }) {
                    Text(
                        text = "Crossfade",
                        style = WearType.row,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(if (crossfadeSeconds > 0) R.string.on else R.string.off),
                        style = WearType.rowSub,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item(key = "skip-silence") {
                Cell(onClick = { AppSettings.setSkipSilence(!skipSilence) }) {
                    Text(
                        text = "Skip silence",
                        style = WearType.row,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(if (skipSilence) R.string.on else R.string.off),
                        style = WearType.rowSub,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item(key = "version") {
                Hint("JusPlayer ${BuildConfig.VERSION_NAME} · ${BuildConfig.DEVICE}")
            }
        }
    }
}
