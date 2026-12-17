package com.cctvvision.core.rtsp

import com.cctvvision.core.model.CameraChannel
import com.cctvvision.core.model.NvrConfig
import com.cctvvision.core.model.NvrPreset
import com.cctvvision.core.model.StreamQualityMode
import com.cctvvision.core.model.StreamTier
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Builds and sanitizes RTSP stream URIs for A1+ NVR channels across Main and Sub tiers.
 */
object RtspUrlBuilder {

  /**
   * Resolves which [StreamTier] to request based on user quality preference and presentation mode.
   */
  fun resolveTier(qualityMode: StreamQualityMode, isFullscreen: Boolean): StreamTier {
    return when (qualityMode) {
      StreamQualityMode.FORCE_MAIN -> StreamTier.MAIN
      StreamQualityMode.FORCE_SUB -> StreamTier.SUB
      StreamQualityMode.AUTO -> if (isFullscreen) StreamTier.MAIN else StreamTier.SUB
    }
  }

  /**
   * Builds the full RTSP URI for [channel] on [nvr], injecting percent-encoded credentials when configured.
   */
  fun buildUrl(
    nvr: NvrConfig,
    password: String,
    channel: CameraChannel,
    tier: StreamTier,
  ): String {
    val perChannelOverride = when (tier) {
      StreamTier.MAIN -> channel.customMainUrl.trim()
      StreamTier.SUB -> channel.customSubUrl.trim()
    }
    if (perChannelOverride.isNotEmpty()) {
      return injectCredentialsIfMissing(perChannelOverride, nvr.username, password)
    }

    val cleanHost = formatHostForUri(nvr.host.trim())
    val port = nvr.rtspPort.coerceIn(1, 65535)
    val ch = channel.channelNumber.coerceAtLeast(1)
    val ch2 = ch.toString().padStart(2, '0')
    val sub0 = if (tier == StreamTier.MAIN) "0" else "1"
    val sub1 = if (tier == StreamTier.MAIN) "1" else "2"

    val encodedUser = encodeUserInfoComponent(nvr.username.trim())
    val encodedPass = encodeUserInfoComponent(password)
    val authPrefix = buildAuthPrefix(nvr.username.trim(), password)

    if (nvr.preset == NvrPreset.CUSTOM_TEMPLATE) {
      val template = if (tier == StreamTier.MAIN) {
        nvr.customMainTemplate.trim()
      } else {
        nvr.customSubTemplate.trim()
      }
      if (template.isNotEmpty()) {
        val raw = template
          .replace("{host}", cleanHost)
          .replace("{port}", port.toString())
          .replace("{user}", encodedUser)
          .replace("{pass}", encodedPass)
          .replace("{channel}", ch.toString())
          .replace("{channel2}", ch2)
          .replace("{ch}", ch.toString())
          .replace("{ch2}", ch2)
          .replace("{sub}", sub0)
          .replace("{sub0}", sub0)
          .replace("{sub1}", sub1)
        val cleaned = cleanupEmptyUserInfo(raw)
        return injectCredentialsIfMissing(cleaned, nvr.username, password)
      }
    }

    val pathTemplate = if (tier == StreamTier.MAIN) {
      nvr.preset.mainPathTemplate
    } else {
      nvr.preset.subPathTemplate
    }
    val resolvedPath = pathTemplate
      .replace("{channel}", ch.toString())
      .replace("{channel2}", ch2)
      .replace("{ch}", ch.toString())
      .replace("{ch2}", ch2)
      .replace("{sub0}", sub0)
      .replace("{sub1}", sub1)

    return "rtsp://$authPrefix$cleanHost:$port$resolvedPath"
  }

  /**
   * Masks any password present in an RTSP URI before logging or showing in UI diagnostics.
   */
  fun redactPassword(url: String): String {
    val range = extractAuthorityRange(url) ?: return url
    val authority = url.substring(range.first, range.last + 1)
    val atIndex = authority.lastIndexOf('@')
    if (atIndex < 0) return url
    val userInfo = authority.substring(0, atIndex)
    val colonIndex = userInfo.indexOf(':')
    if (colonIndex < 0) return url
    val redactedUserInfo = userInfo.substring(0, colonIndex + 1) + "****"
    return url.substring(0, range.first) +
      redactedUserInfo +
      authority.substring(atIndex) +
      url.substring(range.last + 1)
  }

  /**
   * Removes all userInfo credentials (username and password) from an RTSP URI for safe probing/logging.
   */
  fun stripUserInfo(url: String): String {
    val range = extractAuthorityRange(url) ?: return url
    val authority = url.substring(range.first, range.last + 1)
    val atIndex = authority.lastIndexOf('@')
    if (atIndex < 0) return url
    return url.substring(0, range.first) +
      authority.substring(atIndex + 1) +
      url.substring(range.last + 1)
  }

  /**
   * Extracts only the destination `host:port` from an RTSP URI without ever exposing credentials.
   */
  fun describeEndpoint(url: String): String {
    val range = extractAuthorityRange(url) ?: return UNKNOWN_ENDPOINT
    val authority = url.substring(range.first, range.last + 1)
    val atIndex = authority.lastIndexOf('@')
    val hostPort = (if (atIndex >= 0) authority.substring(atIndex + 1) else authority).trim()
    if (hostPort.isEmpty()) return UNKNOWN_ENDPOINT

    if (hostPort.startsWith("[")) {
      val closeBracket = hostPort.indexOf(']')
      if (closeBracket < 0) return UNKNOWN_ENDPOINT
      val host = hostPort.substring(0, closeBracket + 1)
      val portSuffix = hostPort.substring(closeBracket + 1)
      val port = if (portSuffix.startsWith(":")) {
        portSuffix.substring(1).toIntOrNull()?.takeIf { it in 1..65535 } ?: DEFAULT_RTSP_PORT
      } else {
        DEFAULT_RTSP_PORT
      }
      return "$host:$port"
    }

    val colonIndex = hostPort.lastIndexOf(':')
    return if (colonIndex > 0) {
      val host = hostPort.substring(0, colonIndex)
      val port = hostPort.substring(colonIndex + 1).toIntOrNull()?.takeIf { it in 1..65535 } ?: DEFAULT_RTSP_PORT
      "$host:$port"
    } else {
      "$hostPort:$DEFAULT_RTSP_PORT"
    }
  }

  /**
   * Strips any embedded RTSP userInfo credentials from arbitrary exception/diagnostic text.
   */
  fun sanitizeDiagnosticText(text: String): String {
    return RTSP_USERINFO_REGEX.replace(text, "rtsp://")
  }

  private fun extractAuthorityRange(url: String): IntRange? {
    val schemeEnd = url.indexOf("://")
    if (schemeEnd < 0) return null
    val authorityStart = schemeEnd + 3
    if (authorityStart >= url.length) return null
    val slashIndex = url.indexOf('/', authorityStart)
    val authorityEndExclusive = if (slashIndex >= 0) slashIndex else url.length
    if (authorityEndExclusive <= authorityStart) return null
    return authorityStart until authorityEndExclusive
  }

  private const val DEFAULT_RTSP_PORT = 554
  private const val UNKNOWN_ENDPOINT = "unknown-endpoint"
  private val RTSP_USERINFO_REGEX = Regex("""rtsp://[^\s/@]+@""", RegexOption.IGNORE_CASE)

  private fun injectCredentialsIfMissing(url: String, username: String, password: String): String {
    if (!url.startsWith("rtsp://", ignoreCase = true)) return url
    val authorityStart = "rtsp://".length
    val slashIndex = url.indexOf('/', authorityStart)
    val authorityEnd = if (slashIndex >= 0) slashIndex else url.length
    val authority = url.substring(authorityStart, authorityEnd)
    if (authority.contains('@') || username.isBlank()) return url
    val prefix = buildAuthPrefix(username.trim(), password)
    return "rtsp://$prefix" + url.substring(authorityStart)
  }

  private fun buildAuthPrefix(username: String, password: String): String {
    if (username.isBlank()) return ""
    val encodedUser = encodeUserInfoComponent(username)
    return if (password.isNotEmpty()) {
      "$encodedUser:${encodeUserInfoComponent(password)}@"
    } else {
      "$encodedUser@"
    }
  }

  private fun cleanupEmptyUserInfo(url: String): String {
    return url
      .replace("rtsp://:@", "rtsp://")
      .replace("rtsp://@", "rtsp://")
  }

  private fun encodeUserInfoComponent(value: String): String {
    return URLEncoder.encode(value, StandardCharsets.UTF_8.name())
      .replace("+", "%20")
      .replace("*", "%2A")
  }

  private fun formatHostForUri(host: String): String {
    return if (host.contains(':') && !host.startsWith("[")) {
      "[$host]"
    } else {
      host
    }
  }
}
