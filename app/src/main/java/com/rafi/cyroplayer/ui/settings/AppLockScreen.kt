package com.rafi.cyroplayer.ui.settings

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.repository.privacy.AppLockRepository
import com.rafi.cyroplayer.data.repository.privacy.AppLockState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppLockSettingsViewModel @Inject constructor(
    private val repository: AppLockRepository
) : ViewModel() {
    val state: StateFlow<AppLockState> = repository.state

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init { viewModelScope.launch { repository.refresh() } }

    fun setPin(pin: String, confirmPin: String) {
        if (pin.length < 4) { _error.value = "Enter a PIN with at least 4 digits."; return }
        if (pin != confirmPin) { _error.value = "The PINs do not match."; return }
        _error.value = null
        viewModelScope.launch { repository.setPin(pin) }
    }

    fun disable() {
        viewModelScope.launch { repository.disable() }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setBiometricEnabled(enabled) }
    }

    fun clearError() { _error.value = null }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppLockScreen(
    onBack: () -> Unit,
    viewModel: AppLockSettingsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val error by viewModel.error.collectAsState()
    val context = LocalContext.current
    val biometricAvailable = remember { isBiometricAvailable(context) }

    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("App Lock") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Go back") }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).padding(20.dp)) {
            Text(
                "Require a PIN or biometrics when opening the app.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(20.dp))

            if (state.enabled && state.hasPin) {
                ListItem(
                    headlineContent = { Text("App Lock is enabled") },
                    trailingContent = {
                        TextButton(onClick = viewModel::disable) { Text("Turn off") }
                    }
                )
                HorizontalDivider()
                if (biometricAvailable) {
                    ListItem(
                        headlineContent = { Text("Fingerprint / Face unlock") },
                        supportingContent = { Text("You can unlock with biometrics as well as your PIN.") },
                        trailingContent = {
                            Switch(
                                checked = state.biometricEnabled,
                                onCheckedChange = viewModel::setBiometricEnabled
                            )
                        }
                    )
                } else {
                    Text(
                        "Biometric unlock is not set up or supported on this device.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text("To change your PIN, enter a new one below:", style = MaterialTheme.typography.titleMedium)
            } else {
                Text("Set a PIN to enable App Lock:", style = MaterialTheme.typography.titleMedium)
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it; viewModel.clearError() },
                label = { Text("New PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = confirmPin,
                onValueChange = { confirmPin = it; viewModel.clearError() },
                label = { Text("Confirm PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    viewModel.setPin(pin, confirmPin)
                    pin = ""; confirmPin = ""
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (state.enabled) "Update PIN" else "Enable App Lock") }
        }
    }
}

private fun isBiometricAvailable(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
        BiometricManager.BIOMETRIC_SUCCESS
