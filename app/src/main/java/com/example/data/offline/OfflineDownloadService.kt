package com.example.data.offline

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.WaveDromeApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service (dataSync) displaying active offline download progress with a Cancel button.
 * Automatically stops and clears the notification as soon as all queued downloads finish or are cancelled.
 */
class OfflineDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var isInForeground = false
    private var lastNotifyMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as WaveDromeApplication

        if (intent?.action == ACTION_CANCEL_ALL) {
            serviceScope.launch {
                app.offlineRepository.cancelAllActiveDownloads()
                finishAndStop()
            }
            return START_NOT_STICKY
        }

        val initialState = app.offlineRepository.downloadNotificationState.value
        if (!initialState.isActive) {
            finishAndStop()
            return START_NOT_STICKY
        }

        promoteToForeground(buildProgressNotification(initialState))
        observeDownloadProgress(app.offlineRepository)
        return START_NOT_STICKY
    }

    private fun observeDownloadProgress(repository: OfflineRepository) {
        if (observerJob?.isActive == true) return
        observerJob = serviceScope.launch {
            repository.downloadNotificationState.collectLatest { state ->
                if (!state.isActive) {
                    finishAndStop()
                } else {
                    val now = System.currentTimeMillis()
                    if (!isInForeground) {
                        promoteToForeground(buildProgressNotification(state))
                        lastNotifyMs = now
                    } else if (now - lastNotifyMs >= 350L || state.overallProgress >= 0.99f) {
                        lastNotifyMs = now
                        updateNotification(buildProgressNotification(state))
                    }
                }
            }
        }
    }

    private fun promoteToForeground(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isInForeground = true
        }.onFailure {
            updateNotification(notification)
        }
    }

    private fun updateNotification(notification: Notification) {
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildProgressNotification(state: DownloadBatchState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, OfflineDownloadService::class.java).apply {
            action = ACTION_CANCEL_ALL
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            102,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val total = state.totalInBatch.coerceAtLeast(1)
        val completed = state.completedInBatch.coerceIn(0, total)
        val currentStep = (completed + 1).coerceAtMost(total)
        val progressPercent = (state.overallProgress * 100f).toInt().coerceIn(0, 100)

        val title = if (total > 1) {
            "Загрузка треков ($currentStep из $total)"
        } else {
            "Загрузка трека"
        }
        val subtitle = state.currentTrackTitle.ifBlank { "Подготовка загрузки…" }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_wavedrome)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSubText("$progressPercent%")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPendingIntent)
            .setProgress(100, progressPercent, progressPercent == 0)
            .addAction(
                0,
                "Отмена",
                cancelPendingIntent
            )
            .build()
    }

    private fun finishAndStop() {
        observerJob?.cancel()
        observerJob = null
        if (isInForeground) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            isInForeground = false
        }
        runCatching { NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID) }
        stopSelf()
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope.cancel()
        runCatching { NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID) }
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "wavedrome_offline_downloads"
        const val NOTIFICATION_ID = 4102
        const val ACTION_CANCEL_ALL = "com.example.action.CANCEL_OFFLINE_DOWNLOADS"

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Загрузка треков",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Отображает прогресс сохранения музыки для офлайн-прослушивания"
                        setShowBadge(false)
                        enableLights(false)
                        enableVibration(false)
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }

        fun startIfNeeded(context: Context) {
            ensureNotificationChannel(context)
            val intent = Intent(context, OfflineDownloadService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure {
                // If OS blocks FGS start while app is backgrounded, try standard startService
                runCatching { context.startService(intent) }
            }
        }
    }
}
