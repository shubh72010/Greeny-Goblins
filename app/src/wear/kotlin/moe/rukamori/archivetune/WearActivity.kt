// Ported from BitChord for Wear OS (https://github.com/kushagrasinghx/BitChord) — GPL-3.0.
// Structure (ambient observer, LocalAmbient) is theirs; the service binding is
// JusPlayer TV's, over its own MusicService instead of a phone link.
package moe.rukamori.archivetune

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.wear.ambient.AmbientLifecycleObserver
import dagger.hilt.android.AndroidEntryPoint
import moe.rukamori.archivetune.data.listentogether.JamInviteLink
import moe.rukamori.archivetune.data.settings.AppSettings
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.playback.MusicService
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.PlayerDeepLink
import moe.rukamori.archivetune.playback.PlayerState
import moe.rukamori.archivetune.playback.WearPlayerBridge
import moe.rukamori.archivetune.ui.MainViewModel
import moe.rukamori.archivetune.ui.wear.WearApp
import moe.rukamori.archivetune.ui.wear.player.Ambient
import moe.rukamori.archivetune.ui.wear.player.LocalAmbient
import moe.rukamori.archivetune.ui.wear.theme.JusPlayerWearTheme
import javax.inject.Inject

/**
 * Dedicated Wear OS activity. Launched via `android.intent.category.LAUNCHER`
 * on the watch, mirroring TvActivity on TV.
 */
@AndroidEntryPoint
class WearActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @Inject
    lateinit var database: MusicDatabase

    private var bridge by mutableStateOf<WearPlayerBridge?>(null)
    private var isBound = false
    private val ambient = mutableStateOf(Ambient())

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is MusicService.MusicBinder) {
                val connection = PlayerConnection(this@WearActivity, service, database, lifecycleScope)
                bridge = WearPlayerBridge(connection, lifecycleScope)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            bridge = null
        }
    }

    /**
     * Always-on, as BitChord's watch app does it: the activity stays up when
     * the screen dims instead of handing back to the watch face, and draws
     * the ambient player until it wakes.
     */
    private val ambientObserver by lazy {
        AmbientLifecycleObserver(
            this,
            object : AmbientLifecycleObserver.AmbientLifecycleCallback {
                override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
                    ambient.value = Ambient(
                        active = true,
                        burnInProtection = ambientDetails.burnInProtectionRequired,
                        lowBit = ambientDetails.deviceHasLowBitAmbient,
                    )
                }

                override fun onUpdateAmbient() {
                    ambient.value = ambient.value.copy(tick = ambient.value.tick + 1)
                }

                override fun onExitAmbient() {
                    ambient.value = Ambient()
                }
            },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        lifecycle.addObserver(ambientObserver)
        // The media notification while playing. Asked once; a "no" only costs that.
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }

        setContent {
            JusPlayerWearTheme {
                CompositionLocalProvider(LocalAmbient provides ambient.value) {
                    val currentBridge = bridge
                    val playerState = if (currentBridge != null) {
                        currentBridge.rememberPlayerState()
                    } else {
                        PlayerState()
                    }
                    WearApp(
                        viewModel = viewModel,
                        bridge = currentBridge,
                        playerState = playerState,
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        isBound = bindService(
            Intent(this, MusicService::class.java),
            serviceConnection,
            Context.BIND_AUTO_CREATE,
        )
    }

    override fun onStop() {
        runCatching { bridge?.connection?.dispose() }
        bridge = null
        if (isBound) {
            runCatching { unbindService(serviceConnection) }
            isBound = false
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeLinks(intent)
    }

    private fun consumeLinks(intent: Intent) {
        PlayerDeepLink.consume(intent)
        JamInviteLink.consume(intent)
    }

    // No pause-on-finish here, unlike TvActivity: on a watch the media session
    // notification is the player, and closing to the watch face keeps music going.
}
