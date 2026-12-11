package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.model.ActivityActionType
import com.example.model.SwitchActivity
import com.example.model.UiState
import com.example.model.WebhookStatus
import com.example.ui.components.activityIcon
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ActivityScreen(
    activityState: UiState<List<SwitchActivity>>,
    isBusy: Boolean,
    onClearActivity: (List<SwitchActivity>) -> Unit,
    modifier: Modifier = Modifier
) {
    when (activityState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            ErrorBanner(message = activityState.message, modifier = modifier)
        }

        is UiState.Success -> {
            val items = activityState.data
            if (items.isEmpty()) {
                Box(
                    modifier = modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "No switch activity yet",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Every device toggle, dimmer adjustment, and scene trigger will be logged here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Switch Activity",
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Text(
                                    text = "Recent state & webhook events",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = { onClearActivity(items) },
                                enabled = !isBusy
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    items(items, key = { it.id }) { event ->
                        ActivityRowCard(event = event)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityRowCard(event: SwitchActivity) {
    val actionType = event.resolvedActionType
    val badgeBg = when (actionType) {
        ActivityActionType.SWITCH_ON, ActivityActionType.SCENE -> MaterialTheme.colorScheme.primaryContainer
        ActivityActionType.SWITCH_OFF -> MaterialTheme.colorScheme.surfaceContainerHigh
        ActivityActionType.LEVEL, ActivityActionType.MASTER -> MaterialTheme.colorScheme.secondaryContainer
    }
    val badgeTint = when (actionType) {
        ActivityActionType.SWITCH_ON, ActivityActionType.SCENE -> MaterialTheme.colorScheme.primary
        ActivityActionType.SWITCH_OFF -> MaterialTheme.colorScheme.onSurfaceVariant
        ActivityActionType.LEVEL, ActivityActionType.MASTER -> MaterialTheme.colorScheme.secondary
    }

    val timeText = formatTimestamp(event.createdAt)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = activityIcon(actionType),
                    contentDescription = null,
                    tint = badgeTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleSmall
                )
                if (event.subtitle.isNotBlank()) {
                    Text(
                        text = event.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (event.resolvedWebhookStatus != WebhookStatus.NONE) {
                    val isOk = event.resolvedWebhookStatus == WebhookStatus.SUCCESS
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (isOk) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.errorContainer
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isOk) "HTTP OK" else "HTTP ERR",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOk) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}

private fun formatTimestamp(ts: Timestamp?): String {
    val date = (ts ?: Timestamp.now()).toDate()
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
}
