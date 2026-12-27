package com.leonoremods.diomedes.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leonoremods.diomedes.data.AiSettings
import com.leonoremods.diomedes.data.Attachment
import com.leonoremods.diomedes.data.Attachments
import com.leonoremods.diomedes.data.ChatMessage
import com.leonoremods.diomedes.data.GitHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val Accent = Color(0xFFFF354B)
private val Faded = Color(0xFF9A969E)

private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Diomedes", text))
    Toast.makeText(context, "Disalin", Toast.LENGTH_SHORT).show()
}

/** Renders common Markdown constructs so raw markers are not shown in chat. */
@Composable
private fun MessageBody(content: String, onPreview: (Map<String, String>) -> Unit) {
    val context = LocalContext.current
    val blocks = content.split("```")
    blocks.forEachIndexed { index, part ->
        if (index % 2 == 0) {
            val lines = part.lines()
            var lineIndex = 0
            while (lineIndex < lines.size) {
                val raw = lines[lineIndex]
                val line = raw.trimEnd()
                when {
                    line.isBlank() -> Spacer(Modifier.height(5.dp))
                    line.trimStart().startsWith("|") && line.trimEnd().endsWith("|") -> {
                        val rowLines = mutableListOf<String>()
                        while (lineIndex < lines.size && lines[lineIndex].trim().let { it.startsWith("|") && it.endsWith("|") }) {
                            val candidate = lines[lineIndex].trim()
                            if (!candidate.matches(Regex("\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?"))) {
                                rowLines += candidate
                            }
                            lineIndex++
                        }
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            rowLines.forEachIndexed { rowIndex, row ->
                                val cells = row.trim('|').split('|').map { it.trim() }
                                Row(Modifier.fillMaxWidth().background(if (rowIndex == 0) Color(0xFF29232A) else Color.Transparent).padding(horizontal = 5.dp, vertical = 5.dp)) {
                                    cells.forEach { cell ->
                                        Text(inlineMarkdown(cell), modifier = Modifier.weight(1f).padding(end = 6.dp),
                                            color = Color.White, fontSize = 11.sp, lineHeight = 15.sp)
                                    }
                                }
                                if (rowIndex == 0) HorizontalDivider(color = Color(0xFF51434B))
                            }
                        }
                        continue
                    }
                    else -> {
                        val trimmed = line.trimStart()
                        val heading = Regex("^(#{1,6})\\s+(.+)$").matchEntire(trimmed)
                        val bullet = Regex("^[-*+]\\s+(.+)$").matchEntire(trimmed)
                        val numbered = Regex("^(\\d+)[.)]\\s+(.+)$").matchEntire(trimmed)
                        when {
                            heading != null -> {
                                val level = heading.groupValues[1].length
                                Text(inlineMarkdown(heading.groupValues[2]), fontSize = when (level) { 1 -> 20.sp; 2 -> 18.sp; 3 -> 16.sp; else -> 14.sp },
                                    fontWeight = FontWeight.Bold, lineHeight = 23.sp, modifier = Modifier.padding(top = 5.dp, bottom = 2.dp))
                            }
                            bullet != null -> Row(Modifier.fillMaxWidth().padding(start = 5.dp), verticalAlignment = Alignment.Top) {
                                Text("•", color = Accent, modifier = Modifier.padding(end = 8.dp), fontSize = 14.sp)
                                Text(inlineMarkdown(bullet.groupValues[1]), fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                            }
                            numbered != null -> Row(Modifier.fillMaxWidth().padding(start = 5.dp), verticalAlignment = Alignment.Top) {
                                Text("${numbered.groupValues[1]}.", color = Accent, modifier = Modifier.padding(end = 8.dp), fontSize = 14.sp)
                                Text(inlineMarkdown(numbered.groupValues[2]), fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                            }
                            else -> Text(inlineMarkdown(trimmed), fontSize = 14.sp, lineHeight = 21.sp)
                        }
                    }
                }
                lineIndex++
            }
        } else {
            val first = part.substringBefore('\n', "").trim()
            val language = if (first.length <= 20 && !first.contains(' ')) first else ""
            val code = (if (language.isNotEmpty() || first.isEmpty()) part.substringAfter('\n', part) else part).trimEnd()
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF07070A))) {
                Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(language.ifEmpty { "kode" }, color = Faded, fontSize = 10.sp, modifier = Modifier.weight(1f))
                    if (language.equals("html", true)) TextButton(onClick = {
                        val files = mutableMapOf("index.html" to code)
                        blocks.filterIndexed { i, _ -> i % 2 == 1 }.forEach { block ->
                            when (block.substringBefore('\n').trim().lowercase()) {
                                "css" -> files["style.css"] = block.substringAfter('\n')
                                "js", "javascript" -> files["script.js"] = block.substringAfter('\n')
                            }
                        }
                        onPreview(files)
                    }) { Text("PREVIEW", color = Accent, fontSize = 11.sp) }
                    TextButton(onClick = { copy(context, code) }) { Text("SALIN", color = Accent, fontSize = 11.sp) }
                }
                SelectionContainer {
                    Text(code, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp, softWrap = false,
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(10.dp))
                }
            }
        }
    }
}

private fun inlineMarkdown(source: String): AnnotatedString = buildAnnotatedString {
    val pattern = Regex("(\\*\\*.+?\\*\\*|(?<!\\*)\\*[^*]+\\*|`[^`]+`|~~.+?~~)")
    var cursor = 0
    pattern.findAll(source).forEach { match ->
        append(source.substring(cursor, match.range.first))
        val token = match.value
        when {
            token.startsWith("**") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(token.removePrefix("**").removeSuffix("**")) }
            token.startsWith("~~") -> withStyle(SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)) { append(token.removePrefix("~~").removeSuffix("~~")) }
            token.startsWith("`") -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0xFF29232A), color = Color(0xFF91BFFF))) { append(token.removePrefix("`").removeSuffix("`")) }
            token.startsWith("*") -> withStyle(SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) { append(token.removePrefix("*").removeSuffix("*")) }
        }
        cursor = match.range.last + 1
    }
    append(source.substring(cursor))
}

@Composable
internal fun ChatScreen(modifier: Modifier, config: AiSettings, messages: List<ChatMessage>, busy: Boolean, onSend: (String, List<Attachment>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var attachments by remember { mutableStateOf(emptyList<Attachment>()) }
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    var preview by remember { mutableStateOf<Map<String, String>?>(null) }
    var pushing by remember { mutableStateOf<String?>(null) }
    var folder by remember { mutableStateOf("") }
    var commit by remember { mutableStateOf("Tambah file dari Diomedes") }
    var sending by remember { mutableStateOf(false) }

    fun openPreview(path: String) {
        scope.launch {
            try {
                val files = withContext(Dispatchers.IO) { GitHub.filesOf(path) }
                if (htmlEntry(files) != null) preview = files
                else Toast.makeText(context, "Tidak ada file HTML.", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { Toast.makeText(context, "Gagal: ${e.message}", Toast.LENGTH_LONG).show() }
        }
    }

    preview?.let { files -> PreviewDialog(files) { preview = null } }
    pushing?.let { path ->
        AlertDialog(
            onDismissRequest = { if (!sending) pushing = null },
            title = { Text("Push ke GitHub") },
            text = {
                Column {
                    Text("${config.githubRepo} · ${config.githubBranch}\nFile dengan nama sama akan ditimpa.", fontSize = 12.sp)
                    OutlinedTextField(folder, { folder = it }, label = { Text("Folder (kosong = root)") }, singleLine = true)
                    OutlinedTextField(commit, { commit = it }, label = { Text("Pesan commit") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = !sending && commit.isNotBlank(), onClick = {
                    sending = true
                    scope.launch {
                        val result = try {
                            withContext(Dispatchers.IO) { GitHub(config).push(GitHub.filesOf(path), folder, commit) }
                        } catch (e: Exception) { "Gagal: ${e.message}" }
                        Toast.makeText(context, result, Toast.LENGTH_LONG).show()
                        sending = false
                        pushing = null
                    }
                }) { Text(if (sending) "MENGIRIM…" else "PUSH", color = Accent) }
            },
            dismissButton = { TextButton(enabled = !sending, onClick = { pushing = null }) { Text("BATAL") } }
        )
    }

    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) list.animateScrollToItem(messages.size - 1) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        scope.launch {
            loading = true
            uris.take(5).forEach { uri ->
                try {
                    val item = withContext(Dispatchers.IO) { Attachments.read(context, uri) }
                    attachments = attachments + item
                } catch (e: Exception) {
                    Toast.makeText(context, e.message ?: "Gagal membaca file.", Toast.LENGTH_LONG).show()
                }
            }
            loading = false
        }
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val source = saving
        saving = null
        if (uri != null && source != null) scope.launch {
            val message = try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)!!.use { out -> File(source).inputStream().use { it.copyTo(out) } }
                }
                "Tersimpan"
            } catch (e: Exception) { "Gagal menyimpan: ${e.message}" }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(messages) { message ->
                val mine = message.role == "user"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Column(Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (mine) Color(0xFF35151D) else Color(0xFF17171E)).padding(13.dp)) {
                        Text(if (mine) "YOU" else "DIOMEDES", color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        message.attachmentNames.forEach { Text("📎 $it", color = Faded, fontSize = 12.sp) }
                        MessageBody(message.content) { preview = it }
                        message.outputs.forEach { path ->
                            OutlinedButton(onClick = { saving = path; saver.launch(File(path).name) }) {
                                Text("Simpan ${File(path).name}", fontSize = 12.sp)
                            }
                            val lower = path.lowercase()
                            if (lower.endsWith(".zip") || lower.endsWith(".html"))
                                TextButton(onClick = { openPreview(path) }) { Text("PREVIEW", color = Accent, fontSize = 12.sp) }
                            TextButton(onClick = { pushing = path }) { Text("PUSH KE GITHUB", color = Accent, fontSize = 12.sp) }
                        }
                        if (!mine) TextButton(onClick = { copy(context, message.content) }) {
                            Text("Salin semua", color = Faded, fontSize = 11.sp)
                        }
                    }
                }
            }
            if (busy) item { Text("Diomedes sedang berpikir…", color = Faded, modifier = Modifier.padding(8.dp)) }
        }
        if (loading) Text("Membaca file…", color = Faded, fontSize = 12.sp)
        attachments.forEach { item ->
            TextButton(onClick = { attachments = attachments - item }) { Text("📎 ${item.name}  ✕", fontSize = 12.sp) }
        }
        val ready = !busy && !loading && (input.isNotBlank() || attachments.isNotEmpty())
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF17171E)).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !loading) {
                Icon(Icons.Default.AttachFile, "Lampirkan file atau foto", tint = Accent)
            }
            BasicTextField(value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f).padding(8.dp), maxLines = 6,
                textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 14.sp), cursorBrush = SolidColor(Accent),
                decorationBox = { inner ->
                    if (input.isEmpty()) Text("Tanya atau beri perintah…", color = Faded)
                    inner()
                })
            IconButton(enabled = ready, onClick = {
                onSend(input.ifBlank { "Tolong baca lampiran ini." }, attachments)
                input = ""
                attachments = emptyList()
            }) { Icon(Icons.Default.Send, "Kirim", tint = Accent) }
        }
    }
}
