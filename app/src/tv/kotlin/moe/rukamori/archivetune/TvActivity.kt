package moe.rukamori.archivetune

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import moe.rukamori.archivetune.data.listentogether.JamInviteLink
import moe.rukamori.archivetune.data.settings.AppSettings
import moe.rukamori.archivetune.data.settings.TvSettings
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.playback.MusicService
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.PlayerDeepLink
import moe.rukamori.archivetune.playback.TvPlayerBridge
import moe.rukamori.archivetune.ui.MainViewModel
import moe.rukamori.archivetune.ui.theme.BitChordTheme
import moe.rukamori.archivetune.ui.tv.TvApp
import moe.rukamori.archivetune.ui.tv.display.TvRefreshRateController
import moe.rukamori.archivetune.ui.tv.theme.BitChordTvTheme
import javax.inject.Inject

/**
 * Dedicated TV Activity for Android TV, Google TV, and Fire TV devices.
 * Launched via `android.intent.category.LEANBACK_LAUNCHER`.
 */
@AndroidEntryPoint
class TvActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @Inject
    lateinit var database: MusicDatabase

    private var bridge by mutableStateOf<TvPlayerBridge?>(null)
    private var isBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is MusicService.MusicBinder) {
                val connection = PlayerConnection(this@TvActivity, service, database, lifecycleScope)
                bridge = TvPlayerBridge(connection, lifecycleScope)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            bridge = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TvSettings.init(this)
        AppSettings.init(this)
        // A looping canvas clip at 24 fps is plenty behind the player and spares the TV GPU.
        moe.rukamori.archivetune.ui.player.CanvasPlaybackLimits.maxFrameRate = 24
        TvRefreshRateController.attach(this)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)

        setContent {
            BitChordTvTheme {
                BitChordTheme(darkTheme = true) {
                    val currentBridge = bridge
                    val playerState = if (currentBridge != null) {
                        currentBridge.rememberPlayerState()
                    } else {
                        moe.rukamori.archivetune.playback.PlayerState()
                    }
                    TvApp(
                        viewModel = viewModel,
                        mediaController = currentBridge,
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

    override fun onDestroy() {
        // Closing the app pauses rather than leaving music playing behind the launcher.
        if (isFinishing) {
            runCatching { bridge?.pause() }
        }
        TvRefreshRateController.detach()
        super.onDestroy()
    }
}
