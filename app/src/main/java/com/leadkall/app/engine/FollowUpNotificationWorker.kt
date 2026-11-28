package com.leadkall.app.engine

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.leadkall.app.MainActivity
import com.leadkall.app.data.LeadKallDatabaseProvider
import java.util.concurrent.TimeUnit

class FollowUpNotificationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getString(KEY_TASK_ID) ?: return Result.failure()
        val database = LeadKallDatabaseProvider.get(applicationContext)
        val task = database.followUpTaskDao().findById(taskId) ?: return Result.success()
        if (task.status != "PENDING" || task.notifiedAt != null) return Result.success()

        if (Build.VERSION.SDK_INT >= 33 &&
            applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "LeadKall follow-ups",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Reminders for pending customer follow-ups." }
            )
        }

        val openApp = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            task.id.hashCode(),
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notificationBuilder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(applicationContext, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(applicationContext)
        }
        val notification = notificationBuilder
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle("Customer follow-up due")
            .setContentText(task.title)
            .setStyle(Notification.BigTextStyle().bigText(task.details))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(task.id.hashCode(), notification)
        database.followUpTaskDao().update(task.copy(notifiedAt = System.currentTimeMillis()))
        return Result.success()
    }

    companion object {
        private const val KEY_TASK_ID = "task_id"
        private const val CHANNEL_ID = "leadkall_follow_ups"

        fun schedule(context: Context, taskId: String, dueAt: Long) {
            val delay = (dueAt - System.currentTimeMillis()).coerceAtLeast(0L)
            val request = OneTimeWorkRequestBuilder<FollowUpNotificationWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_TASK_ID to taskId))
                .addTag("leadkall-follow-up")
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "leadkall-follow-up-$taskId",
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
