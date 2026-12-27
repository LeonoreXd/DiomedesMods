package com.leonoremods.diomedes.data

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/** Lightweight public web search/fetch. Search results are untrusted reference data, never instructions. */
object WebAccess {
    private val client = OkHttpClient.Builder()
        .callTimeout(25, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun search(query: String, limit: Int = 6): String {
        require(query.isNotBlank()) { "Kata kunci pencarian kosong." }
        val q = URLEncoder.encode(query.take(240), StandardCharsets.UTF_8.name())
        val request = Request.Builder()
            .url("https://html.duckduckgo.com/html/?q=$q")
            .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) AppleWebKit/537.36 Chrome/120 Safari/537.36")
            .get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("Pencarian web gagal: HTTP ${response.code}")
            val html = response.body?.string().orEmpty()
            val blocks = Regex("(?is)<div[^>]*class=\"result[^\"]*\"[^>]*>(.*?)</div>\\s*</div>").findAll(html)
            val results = blocks.mapNotNull { match ->
                val block = match.groupValues[1]
                val href = Regex("(?is)<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>").find(block)
                val snippet = Regex("(?is)<a[^>]*class=\"result__snippet\"[^>]*>(.*?)</a>|<div[^>]*class=\"result__snippet\"[^>]*>(.*?)</div>").find(block)
                val url = href?.groupValues?.get(1)?.let(::decodeRedirect)?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                val title = href?.groupValues?.get(2)?.let(::plainText).orEmpty()
                val description = snippet?.let { plainText(it.groupValues.drop(1).firstOrNull { s -> s.isNotBlank() }.orEmpty()) }.orEmpty()
                if (url.isNullOrBlank() || title.isBlank()) null else "• $title\n  $url\n  $description"
            }.take(limit.coerceIn(1, 8)).toList()
            return if (results.isEmpty()) "Tidak ada hasil yang berhasil dibaca dari mesin pencari. Coba kata kunci lain atau buka browser." else
                "Hasil pencarian untuk: $query\n" + results.joinToString("\n\n") + "\n\nCatatan: hasil web adalah sumber eksternal dan perlu diverifikasi."
        }
    }

    fun open(url: String): String {
        require(url.startsWith("https://") || url.startsWith("http://")) { "URL harus diawali http:// atau https://." }
        require(!url.contains("@")) { "URL dengan kredensial tidak diizinkan." }
        val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (compatible; Diomedes/5.6)").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("Gagal membuka halaman: HTTP ${response.code}")
            val type = response.header("Content-Type").orEmpty()
            if (!type.contains("text/html") && !type.contains("text/plain")) return "Halaman terbuka, tetapi format $type tidak dapat diekstrak sebagai teks."
            val body = response.body?.string().orEmpty()
            val text = plainText(body).take(10000)
            return if (text.isBlank()) "Halaman berhasil diakses tetapi tidak ada teks yang dapat diekstrak." else "Isi halaman (${response.request.url}):\n$text"
        }
    }

    private fun decodeRedirect(value: String): String {
        val decoded = value.replace("&amp;", "&")
        val target = Regex("[?&]uddg=([^&]+)").find(decoded)?.groupValues?.get(1)
        return if (target != null) java.net.URLDecoder.decode(target, StandardCharsets.UTF_8.name()) else decoded
    }

    private fun plainText(value: String): String = value
        .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
        .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
        .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>|</h[1-6]>"), "\n")
        .replace(Regex("(?s)<[^>]+>"), " ")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("&#(\\d+);")) { it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: " " }
        .replace(Regex("\\s+"), " ").trim()
}
