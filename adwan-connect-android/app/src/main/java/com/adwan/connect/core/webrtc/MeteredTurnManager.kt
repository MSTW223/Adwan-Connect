package com.adwan.connect.core.webrtc

import com.adwan.connect.core.network.SignalCryptoHelper
import com.adwan.connect.domain.model.TurnServerStatus
import java.net.URI

data class TurnValidationResult(
    val isValid: Boolean,
    val isMeteredApiUrl: Boolean = false,
    val errorReason: String? = null,
    val sanitizedUrl: String = ""
)

data class MeteredParseResult(
    val specs: List<IceServerSpec>,
    val status: TurnServerStatus
)

/**
 * Verified official public STUN servers + Metered.ca API and Coturn TURN config validator.
 * Zero TURN credentials or API keys are hardcoded.
 */
object TurnConfigValidator {

    val VERIFIED_STUN_SERVERS: List<String> = listOf(
        "stun:stun.l.google.com:19302",
        "stun:stun1.l.google.com:19302",
        "stun:stun2.l.google.com:19302",
        "stun:stun.cloudflare.com:3478",
        "stun:stun.relay.metered.ca:80"
    )

    val DEFAULT_STUN_LIST_TEXT: String = VERIFIED_STUN_SERVERS.joinToString("\n")

    fun parseStunServerList(rawInput: String): List<String> {
        val parsed = rawInput.split(',', '\n', ';')
            .map { it.trim() }
            .filter { line ->
                line.startsWith("stun:", ignoreCase = true) &&
                    line.length > 6 &&
                    !line.any { it.isWhitespace() }
            }
            .distinctBy { it.lowercase() }
        return parsed
    }

    fun validateMeteredApiUrl(rawUrl: String): TurnValidationResult {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) {
            return TurnValidationResult(
                isValid = false,
                isMeteredApiUrl = false,
                errorReason = "TURN URL is empty"
            )
        }
        val uri = runCatching { URI(clean) }.getOrNull()
            ?: return TurnValidationResult(
                isValid = false,
                isMeteredApiUrl = true,
                errorReason = "Invalid URL format"
            )

        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "https") {
            return TurnValidationResult(
                isValid = false,
                isMeteredApiUrl = true,
                errorReason = "Metered API URL must start with https://"
            )
        }

        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank() || host == "localhost" || SignalCryptoHelper.isPrivateOrUnroutableIp(host)) {
            return TurnValidationResult(
                isValid = false,
                isMeteredApiUrl = true,
                errorReason = "Unsafe or private host rejected"
            )
        }

        if (host == "dashboard.metered.ca" || host.endsWith(".metered.ca")) {
            return TurnValidationResult(
                isValid = false,
                isMeteredApiUrl = true,
                errorReason = "Dashboard link detected. Copy the REST API URL (https://<app>.metered.live/api/v1/turn/credentials?apiKey=...)"
            )
        }

        val query = uri.rawQuery.orEmpty()
        val hasApiKey = query.split('&').any { param ->
            val parts = param.split('=', limit = 2)
            parts.size == 2 && parts[0].equals("apiKey", ignoreCase = true) &&
                parts[1].isNotBlank() && !parts[1].contains("...")
        }
        if (host.endsWith(".metered.live") && !hasApiKey) {
            return TurnValidationResult(
                isValid = false,
                isMeteredApiUrl = true,
                errorReason = "Missing valid apiKey query parameter in Metered API link"
            )
        }

        return TurnValidationResult(
            isValid = true,
            isMeteredApiUrl = true,
            sanitizedUrl = clean
        )
    }

    fun validateManualTurnInput(rawUrl: String, username: String, password: String): TurnValidationResult {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) {
            return TurnValidationResult(isValid = false, errorReason = "TURN server URL is required")
        }
        val entries = clean.split(',', '\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val validEntries = entries.filter {
            (it.startsWith("turn:", ignoreCase = true) || it.startsWith("turns:", ignoreCase = true)) &&
                !it.any { ch -> ch.isWhitespace() }
        }
        if (validEntries.isEmpty() || validEntries.size != entries.size) {
            return TurnValidationResult(
                isValid = false,
                errorReason = "Manual TURN entries must start with turn: or turns:"
            )
        }
        if (username.isBlank() || password.isBlank()) {
            return TurnValidationResult(
                isValid = false,
                errorReason = "Manual TURN server requires username and password"
            )
        }
        return TurnValidationResult(
            isValid = true,
            isMeteredApiUrl = false,
            sanitizedUrl = validEntries.joinToString(",")
        )
    }

    fun extractProtocols(specs: List<IceServerSpec>): List<String> {
        val protocols = linkedSetOf<String>()
        for (spec in specs) {
            val lower = spec.url.lowercase()
            if (lower.startsWith("turns:")) {
                protocols.add("TLS")
            } else if (lower.startsWith("turn:")) {
                when {
                    lower.contains("transport=tcp") -> protocols.add("TCP")
                    lower.contains("transport=udp") -> protocols.add("UDP")
                    else -> protocols.add("UDP")
                }
            }
        }
        return protocols.toList()
    }

    fun parseAndSummarizeMeteredJson(rawJson: String): MeteredParseResult {
        val parsed = IceServerHelper.parseIceServersJsonArray(rawJson)
        val turnOnly = parsed.filter {
            it.url.startsWith("turn:", ignoreCase = true) || it.url.startsWith("turns:", ignoreCase = true)
        }
        val protocols = extractProtocols(turnOnly)
        val valid = turnOnly.isNotEmpty()
        return MeteredParseResult(
            specs = parsed,
            status = TurnServerStatus(
                isConfigured = valid,
                isValid = valid,
                isDynamicMetered = true,
                serverCount = turnOnly.size,
                supportedProtocols = protocols,
                summaryMessage = if (valid) {
                    "TURN ready: ${turnOnly.size} relay entries (${protocols.joinToString("/")})"
                } else {
                    "No valid TURN servers found in response"
                },
                lastFetchedEpochMs = System.currentTimeMillis()
            )
        )
    }

    fun redactUrlForDisplay(url: String): String = SignalCryptoHelper.redactSecrets(url)
}
