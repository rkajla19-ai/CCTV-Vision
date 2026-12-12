package com.cctvvision.player

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface RtspProbeResult {
  data class Reachable(val statusLine: String, val authRequired: Boolean) : RtspProbeResult
  data class Unreachable(val reason: String) : RtspProbeResult
}

/**
 * Performs a lightweight TCP + RTSP OPTIONS probe to validate A1+ NVR IP/port reachability
 * during setup without spinning up hardware video decoders.
 */
object RtspConnectionTester {

  suspend fun probe(host: String, port: Int, rtspUrl: String): RtspProbeResult =
    withContext(Dispatchers.IO) {
      val cleanHost = host.trim()
      if (cleanHost.isEmpty()) {
        return@withContext RtspProbeResult.Unreachable("Host/IP is empty")
      }
      val validPort = port.coerceIn(1, 65535)
      runCatching {
        Socket().use { socket ->
          socket.soTimeout = 3_000
          socket.connect(InetSocketAddress(cleanHost, validPort), 3_000)

          val sanitizedUri = stripUserInfoForProbe(rtspUrl)
          val writer = OutputStreamWriter(socket.getOutputStream(), Charsets.US_ASCII)
          writer.write("OPTIONS $sanitizedUri RTSP/1.0\r\nCSeq: 1\r\nUser-Agent: CCTVVision/1.0\r\n\r\n")
          writer.flush()

          val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII))
          val statusLine = reader.readLine()?.trim().orEmpty()
          if (statusLine.startsWith("RTSP/", ignoreCase = true)) {
            val authRequired = statusLine.contains("401")
            RtspProbeResult.Reachable(statusLine = statusLine, authRequired = authRequired)
          } else {
            RtspProbeResult.Reachable(statusLine = "TCP port $validPort open", authRequired = false)
          }
        }
      }.getOrElse { error ->
        RtspProbeResult.Unreachable(error.message ?: "Connection refused or timed out")
      }
    }

  private fun stripUserInfoForProbe(rtspUrl: String): String {
    val schemeEnd = rtspUrl.indexOf("://")
    if (schemeEnd < 0) return rtspUrl
    val authorityStart = schemeEnd + 3
    val slashIndex = rtspUrl.indexOf('/', authorityStart)
    val authorityEnd = if (slashIndex >= 0) slashIndex else rtspUrl.length
    val authority = rtspUrl.substring(authorityStart, authorityEnd)
    val atIndex = authority.lastIndexOf('@')
    if (atIndex < 0) return rtspUrl
    return rtspUrl.substring(0, authorityStart) +
      authority.substring(atIndex + 1) +
      rtspUrl.substring(authorityEnd)
  }
}
