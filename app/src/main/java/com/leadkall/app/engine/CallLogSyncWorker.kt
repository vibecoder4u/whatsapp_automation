package com.leadkall.app.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.leadkall.app.data.LeadKallDatabaseProvider
import java.util.concurrent.TimeUnit

/**
 * Imports only new missed-call rows. It never initiates a call, SMS or WhatsApp message.
 * The cursor is stored in app-private preferences to make process restarts idempotent.
 */
class CallLogSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.READ_CALL_LOG
            ) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        return try {
            val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            var lastDate = prefs.getLong(KEY_LAST_DATE, 0L)
            var lastId = prefs.getLong(KEY_LAST_ID, -1L)
            val projection = arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.NUMBER,
                CallLog.Calls.DATE
            )
            val selection = "${CallLog.Calls.TYPE} = ? AND (${CallLog.Calls.DATE} > ? OR (${CallLog.Calls.DATE} = ? AND ${CallLog.Calls._ID} > ?))"
            val args = arrayOf(
                CallLog.Calls.MISSED_TYPE.toString(),
                lastDate.toString(),
                lastDate.toString(),
                lastId.toString()
            )
            val sort = "${CallLog.Calls.DATE} ASC, ${CallLog.Calls._ID} ASC"
            val database = LeadKallDatabaseProvider.get(applicationContext)

            applicationContext.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                selection,
                args,
                sort
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                val numberColumn = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val dateColumn = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                while (cursor.moveToNext()) {
                    val callId = cursor.getLong(idColumn)
                    val number = cursor.getString(numberColumn).orEmpty()
                    val callDate = cursor.getLong(dateColumn)

                    if (number.filter(Char::isDigit).length >= 7) {
                        runCatching {
                            val result = LeadKallEngine(database).recordMissedCall(number, EventSource.ANDROID)
                            result.followUpTaskId?.let { taskId ->
                                val task = database.followUpTaskDao().findById(taskId)
                                if (task != null) {
                                    FollowUpNotificationWorker.schedule(applicationContext, task.id, task.dueAt)
                                }
                            }
                        }
                    }
                    lastDate = callDate
                    lastId = callId
                    prefs.edit()
                        .putLong(KEY_LAST_DATE, lastDate)
                        .putLong(KEY_LAST_ID, lastId)
                        .apply()
                }
            }
            Result.success()
        } catch (_: SecurityException) {
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val PREFS = "leadkall_call_log_sync"
        private const val KEY_LAST_DATE = "last_processed_date"
        private const val KEY_LAST_ID = "last_processed_id"
        private const val PERIODIC_WORK = "leadkall-call-log-periodic"
        private const val IMMEDIATE_WORK = "leadkall-call-log-immediate"

        /** Called only after the user explicitly grants call-log access. */
        fun enable(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_DATE, System.currentTimeMillis())
                .putLong(KEY_LAST_ID, -1L)
                .apply()
            ensureScheduled(context)
            enqueueNow(context)
        }

        fun ensureScheduled(context: Context) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_CALL_LOG
                ) != PackageManager.PERMISSION_GRANTED
            ) return

            val request = PeriodicWorkRequestBuilder<CallLogSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueNow(context: Context) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_CALL_LOG
                ) != PackageManager.PERMISSION_GRANTED
            ) return
            val request = OneTimeWorkRequestBuilder<CallLogSyncWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
