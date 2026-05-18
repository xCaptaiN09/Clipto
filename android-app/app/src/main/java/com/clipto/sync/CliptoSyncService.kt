package com.clipto.sync

import android.app.*
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.Response
import java.util.concurrent.TimeUnit

class CliptoSyncService : Service() {

    private val TAG = "CliptoService"
    private val CHANNEL_ID = "CliptoChannel"
    private val NOTIFICATION_ID = 1

    private var webSocket: WebSocket? = null
    private var client: OkHttpClient? = null
    private var currentHost: String = ""

    companion object {
        var instance: CliptoSyncService? = null
            private set

        // This is the state the UI will read!
        var connectionStatus by mutableStateOf("Disconnected")

        fun sendToLinux(text: String) {
            val encrypted = CryptoUtils.encrypt(text, "clipto-secret-123")
            instance?.webSocket?.send(encrypted)
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification("Connecting..."))
        updateStatus("Connecting...")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val ip = intent?.getStringExtra("IP") ?: ""
        if (ip.isNotEmpty()) {
            currentHost = ip
            updateStatus("Connecting...")
            connectWebSocket(currentHost, 9876)
        }
        return START_NOT_STICKY
    }

    private fun updateStatus(status: String) {
        // Update the Compose state safely on the main thread
        android.os.Handler(Looper.getMainLooper()).post {
            connectionStatus = status
        }
        updateNotification(status)
    }

    private fun connectWebSocket(host: String, port: Int) {
        webSocket?.close(1000, "Reconnecting")

        client = OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(15000, TimeUnit.MILLISECONDS)
            .build()

        val request = Request.Builder()
            .url("ws://$host:$port")
            .build()

        webSocket = client!!.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "WebSocket Opened!")
                updateStatus("Connected to Linux")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val decrypted = CryptoUtils.decrypt(text, "clipto-secret-123")
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        try {
                            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("text", decrypted)
                            clipboard.setPrimaryClip(clip)

                            // CRITICAL FIX: Update the hash so Accessibility doesn't echo it back!
                            CliptoAccessibilityService.lastClipHash = decrypted.sha256()

                        } catch (e: Exception) {
                            Log.e(TAG, "Clipboard write failed: ${e.message}")
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to decrypt: ${e.message}")
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                updateStatus("Disconnected")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "WebSocket Failure: ${t.message}")
                updateStatus("Disconnected. Retrying...")
                Thread {
                    Thread.sleep(3000)
                    if (instance != null) connectWebSocket(host, port)
                }.start()
            }
        })
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Clipto Sync", NotificationManager.IMPORTANCE_LOW)
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(text: String): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Clipto")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_share)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, createNotification(text))
    }

    override fun onDestroy() {
        super.onDestroy()
        webSocket?.close(1000, "Service Stopped")
        client?.dispatcher?.executorService?.shutdown()
        instance = null
        updateStatus("Disconnected")
    }
}