package com.example.tioro

import io.github.mortadelaco.tioro.R
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.tioro.data.local.AppDatabase
import com.example.tioro.data.local.dataStore
import com.example.tioro.data.local.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class TioroNotificationWorker(
    private val appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefsRepo = UserPreferencesRepository(appContext.dataStore)
        val notificationsEnabled = prefsRepo.notificationsEnabledFlow.first()
        
        if (!notificationsEnabled) {
            return Result.success()
        }

        val mode = inputData.getString("MODE") ?: return Result.failure()
        val hour = inputData.getInt("HOUR", -1)
        val today = LocalDate.now().toString()
        val dao = AppDatabase.getDatabase(appContext).dailyRecordDao()

        val triggerTimeStr = inputData.getString("TRIGGER_TIME")
        if (triggerTimeStr != null) {
            val triggerTime = triggerTimeStr.toLongOrNull()
            if (triggerTime != null) {
                val now = System.currentTimeMillis()
                if (now - triggerTime > 45 * 60 * 1000L) {
                    return Result.success()
                }
            }
        }

        when (mode) {
            "BLANCO" -> {
                val logs = dao.getLogsByDateSnapshot(today)
                if (logs.isEmpty()) {
                    val (title, content) = when (hour) {
                        9 -> appContext.getString(R.string.notif_blanco_9_title) to appContext.getString(R.string.notif_blanco_9_sub)
                        12 -> appContext.getString(R.string.notif_blanco_12_title) to appContext.getString(R.string.notif_blanco_12_sub)
                        15 -> appContext.getString(R.string.notif_blanco_15_title) to appContext.getString(R.string.notif_blanco_15_sub)
                        18 -> appContext.getString(R.string.notif_blanco_18_title) to appContext.getString(R.string.notif_blanco_18_sub)
                        else -> appContext.getString(R.string.notif_blanco_default_title) to appContext.getString(R.string.notif_blanco_default_sub)
                    }
                    TioroNotificationManager.showNotification(appContext, title, content, 2001)
                }
            }
            
            "CIERRE" -> {
                if (hour == 23) {
                    val currentHour = LocalTime.now().hour
                    if (currentHour != 23) return Result.success()
                }
                
                val logs = dao.getLogsByDateSnapshot(today)
                val allCompleted = logs.isNotEmpty() && logs.all { it.isCompleted }
                if (!allCompleted) {
                    val (title, content) = when (hour) {
                        23 -> appContext.getString(R.string.notif_cierre_23_title) to appContext.getString(R.string.notif_cierre_23_sub)
                        else -> appContext.getString(R.string.notif_cierre_2345_title) to appContext.getString(R.string.notif_cierre_2345_sub) // 23:45
                    }
                    TioroNotificationManager.showNotification(appContext, title, content, 2003)
                }
            }
            
            "DOMINGO" -> {
                // Now handled by 10H
            }
            
            "WORK_BLOCK_10H" -> {
                val currentMonday = LocalDate.now().with(DayOfWeek.MONDAY).toString()
                val objectives = dao.getObjectivesForWeekSnapshot(currentMonday)
                // If there are no objectives for this week OR none of them are incomplete (meaning we have an active but incomplete block? No, wait)
                // "si ya existe un nuevo Bloque de Trabajo activo/registrado posterior al cierre, NO muestres la notificación."
                // A new active block means there are objectives for this week and at least one is NOT completed.
                // Wait, if there are NO objectives at all (empty), then they haven't registered a new one. Show notification.
                // If there ARE objectives, but ALL are completed (isCompleted = true), they haven't registered a new one (it's the old closed one). Show notification.
                val hasActiveBlock = objectives.isNotEmpty() && objectives.any { !it.isCompleted }
                if (!hasActiveBlock) {
                    TioroNotificationManager.showNotification(
                        appContext,
                        appContext.getString(R.string.notif_work_block_10h_title),
                        appContext.getString(R.string.notif_work_block_10h_sub),
                        2004
                    )
                }
            }

            "CHECK_RESCHEDULE_10H" -> {
                val lastClosed = prefsRepo.lastWorkBlockClosedFlow.first()
                if (lastClosed > 0) {
                    val now = System.currentTimeMillis()
                    val target = lastClosed + 10 * 60 * 60 * 1000L
                    if (target > now) {
                        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
                        val intent = android.content.Intent(appContext, TioroAlarmReceiver::class.java).apply {
                            putExtra("MODE", "WORK_BLOCK_10H")
                            putExtra("TAG", "WORK_BLOCK_10H")
                        }
                        val pendingIntent = android.app.PendingIntent.getBroadcast(
                            appContext, 10000, intent,
                            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                        )
                        try {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                                alarmManager.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, target, pendingIntent)
                            } else {
                                alarmManager.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, target, pendingIntent)
                            }
                        } catch (e: SecurityException) {
                            alarmManager.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, target, pendingIntent)
                        }
                    }
                }
            }
            
            "FOLLOW_UP" -> {
                val currentHour = LocalTime.now().hour
                if (currentHour !in 0..8) {
                    val logs = dao.getLogsByDateSnapshot(today)
                    if (logs.any { !it.isCompleted }) {
                        TioroNotificationManager.showNotification(
                            appContext,
                            appContext.getString(R.string.notif_followup_title),
                            appContext.getString(R.string.notif_followup_sub)
                        )
                        // Reprogramamos otras 5 horas
                        TioroNotificationManager.scheduleFollowUpReminder(appContext)
                    }
                }
            }

            "WIDGET_DISCOVERY" -> {
                val appWidgetManager = android.appwidget.AppWidgetManager.getInstance(appContext)
                val mainWidgetIds = appWidgetManager.getAppWidgetIds(android.content.ComponentName(appContext, TioroWidgetProvider::class.java))
                val streakWidgetIds = appWidgetManager.getAppWidgetIds(android.content.ComponentName(appContext, TioroStreakWidgetProvider::class.java))
                val hasAnyWidgetPlaced = mainWidgetIds.isNotEmpty() || streakWidgetIds.isNotEmpty()
                
                if (!hasAnyWidgetPlaced) {
                    TioroNotificationManager.showNotification(
                        appContext,
                        appContext.getString(R.string.notif_widget_discovery_title),
                        appContext.getString(R.string.notif_widget_discovery_sub),
                        2005
                    )
                }
            }
        }

        // Si fue una franja fija (todo menos FOLLOW_UP), reprogramarla para su siguiente ciclo (al día o semana siguiente)
        if (mode != "FOLLOW_UP") {
            TioroNotificationManager.scheduleAllDailyReminders(appContext)
        }

        return Result.success()
    }
}
