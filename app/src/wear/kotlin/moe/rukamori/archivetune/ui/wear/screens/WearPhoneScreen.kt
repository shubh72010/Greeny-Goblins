// Passbook-style phone discovery: the watch plays on its own Wi-Fi, this
// screen just answers "is my paired phone reachable right now".
package moe.rukamori.archivetune.ui.wear.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.ui.wear.player.Cell
import moe.rukamori.archivetune.ui.wear.player.Header
import moe.rukamori.archivetune.ui.wear.player.Hint
import moe.rukamori.archivetune.ui.wear.theme.WearType
import moe.rukamori.archivetune.ui.wear.theme.WearCanvasBrush

private sealed interface PhoneState {
    data object Searching : PhoneState
    data class Found(val names: List<String>) : PhoneState
    data object NotFound : PhoneState
    data object Unavailable : PhoneState
}

@Composable
fun WearPhoneScreen() {
    val context = LocalContext.current
    var check by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<PhoneState>(PhoneState.Searching) }

    LaunchedEffect(check) {
        state = PhoneState.Searching
        state = runCatching {
            val nodes = withContext(Dispatchers.IO) {
                Tasks.await(Wearable.getNodeClient(context).connectedNodes, 8, java.util.concurrent.TimeUnit.SECONDS)
            }
            if (nodes.isEmpty()) PhoneState.NotFound else PhoneState.Found(nodes.map { it.displayName })
        }.getOrElse { PhoneState.Unavailable }
    }

    val state1 = rememberScalingLazyListState(initialCenterItemIndex = 1)
    ScreenScaffold(scrollState = state1) { padding ->
        ScalingLazyColumn(
            state = state1,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            item(key = "header") { Header("Connect to phone") }
            when (val s = state) {
                PhoneState.Searching -> item(key = "searching") { Hint("Looking for your phone…") }
                PhoneState.NotFound -> item(key = "not-found") {
                    Hint("No phone found. Keep the phone nearby with Bluetooth on, then check again.")
                }
                PhoneState.Unavailable -> item(key = "unavailable") {
                    Hint("Phone link isn't available on this watch. JusPlayer still plays over the watch's own Wi-Fi.")
                }
                is PhoneState.Found -> {
                    item(key = "found-header") { Header("Phone nearby") }
                    items(s.names.size, key = { "phone-$it" }) { i ->
                        Cell(onClick = {}) {
                            Text(
                                text = s.names[i],
                                style = WearType.row,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(text = "✓", style = WearType.row, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
                        }
                    }
                }
            }
            item(key = "recheck") {
                Cell(onClick = { check++ }) {
                    Text(
                        text = "Check again",
                        style = WearType.row,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text(text = "›", style = WearType.row, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                }
            }
            item(key = "note") {
                Hint("The watch fetches and plays on its own Wi-Fi — the phone link is only for pairing status.")
            }
        }
    }
}
