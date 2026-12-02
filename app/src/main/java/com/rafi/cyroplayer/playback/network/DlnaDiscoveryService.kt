package com.rafi.cyroplayer.playback.network

import android.content.Context
import android.net.wifi.WifiManager
import com.rafi.cyroplayer.domain.model.DlnaDevice
import com.rafi.cyroplayer.domain.model.DlnaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.MulticastSocket
import javax.inject.Inject
import javax.inject.Singleton

private const val SSDP_ADDRESS = "239.255.255.250"
private const val SSDP_PORT = 1900
private const val SEARCH_TARGET = "urn:schemas-upnp-org:service:ContentDirectory:1"

/**
 * Finds DLNA/UPnP media servers on the local network (SSDP multicast discovery), then can
 * browse a server's ContentDirectory service to list playable items. DLNA-exposed media is
 * almost always a plain HTTP-streamable resource URL under the hood, so once we have that
 * URL, normal playback takes over — no special DLNA streaming protocol needed at play time.
 *
 * Real-world UPnP servers vary a lot in strictness; this covers the common case (a single
 * "Browse" SOAP call per container) and may need tuning against less-compliant servers.
 */
@Singleton
class DlnaDiscoveryService @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val httpClient = OkHttpClient()

    suspend fun discoverDevices(timeoutMs: Int = 4000): List<DlnaDevice> = withContext(Dispatchers.IO) {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = wifiManager?.createMulticastLock("cyro_dlna_discovery")
        multicastLock?.acquire()
        val found = LinkedHashMap<String, DlnaDevice>()
        try {
            val socket = MulticastSocket()
            socket.soTimeout = timeoutMs
            val group = InetAddress.getByName(SSDP_ADDRESS)

            val searchMessage = "M-SEARCH * HTTP/1.1\r\n" +
                "HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n" +
                "MAN: \"ssdp:discover\"\r\n" +
                "MX: 3\r\n" +
                "ST: $SEARCH_TARGET\r\n\r\n"
            val sendData = searchMessage.toByteArray()
            socket.send(DatagramPacket(sendData, sendData.size, group, SSDP_PORT))

            val endAt = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(4096)
            while (System.currentTimeMillis() < endAt) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val response = String(packet.data, 0, packet.length)
                    val location = Regex("LOCATION:\\s*(\\S+)", RegexOption.IGNORE_CASE)
                        .find(response)?.groupValues?.get(1)
                    if (location != null && !found.containsKey(location)) {
                        fetchDeviceDescription(location)?.let { found[location] = it }
                    }
                } catch (e: java.net.SocketTimeoutException) {
                    break
                }
            }
            socket.close()
        } catch (e: Exception) {
            // Discovery failure just means an empty list — this is a best-effort local scan.
        } finally {
            runCatching { multicastLock?.release() }
        }
        found.values.toList()
    }

    private fun fetchDeviceDescription(location: String): DlnaDevice? {
        return try {
            val request = Request.Builder().url(location).build()
            val response = httpClient.newCall(request).execute()
            val body = response.body?.string() ?: return null
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(StringReader(body))

            var friendlyName = "Unknown device"
            var controlUrl: String? = null
            var currentTag = ""
            var eventType = parser.eventType
            var pendingServiceType: String? = null
            var pendingControlUrl: String? = null

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> currentTag = parser.name
                    XmlPullParser.TEXT -> {
                        val text = parser.text?.trim().orEmpty()
                        when (currentTag) {
                            "friendlyName" -> if (text.isNotEmpty()) friendlyName = text
                            "serviceType" -> pendingServiceType = text
                            "controlURL" -> pendingControlUrl = text
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "service") {
                            if (pendingServiceType?.contains("ContentDirectory") == true) {
                                controlUrl = resolveUrl(location, pendingControlUrl)
                            }
                            pendingServiceType = null
                            pendingControlUrl = null
                        }
                    }
                }
                eventType = parser.next()
            }
            DlnaDevice(friendlyName, location, controlUrl)
        } catch (e: Exception) {
            null
        }
    }

    /** Lists the contents of a DLNA container (root = "0") via a Browse SOAP action. */
    suspend fun browse(device: DlnaDevice, objectId: String = "0"): List<DlnaItem> = withContext(Dispatchers.IO) {
        val controlUrl = device.contentDirectoryControlUrl ?: return@withContext emptyList()
        val soapBody = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:Browse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">
                  <ObjectID>$objectId</ObjectID>
                  <BrowseFlag>BrowseDirectChildren</BrowseFlag>
                  <Filter>*</Filter>
                  <StartingIndex>0</StartingIndex>
                  <RequestedCount>200</RequestedCount>
                  <SortCriteria></SortCriteria>
                </u:Browse>
              </s:Body>
            </s:Envelope>
        """.trimIndent()

        try {
            val request = Request.Builder()
                .url(controlUrl)
                .addHeader("SOAPACTION", "\"urn:schemas-upnp-org:service:ContentDirectory:1#Browse\"")
                .post(soapBody.toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
                .build()
            val response = httpClient.newCall(request).execute()
            val body = response.body?.string() ?: return@withContext emptyList()
            // The Browse response wraps a second, XML-escaped DIDL-Lite document inside <Result>.
            val resultXml = Regex("<Result>(.*?)</Result>", RegexOption.DOT_MATCHES_ALL)
                .find(body)?.groupValues?.get(1)
                ?.replace("&lt;", "<")?.replace("&gt;", ">")
                ?.replace("&quot;", "\"")?.replace("&amp;", "&")
                ?: return@withContext emptyList()
            parseDidl(resultXml)
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun parseDidl(xml: String): List<DlnaItem> {
        val items = mutableListOf<DlnaItem>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        var eventType = parser.eventType
        var currentTitle: String? = null
        var currentRes: String? = null
        var currentId: String? = null
        var isContainer = false
        var currentTag = ""

        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    when (parser.name) {
                        "container" -> {
                            isContainer = true
                            currentId = parser.getAttributeValue(null, "id")
                        }
                        "item" -> {
                            isContainer = false
                            currentId = parser.getAttributeValue(null, "id")
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text
                    when (currentTag) {
                        "dc:title" -> currentTitle = text
                        "res" -> currentRes = text
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "container" || parser.name == "item") {
                        val id = currentId
                        val title = currentTitle
                        if (id != null && title != null) {
                            items += DlnaItem(
                                title = title,
                                resourceUrl = currentRes ?: "",
                                isContainer = isContainer,
                                objectId = id
                            )
                        }
                        currentTitle = null
                        currentRes = null
                        currentId = null
                    }
                }
            }
            eventType = parser.next()
        }
        return items
    }

    private fun resolveUrl(baseUrl: String, relativeOrAbsolute: String?): String? {
        if (relativeOrAbsolute.isNullOrBlank()) return null
        return try {
            java.net.URL(java.net.URL(baseUrl), relativeOrAbsolute).toString()
        } catch (e: Exception) {
            relativeOrAbsolute
        }
    }
}
