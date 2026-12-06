package com.sonopulse.echoguide.core.ui

import androidx.compose.ui.platform.UriHandler

/** Opens [url] only if it is a well-formed HTTPS link; ignores other schemes silently. */
fun UriHandler.openSafeHttpsUrl(url: String) {
    val trimmed = url.trim()
    if (trimmed.startsWith("https://", ignoreCase = true)) {
        runCatching { openUri(trimmed) }
    }
}
