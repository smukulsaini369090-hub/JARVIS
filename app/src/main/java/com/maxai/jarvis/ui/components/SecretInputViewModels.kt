package com.maxai.jarvis.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * In-memory-only ViewModels for sensitive form inputs (passwords & API keys).
 * Survives configuration changes (rotation / split-screen) without writing plaintext
 * secrets into SavedStateHandle or Android instance-state Bundles.
 */
class LoginSecretViewModel : ViewModel() {
    var password by mutableStateOf("")

    override fun onCleared() {
        password = ""
    }
}

class SignupSecretViewModel : ViewModel() {
    var password by mutableStateOf("")
    var confirmPassword by mutableStateOf("")

    override fun onCleared() {
        password = ""
        confirmPassword = ""
    }
}

class GeminiSetupSecretViewModel : ViewModel() {
    var apiKeyInput by mutableStateOf("")
    var backupKeyInput by mutableStateOf("")
    var fallbackApiKeyInput by mutableStateOf("")

    override fun onCleared() {
        apiKeyInput = ""
        backupKeyInput = ""
        fallbackApiKeyInput = ""
    }
}

@Composable
inline fun <reified T : ViewModel> rememberSecretViewModel(crossinline fallback: () -> T): T {
    val owner = LocalViewModelStoreOwner.current
    return if (owner != null) {
        viewModel(viewModelStoreOwner = owner)
    } else {
        remember { fallback() }
    }
}
