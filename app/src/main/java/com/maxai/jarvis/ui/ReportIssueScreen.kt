package com.maxai.jarvis.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.maxai.jarvis.util.LastActionRegistry
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.VoiceRecorder
import kotlinx.coroutines.launch
import java.io.File
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportIssueScreen(
    onBack: () -> Unit,
    preferenceManager: PreferenceManager
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val voiceRecorder = remember { VoiceRecorder(context) }
    
    var expanded by remember { mutableStateOf(false) }
    val categories = listOf("Inappropriate Content", "Incorrect Info (Hallucination)", "Harmful/Dangerous", "Hate Speech", "Not Responding/Glitch")
    var selectedCategory by remember { mutableStateOf(categories[0]) }
    
    var description by remember { mutableStateOf("") }
    var autoFetchLast by remember { mutableStateOf(false) }
    var urgency by remember { mutableStateOf("Low") }
    
    var showTicketDialog by remember { mutableStateOf(false) }
    var ticketId by remember { mutableStateOf("") }

    var screenshotPath by remember { mutableStateOf<String?>(null) }
    var voiceNotePath by remember { mutableStateOf<String?>(null) }
    var isRecording by remember { mutableStateOf(false) }

    // Receiver for screenshot
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == "com.maxai.jarvis.SCREENSHOT_CAPTURED") {
                    screenshotPath = intent.getStringExtra("path")
                    Toast.makeText(context, "Screenshot attached!", Toast.LENGTH_SHORT).show()
                }
            }
        }
        val filter = IntentFilter("com.maxai.jarvis.SCREENSHOT_CAPTURED")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Report Issue") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .padding(16.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Category Dropdown
            Text(text = "Issue Category", style = MaterialTheme.typography.titleMedium)
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = selectedCategory,
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier.menuAnchor(),
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    categories.forEach { category ->
                        DropdownMenuItem(
                            text = { Text(category) },
                            onClick = {
                                selectedCategory = category
                                expanded = false
                            }
                        )
                    }
                }
            }

            // 2. Context Capture
            Text(text = "Context & Description", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { 
                        val intent = Intent("com.maxai.jarvis.CAPTURE_FOR_REPORT").apply {
                            setPackage(context.packageName)
                        }
                        context.sendBroadcast(intent)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (screenshotPath != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    )
                ) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (screenshotPath != null) "Attached" else "Screenshot")
                }
                
                IconButton(
                    onClick = { 
                        if (isRecording) {
                            voiceRecorder.stopRecording()
                            isRecording = false
                            voiceNotePath = context.cacheDir.absolutePath + "/report_voice_note.m4a"
                            Toast.makeText(context, "Voice note saved!", Toast.LENGTH_SHORT).show()
                        } else {
                            val file = voiceRecorder.startRecording()
                            if (file != null) {
                                isRecording = true
                                Toast.makeText(context, "Recording... (30s max)", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Failed to start recording", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (isRecording) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic, 
                        contentDescription = null, 
                        tint = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
                
                if (voiceNotePath != null && !isRecording) {
                    Text("Voice Attached", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = autoFetchLast, 
                    onCheckedChange = { 
                        autoFetchLast = it 
                        if (it) {
                            val lastP = LastActionRegistry.lastPrompt
                            val lastR = LastActionRegistry.lastResponse
                            description = "Last Prompt: $lastP\nLast AI Response: $lastR"
                        }
                    }
                )
                Text("Auto-Fetch Last Response")
            }

            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 2000) description = it },
                label = { Text("Describe the issue") },
                modifier = Modifier.fillMaxWidth().height(150.dp),
                supportingText = {
                    val wordCount = description.split(Regex("\\s+")).filter { it.isNotBlank() }.size
                    Text("$wordCount words")
                }
            )

            // 4. Urgency Selector
            Text(text = "Urgency", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                listOf("Low", "Medium", "High").forEach { level ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = urgency == level, onClick = { urgency = level })
                        Text(text = level, modifier = Modifier.padding(end = 16.dp))
                    }
                }
            }

            // 5. Submission
            Button(
                onClick = {
                    ticketId = "#MAX-${(1000..9999).random()}"
                    
                    // Compile Metadata
                    val metadata = """
                        Ticket ID: $ticketId
                        Category: $selectedCategory
                        Urgency: $urgency
                        Timestamp: ${Date()}
                        Device: ${Build.MODEL} (Android ${Build.VERSION.RELEASE})
                        AI Model: Gemma 2B INT4
                        Description: $description
                    """.trimIndent()

                    // Launch Email Intent
                    val emailIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        action = Intent.ACTION_SEND_MULTIPLE
                        type = "message/rfc822"
                        putExtra(Intent.EXTRA_EMAIL, arrayOf("support@maxaiassistant.com"))
                        putExtra(Intent.EXTRA_SUBJECT, "Issue Report: $ticketId [$selectedCategory]")
                        putExtra(Intent.EXTRA_TEXT, metadata)
                        
                        val uris = ArrayList<Uri>()
                        screenshotPath?.let { 
                            val file = File(it)
                            if (file.exists()) {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                uris.add(uri)
                            }
                        }
                        voiceNotePath?.let {
                            val file = File(it)
                            if (file.exists()) {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                uris.add(uri)
                            }
                        }
                        
                        if (uris.isNotEmpty()) {
                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        }
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }

                    try {
                        context.startActivity(Intent.createChooser(emailIntent, "Send Report via..."))
                    } catch (e: Exception) {
                        Toast.makeText(context, "No email app found", Toast.LENGTH_SHORT).show()
                    }

                    // Local Ban List for High Urgency
                    if (urgency == "High") {
                        val responseToBan = LastActionRegistry.lastResponse
                        if (responseToBan.isNotBlank() && responseToBan != "No intent detected") {
                            coroutineScope.launch {
                                preferenceManager.addBannedPhrase(responseToBan)
                            }
                        }
                    }

                    showTicketDialog = true
                    
                    // Immediate content clearing
                    val clearIntent = Intent("com.maxai.jarvis.CLEAR_CONTENT").apply {
                        setPackage(context.packageName)
                    }
                    context.sendBroadcast(clearIntent)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = description.isNotBlank()
            ) {
                Text("Submit Report")
            }

            // 6. Disclaimer
            Text(
                text = "AI can make mistakes. Please verify important information. Report any harmful content to help us improve.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Light
            )
        }
    }

    if (showTicketDialog) {
        AlertDialog(
            onDismissRequest = { showTicketDialog = false },
            confirmButton = {
                TextButton(onClick = { 
                    showTicketDialog = false
                    onBack()
                }) {
                    Text("OK")
                }
            },
            title = { Text("Report Submitted") },
            text = { 
                Text("Your issue has been logged. Ticket ID: $ticketId\n\nWe have received your report. Our team will review this AI content within 24 hours.") 
            }
        )
    }
}
