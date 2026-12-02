package com.rafi.cyroplayer.domain.model

enum class NetworkSourceKind { DIRECT_URL, IPTV_PLAYLIST, WEBDAV, FTP, SMB, DLNA }

/** One entry parsed out of an M3U/M3U8 (IPTV) playlist. */
data class IptvChannel(
    val title: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val groupTitle: String? = null
)

/** A media server or media item discovered via DLNA/UPnP on the local network. */
data class DlnaDevice(
    val friendlyName: String,
    val descriptionUrl: String,
    val contentDirectoryControlUrl: String? = null
)

data class DlnaItem(
    val title: String,
    val resourceUrl: String,
    val isContainer: Boolean,
    val objectId: String
)
