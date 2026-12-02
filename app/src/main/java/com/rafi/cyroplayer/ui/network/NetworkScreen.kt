package com.rafi.cyroplayer.ui.network

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rafi.cyroplayer.data.local.NetworkHistoryEntity
import com.rafi.cyroplayer.domain.model.NetworkSourceKind

private enum class NetworkTab { URL, IPTV, DLNA, SHARES }

@Composable
fun NetworkScreen(
    onItemClick: () -> Unit,
    viewModel: NetworkViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val history by viewModel.recentHistory.collectAsState()
    var tab by remember { mutableStateOf(NetworkTab.URL) }
    var credentialUrl by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        Text(
            "Network streaming",
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(20.dp)
        )

        TabRow(selectedTabIndex = tab.ordinal) {
            Tab(selected = tab == NetworkTab.URL, onClick = { tab = NetworkTab.URL }, text = { Text("URL") })
            Tab(selected = tab == NetworkTab.IPTV, onClick = { tab = NetworkTab.IPTV }, text = { Text("IPTV") })
            Tab(selected = tab == NetworkTab.DLNA, onClick = { tab = NetworkTab.DLNA }, text = { Text("DLNA") })
            Tab(selected = tab == NetworkTab.SHARES, onClick = { tab = NetworkTab.SHARES }, text = { Text("SMB/FTP") })
        }

        if (state.isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(20.dp))
        }

        when (tab) {
            NetworkTab.URL -> UrlTab(viewModel, history, onItemClick)
            NetworkTab.IPTV -> IptvTab(viewModel, state, onItemClick)
            NetworkTab.DLNA -> DlnaTab(viewModel, state, onItemClick)
            NetworkTab.SHARES -> SharesTab(viewModel, onItemClick)
        }
    }

    if (state.pendingHistoryUrl != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissHistoryCredentials(); credentialUrl = "" },
            title = { Text("Sign in to this stream") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This saved link needs credentials. Enter the full URL again, including your username and password.")
                    OutlinedTextField(
                        value = credentialUrl,
                        onValueChange = { credentialUrl = it },
                        label = { Text("Full URL with credentials") },
                        placeholder = { Text("https://user:password@example.com/stream") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val kind = state.pendingHistoryKind
                        viewModel.reopenHistoryWithCredentials(credentialUrl)
                        credentialUrl = ""
                        if (kind != NetworkSourceKind.IPTV_PLAYLIST.name) onItemClick()
                    },
                    enabled = credentialUrl.isNotBlank()
                ) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissHistoryCredentials(); credentialUrl = "" }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun UrlTab(
    viewModel: NetworkViewModel,
    history: List<NetworkHistoryEntity>,
    onItemClick: () -> Unit
) {
    var url by remember { mutableStateOf("") }
    Column(Modifier.padding(20.dp)) {
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Video/audio URL or .m3u/.m3u8 playlist") },
            placeholder = { Text("https://example.com/stream.m3u8") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Supports HTTP/HTTPS, HLS (.m3u8), DASH (.mpd), RTSP, and WebDAV streams.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                viewModel.openUrl(url)
                onItemClick()
            },
            enabled = url.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Open") }

        Spacer(Modifier.height(24.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Recently played", style = MaterialTheme.typography.titleMedium)
            if (history.isNotEmpty()) {
                TextButton(onClick = { viewModel.clearHistory() }) { Text("Clear all") }
            }
        }
    }
    if (history.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            Text("No network streams opened yet.", style = MaterialTheme.typography.bodyMedium)
        }
    } else {
        LazyColumn {
            items(history, key = { it.url }) { entry ->
                ListItem(
                    headlineContent = { Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(
                            if (entry.requiresAuthentication) "Sign-in required · ${entry.url}" else entry.url,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingContent = {
                        IconButton(onClick = {
                            viewModel.reopenHistoryUrl(entry.url, entry.kind, entry.requiresAuthentication)
                            if (!entry.requiresAuthentication && entry.kind != NetworkSourceKind.IPTV_PLAYLIST.name) onItemClick()
                        }) { Icon(Icons.Filled.PlayArrow, contentDescription = "Open") }
                    }
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun IptvTab(viewModel: NetworkViewModel, state: NetworkUiState, onItemClick: () -> Unit) {
    var playlistUrl by remember { mutableStateOf("") }
    Column(Modifier.padding(20.dp)) {
        OutlinedTextField(
            value = playlistUrl,
            onValueChange = { playlistUrl = it },
            label = { Text("IPTV M3U playlist URL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { viewModel.loadIptvPlaylist(playlistUrl) },
            enabled = playlistUrl.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Load playlist") }

        if (state.iptvChannels.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("Found ${state.iptvChannels.size} channels", style = MaterialTheme.typography.titleMedium)
        }
    }
    LazyColumn {
        itemsIndexed(state.iptvChannels) { index, channel ->
            ListItem(
                headlineContent = { Text(channel.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = channel.groupTitle?.let { group -> { Text(group) } },
                modifier = Modifier.clickable {
                    viewModel.playIptvChannel(index)
                    onItemClick()
                }
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun DlnaTab(viewModel: NetworkViewModel, state: NetworkUiState, onItemClick: () -> Unit) {
    Column(Modifier.padding(20.dp)) {
        Text(
            "Find DLNA/UPnP media servers on your Wi-Fi network.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = { viewModel.scanDlnaDevices() }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Router, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Scan")
        }

        if (state.dlnaBrowsePath.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row {
                state.dlnaBrowsePath.forEachIndexed { index, pair ->
                    TextButton(onClick = { viewModel.dlnaGoBackTo(index) }) { Text(pair.second) }
                    if (index != state.dlnaBrowsePath.lastIndex) Text("/")
                }
            }
        }
    }

    if (state.dlnaBrowsePath.isEmpty()) {
        LazyColumn {
            items(state.dlnaDevices) { device ->
                ListItem(
                    headlineContent = { Text(device.friendlyName) },
                    leadingContent = { Icon(Icons.Filled.Router, contentDescription = null) },
                    modifier = Modifier.clickable { viewModel.openDlnaDevice(device) }
                )
                HorizontalDivider()
            }
        }
    } else {
        LazyColumn {
            items(state.dlnaItems) { item ->
                ListItem(
                    headlineContent = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = {
                        Icon(
                            if (item.isContainer) Icons.Filled.Folder else Icons.Filled.PlayArrow,
                            contentDescription = null
                        )
                    },
                    modifier = Modifier.clickable {
                        if (item.isContainer) {
                            viewModel.openDlnaFolder(item)
                        } else {
                            viewModel.playDlnaItem(item)
                            onItemClick()
                        }
                    }
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun SharesTab(viewModel: NetworkViewModel, onItemClick: () -> Unit) {
    var ftpUrl by remember { mutableStateOf("") }
    var smbUrl by remember { mutableStateOf("") }
    Column(Modifier.padding(20.dp)) {
        Text("FTP", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = ftpUrl,
            onValueChange = { ftpUrl = it },
            placeholder = { Text("ftp://user:pass@host/path/file.mp4") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                viewModel.openSmbOrFtp(ftpUrl, NetworkSourceKind.FTP)
                onItemClick()
            },
            enabled = ftpUrl.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Open from FTP") }

        Spacer(Modifier.height(24.dp))
        Text("SMB", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = smbUrl,
            onValueChange = { smbUrl = it },
            placeholder = { Text("smb://user:pass@host/share/file.mkv") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                viewModel.openSmbOrFtp(smbUrl, NetworkSourceKind.SMB)
                onItemClick()
            },
            enabled = smbUrl.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Open from SMB") }

        Spacer(Modifier.height(16.dp))
        Text(
            "Credentials in the URL are used for this connection but removed from recent history and backups. Use host:port for a custom port.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
