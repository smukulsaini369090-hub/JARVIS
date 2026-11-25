package com.maxai.jarvis.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxai.jarvis.data.db.KnowledgeDao
import com.maxai.jarvis.data.model.Knowledge
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.ContactManager
import android.content.Context
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class KnowledgeBaseViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val knowledgeDao: com.maxai.jarvis.data.db.KnowledgeDao,
    val preferenceManager: PreferenceManager
) : ViewModel() {

    private val _frequentContacts = MutableStateFlow<List<ContactManager.ContactMatch>>(emptyList())
    val frequentContacts = _frequentContacts.asStateFlow()

    init {
        loadFrequentContacts()
    }

    private fun loadFrequentContacts() {
        viewModelScope.launch {
            _frequentContacts.value = ContactManager.getFrequentContacts(context)
        }
    }

    val knowledgeList: StateFlow<List<Knowledge>> = knowledgeDao.getAllKnowledge()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun deleteKnowledge(knowledge: Knowledge) {
        viewModelScope.launch {
            knowledgeDao.deleteKnowledge(knowledge)
        }
    }

    fun addKnowledge(category: String, content: String) {
        viewModelScope.launch {
            knowledgeDao.insertKnowledge(Knowledge(category = category, content = content))
        }
    }

    fun updatePersonalDetails(name: String, email: String, address: String) {
        viewModelScope.launch {
            preferenceManager.updatePersonalDetails(name = name, email = email, address = address)
        }
    }
}
