package com.maxai.jarvis.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxai.jarvis.data.db.CustomActionDao
import com.maxai.jarvis.data.db.KnowledgeDao
import com.maxai.jarvis.data.repository.AuthRepository
import com.maxai.jarvis.data.repository.AuthResult
import com.maxai.jarvis.util.PreferenceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val knowledgeDao: KnowledgeDao,
    private val customActionDao: CustomActionDao,
    val preferenceManager: PreferenceManager
) : ViewModel() {

    data class UserProfile(
        val name: String = "Sir",
        val email: String = "",
        val address: String = "Not set",
        val imageUri: String? = null,
        val systemTier: String = "Detecting...",
        val recentActions: List<com.maxai.jarvis.data.model.CustomAction> = emptyList()
    )

    private val userDataFlow = combine(
        preferenceManager.userName,
        preferenceManager.userEmail,
        preferenceManager.userAddress,
        preferenceManager.userImageUri
    ) { name, email, address, imageUri ->
        Triple(name, email, address) to imageUri
    }

    val profileState: StateFlow<UserProfile> = combine(
        userDataFlow,
        customActionDao.getAllCustomActions()
    ) { userData, actions ->
        val (userBase, imageUri) = userData
        val (name, email, address) = userBase
        
        UserProfile(
            name = name ?: "Sir",
            email = email ?: "",
            address = address ?: "Not set",
            imageUri = imageUri,
            systemTier = "Institutional Grade",
            recentActions = actions.take(6)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserProfile()
    )

    fun updateProfileImage(uri: String?) {
        viewModelScope.launch {
            preferenceManager.updateProfileImage(uri)
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
        }
    }

    fun deleteAccount(onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = authRepository.deleteAccount()
            if (result is AuthResult.Success) {
                onSuccess()
            }
        }
    }
}
