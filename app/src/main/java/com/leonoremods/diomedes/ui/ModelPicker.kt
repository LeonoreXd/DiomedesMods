package com.leonoremods.diomedes.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leonoremods.diomedes.data.AiSettings
import com.leonoremods.diomedes.data.ChatRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Accent = Color(0xFFFF354B)

internal fun levelLabel(level: String) = when (level) {
    "low" -> "Rendah"
    "medium" -> "Sedang"
    else -> "Tinggi"
}

/** Chip on the chat page: shows the active model and effort, opens the picker. */
@Composable
internal fun ModelChip(config: AiSettings, onChange: (AiSettings) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val name = config.model.substringAfterLast('/').ifBlank { "pilih model" }
    OutlinedButton(onClick = { open = true }) {
        Text("$name · ${levelLabel(config.reasoningLevel)}", fontSize = 12.sp)
    }
    if (open) ModelSheet(config, onChange) { open = false }
}

/** Lists models from the Base URL and API key in Settings, plus the effort level. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelSheet(config: AiSettings, onChange: (AiSettings) -> Unit, onDismiss: () -> Unit) {
    var models by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(config.baseUrl, config.apiKey) {
        loading = true
        error = ""
        try {
            models = withContext(Dispatchers.IO) { ChatRepository().listModels(config) }
            if (models.isEmpty()) error = "Server tidak mengembalikan daftar model."
        } catch (e: Exception) {
            error = e.message ?: "Gagal memuat model. Cek Base URL dan API Key di Settings."
        }
        loading = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF17151A)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text("Model", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            when {
                loading -> Text("Memuat daftar model…", fontSize = 12.sp)
                error.isNotBlank() -> Text(error, color = Accent, fontSize = 12.sp)
                else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    items(models) { (name, id) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onChange(config.copy(model = id)); onDismiss() }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(name, fontSize = 14.sp, color = if (id == config.model) Accent else Color.White)
                                Text(id, fontSize = 10.sp, color = Color(0xFF9A969E))
                            }
                            if (id == config.model) Text("✓", color = Accent)
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color(0xFF3A252B))
            Text("Upaya (level berpikir)", fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("low", "medium", "high").forEach { level ->
                    FilterChip(
                        selected = config.reasoningLevel == level,
                        onClick = { onChange(config.copy(reasoningLevel = level)) },
                        label = { Text(levelLabel(level), fontSize = 12.sp) }
                    )
                }
            }
        }
    }
}
