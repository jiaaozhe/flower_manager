package com.flowermanager.domain

import androidx.compose.runtime.Immutable
import java.time.LocalDate

object GardenConstants {
    const val HEALTH_HEALTHY = "健康"
    const val HEALTH_WEAK = "虚弱"
    const val HEALTH_DORMANT = "休眠"

    val HEALTH_STATUSES = listOf(HEALTH_HEALTHY, HEALTH_WEAK, HEALTH_DORMANT)
    val SOURCES = listOf("花市", "网购", "朋友赠送", "其他")
    val INITIAL_STATES = listOf("小苗", "成株", "种子")

    const val CARE_WATER = "water"
    const val CARE_FERTILIZE = "fertilize"

    val DEFAULT_PHOTO_STAGES = listOf("刚买", "花苞", "盛开", "病害", "修剪后", "换盆")
    val FERTILIZER_EFFECT_SUGGESTIONS = listOf("通用", "促花", "促叶", "促根", "缓释", "有机", "叶面肥", "调酸")
    val FERTILIZER_RATIO_SUGGESTIONS = listOf("1:500", "1:1000", "1:2000", "直接撒施")

    const val WATER_INTERVAL_DAYS = 7L
    const val FERTILIZE_INTERVAL_DAYS = 30L
}

@Immutable
data class Plant(
    val id: Long = 0L,
    val name: String,
    val species: String = "",
    val purchaseDate: String? = null,
    val healthStatus: String = GardenConstants.HEALTH_HEALTHY,
    val nextWaterDate: String? = null,
    val nextFertilizeDate: String? = null,
    val source: String = "",
    val initialState: String = "",
    val location: String = "",
    val notes: String = "",
    val coverPhotoId: Long? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Immutable
data class CareLog(
    val id: Long = 0L,
    val plantId: Long,
    val type: String,
    val date: String,
    val notes: String = "",
    val fertilizerTypes: List<String> = emptyList(),
    val createdAt: String = "",
) {
    val isWater: Boolean get() = type == GardenConstants.CARE_WATER
    val isFertilize: Boolean get() = type == GardenConstants.CARE_FERTILIZE
    val fertilizerSummary: String get() = fertilizerTypes.joinToString(" + ")
}

@Immutable
data class Photo(
    val id: Long = 0L,
    val plantId: Long,
    val filePath: String,
    val caption: String = "",
    val stage: String = "",
    val takenAt: String? = null,
    val createdAt: String = "",
)

@Immutable
data class Fertilizer(
    val id: Long = 0L,
    val name: String,
    val photoPath: String? = null,
    val tags: List<String> = emptyList(),
    val dilutionRatio: String = "",
    val notes: String = "",
    val createdAt: String = "",
)

@Immutable
data class GardenSettings(
    val photoStages: List<String> = GardenConstants.DEFAULT_PHOTO_STAGES,
)

@Immutable
data class GardenStats(
    val total: Int = 0,
    val healthy: Int = 0,
    val unhealthy: Int = 0,
    val companionDays: Long = 0L,
    val totalWater: Int = 0,
    val totalFertilize: Int = 0,
    val monthWater: Int = 0,
    val monthFertilize: Int = 0,
)

@Immutable
data class GardenSnapshot(
    val plants: List<Plant> = emptyList(),
    val careLogs: List<CareLog> = emptyList(),
    val photos: List<Photo> = emptyList(),
    val fertilizers: List<Fertilizer> = emptyList(),
    val settings: GardenSettings = GardenSettings(),
    val imageAspectRatios: Map<String, Float> = emptyMap(),
    val existingImages: Set<String> = emptySet(),
    val isLoaded: Boolean = true,
) {
    private val plantMap: Map<Long, Plant> by lazy { plants.associateBy { it.id } }

    private val photosByPlant: Map<Long, List<Photo>> by lazy {
        photos.groupBy { it.plantId }.mapValues { (_, list) ->
            list.sortedBy { DateUtils.parseLocalDate(it.takenAt)?.toEpochDay() ?: Long.MIN_VALUE }
        }
    }

    private val lastWaterByPlant: Map<Long, CareLog> by lazy {
        buildMap {
            for (log in careLogs) {
                if (!log.isWater) continue
                val prev = this[log.plantId]
                val logTime = DateUtils.parseEpochMillis(log.date) ?: Long.MIN_VALUE
                val prevTime = prev?.let { DateUtils.parseEpochMillis(it.date) } ?: Long.MIN_VALUE
                if (prev == null || logTime > prevTime) {
                    this[log.plantId] = log
                }
            }
        }
    }

    private val lastFertilizeByPlant: Map<Long, CareLog> by lazy {
        buildMap {
            for (log in careLogs) {
                if (!log.isFertilize) continue
                val prev = this[log.plantId]
                val logTime = DateUtils.parseEpochMillis(log.date) ?: Long.MIN_VALUE
                val prevTime = prev?.let { DateUtils.parseEpochMillis(it.date) } ?: Long.MIN_VALUE
                if (prev == null || logTime > prevTime) {
                    this[log.plantId] = log
                }
            }
        }
    }

    fun plantById(id: Long): Plant? = plantMap[id]

    fun plantName(id: Long): String = plantMap[id]?.name ?: "未知植物"

    fun photosFor(plantId: Long): List<Photo> = photosByPlant[plantId].orEmpty()

    fun coverPhotoFor(plantId: Long): Photo? {
        val plant = plantMap[plantId]
        val list = photosFor(plantId)
        if (plant?.coverPhotoId != null) {
            list.firstOrNull { it.id == plant.coverPhotoId }?.let { return it }
        }
        return list.lastOrNull()
    }

    fun hasImage(filePath: String?): Boolean =
        !filePath.isNullOrBlank() && (existingImages.isEmpty() || filePath in existingImages)

    fun aspectRatioFor(filePath: String?): Float =
        filePath?.let { imageAspectRatios[it] } ?: (4f / 3f)

    fun lastCareLog(plantId: Long, type: String): CareLog? = when (type) {
        GardenConstants.CARE_WATER -> lastWaterByPlant[plantId]
        GardenConstants.CARE_FERTILIZE -> lastFertilizeByPlant[plantId]
        else -> null
    }

    fun careLogsFor(plantId: Long): List<CareLog> =
        careLogs
            .filter { it.plantId == plantId }
            .sortedByDescending { DateUtils.parseEpochMillis(it.date) ?: Long.MIN_VALUE }

    fun recentCareLogs(limit: Int = 5): List<CareLog> =
        careLogs
            .sortedByDescending { DateUtils.parseEpochMillis(it.date) ?: Long.MIN_VALUE }
            .take(limit)

    fun knownSpecies(): List<String> =
        plants.mapNotNull { it.species.trim().takeIf(String::isNotEmpty) }.distinct()

    fun fertilizerUsageCounts(): Map<String, Int> {
        val counts = mutableMapOf<String, Int>()
        for (log in careLogs) {
            if (log.isFertilize) {
                for (fert in log.fertilizerTypes) {
                    if (fert.isNotBlank()) {
                        counts[fert] = (counts[fert] ?: 0) + 1
                    }
                }
            }
        }
        return counts
    }

    fun computeStats(today: LocalDate = LocalDate.now()): GardenStats {
        val total = plants.size
        val healthy = plants.count { it.healthStatus == GardenConstants.HEALTH_HEALTHY }
        val earliest = plants.mapNotNull { DateUtils.parseLocalDate(it.purchaseDate) }.minOrNull()
        val companionDays = earliest?.let { DateUtils.daysSince(it, today) } ?: 0L

        var totalWater = 0
        var totalFert = 0
        var monthWater = 0
        var monthFert = 0
        for (log in careLogs) {
            val date = DateUtils.parseLocalDate(log.date)
            val sameMonth = date != null && date.year == today.year && date.monthValue == today.monthValue
            when (log.type) {
                GardenConstants.CARE_WATER -> {
                    totalWater++
                    if (sameMonth) monthWater++
                }
                GardenConstants.CARE_FERTILIZE -> {
                    totalFert++
                    if (sameMonth) monthFert++
                }
            }
        }
        return GardenStats(
            total = total,
            healthy = healthy,
            unhealthy = total - healthy,
            companionDays = companionDays,
            totalWater = totalWater,
            totalFertilize = totalFert,
            monthWater = monthWater,
            monthFertilize = monthFert,
        )
    }

    fun dueWaterPlants(today: LocalDate = LocalDate.now()): List<Plant> =
        plants.filter { DateUtils.isDueOrOverdue(it.nextWaterDate, today) }

    fun dueFertilizePlants(today: LocalDate = LocalDate.now()): List<Plant> =
        plants.filter { DateUtils.isDueOrOverdue(it.nextFertilizeDate, today) }
}
