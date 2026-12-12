// The phone player's sleep timer, over the bridge's WearSleepTimer facade.
package moe.rukamori.archivetune.ui.wear.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import moe.rukamori.archivetune.playback.WearSleepTimer
import moe.rukamori.archivetune.ui.wear.player.Cell
import moe.rukamori.archivetune.ui.wear.player.Header
import moe.rukamori.archivetune.ui.wear.player.Hint
import moe.rukamori.archivetune.ui.wear.theme.WearCanvasBrush
import moe.rukamori.archivetune.ui.wear.theme.WearType

@Composable
fun WearSleepTimerScreen() {
    val deadline by WearSleepTimer.deadline.collectAsStateWithLifecycle()
    val afterTrack by WearSleepTimer.afterTrack.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val remainingMs = deadline?.let { (it - now).coerceAtLeast(0L) }

    fun remainingText(ms: Long): String {
        val totalSec = ms / 1_000
        return "%d:%02d left".format(totalSec / 60, totalSec % 60)
    }

    val options = listOf(5, 10, 15, 30, 45, 60)
    val state = rememberScalingLazyListState(initialCenterItemIndex = 1)
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(
            state = state,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.background(WearCanvasBrush),
        ) {
            item(key = "header") { Header("Sleep timer") }
            when {
                remainingMs != null -> item(key = "status") { Hint(remainingText(remainingMs)) }
                afterTrack -> item(key = "status") { Hint("Stops after this song") }
            }
            item(key = "off") {
                TimerRow(label = "Off", selected = deadline == null && !afterTrack) { WearSleepTimer.cancel() }
            }
            item(key = "after-track") {
                TimerRow(label = "After this song", selected = afterTrack) { WearSleepTimer.startAfterTrack() }
            }
            for (minutes in options) {
                item(key = "min-$minutes") {
                    TimerRow(label = "$minutes minutes", selected = false) { WearSleepTimer.start(minutes) }
                }
            }
        }
    }
}

@Composable
private fun TimerRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Cell(onClick = onClick) {
        Text(
            text = label,
            style = WearType.row,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Text(text = "✓", style = WearType.row, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
        }
    }
}
