package com.flowermanager.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 深林花园（Botanical Editorial）视觉色板令牌。
 * 保持与 Web 版一致的暖雾纸白背景、纯白卡片与正交领域语义色。
 */
object GardenColors {
    // 表面与文字（iOS / HyperOS 原生浅灰雾底 + 纯白分组卡片）
    val Background = Color(0xFFF3F4F0)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceMuted = Color(0xFFECEEE9)
    val SurfaceSecondary = Color(0xFFE6E9E2)
    val TextPrimary = Color(0xFF1A241E)
    val TextMuted = Color(0xFF637269)
    val Border = Color(0xFFE5E8E0)
    val InputBorder = Color(0xFFD5D9CE)

    // 品牌主色：深林绿
    val Primary = Color(0xFF2D5F3F)
    val PrimarySoft = Color(0xFFE8F1EB)
    val OnPrimary = Color(0xFFFCFDFA)

    // 正交领域语义色：浇水（清冽水青）
    val Water = Color(0xFF247881)
    val WaterSoft = Color(0xFFEBF6F7)
    val WaterBorder = Color(0xFFBDDEE2)

    // 正交领域语义色：施肥（陶土暖橙）
    val Fertilize = Color(0xFFC8804D)
    val FertilizeSoft = Color(0xFFFAF2EB)
    val FertilizeBorder = Color(0xFFEBCEB6)

    // 危险 / 缺水：砖红
    val Destructive = Color(0xFFB23A3A)
    val DestructiveSoft = Color(0xFFF9ECEC)
    val OnDestructive = Color(0xFFFFFFFF)

    // 健康状态语义色
    val StatusHealthy = Primary
    val StatusHealthySoft = PrimarySoft
    val StatusThirsty = Destructive
    val StatusThirstySoft = DestructiveSoft
    val StatusWeak = Fertilize
    val StatusWeakSoft = FertilizeSoft
    val StatusDormant = TextMuted
    val StatusDormantSoft = Color(0xFFECEFED)
}
