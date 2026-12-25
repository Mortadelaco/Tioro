package com.example.tioro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf

class TioroAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            TioroNotificationManager.scheduleAllDailyReminders(context)
            TioroNotificationManager.rescheduleWorkBlock10hIfActive(context)
            return
        }

        val mode = intent.getStringExtra("MODE") ?: return
        val hour = intent.getIntExtra("HOUR", -1)
        val triggerTimeStr = intent.getStringExtra("TRIGGER_TIME")

        val inputData = workDataOf("MODE" to mode, "HOUR" to hour, "TRIGGER_TIME" to triggerTimeStr)
        val tag = intent.getStringExtra("TAG") ?: mode

        val request = OneTimeWorkRequestBuilder<TioroNotificationWorker>()
            .setInputData(inputData)
            .addTag(tag)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
            
        WorkManager.getInstance(context).enqueueUniqueWork("tioro_alarm_worker_$tag", ExistingWorkPolicy.KEEP, request)

        // Reschedule the fixed alarm for the next occurrence if it's not a dynamic one
        if (mode != "WORK_BLOCK_10H") {
            TioroNotificationManager.scheduleAllDailyReminders(context)
        }
    }
}
