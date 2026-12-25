package moe.rukamori.archivetune.ui.tv.auth

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.ui.tv.data.TvTrack
import moe.rukamori.archivetune.ui.tv.data.toTvTrack
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean

data class TvRemoteStatus(
    val isPlaying: Boolean,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val currentPositionMs: Long,
    val durationMs: Long,
)

object TvAuthServer {
    private const val TAG = "TvAuthServer"
    private const val DEFAULT_PORT = 8765

    private var serverSocket: ServerSocket? = null
    private val isRunning = AtomicBoolean(false)
    private val scope = CoroutineScope(Dispatchers.IO)

    var statusProvider: (() -> TvRemoteStatus)? = null
    var onPlayPauseAction: (() -> Unit)? = null
    var onNextAction: (() -> Unit)? = null
    var onPreviousAction: (() -> Unit)? = null
    var onSeekAction: ((Long) -> Unit)? = null
    var onPlayTrackAction: ((TvTrack) -> Unit)? = null
    var onKeyAction: ((String) -> Unit)? = null

    fun getLocalIpAddress(): String? {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            var fallbackIp: String? = null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (iface.isLoopback || !iface.isUp) continue
                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")) {
                            return host
                        }
                        if (fallbackIp == null) fallbackIp = host
                    }
                }
            }
            return fallbackIp
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to resolve local IP")
        }
        return null
    }

    suspend fun start(
        onCookieReceived: ((String) -> Unit)? = null,
    ): Pair<Int, String>? = withContext(Dispatchers.IO) {
        stop()

        val ip = getLocalIpAddress() ?: return@withContext null
        try {
            val socket = try {
                ServerSocket(DEFAULT_PORT)
            } catch (_: Exception) {
                ServerSocket(0)
            }
            serverSocket = socket
            isRunning.set(true)
            val port = socket.localPort

            Thread {
                while (isRunning.get() && !socket.isClosed) {
                    try {
                        val client = socket.accept()
                        handleClient(client, onCookieReceived)
                    } catch (_: Exception) {
                        if (!isRunning.get()) break
                    }
                }
            }.start()

            Pair(port, ip)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to start TV server")
            null
        }
    }

    fun stop() {
        isRunning.set(false)
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
    }

    private fun handleClient(client: Socket, onCookieReceived: ((String) -> Unit)?) {
        Thread {
            try {
                val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                val writer = PrintWriter(client.getOutputStream(), true)

                val requestLine = reader.readLine() ?: return@Thread
                val parts = requestLine.split(" ")
                val method = parts.getOrNull(0) ?: "GET"
                val rawPath = parts.getOrNull(1) ?: "/"
                val path = rawPath.substringBefore("?")
                val query = if (rawPath.contains("?")) rawPath.substringAfter("?") else ""

                var contentLength = 0
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    if (line.isNullOrBlank()) break
                    if (line!!.startsWith("Content-Length:", ignoreCase = true)) {
                        contentLength = line!!.substringAfter(":").trim().toIntOrNull() ?: 0
                    }
                }

                var requestBody = ""
                if (contentLength > 0) {
                    val bodyChars = CharArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val count = reader.read(bodyChars, read, contentLength - read)
                        if (count <= 0) break
                        read += count
                    }
                    requestBody = String(bodyChars)
                }

                when {
                    path == "/api/status" -> {
                        val status = statusProvider?.invoke()
                            ?: TvRemoteStatus(false, "No Song Playing", "JusPlayer TV", null, 0, 0)
                        val json = JSONObject().apply {
                            put("isPlaying", status.isPlaying)
                            put("title", status.title)
                            put("artist", status.artist)
                            put("artworkUrl", status.artworkUrl ?: "")
                            put("currentPositionMs", status.currentPositionMs)
                            put("durationMs", status.durationMs)
                        }
                        sendJsonResponse(writer, json.toString())
                    }

                    path == "/api/action" -> {
                        val action = if (method == "POST") {
                            parseFormParam(requestBody, "action") ?: parseQueryParam(query, "action")
                        } else {
                            parseQueryParam(query, "action")
                        }
                        when (action) {
                            "play", "pause", "play_pause" -> onPlayPauseAction?.invoke()
                            "next" -> onNextAction?.invoke()
                            "prev", "previous" -> onPreviousAction?.invoke()
                            "seek" -> {
                                val ms = (parseFormParam(requestBody, "ms") ?: parseQueryParam(query, "ms"))?.toLongOrNull() ?: 0L
                                onSeekAction?.invoke(ms)
                            }
                            "key_up", "key_down", "key_left", "key_right", "key_select", "key_back" -> {
                                onKeyAction?.invoke(action)
                            }
                        }
                        sendJsonResponse(writer, """{"success":true}""")
                    }

                    path == "/api/search" -> {
                        val q = parseQueryParam(query, "q") ?: ""
                        if (q.isBlank()) {
                            sendJsonResponse(writer, "[]")
                        } else {
                            scope.launch {
                                val items = YouTube.search(q, YouTube.SearchFilter.FILTER_SONG)
                                    .map { it.items }
                                    .getOrDefault(emptyList())
                                val arr = JSONArray()
                                items.filterIsInstance<SongItem>().take(15).forEach { song ->
                                    arr.put(
                                        JSONObject().apply {
                                            put("videoId", song.id)
                                            put("title", song.title)
                                            put("subtitle", song.artists.joinToString(", ") { it.name })
                                            put("thumbnailUrl", song.thumbnail)
                                        },
                                    )
                                }
                                sendJsonResponse(writer, arr.toString())
                            }
                        }
                    }

                    path == "/api/play" -> {
                        val videoId = parseFormParam(requestBody, "videoId") ?: parseQueryParam(query, "videoId")
                        val title = parseFormParam(requestBody, "title") ?: parseQueryParam(query, "title") ?: "Track"
                        val artist = parseFormParam(requestBody, "artist") ?: parseQueryParam(query, "artist") ?: ""
                        val thumb = parseFormParam(requestBody, "thumbnailUrl") ?: parseQueryParam(query, "thumbnailUrl")

                        if (!videoId.isNullOrBlank()) {
                            onPlayTrackAction?.invoke(
                                TvTrack(
                                    id = videoId,
                                    title = title,
                                    artist = artist,
                                    artworkUrl = thumb,
                                ),
                            )
                        }
                        sendJsonResponse(writer, """{"success":true}""")
                    }

                    path == "/submit" && method == "POST" -> {
                        val cookieValue = parseCookieFromBody(requestBody)
                        if (!cookieValue.isNullOrBlank()) {
                            onCookieReceived?.invoke(cookieValue)
                            sendHtmlResponse(writer, getSuccessHtml())
                        } else {
                            sendHtmlResponse(writer, getAuthHtml(error = "No cookie detected. Please follow the instructions."))
                        }
                    }

                    path == "/remote" -> {
                        sendHtmlResponse(writer, getRemoteControlHtml())
                    }

                    else -> {
                        sendHtmlResponse(writer, getAuthHtml())
                    }
                }
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Client error in TvAuthServer")
            } finally {
                try { client.close() } catch (_: Exception) {}
            }
        }.start()
    }

    private fun sendJsonResponse(writer: PrintWriter, json: String) {
        writer.print("HTTP/1.1 200 OK\r\n")
        writer.print("Content-Type: application/json; charset=utf-8\r\n")
        writer.print("Access-Control-Allow-Origin: *\r\n")
        writer.print("Content-Length: ${json.toByteArray().size}\r\n")
        writer.print("\r\n")
        writer.print(json)
        writer.flush()
    }

    private fun sendHtmlResponse(writer: PrintWriter, html: String) {
        writer.print("HTTP/1.1 200 OK\r\n")
        writer.print("Content-Type: text/html; charset=utf-8\r\n")
        writer.print("Content-Length: ${html.toByteArray().size}\r\n")
        writer.print("\r\n")
        writer.print(html)
        writer.flush()
    }

    private fun parseFormParam(body: String, param: String): String? {
        val pairs = body.split("&")
        for (pair in pairs) {
            val idx = pair.indexOf("=")
            if (idx > 0) {
                val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                if (key == param) {
                    return URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                }
            }
        }
        return null
    }

    private fun parseQueryParam(query: String, param: String): String? = parseFormParam(query, param)

    private fun parseCookieFromBody(body: String): String? {
        return parseFormParam(body, "cookie")?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun getRemoteControlHtml(): String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<title>JusPlayer TV Remote</title>
<style>
* { box-sizing: border-box; margin: 0; padding: 0; font-family: -apple-system, BlinkMacSystemFont, sans-serif; }
body { background: #0A0A0E; color: #FFFFFF; padding: 20px 16px; display: flex; flex-direction: column; align-items: center; min-height: 100vh; }
.header { text-align: center; margin-bottom: 20px; width: 100%; max-width: 440px; }
.header h1 { font-size: 20px; font-weight: 800; letter-spacing: -0.4px; }
.header p { font-size: 13px; color: #888; margin-top: 2px; }
.card { width: 100%; max-width: 440px; background: rgba(255,255,255,0.06); border: 1px solid rgba(255,255,255,0.12); border-radius: 22px; padding: 18px; margin-bottom: 16px; }
.now-playing { display: flex; align-items: center; gap: 14px; }
.art { width: 64px; height: 64px; border-radius: 12px; background: #222; object-fit: cover; flex-shrink: 0; }
.info { overflow: hidden; flex: 1; }
.title { font-size: 16px; font-weight: 700; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.artist { font-size: 13px; color: #AAA; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; margin-top: 3px; }
.controls { display: flex; justify-content: space-around; align-items: center; margin-top: 18px; }
.btn-ctrl { background: rgba(255,255,255,0.1); border: none; color: #FFF; width: 52px; height: 52px; border-radius: 50%; font-size: 20px; cursor: pointer; display: flex; align-items: center; justify-content: center; }
.btn-play { background: #FA2D48; width: 64px; height: 64px; font-size: 24px; }
.dpad { display: grid; grid-template-columns: repeat(3, 64px); grid-template-rows: repeat(3, 56px); gap: 8px; justify-content: center; margin: 6px auto; }
.dpad-btn { background: rgba(255,255,255,0.09); border: 1px solid rgba(255,255,255,0.14); border-radius: 14px; color: #FFF; font-size: 18px; font-weight: 600; cursor: pointer; }
.dpad-ok { background: #FA2D48; border-color: transparent; }
.search-row { display: flex; gap: 8px; }
input { flex: 1; height: 44px; background: rgba(0,0,0,0.45); border: 1px solid rgba(255,255,255,0.2); border-radius: 12px; color: #FFF; padding: 0 12px; font-size: 14px; outline: none; }
.btn-go { height: 44px; padding: 0 16px; border-radius: 12px; border: none; background: #FA2D48; color: #FFF; font-weight: 700; cursor: pointer; }
.result-item { display: flex; align-items: center; gap: 10px; padding: 8px; border-radius: 10px; cursor: pointer; margin-top: 8px; background: rgba(255,255,255,0.04); }
.result-thumb { width: 42px; height: 42px; border-radius: 8px; object-fit: cover; background: #222; }
.result-title { font-size: 14px; font-weight: 600; }
.result-sub { font-size: 12px; color: #AAA; }
</style>
</head>
<body>
<div class="header">
  <h1>JusPlayer TV Remote</h1>
  <p>Control playback on your TV</p>
</div>
<div class="card">
  <div class="now-playing">
    <img id="artImg" class="art" src="" />
    <div class="info">
      <div id="trackTitle" class="title">Not Playing</div>
      <div id="trackArtist" class="artist">Connected to JusPlayer TV</div>
    </div>
  </div>
  <div class="controls">
    <button class="btn-ctrl" onclick="act('prev')">⏮</button>
    <button id="playBtn" class="btn-ctrl btn-play" onclick="act('play_pause')">▶</button>
    <button class="btn-ctrl" onclick="act('next')">⏭</button>
  </div>
</div>
<div class="card">
  <div class="dpad">
    <div></div><button class="dpad-btn" onclick="act('key_up')">▲</button><div></div>
    <button class="dpad-btn" onclick="act('key_left')">◀</button><button class="dpad-btn dpad-ok" onclick="act('key_select')">OK</button><button class="dpad-btn" onclick="act('key_right')">▶</button>
    <button class="dpad-btn" onclick="act('key_back')">BACK</button><button class="dpad-btn" onclick="act('key_down')">▼</button><div></div>
  </div>
</div>
<div class="card">
  <div class="search-row">
    <input id="qInput" placeholder="Search YouTube Music..." />
    <button class="btn-go" onclick="search()">Search</button>
  </div>
  <div id="sResults"></div>
</div>
<script>
function act(a) { fetch('/api/action?action=' + a, { method: 'POST' }); }
function updateStatus() {
  fetch('/api/status').then(r => r.json()).then(data => {
    document.getElementById('trackTitle').innerText = data.title || "Not Playing";
    document.getElementById('trackArtist').innerText = data.artist || "JusPlayer TV";
    document.getElementById('playBtn').innerText = data.isPlaying ? "⏸" : "▶";
    if (data.artworkUrl) document.getElementById('artImg').src = data.artworkUrl;
  }).catch(()=>{});
}
function search() {
  const q = document.getElementById('qInput').value;
  if (!q) return;
  fetch('/api/search?q=' + encodeURIComponent(q)).then(r => r.json()).then(items => {
    const c = document.getElementById('sResults'); c.innerHTML = '';
    items.forEach(item => {
      const div = document.createElement('div'); div.className = 'result-item';
      div.innerHTML = '<img class="result-thumb" src="' + (item.thumbnailUrl||'') + '" /><div class="info"><div class="result-title"></div><div class="result-sub"></div></div>';
      div.querySelector('.result-title').textContent = item.title;
      div.querySelector('.result-sub').textContent = item.subtitle;
      div.onclick = () => { fetch('/api/play?videoId=' + encodeURIComponent(item.videoId) + '&title=' + encodeURIComponent(item.title) + '&artist=' + encodeURIComponent(item.subtitle) + '&thumbnailUrl=' + encodeURIComponent(item.thumbnailUrl), { method: 'POST' }); };
      c.appendChild(div);
    });
  });
}
setInterval(updateStatus, 1500);
updateStatus();
</script>
</body>
</html>
""".trimIndent()

    private fun getAuthHtml(error: String? = null): String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>JusPlayer TV • Sign In</title>
<style>
* { box-sizing: border-box; margin: 0; padding: 0; }
body { background: #08080B; color: #FFF; font-family: -apple-system, BlinkMacSystemFont, sans-serif; padding: 24px 16px; display: flex; flex-direction: column; align-items: center; }
.card { width: 100%; max-width: 460px; background: rgba(255,255,255,0.08); border: 1px solid rgba(255,255,255,0.14); border-radius: 24px; padding: 24px; margin-bottom: 20px; }
.btn-google { width: 100%; height: 52px; background: #FFFFFF; color: #000; border: none; border-radius: 16px; font-size: 16px; font-weight: 700; cursor: pointer; text-decoration: none; display: flex; align-items: center; justify-content: center; margin-top: 14px; }
.btn-primary { width: 100%; height: 50px; background: #FA2D48; color: #FFF; border: none; border-radius: 14px; font-size: 16px; font-weight: bold; cursor: pointer; margin-top: 12px; }
textarea { width: 100%; height: 90px; background: rgba(0,0,0,0.5); border: 1px solid rgba(255,255,255,0.2); border-radius: 14px; color: #FFF; padding: 12px; font-size: 13px; font-family: monospace; margin-top: 10px; outline: none; }
</style>
</head>
<body>
<div class="card" style="text-align: center;">
  <h1 style="font-size: 22px; font-weight: 800; margin-bottom: 6px;">Sign In to JusPlayer TV</h1>
  <p style="font-size: 14px; color: #A0A0AB;">Fast sign in from your phone</p>
  <a href="https://music.youtube.com" target="_blank" class="btn-google">Open YouTube Music on Phone</a>
</div>
<div class="card">
  <h2 style="font-size: 17px; font-weight: bold; margin-bottom: 8px;">Paste Session Cookie</h2>
  <p style="font-size: 13px; color: #AAA;">Paste your YouTube Music cookie below to sign in on TV:</p>
  ${if (error != null) "<div style='color:#FF375F;font-size:13px;margin-top:8px;'>$error</div>" else ""}
  <form action="/submit" method="POST">
    <textarea name="cookie" placeholder="Paste SAPISID / Session Cookie here..."></textarea>
    <button type="submit" class="btn-primary">Connect Account to TV</button>
  </form>
</div>
</body>
</html>
""".trimIndent()

    private fun getSuccessHtml(): String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>JusPlayer TV • Connected</title>
<style>
body { background: #08080B; color: #FFF; font-family: -apple-system, sans-serif; display: flex; flex-direction: column; align-items: center; justify-content: center; min-height: 100vh; padding: 20px; text-align: center; }
.card { background: rgba(255,255,255,0.08); border: 1px solid rgba(255,255,255,0.15); border-radius: 24px; padding: 32px; max-width: 380px; }
.btn { display: inline-block; background: #FA2D48; color: #FFF; padding: 12px 24px; border-radius: 14px; text-decoration: none; font-weight: bold; margin-top: 18px; }
</style>
</head>
<body>
<div class="card">
  <h1 style="font-size: 22px; font-weight: bold; margin-bottom: 8px;">Paired Successfully</h1>
  <p style="font-size: 14px; color: #AAA;">Your JusPlayer TV session is now connected.</p>
  <a href="/remote" class="btn">Open TV Remote</a>
</div>
</body>
</html>
""".trimIndent()
}
