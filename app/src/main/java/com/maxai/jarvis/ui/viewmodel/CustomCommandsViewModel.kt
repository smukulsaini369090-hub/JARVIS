package com.maxai.jarvis.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxai.jarvis.data.model.CustomAction
import com.maxai.jarvis.data.repository.CustomActionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CustomCommandsViewModel @Inject constructor(
    private val repository: CustomActionRepository
) : ViewModel() {

    val customActions: StateFlow<List<CustomAction>> = repository.getAllCustomActions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun deleteAction(action: CustomAction) {
        viewModelScope.launch {
            repository.deleteCustomAction(action)
        }
    }
}
