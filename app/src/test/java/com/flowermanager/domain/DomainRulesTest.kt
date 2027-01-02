package com.flowermanager.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DomainRulesTest {

    @Test
    fun parseLocalDateHandlesPlainAndIsoFormats() {
        assertEquals(LocalDate.of(2026, 12, 28), DateUtils.parseLocalDate("2026-12-28"))
        assertEquals(LocalDate.of(2026, 12, 28), DateUtils.parseLocalDate("2026-12-28T00:00:00"))
        assertEquals(LocalDate.of(2026, 12, 28), DateUtils.parseLocalDate("2026-12-28 08:30:00"))
        assertEquals(null, DateUtils.parseLocalDate(""))
        assertEquals(null, DateUtils.parseLocalDate(null))
    }

    @Test
    fun addDaysReminderIsoComputesWaterAndFertilizeIntervals() {
        val base = LocalDate.of(2026, 12, 28)
        assertEquals("2027-01-04T00:00:00", DateUtils.addDaysReminderIso(base, GardenConstants.WATER_INTERVAL_DAYS))
        assertEquals("2027-01-27T00:00:00", DateUtils.addDaysReminderIso(base, GardenConstants.FERTILIZE_INTERVAL_DAYS))
    }

    @Test
    fun healthStatusSynthesizesThirstyOnlyWhenHealthyAndOverdue() {
        val today = LocalDate.of(2026, 12, 28)

        val overdueHealthy = getHealthStatusMeta("健康", "2026-12-27", today)
        assertEquals(HealthStatusKey.THIRSTY, overdueHealthy.key)
        assertEquals("缺水", overdueHealthy.text)

        val dueTodayHealthy = getHealthStatusMeta("健康", "2026-12-28", today)
        assertEquals(HealthStatusKey.HEALTHY, dueTodayHealthy.key)
        assertEquals("健康", dueTodayHealthy.text)

        val overdueWeak = getHealthStatusMeta("虚弱", "2026-12-20", today)
        assertEquals(HealthStatusKey.WEAK, overdueWeak.key)
        assertEquals("虚弱", overdueWeak.text)

        val overdueDormant = getHealthStatusMeta("休眠", "2026-12-20", today)
        assertEquals(HealthStatusKey.DORMANT, overdueDormant.key)
        assertEquals("休眠", overdueDormant.text)
    }

    @Test
    fun isOverdueVsDueOrOverdueSemantics() {
        val today = LocalDate.of(2026, 12, 28)
        assertTrue(DateUtils.isOverdueDate("2026-12-27", today))
        assertFalse(DateUtils.isOverdueDate("2026-12-28", today))
        assertTrue(DateUtils.isDueOrOverdue("2026-12-28", today))
        assertFalse(DateUtils.isDueOrOverdue("2026-12-29", today))
    }

    @Test
    fun snapshotStatsAndCoverFallbackWorkAsExpected() {
        val today = LocalDate.of(2026, 12, 28)
        val plants = listOf(
            Plant(id = 1, name = "祥云", species = "蝴蝶兰", purchaseDate = "2026-12-18", healthStatus = "健康", coverPhotoId = 10),
            Plant(id = 2, name = "果汁阳台", species = "月季", purchaseDate = "2026-12-20", healthStatus = "休眠"),
        )
        val photos = listOf(
            Photo(id = 10, plantId = 1, filePath = "images/a.jpg", takenAt = "2026-12-19"),
            Photo(id = 11, plantId = 1, filePath = "images/b.jpg", takenAt = "2026-12-25"),
            Photo(id = 12, plantId = 2, filePath = "images/c.jpg", takenAt = "2026-12-21"),
            Photo(id = 13, plantId = 2, filePath = "images/d.jpg", takenAt = "2026-12-26"),
        )
        val logs = listOf(
            CareLog(id = 1, plantId = 1, type = "water", date = "2026-12-26"),
            CareLog(
                id = 2,
                plantId = 2,
                type = "fertilize",
                date = "2026-11-15",
                fertilizerTypes = listOf("开花肥", "螯合铁"),
            ),
            CareLog(
                id = 3,
                plantId = 1,
                type = "fertilize",
                date = "2026-12-20",
                fertilizerTypes = listOf("开花肥"),
            ),
        )
        val snap = GardenSnapshot(plants = plants, careLogs = logs, photos = photos)

        assertEquals(10L, snap.coverPhotoFor(1L)?.id)
        assertEquals(13L, snap.coverPhotoFor(2L)?.id)
        assertEquals("开花肥 + 螯合铁", logs[1].fertilizerSummary)
        assertEquals("开花肥", logs[2].fertilizerSummary)
        assertEquals("", logs[0].fertilizerSummary)
        assertEquals(mapOf("开花肥" to 2, "螯合铁" to 1), snap.fertilizerUsageCounts())

        val stats = snap.computeStats(today)
        assertEquals(2, stats.total)
        assertEquals(1, stats.healthy)
        assertEquals(1, stats.unhealthy)
        assertEquals(10L, stats.companionDays)
        assertEquals(1, stats.totalWater)
        assertEquals(1, stats.monthWater)
        assertEquals(2, stats.totalFertilize)
        assertEquals(1, stats.monthFertilize)
    }
}
