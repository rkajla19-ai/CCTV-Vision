package com.cctvvision.player

import android.util.Log
import com.cctvvision.core.rtsp.RtspUrlBuilder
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

  private const val TAG = "RtspConnectionTester"

  suspend fun probe(host: String, port: Int, rtspUrl: String): RtspProbeResult =
    withContext(Dispatchers.IO) {
      val cleanHost = host.trim()
      if (cleanHost.isEmpty()) {
        return@withContext RtspProbeResult.Unreachable("Host/IP is empty")
      }
      val validPort = port.coerceIn(1, 65535)
      runCatching { Log.i(TAG, "Probing RTSP endpoint $cleanHost:$validPort") }
      runCatching {
        Socket().use { socket ->
          socket.soTimeout = 3_000
          socket.connect(InetSocketAddress(cleanHost, validPort), 3_000)

          val sanitizedUri = RtspUrlBuilder.stripUserInfo(rtspUrl)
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
        val safeMessage = RtspUrlBuilder.sanitizeDiagnosticText(
          error.message ?: "Connection refused or timed out",
        )
        runCatching {
          Log.w(TAG, "RTSP probe failed [$cleanHost:$validPort, ${error.javaClass.simpleName}]: $safeMessage")
        }
        RtspProbeResult.Unreachable(safeMessage)
      }
    }
}
