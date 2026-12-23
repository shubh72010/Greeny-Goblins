package moe.rukamori.archivetune

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.IBinder
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.lifecycleScope
import com.valentinilk.shimmer.LocalShimmerTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.auth.YouTubeLoginRepository
import moe.rukamori.archivetune.constants.AppFontPreference
import moe.rukamori.archivetune.constants.CustomFontUriKey
import moe.rukamori.archivetune.constants.CustomThemeColorKey
import moe.rukamori.archivetune.constants.DarkModeKey
import moe.rukamori.archivetune.constants.DisableAnimationsKey
import moe.rukamori.archivetune.constants.DisableScreenshotKey
import moe.rukamori.archivetune.constants.EnableHapticFeedbackKey
import moe.rukamori.archivetune.constants.FontPreferenceKey
import moe.rukamori.archivetune.constants.ForceHighRefreshRateKey
import moe.rukamori.archivetune.constants.LiquidGlassEnabledKey
import moe.rukamori.archivetune.constants.PureBlackKey
import moe.rukamori.archivetune.constants.UpdateChannel
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.playback.DownloadUtil
import moe.rukamori.archivetune.playback.MusicService
import moe.rukamori.archivetune.playback.MusicService.MusicBinder
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.ui.component.BottomSheetMenu
import moe.rukamori.archivetune.ui.component.BottomSheetPage
import moe.rukamori.archivetune.ui.component.BottomSheetPageState
import moe.rukamori.archivetune.ui.component.GlassEffectConfig
import moe.rukamori.archivetune.ui.component.LocalAppBackdrop
import moe.rukamori.archivetune.ui.component.LocalBottomSheetPageState
import moe.rukamori.archivetune.ui.component.LocalGlassEffectConfig
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.component.MenuState
import moe.rukamori.archivetune.ui.component.backdrop.backdrops.rememberLayerBackdrop
import moe.rukamori.archivetune.ui.component.shimmer.ShimmerTheme
import moe.rukamori.archivetune.ui.screens.settings.DarkMode
import moe.rukamori.archivetune.ui.theme.ArchiveTuneTheme
import moe.rukamori.archivetune.ui.theme.DefaultThemeColor
import moe.rukamori.archivetune.ui.theme.ThemeSeedPaletteCodec
import moe.rukamori.archivetune.ui.tv.TvApp
import moe.rukamori.archivetune.ui.tv.display.TvRefreshRateController
import moe.rukamori.archivetune.ui.tv.theme.JusPlayerTvTheme
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.utils.SyncUtils
import moe.rukamori.archivetune.utils.Updater
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.rememberEnumPreference
import moe.rukamori.archivetune.utils.rememberPreference
import javax.inject.Inject

@AndroidEntryPoint
class TvActivity : ComponentActivity() {

    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var downloadUtil: DownloadUtil

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var loginRepository: YouTubeLoginRepository

    private var playerConnection by mutableStateOf<PlayerConnection?>(null)
    private var isMusicServiceBound = false
    private var latestVersionName by mutableStateOf(BuildConfig.VERSION_NAME)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            isMusicServiceBound = true
            if (service is MusicBinder) {
                playerConnection = PlayerConnection(this@TvActivity, service, database, lifecycleScope)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            isMusicServiceBound = false
            playerConnection?.dispose()
            playerConnection = null
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { startService(Intent(this, MusicService::class.java)) }
        isMusicServiceBound = runCatching {
            bindService(Intent(this, MusicService::class.java), serviceConnection, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
    }

    override fun onStop() {
        if (isMusicServiceBound) {
            runCatching { unbindService(serviceConnection) }
            isMusicServiceBound = false
        }
        super.onStop()
    }

    override fun onDestroy() {
        playerConnection?.dispose()
        playerConnection = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )

        TvRefreshRateController.refreshCapabilities(this)

        setContent {
            val customThemeColorValue by rememberPreference(CustomThemeColorKey, defaultValue = "default")
            val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.ON)
            val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = true)
            val disableAnimations by rememberPreference(DisableAnimationsKey, defaultValue = false)
            val fontPreference by rememberEnumPreference(FontPreferenceKey, defaultValue = AppFontPreference.DEFAULT)
            val customFontUri by rememberPreference(CustomFontUriKey, defaultValue = "")
            val forceHighRefreshRate by rememberPreference(ForceHighRefreshRateKey, defaultValue = false)
            val disableScreenshot by rememberPreference(DisableScreenshotKey, defaultValue = false)
            val liquidGlassEnabled by rememberPreference(LiquidGlassEnabledKey, defaultValue = true)
            val enableHapticFeedback by rememberPreference(EnableHapticFeedbackKey, defaultValue = true)
            val updateChannel by rememberEnumPreference(
                moe.rukamori.archivetune.constants.UpdateChannelKey,
                defaultValue = defaultUpdateChannel,
            )

            val isSystemInDark = isSystemInDarkTheme()
            val useDarkTheme = if (darkTheme == DarkMode.AUTO) isSystemInDark else darkTheme == DarkMode.ON
            val pureBlack = pureBlackEnabled && useDarkTheme

            val seedPalette = remember(customThemeColorValue) {
                ThemeSeedPaletteCodec.decodeFromPreference(customThemeColorValue)
            }
            val themeColor = remember(customThemeColorValue, seedPalette) {
                seedPalette?.primary ?: when {
                    customThemeColorValue.startsWith("#") -> runCatching {
                        Color(AndroidColor.parseColor(customThemeColorValue))
                    }.getOrElse { DefaultThemeColor }
                    else -> DefaultThemeColor
                }
            }

            DisposableEffect(disableScreenshot) {
                if (disableScreenshot) {
                    window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose {}
            }

            LaunchedEffect(forceHighRefreshRate) {
                TvRefreshRateController.applyPreference(this@TvActivity, forceHighRefreshRate)
            }

            LaunchedEffect(updateChannel) {
                val latest = withContext(Dispatchers.IO) {
                    when (updateChannel) {
                        UpdateChannel.STABLE -> Updater.getLatestVersionName().getOrNull()
                        UpdateChannel.CANARY -> Updater.getLatestCanaryVersionName().getOrNull()
                    }
                }
                if (!latest.isNullOrBlank()) {
                    latestVersionName = latest
                }
            }

            val bottomSheetPageState = remember { BottomSheetPageState() }
            val menuState = remember { MenuState() }
            val glassConfig = remember(liquidGlassEnabled) { GlassEffectConfig(globalEnabled = liquidGlassEnabled) }
            val appBackdrop = rememberLayerBackdrop()
            val baseHaptic = LocalHapticFeedback.current
            val customHaptic = remember(baseHaptic, enableHapticFeedback) {
                object : HapticFeedback {
                    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                        if (enableHapticFeedback) baseHaptic.performHapticFeedback(hapticFeedbackType)
                    }
                }
            }

            ArchiveTuneTheme(
                darkTheme = useDarkTheme,
                pureBlack = pureBlack,
                themeColor = themeColor,
                seedPalette = seedPalette,
                disableAnimations = disableAnimations,
                fontPreference = fontPreference,
                customFontUri = customFontUri,
            ) {
                CompositionLocalProvider(
                    LocalHapticFeedback provides customHaptic,
                    LocalAnimationsDisabled provides disableAnimations,
                    LocalGlassEffectConfig provides glassConfig,
                    LocalAppBackdrop provides appBackdrop,
                    LocalDatabase provides database,
                    LocalPlayerConnection provides playerConnection,
                    LocalPlayerAwareWindowInsets provides WindowInsets(0, 0, 0, 0),
                    LocalDownloadUtil provides downloadUtil,
                    LocalShimmerTheme provides ShimmerTheme,
                    LocalSyncUtils provides syncUtils,
                    LocalBottomSheetPageState provides bottomSheetPageState,
                    LocalMenuState provides menuState,
                ) {
                    JusPlayerTvTheme(pureBlack = pureBlack) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            TvApp(
                                loginRepository = loginRepository,
                                syncUtils = syncUtils,
                                latestVersionName = { latestVersionName },
                                disableAnimations = disableAnimations,
                                onClearUpdateBadge = { latestVersionName = BuildConfig.VERSION_NAME },
                                modifier = Modifier.fillMaxSize(),
                            )
                            BottomSheetMenu(
                                modifier = Modifier.align(Alignment.BottomCenter),
                                state = menuState,
                            )
                            BottomSheetPage(
                                modifier = Modifier.align(Alignment.BottomCenter),
                                state = bottomSheetPageState,
                            )
                        }
                    }
                }
            }
        }
    }
}
