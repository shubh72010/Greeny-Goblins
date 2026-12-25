/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear

import org.json.JSONArray
import org.json.JSONObject

/**
 * Shared Wearable Data Layer contract between the JusPlayer phone app (:app)
 * and the Wear OS companion app (:wearos).
 *
 * Pure Kotlin + org.json so both modules and JVM unit tests share exact keys,
 * paths, capability names, and wire codecs with zero duplication.
 */
object WearProtocol {
    const val CAPABILITY_PHONE = "jusplayer_phone"
    const val CAPABILITY_WATCH = "jusplayer_watch"

    const val PATH_NOW_PLAYING = "/jusplayer/now_playing"
    const val PATH_CMD = "/jusplayer/cmd"
    const val PATH_QUEUE_REQ = "/jusplayer/queue_req"
    const val PATH_QUEUE = "/jusplayer/queue"
    const val PATH_OUTPUTS_REQ = "/jusplayer/outputs_req"
    const val PATH_OUTPUTS = "/jusplayer/outputs"
    const val PATH_OUTPUT_SELECT = "/jusplayer/output_select"
    const val PATH_SPEAKER = "/jusplayer/speaker"
    const val PATH_WATCH = "/jusplayer/watch"

    const val CHANNEL_STREAM = "/jusplayer/stream"
    const val CHANNEL_APK = "/jusplayer/apk"

    // DataItem keys for /jusplayer/now_playing
    const val KEY_MEDIA_ID = "id"
    const val KEY_TITLE = "title"
    const val KEY_ARTIST = "artist"
    const val KEY_ALBUM = "album"
    const val KEY_IS_PLAYING = "playing"
    const val KEY_POSITION_MS = "pos_ms"
    const val KEY_DURATION_MS = "dur_ms"
    const val KEY_SPEED = "speed"
    const val KEY_SHUFFLE = "shuffle"
    const val KEY_REPEAT = "repeat"
    const val KEY_LIKED = "liked"
    const val KEY_VOLUME = "vol"
    const val KEY_OUTPUT = "output"
    const val KEY_OUTPUT_TYPE = "output_type"
    const val KEY_WATCH_OUTPUT = "watch_out"
    const val KEY_ART = "art"
    const val KEY_ART_KEY = "art_key"
    const val KEY_SEQ = "seq"
    const val KEY_SENT_AT_MS = "sent_at"

    // Repeat mode values matching Media3 Player.REPEAT_MODE_*
    const val REPEAT_OFF = 0
    const val REPEAT_ONE = 1
    const val REPEAT_ALL = 2

    // Output route types
    const val OUTPUT_PHONE_SPEAKER = "phone_speaker"
    const val OUTPUT_BLUETOOTH = "bluetooth"
    const val OUTPUT_WIRED = "wired"
    const val OUTPUT_USB = "usb"
    const val OUTPUT_HDMI = "hdmi"
    const val OUTPUT_WATCH = "watch"
    const val OUTPUT_OTHER = "other"

    // Playback commands (watch -> phone)
    const val CMD_PLAY = "play"
    const val CMD_PAUSE = "pause"
    const val CMD_TOGGLE = "toggle"
    const val CMD_NEXT = "next"
    const val CMD_PREV = "prev"
    const val CMD_SEEK = "seek"
    const val CMD_PLAY_INDEX = "play_index"
    const val CMD_SHUFFLE = "shuffle"
    const val CMD_REPEAT = "repeat"
    const val CMD_LIKE = "like"
    const val CMD_VOLUME = "volume"
    const val CMD_RESEND = "resend"

    // Watch speaker streaming control (phone <-> watch on PATH_SPEAKER)
    const val SPEAKER_START = "start"
    const val SPEAKER_STOP = "stop"
    const val SPEAKER_PAUSE = "pause"
    const val SPEAKER_RESUME = "resume"
    const val SPEAKER_VOL = "vol"
    const val SPEAKER_SELECT = "select"
    const val SPEAKER_DESELECT = "deselect"
    const val SPEAKER_PLAYING = "playing"
    const val SPEAKER_ENDED = "ended"

    // Watch info & companion update actions on PATH_WATCH
    const val WATCH_PING = "ping"
    const val WATCH_PONG = "pong"
    const val WATCH_OPEN_UPDATE = "open_update"

    const val MAX_QUEUE_ITEMS = 40

    data class QueueItem(
        val index: Int,
        val mediaId: String,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val isCurrent: Boolean,
    )

    data class OutputRoute(
        val id: String,
        val name: String,
        val type: String,
        val isActive: Boolean,
    )

    data class Command(
        val cmd: String,
        val longArg: Long = 0L,
        val floatArg: Float = 0f,
    )

    data class SpeakerMessage(
        val action: String,
        val mediaId: String = "",
        val title: String = "",
        val artist: String = "",
        val mimeType: String = "audio/mp4",
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val playWhenReady: Boolean = true,
        val volume: Float = 0.8f,
    )

    fun encodeCommand(
        cmd: String,
        longArg: Long = 0L,
        floatArg: Float = 0f,
    ): ByteArray =
        JSONObject()
            .put("cmd", cmd)
            .put("l", longArg)
            .put("f", floatArg.toDouble())
            .toString()
            .encodeToByteArray()

    fun decodeCommand(bytes: ByteArray): Command? =
        runCatching {
            val obj = JSONObject(bytes.decodeToString())
            val cmd = obj.optString("cmd", "")
            if (cmd.isBlank()) return null
            Command(
                cmd = cmd,
                longArg = obj.optLong("l", 0L),
                floatArg = obj.optDouble("f", 0.0).toFloat(),
            )
        }.getOrNull()

    fun encodeQueue(items: List<QueueItem>): ByteArray {
        val arr = JSONArray()
        for (item in items.take(MAX_QUEUE_ITEMS)) {
            arr.put(
                JSONObject()
                    .put("i", item.index)
                    .put("id", item.mediaId)
                    .put("t", item.title)
                    .put("a", item.artist)
                    .put("d", item.durationMs)
                    .put("c", item.isCurrent),
            )
        }
        return JSONObject().put("items", arr).toString().encodeToByteArray()
    }

    fun decodeQueue(bytes: ByteArray): List<QueueItem> =
        runCatching {
            val arr = JSONObject(bytes.decodeToString()).optJSONArray("items") ?: return emptyList()
            buildList(arr.length()) {
                for (idx in 0 until arr.length()) {
                    val o = arr.optJSONObject(idx) ?: continue
                    add(
                        QueueItem(
                            index = o.optInt("i", idx),
                            mediaId = o.optString("id", ""),
                            title = o.optString("t", ""),
                            artist = o.optString("a", ""),
                            durationMs = o.optLong("d", 0L),
                            isCurrent = o.optBoolean("c", false),
                        ),
                    )
                }
            }
        }.getOrElse { emptyList() }

    fun encodeOutputs(routes: List<OutputRoute>): ByteArray {
        val arr = JSONArray()
        for (route in routes) {
            arr.put(
                JSONObject()
                    .put("id", route.id)
                    .put("n", route.name)
                    .put("t", route.type)
                    .put("a", route.isActive),
            )
        }
        return JSONObject().put("routes", arr).toString().encodeToByteArray()
    }

    fun decodeOutputs(bytes: ByteArray): List<OutputRoute> =
        runCatching {
            val arr = JSONObject(bytes.decodeToString()).optJSONArray("routes") ?: return emptyList()
            buildList(arr.length()) {
                for (idx in 0 until arr.length()) {
                    val o = arr.optJSONObject(idx) ?: continue
                    add(
                        OutputRoute(
                            id = o.optString("id", ""),
                            name = o.optString("n", ""),
                            type = o.optString("t", OUTPUT_OTHER),
                            isActive = o.optBoolean("a", false),
                        ),
                    )
                }
            }
        }.getOrElse { emptyList() }

    fun encodeSpeakerMessage(msg: SpeakerMessage): ByteArray =
        JSONObject()
            .put("act", msg.action)
            .put("id", msg.mediaId)
            .put("t", msg.title)
            .put("a", msg.artist)
            .put("m", msg.mimeType)
            .put("pos", msg.positionMs)
            .put("dur", msg.durationMs)
            .put("play", msg.playWhenReady)
            .put("vol", msg.volume.toDouble())
            .toString()
            .encodeToByteArray()

    fun decodeSpeakerMessage(bytes: ByteArray): SpeakerMessage? =
        runCatching {
            val o = JSONObject(bytes.decodeToString())
            val action = o.optString("act", "")
            if (action.isBlank()) return null
            SpeakerMessage(
                action = action,
                mediaId = o.optString("id", ""),
                title = o.optString("t", ""),
                artist = o.optString("a", ""),
                mimeType = o.optString("m", "audio/mp4"),
                positionMs = o.optLong("pos", 0L),
                durationMs = o.optLong("dur", 0L),
                playWhenReady = o.optBoolean("play", true),
                volume = o.optDouble("vol", 0.8).toFloat(),
            )
        }.getOrNull()

    fun encodeWatchPing(
        action: String,
        versionName: String = "",
        versionCode: Long = 0L,
        nodeName: String = "",
    ): ByteArray =
        JSONObject()
            .put("act", action)
            .put("vn", versionName)
            .put("vc", versionCode)
            .put("node", nodeName)
            .toString()
            .encodeToByteArray()

    fun decodeWatchPing(bytes: ByteArray): Triple<String, String, Long>? =
        runCatching {
            val o = JSONObject(bytes.decodeToString())
            val act = o.optString("act", "")
            if (act.isBlank()) return null
            Triple(act, o.optString("vn", ""), o.optLong("vc", 0L))
        }.getOrNull()
}
