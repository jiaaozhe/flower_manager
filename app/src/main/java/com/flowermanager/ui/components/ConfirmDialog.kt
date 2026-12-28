package com.flowermanager.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.flowermanager.ui.theme.GardenColors

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "确认",
    cancelText: String = "取消",
    danger: Boolean = false,
    loading: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        containerColor = GardenColors.Surface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = GardenColors.TextPrimary,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = GardenColors.TextMuted,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !loading,
                colors = if (danger) {
                    ButtonDefaults.buttonColors(
                        containerColor = GardenColors.Destructive,
                        contentColor = GardenColors.OnDestructive,
                    )
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = GardenColors.Primary,
                        contentColor = GardenColors.OnPrimary,
                    )
                },
            ) {
                Text(if (loading) "处理中..." else confirmText)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !loading,
            ) {
                Text(cancelText)
            }
        },
    )
}
