package com.leonoremods.diomedes.automation.accessibility

import com.leonoremods.diomedes.core.bankingKeywords

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class DiomedesAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /** Automation is refused inside system settings and permission dialogs. */
    fun blockedScreen(): Boolean {
        val pkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        return pkg.contains("settings") || pkg.contains("permissioncontroller") || pkg.contains("packageinstaller") ||
            bankingKeywords.any { pkg.contains(it, true) }
    }

    private fun nodes(): List<AccessibilityNodeInfo> {
        val result = mutableListOf<AccessibilityNodeInfo>()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || result.size >= 400) return
            result.add(node)
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(rootInActiveWindow)
        return result
    }

    private fun label(node: AccessibilityNodeInfo): String =
        if (node.isPassword) "" else (node.text ?: node.contentDescription)?.toString().orEmpty()

    fun screenText(): String = nodes().filter { it.isVisibleToUser }.map { label(it) }
        .filter { it.isNotBlank() }.distinct().joinToString("\n").take(3000)

    fun press(text: String, long: Boolean): String {
        val visible = nodes().filter { it.isVisibleToUser }
        var node: AccessibilityNodeInfo? = visible.firstOrNull { label(it).equals(text, true) }
            ?: visible.firstOrNull { label(it).contains(text, true) }
            ?: return "Elemen '$text' tidak ditemukan di layar."
        val action = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        while (node != null) {
            if ((if (long) node.isLongClickable else node.isClickable) && node.performAction(action)) return "Berhasil menekan '$text'."
            node = node.parent
        }
        return "Elemen '$text' tidak bisa ditekan."
    }

    /** Full label of the element that press() would hit, for sensitive-action checks. */
    fun labelFor(text: String): String = nodes().filter { it.isVisibleToUser }
        .map { label(it) }.firstOrNull { it.contains(text, true) }.orEmpty()

    fun enterText(value: String): String {
        val all = nodes()
        val field = all.firstOrNull { it.isEditable && it.isFocused }
            ?: all.firstOrNull { it.isEditable && it.isVisibleToUser }
            ?: return "Tidak ada kolom teks di layar."
        if (field.isPassword) return "Diomedes tidak mengisi kolom password."
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
        return if (field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) "Teks dimasukkan." else "Kolom menolak teks."
    }

    suspend fun scroll(down: Boolean, times: Int): String {
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels / 2f
        val high = metrics.heightPixels * 0.25f
        val low = metrics.heightPixels * 0.75f
        var done = 0
        repeat(times.coerceIn(1, 20)) {
            if (blockedScreen()) return "Dihentikan di layar sistem setelah $done scroll."
            val path = Path().apply {
                moveTo(x, if (down) low else high)
                lineTo(x, if (down) high else low)
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 300)).build()
            val ok = withTimeoutOrNull(3000) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    val callback = object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) { if (cont.isActive) cont.resume(true) }
                        override fun onCancelled(gestureDescription: GestureDescription?) { if (cont.isActive) cont.resume(false) }
                    }
                    if (!dispatchGesture(gesture, callback, null) && cont.isActive) cont.resume(false)
                }
            } ?: false
            if (ok) done++
            delay(700)
        }
        return "Scroll berhasil $done kali."
    }

    suspend fun swipe(direction: String): String {
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        val cy = metrics.heightPixels / 2f
        val (sx, sy, ex, ey) = when (direction.lowercase()) {
            "left" -> listOf(metrics.widthPixels * .85f, cy, metrics.widthPixels * .15f, cy)
            "right" -> listOf(metrics.widthPixels * .15f, cy, metrics.widthPixels * .85f, cy)
            "up" -> listOf(cx, metrics.heightPixels * .78f, cx, metrics.heightPixels * .22f)
            else -> listOf(cx, metrics.heightPixels * .22f, cx, metrics.heightPixels * .78f)
        }
        val path = Path().apply { moveTo(sx, sy); lineTo(ex, ey) }
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 350)).build()
        val ok = withTimeoutOrNull(3000) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val callback = object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) { if (cont.isActive) cont.resume(true) }
                    override fun onCancelled(gestureDescription: GestureDescription?) { if (cont.isActive) cont.resume(false) }
                }
                if (!dispatchGesture(gesture, callback, null) && cont.isActive) cont.resume(false)
            }
        } ?: false
        return if (ok) "Swipe $direction berhasil." else "Swipe $direction gagal."
    }

    fun global(name: String): String {
        val action = when (name) {
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "open_notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "open_quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> GLOBAL_ACTION_BACK
        }
        return if (performGlobalAction(action)) "Berhasil: $name." else "Gagal: $name."
    }

    companion object {
        @Volatile var instance: DiomedesAccessibilityService? = null
            private set
    }
}
