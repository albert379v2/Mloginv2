package com.albert379v2.mlogin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.albert379v2.mlogin.R
import com.albert379v2.mlogin.browser.ProxyBlockEvent
import com.albert379v2.mlogin.browser.ProxyBlockLog
import com.albert379v2.mlogin.ui.theme.AmberProxy
import com.albert379v2.mlogin.ui.theme.CyberTeal
import com.albert379v2.mlogin.ui.theme.ElevatedContainer
import com.albert379v2.mlogin.ui.theme.HairlineBorder
import com.albert379v2.mlogin.ui.theme.HighestContainer
import com.albert379v2.mlogin.ui.theme.ObsidianBg
import com.albert379v2.mlogin.ui.theme.SlateTextMuted
import com.albert379v2.mlogin.ui.theme.SlateTextPrimary
import com.albert379v2.mlogin.ui.theme.SlateTextSecondary

@Composable
fun ProxyBlockLogDialog(
    events: List<ProxyBlockEvent>,
    onCopyAll: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var copiedFeedback by remember(events.size) { mutableStateOf(false) }
    var onlyRealBlocks by remember { mutableStateOf(false) }
    val realBlockCount = remember(events) { events.count { !it.suppressed } }
    val displayedEvents = remember(events, onlyRealBlocks) {
        if (onlyRealBlocks) events.filter { !it.suppressed } else events
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("proxy_block_log_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = ElevatedContainer,
            border = BorderStroke(1.dp, HairlineBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = null,
                        tint = AmberProxy,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.proxy_block_log_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = stringResource(R.string.proxy_block_log_subtitle, events.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("proxy_block_log_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.history_close),
                            tint = SlateTextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !onlyRealBlocks,
                        onClick = { onlyRealBlocks = false },
                        label = {
                            Text(
                                text = stringResource(R.string.proxy_block_log_filter_all, events.size),
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberTeal.copy(alpha = 0.2f),
                            selectedLabelColor = CyberTeal,
                            labelColor = SlateTextSecondary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("proxy_block_log_filter_all")
                    )
                    FilterChip(
                        selected = onlyRealBlocks,
                        onClick = { onlyRealBlocks = true },
                        label = {
                            Text(
                                text = stringResource(R.string.proxy_block_log_filter_blocks, realBlockCount),
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AmberProxy.copy(alpha = 0.2f),
                            selectedLabelColor = AmberProxy,
                            labelColor = SlateTextSecondary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("proxy_block_log_filter_blocks")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (displayedEvents.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(ObsidianBg, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(
                                if (onlyRealBlocks && events.isNotEmpty()) {
                                    R.string.proxy_block_log_empty_filtered
                                } else {
                                    R.string.proxy_block_log_empty
                                }
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateTextMuted
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .background(ObsidianBg, RoundedCornerShape(12.dp))
                            .testTag("proxy_block_log_list"),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(displayedEvents, key = { it.id }) { event ->
                            ProxyBlockEventCard(event = event)
                        }
                    }
                }

                if (copiedFeedback) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.proxy_block_log_copied),
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberTeal
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            copiedFeedback = false
                            onClear()
                        },
                        enabled = events.isNotEmpty(),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("proxy_block_log_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = SlateTextSecondary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.proxy_block_log_clear),
                            color = SlateTextPrimary,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = {
                            onCopyAll(ProxyBlockLog.formatForClipboard(displayedEvents))
                            copiedFeedback = true
                        },
                        enabled = displayedEvents.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberTeal,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("proxy_block_log_copy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.proxy_block_log_copy),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProxyBlockEventCard(event: ProxyBlockEvent) {
    val badgeColor = if (event.suppressed) SlateTextMuted else AmberProxy
    val badgeLabel = if (event.suppressed) "FONDO" else "BLOQUEO"

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = HighestContainer,
        border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = ProxyBlockLog.formatTimestamp(event.timestampMs),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = SlateTextSecondary
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badgeLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (event.source.isNotEmpty()) {
                    Text(
                        text = event.source,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = CyberTeal,
                        maxLines = 1
                    )
                }
            }

            if (event.detail.isNotEmpty()) {
                Text(
                    text = event.detail,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = SlateTextPrimary
                )
            }

            if (event.message.isNotEmpty()) {
                Text(
                    text = event.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary,
                    maxLines = 2
                )
            }
        }
    }
}
