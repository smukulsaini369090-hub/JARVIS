package com.maxai.jarvis.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import com.maxai.jarvis.data.model.Knowledge
import com.maxai.jarvis.ui.viewmodel.KnowledgeBaseViewModel
import com.maxai.jarvis.util.BiometricAuthManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowledgeBaseScreen(
    onBack: () -> Unit,
    viewModel: KnowledgeBaseViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = com.maxai.jarvis.util.ActivityUtils.findActivity(context)
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val knowledgeList by viewModel.knowledgeList.collectAsState()
    val frequentContacts by viewModel.frequentContacts.collectAsState()
    val userName by viewModel.preferenceManager.userName.collectAsState(initial = "")
    val userEmail by viewModel.preferenceManager.userEmail.collectAsState(initial = "")
    val userAddress by viewModel.preferenceManager.userAddress.collectAsState(initial = "")

    var isUnlocked by remember { mutableStateOf(false) }
    var showPersonalDetails by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Memory & Knowledge", fontWeight = FontWeight.Black) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!isUnlocked) {
                        IconButton(onClick = {
                            android.widget.Toast.makeText(context, "Lock clicked", android.widget.Toast.LENGTH_SHORT).show()
                            if (activity != null) {
                                val available = BiometricAuthManager.isBiometricAvailable(activity)
                                if (available) {
                                    BiometricAuthManager.showBiometricPrompt(
                                        activity = activity,
                                        onSuccess = { isUnlocked = true },
                                        onError = { error ->
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar(error)
                                            }
                                        }
                                    )
                                } else {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Biometric lock not configured on this device.")
                                    }
                                }
                            } else {
                                android.widget.Toast.makeText(context, "System Error: Activity not found", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Icon(Icons.Rounded.Lock, contentDescription = "Unlock Vault", tint = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        Icon(Icons.Rounded.LockOpen, contentDescription = "Vault Unlocked", tint = Color(0xFF10B981), modifier = Modifier.padding(end = 12.dp))
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header: Vault Status
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isUnlocked) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.2f) 
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isUnlocked) Icons.Rounded.VerifiedUser else Icons.Rounded.GppMaybe,
                            contentDescription = null,
                            tint = if (isUnlocked) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                if (isUnlocked) "The Vault is Open" else "Memory Vault Locked",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isUnlocked) "You can now view and edit sensitive information." 
                                else "Biometric authentication required to manage personal memory.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Section: Personal Identity
            item {
                Text(
                    "Personal Identity",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                IdentityCard(
                    isUnlocked = isUnlocked,
                    name = userName ?: "Not set",
                    email = userEmail ?: "Not set",
                    address = userAddress ?: "Not set",
                    onEdit = { showPersonalDetails = true }
                )
            }

            // Section: Frequent Contacts
            if (frequentContacts.isNotEmpty()) {
                item {
                    Text(
                        "Frequent Contacts",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.05f))
                    ) {
                        Column(Modifier.padding(8.dp)) {
                            frequentContacts.forEach { contact ->
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.ContactPhone, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                    Spacer(Modifier.width(16.dp))
                                    Column {
                                        Text(contact.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                        Text(if (isUnlocked) contact.number else "••••••••", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (contact != frequentContacts.last()) {
                                    HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.05f))
                                }
                            }
                        }
                    }
                }
            }

            // Section: Learned Facts & Clipboard
            item {
                Text(
                    "Knowledge Base",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            if (knowledgeList.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("MAX AI hasn't learned anything yet.", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    }
                }
            } else {
                items(knowledgeList) { item ->
                    KnowledgeItemCard(
                        item = item,
                        isUnlocked = isUnlocked,
                        onDelete = { viewModel.deleteKnowledge(item) }
                    )
                }
            }
        }
    }

    if (showPersonalDetails) {
        PersonalDetailsEditDialog(
            currentName = userName ?: "",
            currentEmail = userEmail ?: "",
            currentAddress = userAddress ?: "",
            onDismiss = { showPersonalDetails = false },
            onSave = { n, e, a ->
                viewModel.updatePersonalDetails(n, e, a)
                showPersonalDetails = false
            }
        )
    }
}

@Composable
fun IdentityCard(
    isUnlocked: Boolean,
    name: String,
    email: String,
    address: String,
    onEdit: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp
    ) {
        Column(Modifier.padding(16.dp)) {
            IdentityRow(Icons.Rounded.Badge, "Name", if (isUnlocked) name else "••••••••")
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
            IdentityRow(Icons.Rounded.AlternateEmail, "Email", if (isUnlocked) email else "••••••••")
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
            IdentityRow(Icons.Rounded.HomeWork, "Address", if (isUnlocked) address else "••••••••")
            
            if (isUnlocked) {
                Spacer(Modifier.height(16.dp))
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.align(Alignment.End),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Update Details")
                }
            }
        }
    }
}

@Composable
fun IdentityRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun KnowledgeItemCard(
    item: Knowledge,
    isUnlocked: Boolean,
    onDelete: () -> Unit
) {
    val isSensitive = item.category == "CLIPBOARD" || item.content.length < 50 // Heuristic for keys/codes
    
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                when (item.category) {
                    "CLIPBOARD" -> Icons.Rounded.ContentPaste
                    "FACT" -> Icons.Rounded.AutoAwesome
                    else -> Icons.Rounded.Psychology
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isSensitive && !isUnlocked) "Content Encrypted • Use Lock to View" else item.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isSensitive && !isUnlocked) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(item.timestamp)),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            if (isUnlocked) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun PersonalDetailsEditDialog(
    currentName: String,
    currentEmail: String,
    currentAddress: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    var email by remember { mutableStateOf(currentEmail) }
    var address by remember { mutableStateOf(currentAddress) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Identity", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") })
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") })
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, minLines = 2)
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, email, address) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
