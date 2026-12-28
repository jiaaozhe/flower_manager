package com.flowermanager.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.flowermanager.data.prefs.BackupStatus
import com.flowermanager.data.prefs.ReminderConfig
import com.flowermanager.data.prefs.SCHEDULE_WEEKLY
import com.flowermanager.data.prefs.WebDavConfig
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

class WorkScheduler(
    private val context: Context,
) {
    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    fun syncAutoBackup(config: WebDavConfig) {
        if (!config.enabled || !config.autoBackup || config.url.isBlank()) {
            workManager.cancelUniqueWork(WORK_AUTO_BACKUP)
            return
        }
        val (hour, minute) = BackupStatus.parseClock(config.scheduleTime)
        val isWeekly = config.schedule == SCHEDULE_WEEKLY
        val initialDelayMinutes = computeInitialDelayMinutes(
            hour = hour,
            minute = minute,
            weeklySunday = isWeekly,
        )
        val repeatDays = if (isWeekly) 7L else 1L
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(repeatDays, TimeUnit.DAYS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        workManager.enqueueUniquePeriodicWork(
            WORK_AUTO_BACKUP,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun syncCareReminder(config: ReminderConfig) {
        if (!config.enabled) {
            workManager.cancelUniqueWork(WORK_CARE_REMINDER)
            return
        }
        val initialDelayMinutes = computeInitialDelayMinutes(
            hour = config.hour,
            minute = config.minute,
            weeklySunday = false,
        )
        val request = PeriodicWorkRequestBuilder<CareReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(
            WORK_CARE_REMINDER,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    companion object {
        private const val WORK_AUTO_BACKUP = "flower_manager_auto_webdav_backup"
        private const val WORK_CARE_REMINDER = "flower_manager_daily_care_reminder"

        internal fun computeInitialDelayMinutes(
            hour: Int,
            minute: Int,
            weeklySunday: Boolean,
            now: ZonedDateTime = ZonedDateTime.now(),
        ): Long {
            var target = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
            if (weeklySunday) {
                target = target.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
                if (!target.isAfter(now)) {
                    target = target.plusWeeks(1)
                }
            } else if (!target.isAfter(now)) {
                target = target.plusDays(1)
            }
            return Duration.between(now, target).toMinutes().coerceAtLeast(1L)
        }
    }
}
