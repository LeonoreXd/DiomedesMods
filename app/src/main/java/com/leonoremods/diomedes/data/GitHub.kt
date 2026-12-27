package com.leonoremods.diomedes.data

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/** Minimal GitHub REST client. All calls block; use Dispatchers.IO. */
class GitHub(private val config: AiSettings) {
    private val client = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build()
    private val repo = config.githubRepo.trim().removePrefix("https://github.com/").removeSuffix(".git").trim('/')

    private fun call(path: String, method: String = "GET", body: JSONObject? = null): String {
        require(config.githubToken.isNotBlank() && repo.count { it == '/' } == 1) { "Isi token dan repo (owner/nama) GitHub di Settings." }
        val request = Request.Builder().url("https://api.github.com/repos/$repo$path")
            .header("Authorization", "Bearer ${config.githubToken}")
            .header("Accept", "application/vnd.github+json")
            .method(method, body?.toString()?.toRequestBody("application/json".toMediaType()))
            .build()
        return client.newCall(request).execute().use { response ->
            val text = response.body.string()
            check(response.isSuccessful) { "GitHub HTTP ${response.code}: ${text.take(200)}" }
            text
        }
    }

    fun test(): String {
        call("/branches/${config.githubBranch}")
        return "GitHub tersambung: $repo (${config.githubBranch})"
    }

    /** Lists a folder or returns the text of a file. */
    fun read(path: String): String {
        val clean = path.trim('/')
        require(".." !in clean && '?' !in clean && '#' !in clean) { "Path tidak valid." }
        val encoded = clean.split('/').joinToString("/") { android.net.Uri.encode(it) }
        val text = call("/contents/$encoded?ref=${android.net.Uri.encode(config.githubBranch)}")
        if (text.startsWith("[")) {
            val items = JSONArray(text)
            return (0 until items.length()).joinToString("\n") {
                val item = items.getJSONObject(it)
                item.getString("type") + " " + item.getString("path")
            }.take(30_000)
        }
        val data = Base64.decode(JSONObject(text).optString("content"), Base64.DEFAULT)
        return data.toString(Charsets.UTF_8).take(60_000)
    }


    /** Create or update one text file. Existing files are fetched first to obtain their blob SHA. */
    fun writeFile(path: String, content: String, message: String): String {
        val clean = path.trim('/')
        require(clean.isNotBlank() && !clean.split('/').any { it == ".." } &&
            '?' !in clean && '#' !in clean && '\\' !in clean) { "Path file tidak valid." }
        require(content.length <= 500_000) { "File terlalu besar untuk penulisan langsung (maksimum 500 KB)." }
        require(message.isNotBlank()) { "Pesan commit wajib diisi." }

        val encoded = clean.split('/').joinToString("/") { android.net.Uri.encode(it) }
        val existing = runCatching {
            JSONObject(call("/contents/$encoded?ref=${android.net.Uri.encode(config.githubBranch)}"))
                .optString("sha").takeIf { it.isNotBlank() }
        }.getOrNull()

        val body = JSONObject()
            .put("message", message)
            .put("content", android.util.Base64.encodeToString(content.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP))
            .put("branch", config.githubBranch)
        if (existing != null) body.put("sha", existing)
        val result = JSONObject(call("/contents/$encoded", "PUT", body))
        val commitSha = result.optJSONObject("commit")?.optString("sha").orEmpty()
        return "File $clean berhasil ${if (existing == null) "dibuat" else "diperbarui"} pada $repo (${config.githubBranch}). Commit: ${commitSha.take(12)}"
    }

    /** Create a branch from the configured base branch. */
    fun createBranch(name: String): String {
        val clean = name.trim()
        require(clean.matches(Regex("[A-Za-z0-9._/-]{1,120}")) && !clean.contains("..")) { "Nama branch tidak valid." }
        val source = JSONObject(call("/git/ref/heads/${android.net.Uri.encode(config.githubBranch)}"))
            .getJSONObject("object").getString("sha")
        call("/git/refs", "POST", JSONObject()
            .put("ref", "refs/heads/$clean")
            .put("sha", source))
        return "Branch $clean berhasil dibuat dari ${config.githubBranch}."
    }

    /** Adds or overwrites the files in one commit. */
    fun push(files: Map<String, String>, folder: String, message: String): String {
        require(files.isNotEmpty()) { "Tidak ada file teks untuk dikirim." }
        val branch = config.githubBranch
        val parent = JSONObject(call("/git/ref/heads/$branch")).getJSONObject("object").getString("sha")
        val baseTree = JSONObject(call("/git/commits/$parent")).getJSONObject("tree").getString("sha")
        val tree = JSONArray()
        files.forEach { (name, content) ->
            val path = listOf(folder.trim().trim('/'), name).filter { it.isNotEmpty() }.joinToString("/")
            tree.put(JSONObject().put("path", path).put("mode", "100644").put("type", "blob").put("content", content))
        }
        val newTree = JSONObject(call("/git/trees", "POST", JSONObject().put("base_tree", baseTree).put("tree", tree))).getString("sha")
        val commit = JSONObject(call("/git/commits", "POST", JSONObject()
            .put("message", message).put("tree", newTree).put("parents", JSONArray().put(parent)))).getString("sha")
        call("/git/refs/heads/$branch", "PATCH", JSONObject().put("sha", commit))
        return "${files.size} file terkirim ke $repo ($branch)."
    }

    companion object {
        /** Text files inside a generated file or zip, keyed by path. */
        fun filesOf(path: String): Map<String, String> {
            val file = File(path)
            if (!file.name.lowercase().endsWith(".zip")) return mapOf(file.name to file.readText())
            val result = LinkedHashMap<String, String>()
            ZipInputStream(file.inputStream()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) result[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                    entry = zip.nextEntry
                }
            }
            return result
        }
    }
}
