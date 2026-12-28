package com.flowermanager.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.flowermanager.domain.HealthStatusKey
import com.flowermanager.domain.Plant
import com.flowermanager.domain.healthStatusMeta
import com.flowermanager.ui.theme.GardenColors

/**
 * Badges are for exceptions: 默认仅在「缺水 / 虚弱 / 休眠」等异常状态时显示，健康常态保持画面克制。
 */
@Composable
fun HealthBadge(
    plant: Plant,
    modifier: Modifier = Modifier,
    overlay: Boolean = false,
    showWhenHealthy: Boolean = false,
) {
    val meta = plant.healthStatusMeta()
    if (!showWhenHealthy && meta.key == HealthStatusKey.HEALTHY) return

    val (bg, fg, dot) = when (meta.key) {
        HealthStatusKey.HEALTHY -> if (overlay) {
            Triple(GardenColors.Primary.copy(alpha = 0.88f), Color.White, Color(0xFFB7E4C7))
        } else {
            Triple(GardenColors.StatusHealthySoft, GardenColors.StatusHealthy, GardenColors.StatusHealthy)
        }
        HealthStatusKey.THIRSTY -> if (overlay) {
            Triple(GardenColors.Destructive.copy(alpha = 0.92f), Color.White, Color(0xFFFFCCCC))
        } else {
            Triple(GardenColors.StatusThirstySoft, GardenColors.StatusThirsty, GardenColors.StatusThirsty)
        }
        HealthStatusKey.WEAK -> if (overlay) {
            Triple(GardenColors.Fertilize.copy(alpha = 0.92f), Color.White, Color(0xFFFFE5CC))
        } else {
            Triple(GardenColors.StatusWeakSoft, GardenColors.StatusWeak, GardenColors.StatusWeak)
        }
        HealthStatusKey.DORMANT, HealthStatusKey.UNKNOWN -> if (overlay) {
            Triple(GardenColors.TextMuted.copy(alpha = 0.88f), Color.White, Color(0xFFE0E5E2))
        } else {
            Triple(GardenColors.StatusDormantSoft, GardenColors.StatusDormant, GardenColors.StatusDormant)
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = if (overlay) null else BorderStroke(0.5.dp, fg.copy(alpha = 0.2f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(dot),
            )
            Text(
                text = meta.text,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
            )
        }
    }
}
