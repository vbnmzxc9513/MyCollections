package com.mycollections.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mycollections.app.data.model.SyncStatus
import com.mycollections.app.data.model.SyncUiState
import com.mycollections.app.ui.theme.SyncErrorRed
import com.mycollections.app.ui.theme.SyncSuccessGreen
import com.mycollections.app.ui.theme.SyncWarningAmber

@Composable
fun SyncStatusPill(
    syncState: SyncUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (label, tint, icon) = when (syncState.status) {
        SyncStatus.SIGNED_OUT -> Triple("未登入雲端", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Outlined.CloudOff)
        SyncStatus.SYNCING -> Triple("同步中", MaterialTheme.colorScheme.primary, Icons.Outlined.CloudSync)
        SyncStatus.SYNCED -> Triple("已同步", SyncSuccessGreen, Icons.Outlined.CloudDone)
        SyncStatus.PENDING_OFFLINE -> Triple("待同步", SyncWarningAmber, Icons.Outlined.CloudQueue)
        SyncStatus.ERROR -> Triple("同步異常", SyncErrorRed, Icons.Outlined.ErrorOutline)
        SyncStatus.IDLE -> Triple("已連線", MaterialTheme.colorScheme.primary, Icons.Outlined.CloudDone)
    }

    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = tint.copy(alpha = 0.12f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (syncState.status == SyncStatus.SYNCING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = tint
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint
            )
        }
    }
}
