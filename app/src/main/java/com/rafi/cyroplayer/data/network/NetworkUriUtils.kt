package com.rafi.cyroplayer.data.network

import android.net.Uri
import android.util.Base64

/**
 * Helpers for turning what the user types into something ExoPlayer/our DataSources can
 * actually open. WebDAV is really just HTTP(S) with optional Basic Auth — there's no
 * separate wire protocol to implement for straight file streaming — so "webdav://" and
 * "webdavs://" are just aliases that get rewritten to http/https here.
 */
object NetworkUriUtils {

    fun normalize(rawInput: String): Uri {
        val trimmed = rawInput.trim()
        val uri = Uri.parse(trimmed)
        return when (uri.scheme?.lowercase()) {
            "webdav" -> uri.buildUpon().scheme("http").build()
            "webdavs" -> uri.buildUpon().scheme("https").build()
            else -> uri
        }
    }

    /** Basic-Auth header built from `user:pass@host` credentials embedded in the URI, if any. */
    fun basicAuthHeader(uri: Uri): Pair<String, String>? {
        val userInfo = uri.userInfo ?: return null
        if (userInfo.isBlank()) return null
        val encoded = Base64.encodeToString(userInfo.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return "Authorization" to "Basic $encoded"
    }

    /** Remove embedded credentials before a URL is persisted in history or a backup. */
    fun sanitizeForHistory(rawUrl: String): String = runCatching {
        stripCredentials(Uri.parse(rawUrl)).toString()
    }.getOrDefault(rawUrl)

    /** Same URI but with the `user:pass@` part removed — what should actually be requested. */
    fun stripCredentials(uri: Uri): Uri {
        if (uri.userInfo.isNullOrEmpty()) return uri
        val authorityWithoutUserInfo = uri.authority?.substringAfter('@') ?: return uri
        return uri.buildUpon().encodedAuthority(authorityWithoutUserInfo).build()
    }

    fun isNetworkScheme(uri: Uri): Boolean =
        uri.scheme?.lowercase() in setOf(
            "http", "https", "rtsp", "rtsps", "ftp", "smb", "webdav", "webdavs"
        )

    fun looksLikePlaylist(uri: Uri): Boolean {
        val path = uri.path?.lowercase() ?: return false
        return path.endsWith(".m3u") || path.endsWith(".m3u8")
    }
}
