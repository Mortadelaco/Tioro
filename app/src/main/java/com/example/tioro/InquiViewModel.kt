package com.example.tioro

import androidx.lifecycle.ViewModel
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.example.tioro.data.local.ActivityLog
import com.example.tioro.data.local.ActivityTemplate
import com.example.tioro.data.local.DailyRecord
import com.example.tioro.data.local.DailyRecordDao
import com.example.tioro.data.local.StatsResult
import com.example.tioro.data.local.UserPreferencesRepository
import com.example.tioro.data.local.WorkBlockObjective
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.temporal.ChronoUnit

data class ActivityLogItemData(
    val id: Int,
    val name: String,
    val date: String,
    val category: String,
    val isCompleted: Boolean
)

data class MondayRecapData(
    val lastWeekFinalScore: Float,
    val lastWeekEarnedMedal: Boolean,
    val carriedOverObjectivesCount: Int
)

data class InquiUiState(
    val isAppLoading: Boolean = true,
    val hasCompletedTutorial: Boolean = false,
    val userName: String? = null,
    val leisureCount: Int = 0,
    val effortCount: Int = 0,
    val baseScore: Float = 0f,
    val bonusScore: Float = 0f,
    val dailyScore: Float = 0f,
    val currentStreak: Int = 0,
    val isStreakSavedToday: Boolean = false,
    val streakHistory: List<Boolean> = List(7) { false },
    val logs: List<ActivityLogItemData> = emptyList(),
    
    // Novedad: Bloques de Trabajo Semanales
    val currentWeekObjectives: List<WorkBlockObjective> = emptyList(),
    val isBlockLockedForWeek: Boolean = false,

    val backupSelectedDate: String = LocalDate.now().minusDays(1).toString(),
    val backupLogs: List<ActivityLogItemData> = emptyList(),
    val backupDayScore: Float = 0f,
    
    val notificationsEnabled: Boolean = true,
    val mondayRecapData: MondayRecapData? = null,
    
    val weeklyAverage: Float = 0f,
    val weeklyLeisurePct: Float = 0f,
    val weeklyEffortPct: Float = 0f,
    val weeklyProjectsPct: Float = 0f, // Reutilizado para Bloque de Trabajo
    val weeklyActivityChartData: List<Float> = List(7) { 0f },
    
    val monthlyAverage: Float = 0f,
    val monthlyLeisurePct: Float = 0f,
    val monthlyEffortPct: Float = 0f,
    val monthlyProjectsPct: Float = 0f, // Reutilizado para Bloque de Trabajo
    val monthlyActivityChartData: List<Float> = List(4) { 0f },
    val monthlyMedals: List<Boolean> = List(5) { false },
    val isMonthlyMedalUnlocked: Boolean = false,
    
    val annualAverage: Float = 0f,
    val annualLeisurePct: Float = 0f,
    val annualEffortPct: Float = 0f,
    val annualProjectsPct: Float = 0f, // Reutilizado para Bloque de Trabajo
    val annualActivityChartData: List<Float> = List(12) { 0f },
    val annualMedals: List<Int> = List(12) { 0 },
    val annualMonthlyMedals: List<Boolean> = List(12) { false }
)

class InquiViewModel(
    private val dao: DailyRecordDao,
    private val userPrefs: UserPreferencesRepository,
    private val appContext: android.content.Context? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(InquiUiState())
    val uiState: StateFlow<InquiUiState> = _uiState.asStateFlow()

    private var currentRecord: DailyRecord? = null
    private var logsJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            userPrefs.userNameFlow.collect { name ->
                _uiState.value = _uiState.value.copy(userName = name, isAppLoading = false)
            }
        }
        viewModelScope.launch {
            userPrefs.hasCompletedTutorialFlow.collect { completed ->
                _uiState.value = _uiState.value.copy(hasCompletedTutorial = completed)
            }
        }
        viewModelScope.launch {
            userPrefs.notificationsEnabledFlow.collect { enabled ->
                _uiState.value = _uiState.value.copy(notificationsEnabled = enabled)
            }
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                dao.clearAllTemplates()
            } catch (_: Exception) {
                // Ignore safety net
            }
            syncAndLoadTodayRecord()
        }
    }

    fun saveUserName(name: String) {
        viewModelScope.launch {
            userPrefs.saveUserName(name)
        }
    }

    fun saveTutorialCompleted(completed: Boolean) {
        viewModelScope.launch {
            userPrefs.saveTutorialCompleted(completed)
        }
    }
    
    suspend fun getRecordsInRange(start: String, end: String): List<DailyRecord> {
        return dao.getRecordsInRangeSnapshot(start, end)
    }
    
    fun saveNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPrefs.saveNotificationsEnabled(enabled)
        }
    }

    fun reloadAllDataAfterImport() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            syncAndLoadTodayRecord()
        }
    }

    fun dismissMondayRecap() {
        val currentMondayStr = LocalDate.now().with(DayOfWeek.MONDAY).toString()
        viewModelScope.launch {
            userPrefs.saveLastRecapWeek(currentMondayStr)
            _uiState.value = _uiState.value.copy(mondayRecapData = null)
        }
    }

    suspend fun exportBackupJson(context: android.content.Context): String {
        return TioroBackupExporter.exportToJson(context, dao, userPrefs)
    }

    suspend fun importBackupJson(context: android.content.Context, jsonString: String): Boolean {
        val success = TioroBackupExporter.importFromJson(context, dao, userPrefs, jsonString)
        if (success) {
            reloadAllDataAfterImport()
        }
        return success
    }

    private fun getTodayDateString(): String {
        return LocalDate.now().toString()
    }

    private suspend fun syncAndLoadTodayRecord() {
        val todayStr = getTodayDateString()
        val today = LocalDate.now()
        val currentMonday = today.with(DayOfWeek.MONDAY).toString()

        // 1. Arrastre de objetivos no completados
        // Se ha delegado la lógica al motor FASE 3 (en cálculo dinámico).

        // 2. Resumen de Cierre de Semana los Lunes
        if (today.dayOfWeek == DayOfWeek.MONDAY) {
            val lastRecapWeek = userPrefs.lastRecapWeekFlow.first()
            if (lastRecapWeek != currentMonday) {
                val lastMonday = today.minusWeeks(1).with(DayOfWeek.MONDAY)
                val lastSunday = lastMonday.plusDays(6)
                val lastWeekRecords = dao.getRecordsInRangeSnapshot(lastMonday.toString(), lastSunday.toString())
                val lastWeekObjs = dao.getObjectivesForWeekSnapshot(lastMonday.toString())
                
                val dailyAvg = if (lastWeekRecords.isNotEmpty()) {
                    lastWeekRecords.sumOf { it.dailyScore.toDouble() }.toFloat() / 7f
                } else 0f
                
                val blockPct = if (lastWeekObjs.isNotEmpty()) {
                    lastWeekObjs.count { it.isCompleted }.toFloat() / lastWeekObjs.size.toFloat()
                } else 0f
                
                val lastWeekFinalScore = (dailyAvg * 0.70f) + (blockPct * 100f * 0.30f)
                val lastWeekEarnedMedal = lastWeekFinalScore >= 60f
                val carriedOverCount = lastWeekObjs.count { !it.isCompleted }

                if (lastWeekRecords.isNotEmpty() || lastWeekObjs.isNotEmpty()) {
                    _uiState.value = _uiState.value.copy(
                        mondayRecapData = MondayRecapData(
                            lastWeekFinalScore = lastWeekFinalScore,
                            lastWeekEarnedMedal = lastWeekEarnedMedal,
                            carriedOverObjectivesCount = carriedOverCount
                        )
                    )
                }
            }
        }

        var record = dao.getRecordByDate(todayStr)
        if (record == null) {
            record = DailyRecord(
                date = todayStr,
                leisureCount = 0,
                effortCount = 0,
                projectPoints = 0f,
                baseScore = 0f,
                bonusScore = 0f,
                dailyScore = 0f
            )
            dao.insert(record)
            record = dao.getRecordByDate(todayStr)
        }
        
        currentRecord = record
        updateUiState()
        
        generateTasksForToday()

        recalculateStreak()
        recalculateAllStats()

        logsJob?.cancel()
        record?.let { rec ->
            logsJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                dao.getLogsForRecord(rec.id).collect { logs ->
                    val formattedLogs = logs.map { log ->
                        ActivityLogItemData(log.id, log.name, log.date, log.category, log.isCompleted)
                    }
                    
                    _uiState.value = _uiState.value.copy(
                        logs = formattedLogs
                    )
                }
            }
        }
    }

    private suspend fun recalculateStreak() {
        var streak = 0
        var savedToday = false
        var offset = 0
        
        while (offset < 3650) {
            val dateToCheck = LocalDate.now().minusDays(offset.toLong()).toString()
            val r = dao.getRecordByDate(dateToCheck)
            
            if (r != null && r.dailyScore >= 50.0f) {
                streak++
                if (offset == 0) savedToday = true
            } else {
                if (offset != 0) {
                    val allBefore = dao.getRecordsInRangeSnapshot("2000-01-01", dateToCheck)
                    if (allBefore.isEmpty()) break
                }
            }
            offset++
        }

        val sevenDaysHistory = BooleanArray(7) { false }
        for (i in 0..6) {
            val dateToCheck = LocalDate.now().minusDays(i.toLong()).toString()
            val r = dao.getRecordByDate(dateToCheck)
            sevenDaysHistory[6 - i] = (r != null && r.dailyScore >= 50.0f)
        }
        
        _uiState.value = _uiState.value.copy(
            currentStreak = streak,
            isStreakSavedToday = savedToday,
            streakHistory = sevenDaysHistory.toList()
        )
    }

    private fun generateTasksForToday() {
        updateTodayScore()
    }

    private fun updateTodayScore() {
        val record = currentRecord ?: return
        viewModelScope.launch {
            val start = getTodayDateString()
            val end = getTodayDateString()
            
            val stats = dao.getLogStatsSnapshot(start, end) ?: StatsResult(0,0,0,0,0,0)
            
            val safeLeisureCount = stats.safeLeisureCount
            val safeLeisureCompleted = stats.safeLeisureCompleted
            val safeEffortCount = stats.safeEffortCount
            val safeEffortCompleted = stats.safeEffortCompleted

            val leisureScore = if (safeLeisureCount > 0) {
                (safeLeisureCompleted.toFloat() / safeLeisureCount) * 36.25f
            } else 0f
            
            val effortScore = if (safeEffortCount > 0) {
                (safeEffortCompleted.toFloat() / safeEffortCount) * 63.75f
            } else 0f
            
            val totalScore = Math.round(leisureScore + effortScore).toFloat().coerceIn(0f, 100f)
            
            val updated = record.copy(
                dailyScore = totalScore
            )
            
            currentRecord = updated
            _uiState.value = _uiState.value.copy(
                dailyScore = totalScore,
                leisureCount = safeLeisureCount,
                effortCount = safeEffortCount
            )
            dao.update(updated)
            
            recalculateStreak()
            recalculateAllStats()
        }
    }

    private fun safeParseDate(dateStr: String?): LocalDate? {
        return runCatching { LocalDate.parse(dateStr) }.getOrNull()
    }

    private suspend fun recalculateAllStats() {
        val today = LocalDate.now()
        val currentMonday = today.with(DayOfWeek.MONDAY)
        val currentMondayStr = currentMonday.toString()
        
        // Saneamiento de Base de Datos al iniciar cálculos: Reparar fechas nulas/corruptas y eliminar huérfanos/vacíos.
        val allObjs = dao.getAllObjectivesSnapshot()
        val objsToUpdate = mutableListOf<WorkBlockObjective>()
        val objsToDelete = mutableListOf<WorkBlockObjective>()

        val activeObjsThisWeek = allObjs.filter { it.weekStartDate == currentMondayStr && !it.isClosed && it.blockTitle.isNotBlank() }
        val activeBlockTitle = activeObjsThisWeek.lastOrNull()?.blockTitle

        for (obj in allObjs) {
            var needsUpdate = false
            val isUncompleted = obj.completedDate == null && !obj.isCompleted
            val isTitleOrNameBlank = obj.blockTitle.isBlank() || obj.objectiveName.isBlank()
            val isNotActiveVisibleBlock = !obj.isClosed && (obj.weekStartDate != currentMondayStr || obj.blockTitle != activeBlockTitle)

            if (isUncompleted && (isTitleOrNameBlank || isNotActiveVisibleBlock)) {
                objsToDelete.add(obj)
                continue
            }

            val parsedCreatedAt = safeParseDate(obj.createdAt)
            var newCreatedAt = obj.createdAt
            if (parsedCreatedAt == null) {
                newCreatedAt = today.toString()
                needsUpdate = true
            }
            if (obj.completedDate != null && safeParseDate(obj.completedDate) == null) {
                needsUpdate = true
            }
            if (needsUpdate) {
                objsToUpdate.add(obj.copy(
                    createdAt = newCreatedAt,
                    completedDate = if (obj.completedDate != null && safeParseDate(obj.completedDate) == null) today.toString() else obj.completedDate
                ))
            }
        }
        
        if (objsToDelete.isNotEmpty() || objsToUpdate.isNotEmpty()) {
            objsToDelete.forEach { dao.deleteObjectiveById(it.id) }
            objsToUpdate.forEach { dao.insertObjective(it) }
        }

        val cleanObjs = dao.getAllObjectivesSnapshot()

        // Bloque de trabajo actual
        val currentObjs = cleanObjs.filter { it.weekStartDate == currentMondayStr }
        val activeCurrentObjs = currentObjs.filter { !it.isClosed }
        val isLocked = activeCurrentObjs.isNotEmpty() && activeCurrentObjs.all { it.isCompleted }
        
        _uiState.value = _uiState.value.copy(
            currentWeekObjectives = activeCurrentObjs,
            isBlockLockedForWeek = isLocked
        )

        // Helper function for Work Block percentage
        fun getWorkBlockPercentage(weekStartStr: String, weekEndStr: String): Float {
            val wStart = safeParseDate(weekStartStr) ?: return 0f
            val wEnd = safeParseDate(weekEndStr) ?: return 0f
            val activeTasks = cleanObjs.filter { obj ->
                if (obj.blockTitle.isBlank() || obj.objectiveName.isBlank()) return@filter false
                val createdAt = safeParseDate(obj.createdAt) ?: wStart
                val completedAt = obj.completedDate?.let { safeParseDate(it) }
                
                if (createdAt.isAfter(wEnd)) {
                    return@filter false
                }
                
                if (completedAt != null) {
                    completedAt.isEqual(wStart) || completedAt.isAfter(wStart)
                } else {
                    !obj.isClosed
                }
            }
            if (activeTasks.isEmpty()) return 0f
            val completedInWeek = activeTasks.count { obj ->
                val cAt = obj.completedDate?.let { safeParseDate(it) }
                cAt != null && (cAt.isEqual(wStart) || cAt.isAfter(wStart)) && (cAt.isEqual(wEnd) || cAt.isBefore(wEnd))
            }
            return (completedInWeek.toFloat() / activeTasks.size.toFloat()).coerceIn(0f, 1f)
        }

        // --- Weekly Stats ---
        val aPointsWeek = FloatArray(7) { 0f }
        var sumDailyWeek = 0f
        val daysElapsedThisWeek = ChronoUnit.DAYS.between(currentMonday, today).toInt() + 1
        
        val weeklyRecords = dao.getRecordsInRangeSnapshot(currentMondayStr, currentMonday.plusDays(6).toString())
        for (i in 0..6) {
            val d = currentMonday.plusDays(i.toLong())
            if (d.isAfter(today)) {
                aPointsWeek[i] = 0f
            } else {
                val r = weeklyRecords.find { it.date == d.toString() }
                if (r != null) {
                    aPointsWeek[i] = (r.dailyScore / 100f).coerceIn(0f, 1f)
                    sumDailyWeek += r.dailyScore
                } else {
                    aPointsWeek[i] = 0f
                }
            }
        }
        val dailyWeekAvg = sumDailyWeek / daysElapsedThisWeek.toFloat()
        
        val blockPctWeek = getWorkBlockPercentage(currentMondayStr, currentMonday.plusDays(6).toString())
        
        val weeklyAverage = (dailyWeekAvg * 0.70f) + (blockPctWeek * 100f * 0.30f)

        val statsWeek = dao.getLogStatsSnapshot(currentMondayStr, today.toString()) ?: StatsResult(0,0,0,0,0,0)
        val weeklyEffortPct = if (statsWeek.safeEffortCount > 0) (statsWeek.safeEffortCompleted.toFloat() / statsWeek.safeEffortCount).coerceIn(0f, 1f) else 0f
        val weeklyLeisurePct = if (statsWeek.safeLeisureCount > 0) (statsWeek.safeLeisureCompleted.toFloat() / statsWeek.safeLeisureCount).coerceIn(0f, 1f) else 0f

        // --- Monthly Stats ---
        // (Moved to a dynamic function `loadMonthlyStats` to support selecting specific months)

        // --- Annual Stats ---
        val aPointsYear = FloatArray(12) { 0f }
        val medalsYear = MutableList(12) { 0 }
        val annualMonthlyMedals = MutableList(12) { false }
        var sumYearAvgs = 0f
        var monthsElapsed = today.monthValue
        
        val currentYear = today.year
        
        for (m in 1..12) {
            if (m > today.monthValue) {
                aPointsYear[m - 1] = 0f
                medalsYear[m - 1] = 0
            } else {
                val mWeeks = getIsoWeeksForMonth(currentYear, m)
                val mQueryStart = mWeeks.firstOrNull()?.first?.toString() ?: continue
                val mQueryEnd = mWeeks.lastOrNull()?.second?.toString() ?: continue
                
                val mRecords = dao.getRecordsInRangeSnapshot(mQueryStart, mQueryEnd)
                
                var mSumAvgs = 0f
                var earnedMedalsInMonth = 0
                var weeksCounted = 0
                
                for ((monday, sunday) in mWeeks) {
                    if (monday.isAfter(today)) continue
                    val effectiveEnd = minOf(sunday, today)
                    val elapsedDays = ChronoUnit.DAYS.between(monday, effectiveEnd).toInt() + 1
                    var wSum = 0f
                    var hasRecord = false
                    for (i in 0 until elapsedDays) {
                        val d = monday.plusDays(i.toLong())
                        val r = mRecords.find { it.date == d.toString() }
                        if (r != null) {
                            wSum += r.dailyScore
                            hasRecord = true
                        }
                    }
                    val wDailyAvg = wSum / elapsedDays.toFloat()
                    val wBlockPct = getWorkBlockPercentage(monday.toString(), effectiveEnd.toString())
                    val wAvgFinal = (wDailyAvg * 0.70f) + (wBlockPct * 100f * 0.30f)
                    
                    if (hasRecord && wAvgFinal >= 50f) {
                        earnedMedalsInMonth++
                    }
                    
                    mSumAvgs += wAvgFinal
                    weeksCounted++
                }
                
                // Average for the month is calculated over the natural month days for consistency with Monthly screen
                val firstDayOfMonth = java.time.YearMonth.of(currentYear, m).atDay(1)
                val lastDayOfMonth = firstDayOfMonth.plusMonths(1).minusDays(1)
                val mNaturalEnd = minOf(lastDayOfMonth, today)
                val mNaturalRecords = dao.getRecordsInRangeSnapshot(firstDayOfMonth.toString(), mNaturalEnd.toString())
                
                val mNaturalDays = ChronoUnit.DAYS.between(firstDayOfMonth, mNaturalEnd).toInt() + 1
                val mNaturalSum = mNaturalRecords.sumOf { it.dailyScore.toDouble() }.toFloat()
                val mNaturalDailyAvg = if (mNaturalDays > 0) mNaturalSum / mNaturalDays.toFloat() else 0f
                val mNaturalBlockPct = getWorkBlockPercentage(firstDayOfMonth.toString(), mNaturalEnd.toString())
                
                val mFinalNaturalAvg = (mNaturalDailyAvg * 0.70f) + (mNaturalBlockPct * 100f * 0.30f)
                val mIsMonthlyMedalUnlocked = mNaturalRecords.isNotEmpty() && mFinalNaturalAvg >= 50f
                
                aPointsYear[m - 1] = (mFinalNaturalAvg / 100f).coerceIn(0f, 1f)
                medalsYear[m - 1] = earnedMedalsInMonth
                
                // Pack monthly medal info in the higher bits of medalsYear or expose separate list.
                // For simplicity without breaking UI much, let's keep medalsYear for weekly count,
                // and we'll expose a new list for monthly medals in annual state.
                // Let's just add it to InquiUiState.
                annualMonthlyMedals[m - 1] = mIsMonthlyMedalUnlocked
                
                sumYearAvgs += mFinalNaturalAvg
            }
        }
        
        val annualAverage = sumYearAvgs / monthsElapsed.toFloat()
        val annualProjectsPct = getWorkBlockPercentage(today.withDayOfYear(1).toString(), today.toString())

        val yearStartStr = today.withDayOfYear(1).toString()
        val statsYear = dao.getLogStatsSnapshot(yearStartStr, today.toString()) ?: StatsResult(0,0,0,0,0,0)
        val annualEffortPct = if (statsYear.safeEffortCount > 0) (statsYear.safeEffortCompleted.toFloat() / statsYear.safeEffortCount).coerceIn(0f, 1f) else 0f
        val annualLeisurePct = if (statsYear.safeLeisureCount > 0) (statsYear.safeLeisureCompleted.toFloat() / statsYear.safeLeisureCount).coerceIn(0f, 1f) else 0f

        _uiState.value = _uiState.value.copy(
            weeklyAverage = weeklyAverage,
            weeklyEffortPct = weeklyEffortPct,
            weeklyLeisurePct = weeklyLeisurePct,
            weeklyProjectsPct = blockPctWeek,
            weeklyActivityChartData = aPointsWeek.toList(),
            
            annualAverage = annualAverage,
            annualEffortPct = annualEffortPct,
            annualLeisurePct = annualLeisurePct,
            annualProjectsPct = annualProjectsPct,
            annualActivityChartData = aPointsYear.toList(),
            annualMedals = medalsYear,
            annualMonthlyMedals = annualMonthlyMedals
        )

        // Load monthly stats for current month by default
        loadMonthlyStats(today.year, today.monthValue)

        appContext?.let { 
            TioroWidgetProvider.updateAllWidgets(it) 
            TioroStreakWidgetProvider.updateAllWidgets(it)
        }
    }

    private fun getIsoWeeksForMonth(year: Int, month: Int): List<Pair<LocalDate, LocalDate>> {
        val result = mutableListOf<Pair<LocalDate, LocalDate>>()
        val firstDayOfMonth = java.time.YearMonth.of(year, month).atDay(1)
        val lastDayOfMonth = firstDayOfMonth.plusMonths(1).minusDays(1)

        var currentMonday = firstDayOfMonth
        while (currentMonday.dayOfWeek != DayOfWeek.MONDAY) {
            currentMonday = currentMonday.minusDays(1)
        }

        while (!currentMonday.isAfter(lastDayOfMonth)) {
            val thursday = currentMonday.plusDays(3)
            if (thursday.year == year && thursday.monthValue == month) {
                result.add(Pair(currentMonday, currentMonday.plusDays(6)))
            }
            currentMonday = currentMonday.plusWeeks(1)
        }
        return result
    }

    suspend fun loadMonthlyStats(year: Int, month: Int) {
        val today = LocalDate.now()
        val firstDayOfMonth = java.time.YearMonth.of(year, month).atDay(1)
        val lastDayOfMonth = firstDayOfMonth.plusMonths(1).minusDays(1)
        
        val lastDayToConsiderNatural = if (year == today.year && month == today.monthValue) today else lastDayOfMonth

        val weeks = getIsoWeeksForMonth(year, month)
        
        val monthlyActivityChart = mutableListOf<Float>()
        val monthlyMedals = mutableListOf<Boolean>()
        
        val queryStart = weeks.first().first.toString()
        val queryEnd = weeks.last().second.toString()
        val allRecordsForMonthWeeks = dao.getRecordsInRangeSnapshot(queryStart, queryEnd)
        val allObjs = dao.getAllObjectivesSnapshot()
        
        fun getWorkBlockPercentage(weekStartStr: String, weekEndStr: String): Float {
            val wStart = safeParseDate(weekStartStr) ?: return 0f
            val wEnd = safeParseDate(weekEndStr) ?: return 0f
            val activeTasks = allObjs.filter { obj ->
                if (obj.blockTitle.isBlank() || obj.objectiveName.isBlank()) return@filter false
                val createdAt = safeParseDate(obj.createdAt) ?: wStart
                val completedAt = obj.completedDate?.let { safeParseDate(it) }
                
                if (createdAt.isAfter(wEnd)) {
                    return@filter false
                }
                
                if (completedAt != null) {
                    completedAt.isEqual(wStart) || completedAt.isAfter(wStart)
                } else {
                    !obj.isClosed
                }
            }
            if (activeTasks.isEmpty()) return 0f
            val completedInWeek = activeTasks.count { obj ->
                val cAt = obj.completedDate?.let { safeParseDate(it) }
                cAt != null && (cAt.isEqual(wStart) || cAt.isAfter(wStart)) && (cAt.isEqual(wEnd) || cAt.isBefore(wEnd))
            }
            return (completedInWeek.toFloat() / activeTasks.size.toFloat()).coerceIn(0f, 1f)
        }
        
        var sumMonthAvgs = 0f
        var weeksCountedForAvg = 0

        for ((monday, sunday) in weeks) {
            if (monday.isAfter(today)) {
                monthlyActivityChart.add(0f)
                monthlyMedals.add(false)
                continue
            }
            
            val effectiveEnd = minOf(sunday, today)
            val elapsedDays = ChronoUnit.DAYS.between(monday, effectiveEnd).toInt() + 1
            
            var wSum = 0f
            var hasAtLeastOneRecord = false
            for (i in 0 until elapsedDays) {
                val d = monday.plusDays(i.toLong())
                val r = allRecordsForMonthWeeks.find { it.date == d.toString() }
                if (r != null) {
                    wSum += r.dailyScore
                    hasAtLeastOneRecord = true
                }
            }
            
            val wDailyAvg = wSum / elapsedDays.toFloat()
            val wBlockPct = getWorkBlockPercentage(monday.toString(), effectiveEnd.toString())
            val wAvgFinal = (wDailyAvg * 0.70f) + (wBlockPct * 100f * 0.30f)
            
            monthlyActivityChart.add((wAvgFinal / 100f).coerceIn(0f, 1f))
            
            val earned = hasAtLeastOneRecord && wAvgFinal >= 50f
            monthlyMedals.add(earned)
            
            sumMonthAvgs += wAvgFinal
            weeksCountedForAvg++
        }
        
        // Natural days for total averages
        val allRecordsNatural = dao.getRecordsInRangeSnapshot(firstDayOfMonth.toString(), lastDayToConsiderNatural.toString())
        val naturalDaysCount = ChronoUnit.DAYS.between(firstDayOfMonth, lastDayToConsiderNatural).toInt() + 1
        val naturalDailySum = allRecordsNatural.sumOf { it.dailyScore.toDouble() }.toFloat()
        val naturalDailyAvg = if (naturalDaysCount > 0) naturalDailySum / naturalDaysCount.toFloat() else 0f
        
        val naturalBlockPct = getWorkBlockPercentage(firstDayOfMonth.toString(), lastDayToConsiderNatural.toString())
        
        val monthlyAverage = (naturalDailyAvg * 0.70f) + (naturalBlockPct * 100f * 0.30f)
        val monthlyProjectsPct = naturalBlockPct
        val isMonthlyMedalUnlocked = allRecordsNatural.isNotEmpty() && monthlyAverage >= 50f

        val statsMonth = dao.getLogStatsSnapshot(firstDayOfMonth.toString(), lastDayToConsiderNatural.toString()) ?: StatsResult(0,0,0,0,0,0)
        val monthlyEffortPct = if (statsMonth.safeEffortCount > 0) (statsMonth.safeEffortCompleted.toFloat() / statsMonth.safeEffortCount).coerceIn(0f, 1f) else 0f
        val monthlyLeisurePct = if (statsMonth.safeLeisureCount > 0) (statsMonth.safeLeisureCompleted.toFloat() / statsMonth.safeLeisureCount).coerceIn(0f, 1f) else 0f

        _uiState.value = _uiState.value.copy(
            monthlyAverage = monthlyAverage,
            monthlyEffortPct = monthlyEffortPct,
            monthlyLeisurePct = monthlyLeisurePct,
            monthlyProjectsPct = monthlyProjectsPct,
            monthlyActivityChartData = monthlyActivityChart,
            monthlyMedals = monthlyMedals,
            isMonthlyMedalUnlocked = isMonthlyMedalUnlocked
        )
    }

    fun addActivity(name: String, isEffort: Boolean, context: android.content.Context) {
        val record = currentRecord ?: return
        viewModelScope.launch {
            dao.insertLog(
                ActivityLog(
                    dailyRecordId = record.id,
                    name = name,
                    category = if (isEffort) "Actividad+" else "Actividad",
                    date = getTodayDateString(),
                    isCompleted = false
                )
            )
            updateTodayScore()
            TioroNotificationManager.scheduleFollowUpReminder(context)
        }
    }

    private fun updateUiState() {
        currentRecord?.let {
            _uiState.value = _uiState.value.copy(
                dailyScore = it.dailyScore
            )
        }
    }

    fun toggleActivityCompletion(log: ActivityLogItemData) {
        val newCompleted = !log.isCompleted
        viewModelScope.launch {
            dao.updateLogCompletion(log.id, newCompleted)
            updateTodayScore()
        }
    }

    fun deleteLog(log: ActivityLogItemData) {
        viewModelScope.launch {
            dao.deleteLogById(log.id)
            updateTodayScore()
        }
    }

    fun updateLogName(logId: Int, newName: String) {
        viewModelScope.launch {
            dao.updateLogName(logId, newName)
        }
    }
    
    // --- WORK BLOCK OBJECTIVES ---
    
    fun addWorkBlockObjective(title: String, objectiveName: String, context: android.content.Context) {
        viewModelScope.launch {
            val currentMondayStr = LocalDate.now().with(DayOfWeek.MONDAY).toString()
            
            val activeCurrentObjs = dao.getObjectivesForWeekSnapshot(currentMondayStr).filter { !it.isClosed }
            val existingBlockTitle = activeCurrentObjs.firstOrNull()?.blockTitle

            dao.insertObjective(
                WorkBlockObjective(
                    weekStartDate = currentMondayStr,
                    blockTitle = existingBlockTitle ?: title,
                    objectiveName = objectiveName,
                    isCompleted = false,
                    completedDate = null,
                    createdAt = LocalDate.now().toString()
                )
            )
            TioroNotificationManager.cancelWorkBlock10h(context)
            recalculateAllStats()
        }
    }

    fun createMultipleWorkBlockObjectives(title: String, objectiveNames: List<String>, context: android.content.Context) {
        viewModelScope.launch {
            val currentMondayStr = LocalDate.now().with(DayOfWeek.MONDAY).toString()
            
            if (_uiState.value.isBlockLockedForWeek) {
                dao.closeActiveBlockForWeek(currentMondayStr)
            }
            
            val newObjs = objectiveNames.map {
                WorkBlockObjective(
                    weekStartDate = currentMondayStr,
                    blockTitle = title,
                    objectiveName = it,
                    isCompleted = false,
                    completedDate = null,
                    createdAt = LocalDate.now().toString()
                )
            }
            dao.insertAllObjectives(newObjs)
            
            TioroNotificationManager.cancelWorkBlock10h(context)
            recalculateAllStats()
        }
    }
    
    fun closeCurrentWorkBlock(context: android.content.Context) {
        viewModelScope.launch {
            val currentMondayStr = LocalDate.now().with(DayOfWeek.MONDAY).toString()
            dao.closeActiveBlockForWeek(currentMondayStr)
            userPrefs.saveLastWorkBlockClosed(System.currentTimeMillis())
            TioroNotificationManager.scheduleWorkBlock10h(context)
            recalculateAllStats()
        }
    }
    
    fun toggleWorkBlockObjectiveCompletion(obj: WorkBlockObjective) {
        if (_uiState.value.isBlockLockedForWeek && !obj.isCompleted) return
        val newStatus = !obj.isCompleted
        val completedDate = if (newStatus) LocalDate.now().toString() else null
        viewModelScope.launch {
            dao.updateObjectiveCompletion(obj.id, newStatus, completedDate)
            recalculateAllStats()
        }
    }
    
    fun deleteWorkBlockObjective(obj: WorkBlockObjective) {
        if (_uiState.value.isBlockLockedForWeek) return
        viewModelScope.launch {
            dao.deleteObjectiveById(obj.id)
            recalculateAllStats()
        }
    }

    // --- BACKUP (MÁQUINA DEL TIEMPO) ---

    fun selectBackupDate(dateString: String) {
        viewModelScope.launch {
            val record = dao.getRecordByDate(dateString)
            val logs = dao.getLogsByDateSnapshot(dateString).map { log ->
                ActivityLogItemData(log.id, log.name, log.date, log.category, log.isCompleted)
            }
            _uiState.value = _uiState.value.copy(
                backupSelectedDate = dateString,
                backupLogs = logs,
                backupDayScore = record?.dailyScore ?: 0f
            )
        }
    }

    fun addBackupActivity(dateString: String, name: String, isEffort: Boolean) {
        viewModelScope.launch {
            var record = dao.getRecordByDate(dateString)
            if (record == null) {
                record = DailyRecord(
                    date = dateString,
                    leisureCount = 0,
                    effortCount = 0,
                    projectPoints = 0f,
                    baseScore = 0f,
                    bonusScore = 0f,
                    dailyScore = 0f
                )
                dao.insert(record)
                record = dao.getRecordByDate(dateString)
            }
            if (record != null) {
                dao.insertLog(
                    ActivityLog(
                        dailyRecordId = record.id,
                        name = name,
                        category = if (isEffort) "Actividad+" else "Actividad",
                        date = dateString,
                        isCompleted = false
                    )
                )
                recalculateScoreForDate(dateString)
            }
        }
    }

    fun toggleBackupActivityCompletion(log: ActivityLogItemData) {
        viewModelScope.launch {
            dao.updateLogCompletion(log.id, !log.isCompleted)
            recalculateScoreForDate(log.date)
        }
    }

    fun deleteBackupActivity(log: ActivityLogItemData) {
        viewModelScope.launch {
            dao.deleteLogById(log.id)
            recalculateScoreForDate(log.date)
        }
    }

    private suspend fun recalculateScoreForDate(dateString: String) {
        val stats = dao.getLogStatsSnapshot(dateString, dateString) ?: StatsResult(0, 0, 0, 0, 0, 0)
        
        val safeLeisureCount = stats.safeLeisureCount
        val safeLeisureCompleted = stats.safeLeisureCompleted
        val safeEffortCount = stats.safeEffortCount
        val safeEffortCompleted = stats.safeEffortCompleted

        val leisureScore = if (safeLeisureCount > 0) {
            (safeLeisureCompleted.toFloat() / safeLeisureCount) * 36.25f
        } else 0f
        
        val effortScore = if (safeEffortCount > 0) {
            (safeEffortCompleted.toFloat() / safeEffortCount) * 63.75f
        } else 0f
        
        val totalScore = Math.round(leisureScore + effortScore).toFloat().coerceIn(0f, 100f)

        val record = dao.getRecordByDate(dateString)
        if (record != null) {
            val updated = record.copy(dailyScore = totalScore)
            dao.update(updated)
            
            // Refrescar el estado del backup
            val logs = dao.getLogsByDateSnapshot(dateString).map { log ->
                ActivityLogItemData(log.id, log.name, log.date, log.category, log.isCompleted)
            }
            _uiState.value = _uiState.value.copy(
                backupLogs = logs,
                backupDayScore = totalScore
            )
            
            // Si el backup coincide con hoy, actualizar UI state actual
            if (dateString == getTodayDateString()) {
                currentRecord = updated
                _uiState.value = _uiState.value.copy(
                    dailyScore = totalScore,
                    leisureCount = safeLeisureCount,
                    effortCount = safeEffortCount
                )
            }
            
            recalculateStreak()
            recalculateAllStats()
        }
    }
}