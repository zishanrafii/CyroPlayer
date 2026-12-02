package com.rafi.cyroplayer.playback.network

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceUtil
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import com.rafi.cyroplayer.data.network.NetworkUriUtils

/**
 * A DataSource.Factory that dispatches by URI scheme: FTP and SMB get their own custom
 * clients (see FtpDataSource/SmbDataSource), plain http/https (including WebDAV, which is
 * rewritten to http/https before reaching here — see NetworkUriUtils) goes through
 * DefaultHttpDataSource with any embedded Basic Auth credentials converted into a header,
 * and everything else (local files, content:// uris) falls back to Media3's DefaultDataSource.
 */
@UnstableApi
class CyroDataSourceFactory(private val context: Context) : DataSource.Factory {
    override fun createDataSource(): DataSource = RoutingDataSource(context)
}

@UnstableApi
private class RoutingDataSource(private val context: Context) : DataSource {

    private var delegate: DataSource? = null
    private var pendingTransferListener: TransferListener? = null

    override fun open(dataSpec: DataSpec): Long {
        val scheme = dataSpec.uri.scheme?.lowercase()
        val (resolvedSpec, source) = when (scheme) {
            "ftp" -> dataSpec to FtpDataSource()
            "smb" -> dataSpec to SmbDataSource()
            "http", "https" -> {
                val authHeader = NetworkUriUtils.basicAuthHeader(dataSpec.uri)
                val cleanUri = NetworkUriUtils.stripCredentials(dataSpec.uri)
                val httpSource = DefaultHttpDataSource.Factory()
                    .setUserAgent("CyroPlayer/1.0 (Android)")
                    .setAllowCrossProtocolRedirects(true)
                    .apply {
                        if (authHeader != null) setDefaultRequestProperties(mapOf(authHeader))
                    }
                    .createDataSource()
                dataSpec.buildUpon().setUri(cleanUri).build() to httpSource
            }
            else -> dataSpec to DefaultDataSource.Factory(context).createDataSource()
        }
        delegate = source
        pendingTransferListener?.let { source.addTransferListener(it) }
        return source.open(resolvedSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        delegate?.read(buffer, offset, length) ?: -1

    override fun getUri(): Uri? = delegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        delegate?.responseHeaders ?: emptyMap()

    override fun addTransferListener(transferListener: TransferListener) {
        pendingTransferListener = transferListener
        delegate?.addTransferListener(transferListener)
    }

    override fun close() {
        runCatching { delegate?.let { DataSourceUtil.closeQuietly(it) } }
        delegate = null
    }
}
