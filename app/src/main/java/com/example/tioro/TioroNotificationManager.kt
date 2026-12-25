package com.example.tioro

import io.github.mortadelaco.tioro.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import java.util.Calendar
import java.util.concurrent.TimeUnit
import com.example.tioro.data.local.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import com.example.tioro.data.local.dataStore

object TioroNotificationManager {
    const val CHANNEL_ID = "tioro_reminders"
    
    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = context.getString(R.string.notif_channel_name)
            val descriptionText = context.getString(R.string.notif_channel_desc)
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    fun showNotification(context: Context, title: String, content: String, notificationId: Int = 2000) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent: PendingIntent = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE
        )
        
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(content)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(notificationId, builder.build())
    }
    
    private fun getDelayToNextFranja(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
        }
        
        if (target.before(now)) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return target.timeInMillis - now.timeInMillis
    }

    private fun getDelayToNextTuesday16h(): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, Calendar.TUESDAY)
            set(Calendar.HOUR_OF_DAY, 16)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        
        if (target.before(now)) {
            target.add(Calendar.WEEK_OF_YEAR, 1)
        }
        return target.timeInMillis - now.timeInMillis
    }
    
    fun scheduleAllDailyReminders(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        
        // Cancel legacy WorkManager fixed notifications to prevent duplicates
        val workManager = WorkManager.getInstance(context)
        listOf("BLANCO_0900", "BLANCO_1230", "BLANCO_1530", "BLANCO_1830", "CIERRE_2300", "CIERRE_2345", "DOMINGO_1800", "WIDGET_DISCOVERY_1600").forEach {
            workManager.cancelUniqueWork(it)
        }
        
        fun scheduleFixedFranja(tag: String, hour: Int, minute: Int, mode: String, reqCode: Int) {
            val delay = getDelayToNextFranja(hour, minute)
            val triggerTime = System.currentTimeMillis() + delay
            
            val intent = Intent(context, TioroAlarmReceiver::class.java).apply {
                putExtra("MODE", mode)
                putExtra("HOUR", hour)
                putExtra("TAG", tag)
                putExtra("TRIGGER_TIME", triggerTime.toString())
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context, reqCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                    } else {
                        alarmManager.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                    }
                } else {
                    alarmManager.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                }
            } catch (e: SecurityException) {
                alarmManager.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            }
        }
        
        scheduleFixedFranja("BLANCO_0900", 9, 0, "BLANCO", 1001)
        scheduleFixedFranja("BLANCO_1230", 12, 30, "BLANCO", 1002)
        scheduleFixedFranja("BLANCO_1530", 15, 30, "BLANCO", 1003)
        scheduleFixedFranja("BLANCO_1830", 18, 30, "BLANCO", 1004)
        scheduleFixedFranja("CIERRE_2300", 23, 0, "CIERRE", 1005)
        scheduleFixedFranja("CIERRE_2345", 23, 45, "CIERRE", 1006)

        val delayTuesday = getDelayToNextTuesday16h()
        val tuesdayIntent = Intent(context, TioroAlarmReceiver::class.java).apply {
            putExtra("MODE", "WIDGET_DISCOVERY")
            putExtra("HOUR", 16)
            putExtra("TAG", "WIDGET_DISCOVERY_1600")
        }
        val tuesdayPendingIntent = PendingIntent.getBroadcast(
            context, 1007, tuesdayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerTimeTuesday = System.currentTimeMillis() + delayTuesday
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerTimeTuesday, tuesdayPendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerTimeTuesday, tuesdayPendingIntent)
            }
        } catch (e: Exception) {
            alarmManager.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerTimeTuesday, tuesdayPendingIntent)
        }
    }
    
    fun scheduleFollowUpReminder(context: Context) {
        val inputData = workDataOf("MODE" to "FOLLOW_UP")
        val request = OneTimeWorkRequestBuilder<com.example.tioro.TioroNotificationWorker>()
            .setInitialDelay(5, TimeUnit.HOURS)
            .setInputData(inputData)
            .addTag("FOLLOW_UP")
            .build()
            
        WorkManager.getInstance(context).enqueueUniqueWork("FOLLOW_UP", ExistingWorkPolicy.REPLACE, request)
    }
    fun scheduleWorkBlock10h(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val intent = Intent(context, TioroAlarmReceiver::class.java).apply {
            putExtra("MODE", "WORK_BLOCK_10H")
            putExtra("TAG", "WORK_BLOCK_10H")
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context, 1008, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerTime = System.currentTimeMillis() + 10 * 60 * 60 * 1000L
        
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            }
        } catch (e: Exception) {
            alarmManager.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
        }
    }
    
    fun cancelWorkBlock10h(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val intent = Intent(context, TioroAlarmReceiver::class.java).apply {
            putExtra("MODE", "WORK_BLOCK_10H")
            putExtra("TAG", "WORK_BLOCK_10H")
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context, 1008, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    fun rescheduleWorkBlock10hIfActive(context: Context) {
        val workManager = WorkManager.getInstance(context)
        val request = OneTimeWorkRequestBuilder<com.example.tioro.TioroNotificationWorker>()
            .setInputData(workDataOf("MODE" to "CHECK_RESCHEDULE_10H"))
            .addTag("CHECK_RESCHEDULE_10H")
            .build()
        workManager.enqueueUniqueWork("CHECK_RESCHEDULE_10H", ExistingWorkPolicy.REPLACE, request)
    }
}
