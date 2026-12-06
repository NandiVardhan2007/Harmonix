package com.nandu.harmonix.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.nandu.harmonix.MainActivity
import com.nandu.harmonix.data.auth.AuthRepository
import com.nandu.harmonix.data.auth.DeviceLoginRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class HarmonixMessagingService : FirebaseMessagingService() {
    @Inject lateinit var authRepository: AuthRepository
    @Inject lateinit var deviceLoginRepository: DeviceLoginRepository
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        serviceScope.launch {
            if (authRepository.accessToken() != null) runCatching { deviceLoginRepository.registerPushToken(token) }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val requestId = message.data["request_id"] ?: return
        if (!deviceLoginRepository.acceptNotification(requestId)) return
        serviceScope.launch {
            if (authRepository.accessToken() == null) return@launch
            val request = runCatching {
                deviceLoginRepository.refreshPending()
                deviceLoginRepository.pendingRequests.value.firstOrNull { it.id == requestId }
            }.getOrNull() ?: return@launch
            showApprovalNotification(request.id, request.device_name)
        }
    }

    private fun showApprovalNotification(requestId: String, deviceName: String) {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Sign-in approvals", NotificationManager.IMPORTANCE_HIGH))
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = android.net.Uri.parse("harmonix://auth/approvals?requestId=$requestId")
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(this, requestId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.nandu.harmonix.R.drawable.ic_harmonix_symbol)
            .setContentTitle("Desktop sign-in request")
            .setContentText("Review a request from $deviceName")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(requestId.hashCode(), notification) }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object { private const val CHANNEL_ID = "harmonix_signin_approvals" }
}
