package com.flowermanager.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.flowermanager.FlowerManagerApp
import com.flowermanager.MainActivity
import com.flowermanager.R

class CareReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FlowerManagerApp ?: return Result.success()
        val prefs = app.container.prefsStore.current()
        if (!prefs.reminder.enabled) return Result.success()

        app.container.repository.refresh()
        val snapshot = app.container.repository.snapshot.value
        val dueWater = snapshot.dueWaterPlants()
        val dueFertilize = snapshot.dueFertilizePlants()
        if (dueWater.isEmpty() && dueFertilize.isEmpty()) {
            return Result.success()
        }

        val summaryParts = buildList {
            if (dueWater.isNotEmpty()) {
                val names = dueWater.take(3).joinToString("、") { it.name }
                val suffix = if (dueWater.size > 3) " 等 ${dueWater.size} 盆" else ""
                add("待浇水：$names$suffix")
            }
            if (dueFertilize.isNotEmpty()) {
                val names = dueFertilize.take(3).joinToString("、") { it.name }
                val suffix = if (dueFertilize.size > 3) " 等 ${dueFertilize.size} 盆" else ""
                add("待施肥：$names$suffix")
            }
        }

        postNotification(
            context = applicationContext,
            title = "花园养护提醒",
            content = summaryParts.joinToString("；"),
        )
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "garden_care_reminders"
        private const val NOTIFICATION_ID = 2001

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "植物养护提醒",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "当植物到达计划浇水或施肥日期时发送本地提醒"
                }
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.createNotificationChannel(channel)
            }
        }

        fun hasNotificationPermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }

        fun postNotification(context: Context, title: String, content: String): Boolean {
            ensureChannel(context)
            if (!hasNotificationPermission(context)) return false

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_leaf)
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(NotificationCompat.BigTextStyle().bigText(content))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            return true
        }
    }
}
