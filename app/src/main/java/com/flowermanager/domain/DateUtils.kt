package com.flowermanager.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.max

object DateUtils {
    private val DATE_ONLY_REGEX = Regex("""^(\d{4})-(\d{2})-(\d{2})$""")
    private val LOCAL_SPACE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val REMINDER_ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    fun parseLocalDate(raw: String?, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null

        DATE_ONLY_REGEX.matchEntire(text)?.let {
            return runCatching { LocalDate.parse(text) }.getOrNull()
        }

        // Handle explicit offset or UTC timestamps first (e.g. 2025-10-05T14:20:00Z / +08:00)
        runCatching { OffsetDateTime.parse(text).atZoneSameInstant(zoneId).toLocalDate() }
            .getOrNull()?.let { return it }

        runCatching { Instant.parse(text).atZone(zoneId).toLocalDate() }
            .getOrNull()?.let { return it }

        // Local date-time without timezone (e.g. 2025-10-05T00:00:00 or 2025-10-05 14:20:00)
        runCatching { LocalDateTime.parse(text).toLocalDate() }
            .getOrNull()?.let { return it }

        runCatching { LocalDateTime.parse(text, LOCAL_SPACE_FMT).toLocalDate() }
            .getOrNull()?.let { return it }

        // Fallback: leading YYYY-MM-DD prefix
        if (text.length >= 10) {
            return runCatching { LocalDate.parse(text.substring(0, 10)) }.getOrNull()
        }
        return null
    }

    fun parseEpochMillis(raw: String?, zoneId: ZoneId = ZoneId.systemDefault()): Long? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null

        runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }
            .getOrNull()?.let { return it }

        runCatching { Instant.parse(text).toEpochMilli() }
            .getOrNull()?.let { return it }

        runCatching { LocalDateTime.parse(text).atZone(zoneId).toInstant().toEpochMilli() }
            .getOrNull()?.let { return it }

        runCatching {
            LocalDateTime.parse(text, LOCAL_SPACE_FMT).atZone(zoneId).toInstant().toEpochMilli()
        }.getOrNull()?.let { return it }

        return parseLocalDate(text, zoneId)
            ?.atStartOfDay(zoneId)
            ?.toInstant()
            ?.toEpochMilli()
    }

    fun formatDate(date: LocalDate): String = date.format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun formatDisplayDate(raw: String?): String =
        parseLocalDate(raw)?.let(::formatDate).orEmpty()

    fun addDaysReminderIso(baseDate: LocalDate, days: Long): String =
        baseDate.plusDays(days).atStartOfDay().format(REMINDER_ISO_FMT)

    fun addDaysReminderIso(rawBase: String?, days: Long, today: LocalDate = LocalDate.now()): String {
        val base = parseLocalDate(rawBase) ?: today
        return addDaysReminderIso(base, days)
    }

    fun nowIsoTimestamp(): String =
        OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString()

    fun isOverdueDate(raw: String?, today: LocalDate = LocalDate.now()): Boolean {
        val target = parseLocalDate(raw) ?: return false
        return target.isBefore(today)
    }

    fun isDueOrOverdue(raw: String?, today: LocalDate = LocalDate.now()): Boolean {
        val target = parseLocalDate(raw) ?: return false
        return !target.isAfter(today)
    }

    fun daysSince(date: LocalDate, today: LocalDate = LocalDate.now()): Long =
        max(0L, ChronoUnit.DAYS.between(date, today))

    fun daysSince(raw: String?, today: LocalDate = LocalDate.now()): Long {
        val date = parseLocalDate(raw) ?: return 0L
        return daysSince(date, today)
    }

    fun formatRelativeDay(raw: String?, today: LocalDate = LocalDate.now()): String {
        val date = parseLocalDate(raw) ?: return ""
        val diff = ChronoUnit.DAYS.between(date, today)
        return when {
            diff == 0L -> "今天"
            diff == 1L -> "昨天"
            diff == 2L -> "前天"
            diff in 3L..30L -> "${diff} 天前"
            diff == -1L -> "明天"
            else -> formatDate(date)
        }
    }
}
