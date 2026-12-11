package com.mused.multi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mused.multi.R

@Composable
fun SessionsPage(
    accounts: List<MuseAccount>,
    telemetry: HomeTelemetry,
    warmAccountIds: Set<String>,
    cookieAccountIds: Set<String>,
    onRefreshTelemetry: () -> Unit,
    onOpenAccount: (MuseAccount) -> Unit,
    onCloseWarmTab: (MuseAccount) -> Unit,
    onCloseAllWarmTabs: () -> Unit,
    onResetSession: (MuseAccount) -> Unit,
    // Mused v0.1.1: grafik 7 hari simulasi Aktivitas.
    dailyActivity: List<DailyActivityPoint> = emptyList(),
    modifier: Modifier = Modifier
) {
    val warmAccounts = remember(accounts, warmAccountIds) {
        accounts.filter { it.id in warmAccountIds }
    }
    val cookieAccounts = remember(accounts, cookieAccountIds) {
        accounts.filter { it.id in cookieAccountIds }
    }

    val topAccounts = remember(accounts) {
        accounts.sortedByDescending { it.openCount }.take(5)
    }
    val topMax = (topAccounts.firstOrNull()?.openCount ?: 1).coerceAtLeast(1)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 112.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "sessions_header", contentType = "header") {
            // Mused v0.1.1: header editorial simulasi Nocturne.
            NocturneHeader(
                kicker = "STATISTIK AKTIVITAS",
                titleFirst = "Aktivitas ",
                titleGold = "Akun",
                rightText = "${accounts.size}"
            )
        }

        item(key = "top5_head", contentType = "section_header") {
            NocturneSectionHeader(title = "Top 5 akun")
        }
        if (topAccounts.isEmpty()) {
            item(key = "top5_empty", contentType = "empty") {
                Text(
                    text = "Belum ada aktivitas akun.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuseColors.TextSecondary
                )
            }
        } else {
            items(
                items = topAccounts,
                key = { "top_${it.id}" },
                contentType = { "rank_row" }
            ) { account ->
                val rank = topAccounts.indexOf(account) + 1
                NocturneRankRow(
                    rank = rank,
                    name = account.label,
                    sub = "${formatCompactDuration(account.totalSessionSeconds)} • ${account.lastOpenedText}",
                    percent = account.openCount.toFloat() / topMax,
                    valueText = "${account.openCount}×",
                    hot = (account.usageQuota?.weeklyUsedPercent ?: 0) >= 90
                )
            }
        }

        if (dailyActivity.isNotEmpty()) {
            item(key = "week_head", contentType = "section_header") {
                NocturneSectionHeader(title = "7 hari terakhir")
            }
            item(key = "week_chart", contentType = "chart") {
                NocturneWeekChart(points = dailyActivity)
            }
        }

        item(key = "quota_head", contentType = "section_header") {
            NocturneSectionHeader(title = "Kuota & sesi")
        }

        item(key = "ram_summary", contentType = "summary") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tab Aktif di RAM",
                        style = MaterialTheme.typography.titleSmall,
                        color = MuseColors.TextPrimary
                    )
                    if (warmAccounts.isNotEmpty()) {
                        Surface(
                            onClick = onCloseAllWarmTabs,
                            shape = RoundedCornerShape(999.dp),
                            color = MuseColors.Pill
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CleaningServices,
                                    contentDescription = null,
                                    tint = MuseColors.OnPill,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Bebaskan",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MuseColors.OnPill
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "${warmAccounts.size} WebView terbuka • Heap ${telemetry.appHeapUsedMb}/${telemetry.appHeapMaxMb} MB — menutup tab RAM melepaskan memori WebView tanpa menghapus cookie login akun.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuseColors.TextSecondary
                )
            }
        }

        if (warmAccounts.isEmpty()) {
            item(key = "no_warm", contentType = "empty") {
                Text(
                    text = "Belum ada tab WebView yang sedang aktif di RAM.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuseColors.TextSecondary
                )
            }
        } else {
            items(
                items = warmAccounts,
                key = { "warm_${it.id}" },
                contentType = { "warm_row" }
            ) { account ->
                // Mused v0.1.1: baris tanpa kartu gaya simulasi.
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AccountAvatar(
                            account = account,
                            label = account.label,
                            size = 38.dp,
                            ringColor = account.accentColor,
                            shape = RoundedCornerShape(12.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = account.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MuseColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Warm di RAM • ${formatCompactDuration(account.totalSessionSeconds)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MuseColors.TealInk,
                                maxLines = 1
                            )
                        }
                        Surface(
                            onClick = { onOpenAccount(account) },
                            shape = CircleShape,
                            color = MuseColors.Pill
                        ) {
                            Box(
                                modifier = Modifier.size(38.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Buka ${account.label}",
                                    tint = MuseColors.OnPill,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = { onCloseWarmTab(account) },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, MuseColors.Teal.copy(alpha = 0.16f))
                        ) {
                            Box(
                                modifier = Modifier.size(38.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Tutup tab RAM ${account.label}",
                                    tint = MuseColors.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.06f))
                    )
                }
            }
        }

        item(key = "cookie_section_header", contentType = "section_header") {
            NocturneSectionHeader(
                title = "Cookie Login Tersimpan",
                actionLabel = "${cookieAccounts.size}/${accounts.size} profil",
                onAction = {}
            )
        }

        if (cookieAccounts.isEmpty()) {
            item(key = "no_cookies", contentType = "empty") {
                Text(
                    text = "Belum ada profil yang menyimpan cookie login muse.ai.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuseColors.TextSecondary
                )
            }
        } else {
            items(
                items = cookieAccounts,
                key = { "cookie_${it.id}" },
                contentType = { "cookie_row" }
            ) { account ->
                // Mused v0.1.1: baris tanpa kartu gaya simulasi.
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MuseColors.Teal.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MuseColors.Teal,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = account.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MuseColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${account.openCount}x dibuka • ${account.lastOpenedText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MuseColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            onClick = { onResetSession(account) },
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, MuseColors.Teal.copy(alpha = 0.16f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = MuseColors.Teal,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Reset",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MuseColors.Teal
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.06f))
                    )
                }
            }
        }

        item(key = "isolation_badge", contentType = "footer_info") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (telemetry.multiProfileSupported) {
                        "ProfileStore Multi-Profile Aktif"
                    } else {
                        "Mode WebView Fallback"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MuseColors.Teal
                )
                Text(
                    text = "Engine WebView v${telemetry.webViewVersion} • Total data profil ${formatBytes(telemetry.profileStorageBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuseColors.TextSecondary
                )
            }
        }
    }
}
