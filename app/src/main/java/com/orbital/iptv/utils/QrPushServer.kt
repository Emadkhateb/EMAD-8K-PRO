package com.orbital.iptv.utils

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import kotlin.concurrent.thread

class QrPushServer(
    private val port: Int = 8765,
    private val onCredentialsReceived: (name: String, url: String, user: String, pass: String) -> Unit
) {
    private var serverSocket: ServerSocket? = null
    @Volatile private var running = false

    fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val ip = addr.hostAddress ?: continue
                        if (!ip.startsWith("169.254")) return ip
                    }
                }
            }
        } catch (_: Exception) {}
        return "127.0.0.1"
    }

    fun getServerUrl(): String = "http://${getLocalIpAddress()}:$port"

    fun start() {
        if (running) return
        running = true
        thread(isDaemon = true) {
            try {
                serverSocket = ServerSocket(port)
                while (running) {
                    val client = serverSocket?.accept() ?: break
                    thread(isDaemon = true) { handleClient(client) }
                }
            } catch (_: Exception) {}
        }
    }

    fun stop() {
        running = false
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 5000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), "UTF-8"))
            val requestLine = reader.readLine() ?: return
            var contentLength = 0
            var line: String?
            while (reader.readLine().also { line = it } != null && line!!.isNotEmpty()) {
                if (line!!.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line!!.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            if (requestLine.startsWith("POST")) {
                val bodyChars = CharArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val r = reader.read(bodyChars, readTotal, contentLength - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
                val body = String(bodyChars, 0, readTotal)
                val params = parseForm(body)
                val mode = params["mode"] ?: "m3u"
                var name = params["name"]?.trim().orEmpty().ifEmpty { "EMAD 8K PRO" }
                var url = ""
                var user = ""
                var pass = ""

                if (mode == "m3u") {
                    val m3u = params["m3u"]?.trim().orEmpty()
                    val parsed = parseM3uUrl(m3u)
                    if (parsed != null) {
                        url = parsed.first
                        user = parsed.second
                        pass = parsed.third
                    }
                } else {
                    url = params["url"]?.trim().orEmpty()
                    user = params["user"]?.trim().orEmpty()
                    pass = params["pass"]?.trim().orEmpty()
                }

                val out = socket.getOutputStream()
                if (url.isNotEmpty() && user.isNotEmpty() && pass.isNotEmpty()) {
                    onCredentialsReceived(name, url, user, pass)
                    val html = successHtml()
                    val bytes = html.toByteArray(Charsets.UTF_8)
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n\r\n".toByteArray())
                    out.write(bytes)
                } else {
                    val html = formHtml("الرابط أو البيانات غير مكتملة، تأكد من صحة رابط M3U أو بيانات Xtream.")
                    val bytes = html.toByteArray(Charsets.UTF_8)
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n\r\n".toByteArray())
                    out.write(bytes)
                }
                out.flush()
            } else {
                val html = formHtml(null)
                val bytes = html.toByteArray(Charsets.UTF_8)
                val out = socket.getOutputStream()
                out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n\r\n".toByteArray())
                out.write(bytes)
                out.flush()
            }
        } catch (_: Exception) {
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun parseForm(body: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (pair in body.split("&")) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                map[k] = v
            }
        }
        return map
    }

    companion object {
        fun parseM3uUrl(rawUrl: String): Triple<String, String, String>? {
            return try {
                val clean = rawUrl.trim()
                val uri = Uri.parse(clean)
                val scheme = uri.scheme ?: return null
                val host = uri.host ?: return null
                val portPart = if (uri.port != -1) ":${uri.port}" else ""
                val server = "$scheme://$host$portPart"
                val user = uri.getQueryParameter("username") ?: return null
                val pass = uri.getQueryParameter("password") ?: return null
                Triple(server, user, pass)
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun formHtml(error: String?): String = """
<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>EMAD 8K PRO - إرسال الاشتراك</title>
<style>
  body{margin:0;font-family:sans-serif;background:linear-gradient(135deg,#1E0B3B,#2E1065);color:#fff;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:16px}
  .card{width:100%;max-width:440px;background:rgba(46,16,101,0.92);border:1.5px solid #38BDF8;border-radius:20px;padding:24px;box-shadow:0 12px 35px rgba(0,0,0,0.5)}
  h2{margin:0 0 6px;color:#fff;text-align:center}
  p.sub{margin:0 0 18px;color:#BAE6FD;text-align:center;font-size:13px}
  .tabs{display:flex;gap:8px;margin-bottom:16px}
  .tab{flex:1;padding:10px;border-radius:12px;border:1px solid #38BDF8;background:transparent;color:#fff;font-weight:bold;cursor:pointer}
  .tab.active{background:linear-gradient(90deg,#0284C7,#7C3AED);border-color:#fff}
  label{display:block;margin:10px 0 5px;color:#BAE6FD;font-size:13px}
  input,textarea{width:100%;box-sizing:border-box;padding:12px;border-radius:12px;border:1px solid #7C3AED;background:#1E1B4B;color:#fff;font-size:14px}
  button.submit{width:100%;margin-top:18px;padding:14px;border-radius:14px;border:1.5px solid #fff;background:linear-gradient(90deg,#0284C7,#7C3AED);color:#fff;font-size:16px;font-weight:bold;cursor:pointer}
  .err{background:#7F1D1D;color:#FECACA;padding:10px;border-radius:10px;margin-bottom:12px;font-size:13px;text-align:center}
</style>
<script>
function setMode(m){
  document.getElementById('mode').value=m;
  document.getElementById('m3uBox').style.display=(m==='m3u')?'block':'none';
  document.getElementById('xtBox').style.display=(m==='xtream')?'block':'none';
  document.getElementById('t1').className=(m==='m3u')?'tab active':'tab';
  document.getElementById('t2').className=(m==='xtream')?'tab active':'tab';
}
</script>
</head>
<body>
<div class="card">
  <h2>EMAD 8K PRO</h2>
  <p class="sub">أرسل رابط M3U أو بيانات Xtream مباشرةً إلى التلفاز</p>
  ${if (error != null) "<div class='err'>$error</div>" else ""}
  <form method="POST">
    <input type="hidden" id="mode" name="mode" value="m3u">
    <div class="tabs">
      <button type="button" id="t1" class="tab active" onclick="setMode('m3u')">رابط M3U</button>
      <button type="button" id="t2" class="tab" onclick="setMode('xtream')">Xtream Codes</button>
    </div>
    <label>اسم السيرفر (اختياري)</label>
    <input name="name" placeholder="EMAD 8K PRO">
    <div id="m3uBox">
      <label>الصق رابط M3U الكامل هنا</label>
      <textarea name="m3u" rows="3" placeholder="http://server:port/get.php?username=...&password=...&type=m3u_plus"></textarea>
    </div>
    <div id="xtBox" style="display:none">
      <label>رابط السيرفر (Host URL)</label>
      <input name="url" placeholder="http://example.com:8080">
      <label>اسم المستخدم (Username)</label>
      <input name="user" placeholder="Username">
      <label>كلمة المرور (Password)</label>
      <input name="pass" placeholder="Password">
    </div>
    <button type="submit" class="submit">إرسال وتشغيل على التلفاز ▶</button>
  </form>
</div>
</body>
</html>
""".trimIndent()

    private fun successHtml(): String = """
<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>تم الإرسال</title>
<style>body{margin:0;font-family:sans-serif;background:#1E0B3B;color:#fff;min-height:100vh;display:flex;align-items:center;justify-content:center;text-align:center;padding:20px}.box{background:#2E1065;border:2px solid #38BDF8;border-radius:20px;padding:30px}</style>
</head>
<body><div class="box"><h2>✅ تم إرسال البيانات بنجاح!</h2><p style="color:#BAE6FD">جاري تسجيل الدخول وتشغيل القنوات على التلفاز الآن...</p></div></body>
</html>
""".trimIndent()
}
