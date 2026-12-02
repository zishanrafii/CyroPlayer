package com.rafi.cyroplayer.ui.network

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.network.M3uParser
import com.rafi.cyroplayer.data.network.NetworkUriUtils
import com.rafi.cyroplayer.data.repository.NetworkHistoryRepository
import com.rafi.cyroplayer.domain.model.DlnaDevice
import com.rafi.cyroplayer.domain.model.DlnaItem
import com.rafi.cyroplayer.domain.model.IptvChannel
import com.rafi.cyroplayer.domain.model.NetworkSourceKind
import com.rafi.cyroplayer.playback.PlaybackConnection
import com.rafi.cyroplayer.playback.network.DlnaDiscoveryService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject

data class NetworkUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val iptvChannels: List<IptvChannel> = emptyList(),
    val iptvSourceLabel: String? = null,
    val dlnaDevices: List<DlnaDevice> = emptyList(),
    val dlnaBrowsePath: List<Pair<String, String>> = emptyList(), // (objectId, label) breadcrumb
    val dlnaItems: List<DlnaItem> = emptyList(),
    val dlnaCurrentDevice: DlnaDevice? = null,
    val pendingHistoryUrl: String? = null,
    val pendingHistoryKind: String? = null
)

@HiltViewModel
class NetworkViewModel @Inject constructor(
    private val playbackConnection: PlaybackConnection,
    private val historyRepository: NetworkHistoryRepository,
    private val dlnaDiscoveryService: DlnaDiscoveryService
) : ViewModel() {

    private val httpClient = OkHttpClient()

    private val _uiState = MutableStateFlow(NetworkUiState())
    val uiState: StateFlow<NetworkUiState> = _uiState.asStateFlow()

    val recentHistory = historyRepository.recent

    init {
        viewModelScope.launch { historyRepository.refresh() }
    }

    /** Opens whatever the user typed: a direct stream, or an .m3u/.m3u8 playlist URL. */
    fun openUrl(rawInput: String) {
        if (rawInput.isBlank()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val uri = NetworkUriUtils.normalize(rawInput)
                if (NetworkUriUtils.looksLikePlaylist(uri)) {
                    loadIptvPlaylist(uri.toString())
                } else {
                    playbackConnection.playNetworkUrl(uri, title = uri.lastPathSegment ?: rawInput)
                    historyRepository.record(rawInput, uri.lastPathSegment ?: rawInput, NetworkSourceKind.DIRECT_URL)
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message ?: "Could not open URL.")
            } finally {
                _uiState.value = _uiState.value.copy(isLoading = false)
            }
        }
    }

    fun loadIptvPlaylist(url: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val content = withContext(Dispatchers.IO) {
                    val request = Request.Builder().url(url).build()
                    httpClient.newCall(request).execute().use { it.body?.string() ?: "" }
                }
                val channels = M3uParser.parse(content)
                _uiState.value = _uiState.value.copy(iptvChannels = channels, iptvSourceLabel = url)
                historyRepository.record(url, "IPTV: ${channels.size} channels", NetworkSourceKind.IPTV_PLAYLIST)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = "Could not load playlist: ${e.message}")
            } finally {
                _uiState.value = _uiState.value.copy(isLoading = false)
            }
        }
    }

    fun playIptvChannel(index: Int) {
        val channels = _uiState.value.iptvChannels
        if (index in channels.indices) playbackConnection.playNetworkPlaylist(channels, index)
    }

    fun openSmbOrFtp(rawInput: String, kind: NetworkSourceKind) {
        if (rawInput.isBlank()) return
        viewModelScope.launch {
            val uri = Uri.parse(rawInput.trim())
            playbackConnection.playNetworkUrl(uri, title = uri.lastPathSegment ?: rawInput)
            historyRepository.record(rawInput, uri.lastPathSegment ?: rawInput, kind)
        }
    }

    fun reopenHistoryUrl(url: String, kind: String, requiresAuthentication: Boolean = false) {
        if (requiresAuthentication) {
            _uiState.value = _uiState.value.copy(pendingHistoryUrl = url, pendingHistoryKind = kind)
        } else {
            openHistoryEntry(url, kind)
        }
    }

    fun reopenHistoryWithCredentials(fullUrl: String) {
        val kind = _uiState.value.pendingHistoryKind ?: NetworkSourceKind.DIRECT_URL.name
        _uiState.value = _uiState.value.copy(pendingHistoryUrl = null, pendingHistoryKind = null)
        if (fullUrl.isBlank()) return
        openHistoryEntry(fullUrl.trim(), kind)
    }

    fun dismissHistoryCredentials() {
        _uiState.value = _uiState.value.copy(pendingHistoryUrl = null, pendingHistoryKind = null)
    }

    private fun openHistoryEntry(url: String, kindName: String) {
        when (runCatching { NetworkSourceKind.valueOf(kindName) }.getOrDefault(NetworkSourceKind.DIRECT_URL)) {
            NetworkSourceKind.IPTV_PLAYLIST -> loadIptvPlaylist(url)
            NetworkSourceKind.FTP -> openSmbOrFtp(url, NetworkSourceKind.FTP)
            NetworkSourceKind.SMB -> openSmbOrFtp(url, NetworkSourceKind.SMB)
            else -> openUrl(url)
        }
    }

    fun clearHistory() {
        viewModelScope.launch { historyRepository.clear() }
    }

    // ---- DLNA ----

    fun scanDlnaDevices() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null, dlnaDevices = emptyList())
            val devices = dlnaDiscoveryService.discoverDevices()
            _uiState.value = _uiState.value.copy(isLoading = false, dlnaDevices = devices)
            if (devices.isEmpty()) {
                _uiState.value = _uiState.value.copy(error = "No DLNA servers found on the same Wi-Fi network.")
            }
        }
    }

    fun openDlnaDevice(device: DlnaDevice) {
        _uiState.value = _uiState.value.copy(
            dlnaCurrentDevice = device,
            dlnaBrowsePath = listOf("0" to device.friendlyName)
        )
        browseDlna(device, "0")
    }

    fun openDlnaFolder(item: DlnaItem) {
        val device = _uiState.value.dlnaCurrentDevice ?: return
        _uiState.value = _uiState.value.copy(
            dlnaBrowsePath = _uiState.value.dlnaBrowsePath + (item.objectId to item.title)
        )
        browseDlna(device, item.objectId)
    }

    fun dlnaGoBackTo(index: Int) {
        val device = _uiState.value.dlnaCurrentDevice ?: return
        val newPath = _uiState.value.dlnaBrowsePath.take(index + 1)
        _uiState.value = _uiState.value.copy(dlnaBrowsePath = newPath)
        browseDlna(device, newPath.last().first)
    }

    private fun browseDlna(device: DlnaDevice, objectId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val items = dlnaDiscoveryService.browse(device, objectId)
            _uiState.value = _uiState.value.copy(isLoading = false, dlnaItems = items)
        }
    }

    fun playDlnaItem(item: DlnaItem) {
        if (item.resourceUrl.isBlank()) return
        playbackConnection.playNetworkUrl(Uri.parse(item.resourceUrl), title = item.title)
        viewModelScope.launch {
            historyRepository.record(item.resourceUrl, item.title, NetworkSourceKind.DLNA)
        }
    }
}
