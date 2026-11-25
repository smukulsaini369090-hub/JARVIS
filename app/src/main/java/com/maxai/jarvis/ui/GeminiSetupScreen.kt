package com.maxai.jarvis.ui

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.ai.client.generativeai.GenerativeModel
import timber.log.Timber
import com.maxai.jarvis.data.security.GeminiKeyManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeminiSetupScreen(
    keyManager: GeminiKeyManager,
    onBack: () -> Unit,
    onNavigateToEval: () -> Unit
) {
    var apiKeyInput by remember { mutableStateOf(keyManager.getApiKey() ?: "") }
    var isKeyVisible by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testLatencyMs by remember { mutableStateOf<Long?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isCustomKey = keyManager.isUserCustomKeySet()
    val hasKey = keyManager.hasValidKey()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("BYOK Dashboard", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // --- BYOK Security Header Badge ---
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Security,
                        contentDescription = "Encryption",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "Hardware Encrypted Storage",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            keyManager.getEncryptionInfo(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // --- Status Overview Card ---
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Active Key Status", fontWeight = FontWeight.Bold)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (hasKey) Color(0xFF1B5E20) else MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = if (isCustomKey) "Custom Key Active" else if (hasKey) "Default Key Active" else "No Key Set",
                                color = if (hasKey) Color.White else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Masked Key: ${keyManager.getMaskedApiKey()}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // --- Key Input Section ---
            Text(
                "Bring Your Own Key (Gemini API)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Enter your personal Google AI Studio key below. It will be encrypted using AES-256 and stored on-device only.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it.trim() },
                label = { Text("Gemini API Key") },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.VpnKey, null) },
                trailingIcon = {
                    IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                        Icon(
                            imageVector = if (isKeyVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = if (isKeyVisible) "Hide Key" else "Show Key"
                        )
                    }
                },
                visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, "https://aistudio.google.com/app/apikey".toUri())
                        context.startActivity(intent)
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.filledTonalButtonColors()
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Get Free Key", fontSize = 13.sp)
                }

                Button(
                    onClick = {
                        if (apiKeyInput.isNotBlank()) {
                            keyManager.saveApiKey(apiKeyInput)
                            testResult = "Saved and Encrypted Successfully!"
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = apiKeyInput.isNotBlank()
                ) {
                    Icon(Icons.Default.Save, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Key", fontSize = 13.sp)
                }
            }

            if (isCustomKey) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Remove Saved Key")
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            var activeModelName by remember { mutableStateOf(keyManager.getWorkingModel()) }

            // --- Connection & Latency Diagnostics ---
            OutlinedButton(
                onClick = {
                    coroutineScope.launch {
                        isTesting = true
                        testResult = "Testing Multi-Model Pipeline connectivity..."
                        testLatencyMs = null
                        val startTime = System.currentTimeMillis()
                        val activeKey = apiKeyInput.ifBlank { keyManager.getApiKey() ?: "" }
                        var successfulModel: String? = null
                        var resText: String? = null
                        var lastErr: String? = null

                        for (modelName in keyManager.getOrderedModelPipeline()) {
                            try {
                                val model = GenerativeModel(modelName = modelName, apiKey = activeKey)
                                val response = model.generateContent("Respond 'MAX AI Connected'").text
                                if (!response.isNullOrBlank()) {
                                    successfulModel = modelName
                                    resText = response
                                    keyManager.saveWorkingModel(modelName)
                                    activeModelName = modelName
                                    break
                                }
                            } catch (e: Exception) {
                                lastErr = e.message
                                Timber.w("Test connection failed for model '$modelName': ${e.message}")
                            }
                        }

                        val latency = System.currentTimeMillis() - startTime
                        testLatencyMs = latency

                        if (successfulModel != null) {
                            testResult = resText ?: "MAX AI Connected!"
                        } else {
                            testResult = "Connection Failed: ${lastErr ?: "All models in pipeline unreachable."}"
                        }
                        isTesting = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isTesting && (apiKeyInput.isNotBlank() || hasKey)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Testing Pipeline...")
                } else {
                    Icon(Icons.Default.Speed, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Test Connection & Multi-Model Ping")
                }
            }

            testResult?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (msg.contains("Failed") || msg.contains("Error")) 
                            MaterialTheme.colorScheme.errorContainer 
                        else 
                            MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (msg.contains("Failed") || msg.contains("Error")) Icons.Default.Error else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (msg.contains("Failed") || msg.contains("Error")) MaterialTheme.colorScheme.error else Color(0xFF2E7D32)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                msg,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        testLatencyMs?.let { latency ->
                            Text(
                                "Active Model: $activeModelName | Latency: ${latency}ms",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 4.dp, start = 32.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // --- Features Enabled by BYOK ---
            Text(
                "Features Powered by Your Key",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))

            val features = listOf(
                "Multi-Step Chain of Thought (CoT) Reasoning" to "Executes complex multi-app pipelines sequentially.",
                "Agentic Self-Healing UI Automation" to "Auto-detects moved or updated buttons across app updates.",
                "Smart Context & Notification AI" to "Classifies notifications and analyzes shopping screens in real-time."
            )

            features.forEach { (title, desc) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(20.dp)
                            .padding(top = 2.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
            OutlinedButton(
                onClick = onNavigateToEval,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Science, null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open A/B Evaluation Dashboard")
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Remove Saved Key") },
            text = { Text("Are you sure you want to remove your saved Gemini API key from encrypted storage?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        keyManager.clearApiKey()
                        apiKeyInput = ""
                        testResult = "Key removed from secure storage."
                        testLatencyMs = null
                        showDeleteDialog = false
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
