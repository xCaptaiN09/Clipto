package com.clipto.sync

import android.accessibilityservice.AccessibilityService
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import java.security.MessageDigest

class CliptoAccessibilityService : AccessibilityService() {
    private var clipboardManager: ClipboardManager? = null
    private var lastClipHash = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        monitorClipboard()
    }

    private fun monitorClipboard() {
        clipboardManager?.addPrimaryClipChangedListener {
            try {
                val clip = clipboardManager?.primaryClip?.getItemAt(0)?.text?.toString() ?: return@addPrimaryClipChangedListener
                val hash = clip.sha256()
                if (hash != lastClipHash) {
                    lastClipHash = hash
                    CliptoSyncService.sendToLinux(clip)
                }
            } catch (e: Exception) {
                Log.e("CliptoAccessibility", "Failed to read clipboard", e)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    private fun String.sha256(): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(this.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}