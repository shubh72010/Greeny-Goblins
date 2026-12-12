package moe.rukamori.archivetune.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.constants.AutoLoadMoreKey
import moe.rukamori.archivetune.constants.CrossfadeDurationKey
import moe.rukamori.archivetune.constants.CrossfadeEnabledKey
import moe.rukamori.archivetune.constants.DiscordTokenKey
import moe.rukamori.archivetune.constants.EnableLastFMScrobblingKey
import moe.rukamori.archivetune.constants.EqualizerBandLevelsMbKey
import moe.rukamori.archivetune.constants.EqualizerEnabledKey
import moe.rukamori.archivetune.constants.LastFMUsernameKey
import moe.rukamori.archivetune.constants.ListenBrainzEnabledKey
import moe.rukamori.archivetune.constants.ListenBrainzTokenKey
import moe.rukamori.archivetune.constants.SkipSilenceKey
import moe.rukamori.archivetune.data.lyrics.LyricsSource
import moe.rukamori.archivetune.wear.WatchPlayerConfig
import moe.rukamori.archivetune.playback.EqualizerPreset
import androidx.datastore.preferences.core.edit
import moe.rukamori.archivetune.utils.dataStore

/**
 * TV settings facade. Playback-affecting values are read/written through the
 * app's real DataStore keys (the service observes them); TV-dialog-only values
 * live in the same `bitchord_settings` file under `app_` keys.
 */
object AppSettings {
    val smartFadeEnabled = MutableStateFlow(false)
    val crossfadeSeconds = MutableStateFlow(0)
    val autoplay = MutableStateFlow(true)
    val skipSilence = MutableStateFlow(false)
    val loudnessNormalization = MutableStateFlow(true)
    val preferUsbDac = MutableStateFlow(false)
    val syncedLyrics = MutableStateFlow(true)
    val animatedCanvas = MutableStateFlow(true)
    val showNerdStats = MutableStateFlow(false)
    val reduceAnimation = MutableStateFlow(false)
    val reduceDynamicBlur = MutableStateFlow(false)
    val equalizerEnabled = MutableStateFlow(false)
    val equalizerPreset = MutableStateFlow(EqualizerPreset.FLAT)
    val equalizerBands = MutableStateFlow<List<Float>>(emptyList())
    val repeatMode = MutableStateFlow(0)
    val lyricsSources = MutableStateFlow<Set<LyricsSource>>(emptySet())
    val lyricsSourceOrder = MutableStateFlow<List<LyricsSource>>(LyricsSource.values().toList())
    val prioritizeSyllableSync = MutableStateFlow(false)
    val discordRpcEnabled = MutableStateFlow(false)
    val discordToken = MutableStateFlow("")
    val lastfmEnabled = MutableStateFlow(false)
    val lastfmUsername = MutableStateFlow("")
    val listenBrainzEnabled = MutableStateFlow(false)
    val listenBrainzToken = MutableStateFlow("")

    /** Svartifoss player customisation pushed from the phone (Data Layer). */
    val watchPlayerConfig = MutableStateFlow(WatchPlayerConfig())

    private lateinit var prefs: SharedPreferences
    private var appContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = context.getSharedPreferences("bitchord_settings", Context.MODE_PRIVATE)
        smartFadeEnabled.value = prefs.getBoolean("app_smart_fade", false)
        loudnessNormalization.value = prefs.getBoolean("app_loudness", true)
        preferUsbDac.value = prefs.getBoolean("app_prefer_usb_dac", false)
        syncedLyrics.value = prefs.getBoolean("app_synced_lyrics", true)
        animatedCanvas.value = prefs.getBoolean("app_animated_canvas", true)
        showNerdStats.value = prefs.getBoolean("app_show_nerd_stats", false)
        reduceAnimation.value = prefs.getBoolean("app_reduce_animation", false)
        reduceDynamicBlur.value = prefs.getBoolean("app_reduce_blur", false)
        prioritizeSyllableSync.value = prefs.getBoolean("app_prioritize_syllable", false)
        discordRpcEnabled.value = prefs.getBoolean("app_discord_enabled", false)
        runCatching { equalizerPreset.value = EqualizerPreset.valueOf(prefs.getString("app_eq_preset", "FLAT") ?: "FLAT") }
        lyricsSources.value = prefs.getString("app_lyrics_sources", null)
            ?.split(',')?.mapNotNull { runCatching { LyricsSource.valueOf(it.trim()) }.getOrNull() }?.toSet().orEmpty()
        lyricsSourceOrder.value = LyricsSource.ordered(
            prefs.getString("app_lyrics_order", null)
                ?.split(',')?.mapNotNull { runCatching { LyricsSource.valueOf(it.trim()) }.getOrNull() },
        )
        repeatMode.value = prefs.getInt("app_repeat_mode", 0)
        watchPlayerConfig.value = WatchPlayerConfig.decode(prefs.getString("app_watch_player_config", null))

        scope.launch {
            val ctx = appContext ?: return@launch
            val store = ctx.dataStore.data.first()
            store[CrossfadeDurationKey]?.let { crossfadeSeconds.value = it.toInt() }
            if ((store[CrossfadeDurationKey] ?: 0f) <= 0f) {
                crossfadeSeconds.value = store[CrossfadeDurationKey]?.toInt() ?: 0
            }
            store[AutoLoadMoreKey]?.let { autoplay.value = it }
            store[SkipSilenceKey]?.let { skipSilence.value = it }
            store[EqualizerEnabledKey]?.let { equalizerEnabled.value = it }
            store[EqualizerBandLevelsMbKey]?.let { raw ->
                val levels = raw.trim('[', ']').split(',').mapNotNull { it.trim().toIntOrNull() }
                if (levels.isNotEmpty()) equalizerBands.value = levels.map { it / 100f }
            }
            store[DiscordTokenKey]?.let { discordToken.value = it }
            store[EnableLastFMScrobblingKey]?.let { lastfmEnabled.value = it }
            store[LastFMUsernameKey]?.let { lastfmUsername.value = it }
            store[ListenBrainzEnabledKey]?.let { listenBrainzEnabled.value = it }
            store[ListenBrainzTokenKey]?.let { listenBrainzToken.value = it }
        }
    }

    private fun save(edit: SharedPreferences.Editor.() -> Unit) {
        if (::prefs.isInitialized) prefs.edit().apply(edit).apply()
    }

    private fun writeStore(transform: androidx.datastore.preferences.core.MutablePreferences.() -> Unit) {
        val ctx = appContext ?: return
        scope.launch {
            ctx.dataStore.edit { prefs -> with(prefs) { transform() } }
        }
    }

    fun setSmartFadeEnabled(v: Boolean) { smartFadeEnabled.value = v; save { putBoolean("app_smart_fade", v) } }
    fun setCrossfadeSeconds(v: Int) {
        crossfadeSeconds.value = v
        writeStore { this[CrossfadeDurationKey] = v.toFloat(); this[CrossfadeEnabledKey] = v > 0 }
    }
    fun setAutoplay(v: Boolean) { autoplay.value = v; writeStore { this[AutoLoadMoreKey] = v } }
    fun setSkipSilence(v: Boolean) { skipSilence.value = v; writeStore { this[SkipSilenceKey] = v } }
    fun setLoudnessNormalization(v: Boolean) { loudnessNormalization.value = v; save { putBoolean("app_loudness", v) } }
    fun setPreferUsbDac(v: Boolean) { preferUsbDac.value = v; save { putBoolean("app_prefer_usb_dac", v) } }
    fun setSyncedLyrics(v: Boolean) { syncedLyrics.value = v; save { putBoolean("app_synced_lyrics", v) } }
    fun setAnimatedCanvas(v: Boolean) { animatedCanvas.value = v; save { putBoolean("app_animated_canvas", v) } }
    fun setShowNerdStats(v: Boolean) { showNerdStats.value = v; save { putBoolean("app_show_nerd_stats", v) } }
    fun setReduceAnimation(v: Boolean) { reduceAnimation.value = v; save { putBoolean("app_reduce_animation", v) } }
    fun setReduceDynamicBlur(v: Boolean) { reduceDynamicBlur.value = v; save { putBoolean("app_reduce_blur", v) } }
    fun setEqualizerEnabled(v: Boolean) { equalizerEnabled.value = v; writeStore { this[EqualizerEnabledKey] = v } }
    fun setEqualizerPreset(v: EqualizerPreset) { equalizerPreset.value = v; save { putString("app_eq_preset", v.name) } }
    fun setEqualizerBands(v: List<Float>) {
        equalizerBands.value = v
        val mb = v.map { (it * 100).toInt() }
        writeStore { this[EqualizerBandLevelsMbKey] = mb.joinToString(",", "[", "]") }
    }
    fun setRepeatMode(v: Int) { repeatMode.value = v; save { putInt("app_repeat_mode", v) } }
    fun setLyricsSources(v: Set<LyricsSource>) {
        lyricsSources.value = v
        save { putString("app_lyrics_sources", v.joinToString(",") { it.name }) }
    }
    fun setLyricsSourceOrder(v: List<LyricsSource>) {
        lyricsSourceOrder.value = v
        save { putString("app_lyrics_order", v.joinToString(",") { it.name }) }
    }
    fun resetLyricsSourceSettings() {
        lyricsSources.value = emptySet()
        lyricsSourceOrder.value = LyricsSource.values().toList()
        save { remove("app_lyrics_sources"); remove("app_lyrics_order") }
    }
    fun setPrioritizeSyllableSync(v: Boolean) { prioritizeSyllableSync.value = v; save { putBoolean("app_prioritize_syllable", v) } }
    fun setDiscordRpcEnabled(v: Boolean) { discordRpcEnabled.value = v; save { putBoolean("app_discord_enabled", v) } }
    fun setDiscordToken(v: String?) { discordToken.value = v.orEmpty(); writeStore { this[DiscordTokenKey] = v ?: "" } }
    fun setLastfmEnabled(v: Boolean) { lastfmEnabled.value = v; writeStore { this[EnableLastFMScrobblingKey] = v } }
    fun setLastfmUsername(v: String?) { lastfmUsername.value = v.orEmpty(); if (v != null) writeStore { this[LastFMUsernameKey] = v } }
    fun setListenBrainzEnabled(v: Boolean) { listenBrainzEnabled.value = v; writeStore { this[ListenBrainzEnabledKey] = v } }
    fun setListenBrainzToken(v: String?) { listenBrainzToken.value = v.orEmpty(); if (v != null) writeStore { this[ListenBrainzTokenKey] = v } }

    /** Config pushed from the phone; initializes prefs if the listener started the process. */
    fun applyWatchPlayerConfig(context: Context, json: String) {
        if (!::prefs.isInitialized) init(context)
        val config = WatchPlayerConfig.decode(json)
        watchPlayerConfig.value = config
        save { putString("app_watch_player_config", config.toJson()) }
    }
}
