package com.basoncao.plantai.feature.care

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.basoncao.plantai.R
import com.basoncao.plantai.data.AppContainer
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class CareReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = AppContainer(applicationContext)
        val settings = container.settings.settings.first()
        if (!settings.careNotifications) return Result.success()
        val now = System.currentTimeMillis()
        val due = container.repository.dueCareTasks(now)
        if (due.isEmpty()) return Result.success()
        val plants = container.repository.gardenPlants.first().associateBy { it.id }
        val lines = due.take(5).map { task ->
            val plantName = plants[task.plantId]?.name ?: "Cây trong vườn"
            val action = if (task.type == "water") "tưới nước" else "bón phân"
            "$plantName: đến hạn $action"
        }
        notify(lines, due.size)
        return Result.success()
    }

    private fun notify(lines: List<String>, total: Int) {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Nhắc chăm sóc cây",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Nhắc tưới nước và bón phân cho cây trong Vườn của tôi" }
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("PlantAI: $total việc chăm sóc đến hạn")
            .setContentText(lines.firstOrNull() ?: "Mở Vườn của tôi để xem lịch chăm sóc")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n"))
            )
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val CHANNEL_ID = "plantai_care"
        const val NOTIFICATION_ID = 1001
        private const val WORK_NAME = "plantai_care_reminders"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CareReminderWorker>(
                12, TimeUnit.HOURS
            )
                .setConstraints(
                    Constraints.Builder().setRequiresBatteryNotLow(true).build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
