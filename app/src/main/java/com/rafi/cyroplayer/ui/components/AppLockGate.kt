package com.rafi.cyroplayer.ui.components

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rafi.cyroplayer.data.repository.privacy.AppLockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppLockGateViewModel @Inject constructor(
    private val repository: AppLockRepository
) : ViewModel() {
    val lockState = repository.state
    val isUnlocked: StateFlow<Boolean> = repository.isUnlockedThisSession

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init { viewModelScope.launch { repository.refresh() } }

    fun verifyPin(pin: String) {
        viewModelScope.launch {
            if (!repository.verifyPin(pin)) _error.value = "Incorrect PIN"
            else _error.value = null
        }
    }

    fun markUnlockedByBiometric() = repository.markUnlockedByBiometric()

    fun clearError() { _error.value = null }
}

/**
 * Wraps app content: when App Lock is enabled and this session hasn't been unlocked yet,
 * shows a PIN (+ optional biometric) prompt first. Sits inside [PermissionGate] in
 * MainActivity so media permissions are still requested only after the app is unlocked.
 */
@Composable
fun AppLockGate(
    viewModel: AppLockGateViewModel = hiltViewModel(),
    content: @Composable () -> Unit
) {
    val lockState by viewModel.lockState.collectAsState()
    val isUnlocked by viewModel.isUnlocked.collectAsState()

    if (!lockState.enabled || !lockState.hasPin || isUnlocked) {
        content()
    } else {
        AppLockPrompt(viewModel)
    }
}

@Composable
private fun AppLockPrompt(viewModel: AppLockGateViewModel) {
    val lockState by viewModel.lockState.collectAsState()
    val error by viewModel.error.collectAsState()
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }

    val biometricAvailable = remember(lockState.biometricEnabled) {
        lockState.biometricEnabled &&
            BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    // Offer biometric immediately when it's the user's configured preference.
    LaunchedEffect(biometricAvailable) {
        if (biometricAvailable) {
            val activity = context as? FragmentActivity ?: return@LaunchedEffect
            showBiometricPrompt(activity, onSuccess = { viewModel.markUnlockedByBiometric() })
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("CyroPlayer is locked", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it; viewModel.clearError() },
            label = { Text("Enter PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true
        )
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { viewModel.verifyPin(pin) }, enabled = pin.isNotBlank()) { Text("Unlock") }

        if (biometricAvailable) {
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = {
                val activity = context as? FragmentActivity
                if (activity != null) {
                    showBiometricPrompt(activity, onSuccess = { viewModel.markUnlockedByBiometric() })
                }
            }) {
                Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Try biometrics")
            }
        }
    }
}

private fun showBiometricPrompt(activity: FragmentActivity, onSuccess: () -> Unit) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }
            // Errors/failures just leave the PIN field as the fallback — no extra UI needed.
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock CyroPlayer")
        .setSubtitle("Verify with fingerprint or face recognition")
        .setNegativeButtonText("Use PIN")
        .build()
    prompt.authenticate(info)
}
