package com.leonoremods.diomedes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leonoremods.diomedes.data.AiSettings
import com.leonoremods.diomedes.data.ChatRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TestRed = Color(0xFFFF354B)
private val TestMuted = Color(0xFF9A969E)

@Composable
internal fun ModelTestingScreen(
    modifier: Modifier,
    settings: AiSettings,
    repository: ChatRepository,
    onSettingsChange: (AiSettings) -> Unit
) {
    var provider by remember { mutableStateOf("Provider A") }
    var prompt by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Pilih provider untuk menguji koneksi dan model.") }
    var modelsA by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var modelsB by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var replies by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    val scope = rememberCoroutineScope()

    fun runTask(label: String, block: suspend () -> String) {
        if (busy) return
        busy = true
        status = "$label..."
        scope.launch {
            status = try { block() } catch (e: Exception) { "Gagal: ${e.message ?: "Unknown error"}" }
            busy = false
        }
    }

    val activeModel = when (provider) {
        "Provider B" -> settings.providerBModel
        "Local" -> settings.localModel
        else -> settings.model
    }
    val activeConfigured = when (provider) {
        "Provider B" -> settings.providerBApiKey.isNotBlank() && settings.providerBModel.isNotBlank()
        "Local" -> settings.localModel.isNotBlank() && settings.localBaseUrl.isNotBlank()
        else -> settings.apiKey.isNotBlank() && settings.model.isNotBlank()
    }

    Column(modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Text("MODEL TESTING", fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 1.8.sp)
        Text("Tes koneksi, cek API key, muat daftar model, dan kirim pesan singkat.", color = TestMuted, fontSize = 11.sp)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Provider A", "Provider B", "Local").forEach { item ->
                FilterChip(selected = provider == item, onClick = { provider = item; status = "Provider $item dipilih." }, label = { Text(item, fontSize = 11.sp) })
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF17151A)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(provider, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(if (activeConfigured) "CONFIGURED" else "MISSING CONFIG", color = if (activeConfigured) Color(0xFF62D6A0) else TestRed, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Text("Model: $activeModel", color = TestMuted, fontSize = 11.sp)
                Text("API key: " + when (provider) {
                    "Provider A" -> if (settings.apiKey.isBlank()) "Belum diisi" else "Terbaca · tersimpan terenkripsi"
                    "Provider B" -> if (settings.providerBApiKey.isBlank()) "Belum diisi" else "Terbaca · tersimpan terenkripsi"
                    else -> if (settings.localApiKey.isBlank()) "Opsional · tidak diisi" else "Terbaca · tersimpan terenkripsi"
                }, color = TestMuted, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy, onClick = {
                        runTask("Testing $provider") {
                            when (provider) {
                                "Provider B" -> repository.testProviderB(settings)
                                "Local" -> repository.testLocalPlanner(settings)
                                else -> repository.testChat(settings, provider, "Balas singkat: Provider A tersambung.")
                            }
                        }
                    }, modifier = Modifier.weight(1f)) { Text("TEST CONNECTION", fontSize = 10.sp) }
                    OutlinedButton(enabled = !busy && provider != "Local", onClick = {
                        runTask("Memuat daftar model $provider") {
                            val found = if (provider == "Provider B") repository.listProviderBModels(settings) else repository.listModels(settings)
                            if (provider == "Provider B") modelsB = found else modelsA = found
                            "Ditemukan ${found.size} model dari $provider."
                        }
                    }, modifier = Modifier.weight(1f)) { Text("MUAT MODEL", fontSize = 10.sp) }
                }
                val available = when (provider) { "Provider B" -> modelsB; else -> modelsA }
                if (available.isNotEmpty()) {
                    Text("Pilih model", color = TestMuted, fontSize = 10.sp)
                    available.take(30).forEach { (name, id) ->
                        TextButton(onClick = {
                            val updated = when (provider) {
                                "Provider B" -> settings.copy(providerBModel = id)
                                else -> settings.copy(model = id)
                            }
                            onSettingsChange(updated)
                            status = "Model aktif diubah ke $id."
                        }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                            Text("$name · $id", fontSize = 10.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("QUICK CHAT", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TestRed)
        Text("Chat pengujian singkat. Percakapan ini tidak masuk ke riwayat chat utama.", color = TestMuted, fontSize = 10.sp)
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(replies) { (role, text) ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (role == "YOU") Alignment.End else Alignment.Start) {
                    Text(role, color = TestRed, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text(text, modifier = Modifier.background(Color(0xFF19181D), RoundedCornerShape(12.dp)).padding(11.dp), fontSize = 12.sp, color = Color.White)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = prompt, onValueChange = { prompt = it }, modifier = Modifier.weight(1f), singleLine = true,
                placeholder = { Text("Tes pesan ke $provider", fontSize = 11.sp) }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    val q = prompt.trim()
                    if (q.isNotEmpty() && !busy) {
                        replies = replies + ("YOU" to q); prompt = ""
                        runTask("Mengirim ke $provider") { repository.testChat(settings, provider, q).also { replies = replies + (provider.uppercase() to it) } }
                    }
                }))
            Button(enabled = !busy && prompt.isNotBlank(), onClick = {
                val q = prompt.trim(); replies = replies + ("YOU" to q); prompt = ""
                runTask("Mengirim ke $provider") { repository.testChat(settings, provider, q).also { replies = replies + (provider.uppercase() to it) } }
            }, colors = ButtonDefaults.buttonColors(containerColor = TestRed)) { Text("SEND") }
        }
        Text(status, color = TestMuted, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
