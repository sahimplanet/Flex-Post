package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BlockedUserEntry
import com.example.data.model.ReportEntry
import com.example.ui.components.FlexAvatar
import com.example.ui.components.HairlineDivider
import com.example.ui.components.VersionFooter
import com.example.ui.theme.FlexThemeTokens

@Composable
fun BlockListScreen(
    blockedUsers: List<BlockedUserEntry>,
    onBack: () -> Unit,
    onUnblock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("block_list_back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
            Text("Blocked accounts", style = MaterialTheme.typography.titleLarge)
        }
        HairlineDivider()

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (blockedUsers.isEmpty()) {
                item(key = "empty_blocks") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Block,
                            contentDescription = null,
                            tint = FlexThemeTokens.colors.mutedText,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Your block list is empty", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Each user can be blocked once. Blocked accounts are hidden from your feed and replies.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FlexThemeTokens.colors.mutedText
                        )
                    }
                }
            } else {
                items(blockedUsers, key = { it.userId }) { entry ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlexAvatar(
                                avatarRes = null,
                                initials = entry.displayName.take(2),
                                colorIndex = entry.userId.hashCode(),
                                size = 40.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "@${entry.handle} · Blocked ${entry.blockedAtLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FlexThemeTokens.colors.mutedText
                                )
                            }
                            OutlinedButton(
                                onClick = { onUnblock(entry.userId) },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("unblock_${entry.userId}")
                            ) {
                                Text(stringResource(R.string.action_unblock_user))
                            }
                        }
                    }
                }
            }

            item(key = "block_list_footer") {
                VersionFooter()
            }
        }
    }
}

@Composable
fun ReportsHistoryScreen(
    reports: List<ReportEntry>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("reports_back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
            Text("My reports", style = MaterialTheme.typography.titleLarge)
        }
        HairlineDivider()

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (reports.isEmpty()) {
                item(key = "empty_reports") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            tint = FlexThemeTokens.colors.mutedText,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("No reports submitted", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Use the menu on any post to report spam, harassment, or unsafe content.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FlexThemeTokens.colors.mutedText
                        )
                    }
                }
            } else {
                items(reports, key = { it.id }) { report ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "@${report.targetHandle} · ${report.reason.label}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        report.status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = report.targetPreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = FlexThemeTokens.colors.mutedText,
                                maxLines = 2
                            )
                            if (report.details.isNotBlank()) {
                                Text(
                                    text = "Note: ${report.details}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text(
                                text = "Submitted ${report.createdAtLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FlexThemeTokens.colors.mutedText
                            )
                        }
                    }
                }
            }

            item(key = "reports_footer") {
                VersionFooter()
            }
        }
    }
}
