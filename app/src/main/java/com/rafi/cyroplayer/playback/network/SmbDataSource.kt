package com.rafi.cyroplayer.playback.network

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import jcifs.CIFSContext
import jcifs.context.SingletonContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile
import java.io.IOException
import java.io.InputStream

/**
 * Streams a file from an SMB/CIFS network share (smb://[user:pass@]host/share/path) using
 * jcifs-ng, since Media3 has no official module for this protocol.
 */
@UnstableApi
class SmbDataSource : BaseDataSource(/* isNetwork= */ true) {

    private var smbFile: SmbFile? = null
    private var inputStream: InputStream? = null
    private var uri: Uri? = null
    private var bytesRemaining: Long = 0L

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        this.uri = dataSpec.uri
        transferInitializing(dataSpec)

        val userInfo = dataSpec.uri.userInfo?.split(":")
        val baseContext: CIFSContext = SingletonContext.getInstance()
        val context = if (!userInfo.isNullOrEmpty() && userInfo[0].isNotBlank()) {
            val username = userInfo[0]
            val password = userInfo.getOrNull(1) ?: ""
            baseContext.withCredentials(NtlmPasswordAuthenticator("", username, password))
        } else {
            baseContext.withGuestCrendentials()
        }

        // Rebuild the smb:// URL without embedded credentials — jcifs takes those via the context.
        val host = dataSpec.uri.host
        val path = dataSpec.uri.path ?: ""
        val smbUrl = "smb://$host$path"

        val file = SmbFile(smbUrl, context)
        smbFile = file

        val totalLength = file.length()
        val stream = file.inputStream
        if (dataSpec.position > 0) {
            var toSkip = dataSpec.position
            while (toSkip > 0) {
                val skipped = stream.skip(toSkip)
                if (skipped <= 0) break
                toSkip -= skipped
            }
        }
        inputStream = stream

        bytesRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            totalLength > 0 -> totalLength - dataSpec.position
            else -> C.LENGTH_UNSET.toLong()
        }

        transferStarted(dataSpec)
        return bytesRemaining
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val toRead = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            minOf(length.toLong(), bytesRemaining).toInt()
        } else {
            length
        }
        if (toRead == 0) return C.RESULT_END_OF_INPUT
        val read = inputStream?.read(buffer, offset, toRead) ?: -1
        if (read == -1) return C.RESULT_END_OF_INPUT
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        runCatching { inputStream?.close() }
        inputStream = null
        smbFile = null
        transferEnded()
    }

    class Factory : DataSource.Factory {
        override fun createDataSource(): DataSource = SmbDataSource()
    }
}
