// Minimal LAN sign-in server for the watch, after TV's TvAuthServer: the
// phone opens the page, signs in to YouTube Music, pastes its cookie, done.
package moe.rukamori.archivetune.ui.wear.auth

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean

object WearAuthServer {

    private const val TAG = "WearAuthServer"
    private const val DEFAULT_PORT = 8765

    private var serverSocket: ServerSocket? = null
    private val isRunning = AtomicBoolean(false)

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
            Log.w(TAG, "Failed to resolve local IP", e)
        }
        return null
    }

    suspend fun start(onCookieReceived: (String) -> Unit): Pair<Int, String>? = withContext(Dispatchers.IO) {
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
                        handleClient(socket.accept(), onCookieReceived)
                    } catch (e: Exception) {
                        if (!isRunning.get()) break
                    }
                }
            }.start()
            Pair(port, ip)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start sign-in server", e)
            null
        }
    }

    fun stop() {
        isRunning.set(false)
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
    }

    private fun handleClient(client: Socket, onCookieReceived: (String) -> Unit) {
        Thread {
            try {
                val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                val writer = PrintWriter(client.getOutputStream(), true)
                val requestLine = reader.readLine() ?: return@Thread
                val parts = requestLine.split(" ")
                val method = parts.getOrNull(0) ?: "GET"
                val path = (parts.getOrNull(1) ?: "/").substringBefore("?")
                var contentLength = 0
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    if (line.isNullOrBlank()) break
                    if (line!!.startsWith("Content-Length:", ignoreCase = true)) {
                        contentLength = line!!.substringAfter(":").trim().toIntOrNull() ?: 0
                    }
                }
                var body = ""
                if (contentLength > 0) {
                    val chars = CharArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val count = reader.read(chars, read, contentLength - read)
                        if (count <= 0) break
                        read += count
                    }
                    body = String(chars)
                }
                if (path == "/submit" && method == "POST") {
                    val cookie = parseCookie(body)
                    if (!cookie.isNullOrBlank()) {
                        onCookieReceived(cookie)
                        sendHtml(writer, SUCCESS_HTML)
                    } else {
                        sendHtml(writer, authHtml("No cookie detected — paste it and try again."))
                    }
                } else {
                    sendHtml(writer, authHtml(null))
                }
            } catch (e: Exception) {
                Log.w(TAG, "Client error", e)
            } finally {
                try { client.close() } catch (_: Exception) {}
            }
        }.start()
    }

    private fun parseCookie(body: String): String? {
        for (pair in body.split("&")) {
            val idx = pair.indexOf("=")
            if (idx > 0) {
                val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                if (key == "cookie") {
                    return URLDecoder.decode(pair.substring(idx + 1), "UTF-8").trim().takeIf { it.isNotBlank() }
                }
            }
        }
        return null
    }

    private fun sendHtml(writer: PrintWriter, html: String) {
        writer.print("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n\r\n")
        writer.print(html)
        writer.flush()
    }

    private fun authHtml(error: String?): String = """
        <!DOCTYPE html><html lang="en"><head>
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <title>JusPlayer Watch • Sign In</title>
        <style>
        body { background:#08080B; color:#FFF; font-family:-apple-system,sans-serif; padding:24px 16px; display:flex; flex-direction:column; align-items:center; }
        .card { width:100%; max-width:440px; background:rgba(255,255,255,0.08); border:1px solid rgba(255,255,255,0.14); border-radius:24px; padding:24px; margin-bottom:20px; }
        .btn { width:100%; height:52px; background:#FFF; color:#000; border:none; border-radius:16px; font-size:16px; font-weight:700; display:flex; align-items:center; justify-content:center; text-decoration:none; margin-top:14px; }
        .primary { background:#FA2D48; color:#FFF; height:50px; }
        textarea { width:100%; height:90px; background:rgba(0,0,0,0.5); border:1px solid rgba(255,255,255,0.2); border-radius:14px; color:#FFF; padding:12px; font-size:13px; font-family:monospace; margin-top:10px; }
        .steps { font-size:13px; line-height:1.6; color:#DDD; margin-top:14px; }
        h1 { font-size:21px; margin:0 0 6px; } p { color:#A0A0AB; font-size:14px; margin:0; }
        </style></head><body>
        <div class="card">
          <h1>Sign in to JusPlayer Watch</h1>
          <p>Fast &amp; easy login from your phone</p>
          <div class="steps">
            1. Open YouTube Music below and sign in with your Google Account.<br>
            2. Copy your session cookie (SAPISID etc. — see TV sign-in steps).<br>
            3. Paste it here; the watch signs in by itself.
          </div>
          <a class="btn" href="https://music.youtube.com" target="_blank">Open YouTube Music on Phone</a>
        </div>
        <div class="card">
          <h1 style="font-size:17px;">Session cookie</h1>
          ${if (error != null) "<p style='color:#FF375F;font-size:13px;margin-top:8px;'>$error</p>" else ""}
          <form action="/submit" method="POST">
            <textarea name="cookie" placeholder="Paste SAPISID / session cookie here..."></textarea>
            <button type="submit" class="btn primary" style="border:none;cursor:pointer;">Connect Account to Watch</button>
          </form>
        </div>
        </body></html>
    """.trimIndent()

    private val SUCCESS_HTML = """
        <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1.0"></head>
        <body style="background:#08080B;color:#FFF;font-family:-apple-system,sans-serif;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;text-align:center;">
        <div><div style="font-size:48px;margin-bottom:12px;">✅</div>
        <h1 style="font-size:22px;">Signed in!</h1>
        <p style="color:#AAA;">Your JusPlayer Watch is now connected. You can close this page.</p>
        </div></body></html>
    """.trimIndent()
}
