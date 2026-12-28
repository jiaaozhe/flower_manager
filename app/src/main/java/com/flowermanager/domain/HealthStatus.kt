package com.flowermanager.domain

import java.time.LocalDate

enum class HealthStatusKey {
    HEALTHY,
    THIRSTY,
    WEAK,
    DORMANT,
    UNKNOWN,
}

data class HealthStatusMeta(
    val key: HealthStatusKey,
    val text: String,
)

/**
 * 全站唯一的健康状态语义判定逻辑。
 * 「缺水」是合成状态：原状态为「健康」且浇水提醒已超期时判定为 THIRSTY。
 */
fun getHealthStatusMeta(
    healthStatus: String?,
    nextWaterDate: String?,
    today: LocalDate = LocalDate.now(),
): HealthStatusMeta {
    val status = healthStatus?.trim().orEmpty()
    if (status.isEmpty()) return HealthStatusMeta(HealthStatusKey.UNKNOWN, "未知")
    return when (status) {
        GardenConstants.HEALTH_HEALTHY -> {
            if (DateUtils.isOverdueDate(nextWaterDate, today)) {
                HealthStatusMeta(HealthStatusKey.THIRSTY, "缺水")
            } else {
                HealthStatusMeta(HealthStatusKey.HEALTHY, GardenConstants.HEALTH_HEALTHY)
            }
        }
        GardenConstants.HEALTH_WEAK -> HealthStatusMeta(HealthStatusKey.WEAK, GardenConstants.HEALTH_WEAK)
        GardenConstants.HEALTH_DORMANT -> HealthStatusMeta(HealthStatusKey.DORMANT, GardenConstants.HEALTH_DORMANT)
        else -> HealthStatusMeta(HealthStatusKey.UNKNOWN, status)
    }
}

fun Plant.healthStatusMeta(today: LocalDate = LocalDate.now()): HealthStatusMeta =
    getHealthStatusMeta(healthStatus, nextWaterDate, today)
