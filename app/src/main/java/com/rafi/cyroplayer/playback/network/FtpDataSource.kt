package com.rafi.cyroplayer.playback.network

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLDecoder

/**
 * Minimal FTP client implemented directly over sockets (there's no official Media3 FTP
 * module, and pulling in a full Apache Commons Net library just for RETR-over-passive-mode
 * felt heavy). Supports anonymous or user:pass login, passive mode (works behind NAT/most
 * firewalls, unlike active mode), and resuming from a byte offset via REST — which is what
 * ExoPlayer needs for seeking. Best-effort: FTP servers vary in how strictly they follow
 * the RFC, so this needs real-world testing against whatever server you target.
 */
@UnstableApi
class FtpDataSource : BaseDataSource(/* isNetwork= */ true) {

    private var controlSocket: Socket? = null
    private var controlReader: BufferedReader? = null
    private var controlWriter: OutputStreamWriter? = null
    private var dataSocket: Socket? = null
    private var inputStream: InputStream? = null
    private var uri: Uri? = null
    private var bytesRemaining: Long = 0L

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        this.uri = dataSpec.uri
        transferInitializing(dataSpec)

        val host = dataSpec.uri.host ?: throw IOException("Host not found")
        val port = if (dataSpec.uri.port != -1) dataSpec.uri.port else 21
        val userInfo = dataSpec.uri.userInfo?.split(":")
        val user = userInfo?.getOrNull(0)?.takeIf { it.isNotBlank() } ?: "anonymous"
        val pass = userInfo?.getOrNull(1) ?: "anonymous@"
        val path = URLDecoder.decode(dataSpec.uri.path ?: "/", "UTF-8")

        val socket = Socket()
        socket.connect(InetSocketAddress(host, port), 10_000)
        controlSocket = socket
        controlReader = BufferedReader(InputStreamReader(socket.getInputStream()))
        controlWriter = OutputStreamWriter(socket.getOutputStream())

        readResponse() // 220 welcome
        sendCommand("USER $user")
        val userResp = readResponse()
        if (userResp.startsWith("33")) { // 331 need password
            sendCommand("PASS $pass")
            readResponse()
        }
        sendCommand("TYPE I") // binary mode
        readResponse()

        if (dataSpec.position > 0) {
            sendCommand("REST ${dataSpec.position}")
            readResponse()
        }

        sendCommand("PASV")
        val pasvResponse = readResponse()
        val (dataHost, dataPort) = parsePasvResponse(pasvResponse)

        sendCommand("RETR $path")
        val retrResponse = readResponse()
        if (!retrResponse.startsWith("150") && !retrResponse.startsWith("125")) {
            throw IOException("FTP RETR failed: $retrResponse")
        }

        val dSocket = Socket()
        dSocket.connect(InetSocketAddress(dataHost, dataPort), 10_000)
        dataSocket = dSocket
        inputStream = dSocket.getInputStream()

        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else {
            C.LENGTH_UNSET.toLong()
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
        runCatching { dataSocket?.close() }
        runCatching { sendCommand("QUIT") }
        runCatching { controlSocket?.close() }
        inputStream = null
        dataSocket = null
        controlSocket = null
        transferEnded()
    }

    private fun sendCommand(command: String) {
        controlWriter?.write("$command\r\n")
        controlWriter?.flush()
    }

    private fun readResponse(): String {
        val reader = controlReader ?: throw IOException("No FTP connection")
        val builder = StringBuilder()
        var line = reader.readLine() ?: throw IOException("FTP server disconnected")
        builder.append(line)
        // Multi-line responses look like "150-..." followed eventually by "150 ...".
        if (line.length >= 4 && line[3] == '-') {
            val code = line.substring(0, 3)
            while (true) {
                line = reader.readLine() ?: break
                builder.append('\n').append(line)
                if (line.startsWith("$code ")) break
            }
        }
        return builder.toString()
    }

    /** Parses "227 Entering Passive Mode (h1,h2,h3,h4,p1,p2)" into a host/port pair. */
    private fun parsePasvResponse(response: String): Pair<String, Int> {
        val start = response.indexOf('(')
        val end = response.indexOf(')')
        if (start == -1 || end == -1) throw IOException("Could not parse PASV response: $response")
        val parts = response.substring(start + 1, end).split(",").map { it.trim().toInt() }
        if (parts.size != 6) throw IOException("Could not parse PASV response: $response")
        val host = "${parts[0]}.${parts[1]}.${parts[2]}.${parts[3]}"
        val port = (parts[4] shl 8) + parts[5]
        return host to port
    }

    class Factory : DataSource.Factory {
        override fun createDataSource(): DataSource = FtpDataSource()
    }
}
