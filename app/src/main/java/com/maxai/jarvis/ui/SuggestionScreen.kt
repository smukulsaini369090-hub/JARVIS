package com.maxai.jarvis.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.maxai.jarvis.ui.viewmodel.SuggestionUiState
import com.maxai.jarvis.ui.viewmodel.SuggestionViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuggestionScreen(
    onBack: () -> Unit,
    viewModel: SuggestionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    var text by remember { mutableStateOf("") }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Suggest Features", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Rounded.Lightbulb,
                null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            
            Spacer(Modifier.height(16.dp))
            
            Text(
                "What should MAX AI do next?",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold
            )
            
            Text(
                "Share your ideas for new commands, integrations, or functionalities. Your suggestions help build the future of MAX AI.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = text,
                onValueChange = { if (uiState is SuggestionUiState.Idle) text = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp),
                placeholder = { Text("Example: Book a cab to my office, or remind me about the red laptop I saw on Instagram yesterday...") },
                shape = RoundedCornerShape(16.dp),
                enabled = uiState is SuggestionUiState.Idle
            )

            Spacer(Modifier.height(24.dp))

            when (uiState) {
                is SuggestionUiState.Idle -> {
                    Button(
                        onClick = { viewModel.submitSuggestion(text) },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        enabled = text.isNotBlank()
                    ) {
                        Text("Send Suggestion", fontWeight = FontWeight.Bold)
                    }
                }
                is SuggestionUiState.Submitting -> {
                    CircularProgressIndicator()
                    Text("MAX AI is checking for safety...", modifier = Modifier.padding(top = 8.dp))
                }
                is SuggestionUiState.Success -> {
                    ResultView(
                        icon = Icons.Rounded.CheckCircle,
                        title = "Received, Sir!",
                        message = "Your idea has been noted. Thank you for contributing.",
                        color = Color(0xFF10B981),
                        onReset = { 
                            text = ""
                            viewModel.resetState() 
                        }
                    )
                }
                is SuggestionUiState.Blocked -> {
                    ResultView(
                        icon = Icons.Rounded.Warning,
                        title = "Safety Alert",
                        message = "System has detected inappropriate content. This message will not be sent.",
                        color = MaterialTheme.colorScheme.error,
                        onReset = { viewModel.resetState() }
                    )
                }
                is SuggestionUiState.Error -> {
                    val error = (uiState as SuggestionUiState.Error).message
                    Text(error, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { viewModel.resetState() }, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Retry")
                    }
                }
            }
        }
    }
}

@Composable
fun ResultView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    color: Color,
    onReset: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = color, modifier = Modifier.size(48.dp))
        Text(title, fontWeight = FontWeight.Bold, color = color, style = MaterialTheme.typography.titleLarge)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
        TextButton(onClick = onReset) {
            Text("Write Another")
        }
    }
}
