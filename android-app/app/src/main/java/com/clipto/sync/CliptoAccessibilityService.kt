package com.clipto.sync

import android.accessibilityservice.AccessibilityService
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import android.view.accessibility.AccessibilityEvent

class CliptoAccessibilityService : AccessibilityService() {
    private var clipboardManager: ClipboardManager? = null

    companion object {
        // Make this public so CliptoSyncService can update it when receiving from PC
        var lastClipHash = ""
    }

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
                    Log.d("CliptoAccessibility", "Clipboard changed, sending to Linux")
                    CliptoSyncService.sendToLinux(clip)
                }
            } catch (e: Exception) {
                Log.e("CliptoAccessibility", "Failed to read clipboard", e)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}