package com.leonoremods.diomedes.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A file picked by the user, already turned into something a chat model can read. */
data class Attachment(val name: String, val text: String = "", val images: List<String> = emptyList())

object Attachments {
    private const val MAX_BYTES = 20 * 1024 * 1024
    private const val MAX_TEXT = 60_000
    private const val MAX_PDF_PAGES = 5

    /** Blocking; call on Dispatchers.IO. */
    fun read(context: Context, uri: Uri): Attachment {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "file"
        val bytes = context.contentResolver.openInputStream(uri)?.use { limited(it, MAX_BYTES + 1) }
            ?: error("File tidak bisa dibuka.")
        require(bytes.size <= MAX_BYTES) { "$name lebih dari 20 MB." }
        val type = context.contentResolver.getType(uri).orEmpty()
        val lower = name.lowercase()
        return when {
            type.startsWith("image/") -> Attachment(name, images = listOf(image(bytes)))
            lower.endsWith(".pdf") -> pdf(context, name, bytes)
            lower.endsWith(".zip") || lower.endsWith(".jar") -> Attachment(name, zip(bytes))
            lower.endsWith(".docx") -> Attachment(name, docx(bytes))
            else -> Attachment(name, decode(bytes) ?: error("$name adalah file biner yang belum didukung."))
        }
    }

    private fun limited(input: InputStream, max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (out.size() < max) {
            val count = input.read(buffer, 0, minOf(buffer.size, max - out.size()))
            if (count < 0) break
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }

    private fun decode(bytes: ByteArray): String? {
        if (bytes.take(4000).any { it == 0.toByte() }) return null
        val text = bytes.toString(Charsets.UTF_8)
        return if (text.length > MAX_TEXT) text.take(MAX_TEXT) + "\n[dipotong]" else text
    }

    private fun jpeg(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun image(bytes: ByteArray): String {
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val largest = maxOf(info.size.width, info.size.height)
                if (largest > 1536) decoder.setTargetSize(
                    maxOf(1, info.size.width * 1536 / largest), maxOf(1, info.size.height * 1536 / largest))
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1536) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: error("Gambar tidak bisa dibaca.")
        }
        return jpeg(bitmap)
    }

    /** Android has no PDF text extractor, so pages are sent as images (needs a vision model). */
    private fun pdf(context: Context, name: String, bytes: ByteArray): Attachment {
        val file = File.createTempFile("in", ".pdf", context.cacheDir)
        try {
            file.writeBytes(bytes)
            return android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    val pages = (0 until minOf(renderer.pageCount, MAX_PDF_PAGES)).map { index ->
                        renderer.openPage(index).use { page ->
                            val width = 1000
                            val height = maxOf(1, width * page.height / page.width).coerceAtMost(2000)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            jpeg(bitmap).also { bitmap.recycle() }
                        }
                    }
                    Attachment(name, "PDF ${renderer.pageCount} halaman, dikirim ${pages.size} halaman pertama.", pages)
                }
            }
        } finally {
            file.delete()
        }
    }

    private fun zip(bytes: ByteArray): String {
        val list = StringBuilder("Daftar isi:\n")
        val content = StringBuilder()
        ZipInputStream(ByteArrayInputStream(bytes)).use { input ->
            var count = 0
            var entry = input.nextEntry
            while (entry != null && count++ < 300) {
                if (!entry.isDirectory) {
                    list.appendLine(entry.name)
                    if (content.length < MAX_TEXT) {
                        val text = decode(limited(input, 40_000))
                        if (text != null) content.append("\n--- ${entry.name} ---\n").appendLine(text)
                    }
                }
                entry = input.nextEntry
            }
        }
        val result = list.toString().take(8000) + content
        return if (result.length > MAX_TEXT) result.take(MAX_TEXT) + "\n[dipotong]" else result
    }

    private fun docx(bytes: ByteArray): String {
        ZipInputStream(ByteArrayInputStream(bytes)).use { input ->
            var entry = input.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    return limited(input, 4_000_000).toString(Charsets.UTF_8)
                        .replace("</w:p>", "\n").replace(Regex("<[^>]+>"), "")
                        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").take(MAX_TEXT)
                }
                entry = input.nextEntry
            }
        }
        error("Isi DOCX tidak ditemukan.")
    }

    /** Creates a text file, or a zip when the name ends in .zip. Returns its path. */
    fun create(context: Context, filename: String, files: List<Pair<String, String>>): String {
        require(files.isNotEmpty()) { "Tidak ada isi file." }
        val safe = filename.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._ -]"), "_").take(80).ifBlank { "file.txt" }
        val folder = File(context.filesDir, "outputs/${System.currentTimeMillis()}").apply { mkdirs() }
        val target = File(folder, safe)
        if (safe.lowercase().endsWith(".zip")) {
            ZipOutputStream(target.outputStream()).use { zip ->
                files.forEach { (path, text) ->
                    val clean = path.replace('\\', '/').split('/').filter { it.isNotBlank() && it != ".." && it != "." }.joinToString("/")
                    if (clean.isNotEmpty()) {
                        zip.putNextEntry(ZipEntry(clean))
                        zip.write(text.toByteArray())
                        zip.closeEntry()
                    }
                }
            }
        } else target.writeText(files.first().second)
        return target.absolutePath
    }
}
