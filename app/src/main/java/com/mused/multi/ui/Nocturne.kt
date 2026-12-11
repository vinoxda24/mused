package com.mused.multi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

// Mused v0.1.1: komponen bersama gaya simulasi Nocturne — header
// editorial (kicker emas + judul 33sp + lingkaran kanan + garis emas),
// search pill, chip filter, section header, detail sheet akun,
// switch 50x30, baris peringkat, dan grafik 7 hari.

/** Sapaan sesuai jam, gaya simulasi: "SELAMAT PAGI, BOS". */
fun nocturneGreetingKicker(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val word = when {
        h < 4 -> "DINI HARI"
        h < 11 -> "PAGI"
        h < 15 -> "SIANG"
        h < 19 -> "SORE"
        else -> "MALAM"
    }
    return "SELAMAT $word, BOS"
}

/** Header bersama semua layar simulasi. */
@Composable
fun NocturneHeader(
    kicker: String,
    titleFirst: String,
    titleGold: String,
    titleRest: String = "",
    rightText: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = kicker,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp
                    ),
                    color = MuseColors.Teal
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = buildAnnotatedString {
                        append(titleFirst)
                        withStyle(
                            SpanStyle(
                                color = MuseColors.Teal,
                                fontStyle = FontStyle.Italic
                            )
                        ) { append(titleGold) }
                        if (titleRest.isNotEmpty()) append(titleRest)
                    },
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 33.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 37.sp
                    ),
                    color = MuseColors.TextPrimary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .border(1.dp, MuseColors.Teal.copy(alpha = 0.6f), CircleShape)
                    .background(MuseColors.Teal.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = rightText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MuseColors.Teal
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            MuseColors.Teal.copy(alpha = 0.55f),
                            Color.Transparent
                        )
                    )
                )
        )
        Spacer(modifier = Modifier.height(18.dp))
    }
}

/** Search pill simulasi: radius 999, ikon ⌕ + input. */
@Composable
fun NocturneSearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.03f),
        border = BorderStroke(1.dp, MuseColors.Teal.copy(alpha = 0.16f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = "⌕", fontSize = 17.sp, color = MuseColors.TextMuted)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    color = MuseColors.TextPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = MuseColors.TextMuted
                            )
                        }
                        inner()
                    }
                }
            )
        }
    }
}

/** Chip filter pill simulasi. */
@Composable
fun NocturneFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) MuseColors.Pill else Color.Transparent,
        border = BorderStroke(
            1.dp,
            if (selected) MuseColors.Pill else MuseColors.Teal.copy(alpha = 0.16f)
        ),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (selected) MuseColors.OnPill else MuseColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

/** Judul seksi 21sp + tombol emas kanan, gaya simulasi. */
@Composable
fun NocturneSectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp),
            color = MuseColors.TextPrimary
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MuseColors.Teal,
                modifier = Modifier.clickable(onClick = onAction)
            )
        }
    }
}

/** Detail sheet akun simulasi: grab handle, judul 29sp, grid stat 2x2,
 *  aksi Tutup + Buka Akun / Login Ulang. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NocturneAccountSheet(
    account: MuseAccount,
    onDismiss: () -> Unit,
    onOpenAccount: (MuseAccount) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val weekly = account.usageQuota?.weeklyUsedPercent
    val additional = account.usageQuota?.additionalUsedPercent
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF17141F),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 30.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp, 4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.2f))
                    .align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = account.label,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 29.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MuseColors.TextPrimary
            )
            Text(
                text = "muse.ai · ${if (account.sessionExpired) "Sesi berakhir — perlu login ulang" else "Sesi aktif"} · sync ${account.usageQuota?.syncedAtText?.ifBlank { null } ?: account.lastOpenedText}",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = MuseColors.TextSecondary,
                modifier = Modifier.padding(top = 2.dp, bottom = 18.dp)
            )
            val stats = listOf(
                "KUOTA WEEKLY" to (weekly?.let { "$it%" } ?: "—"),
                "ADDITIONAL" to (additional?.let { "$it%" } ?: "—"),
                "DIBUKA (7 HARI)" to "${account.openCount}×",
                "STATUS SESI" to if (account.sessionExpired) "Berakhir" else "Aktif"
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                stats.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { (label, value) ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, MuseColors.Teal.copy(alpha = 0.16f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(13.dp)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 10.sp,
                                            letterSpacing = 1.6.sp
                                        ),
                                        color = MuseColors.TextMuted
                                    )
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 26.sp),
                                        color = MuseColors.TextPrimary,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                        if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, MuseColors.Teal.copy(alpha = 0.16f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tutup",
                            style = MaterialTheme.typography.labelLarge,
                            color = MuseColors.TextPrimary
                        )
                    }
                }
                Surface(
                    onClick = { onDismiss(); onOpenAccount(account) },
                    shape = RoundedCornerShape(999.dp),
                    color = MuseColors.Pill,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (account.sessionExpired) "Login Ulang" else "Buka Akun",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = MuseColors.OnPill
                        )
                    }
                }
            }
        }
    }
}

/** Switch 50x30 gaya simulasi: track emas saat ON, knob geser. */
@Composable
fun NocturneSwitch(
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(50.dp, 30.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (checked) MuseColors.Pill else Color.White.copy(alpha = 0.12f)
            )
            .clickable(onClick = onToggle),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(if (checked) Color(0xFF1A150D) else Color(0xFFCFC9DD))
        )
    }
}

/** Baris peringkat Aktivitas: rank emas, nama + sub, bar, nilai kanan. */
@Composable
fun NocturneRankRow(
    rank: Int,
    name: String,
    sub: String,
    percent: Float,
    valueText: String,
    hot: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "$rank",
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 24.sp),
            color = MuseColors.Teal,
            modifier = Modifier.width(26.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                color = MuseColors.TextPrimary
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = MuseColors.TextSecondary
            )
            Spacer(modifier = Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.09f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(percent.coerceIn(0.03f, 1f))
                        .height(3.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            if (hot) Brush.horizontalGradient(
                                listOf(Color(0xFFE87A6A), Color(0xFFE8B45A))
                            ) else Brush.horizontalGradient(
                                listOf(MuseColors.Pill, MuseColors.TealInk)
                            )
                        )
                )
            }
        }
        Text(
            text = valueText,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 22.sp),
            color = MuseColors.TealInk
        )
    }
}

/** Grafik 7 hari gaya simulasi: bar emas + label hari. */
@Composable
fun NocturneWeekChart(
    points: List<DailyActivityPoint>,
    modifier: Modifier = Modifier
) {
    val max = (points.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            points.forEach { point ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((point.count.toFloat() / max * 96.dp.value).coerceAtLeast(4f).dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        MuseColors.TealInk,
                                        MuseColors.Teal.copy(alpha = 0.25f)
                                    )
                                )
                            )
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = point.dayLabel.uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 10.sp,
                            letterSpacing = 1.sp
                        ),
                        color = MuseColors.TextMuted
                    )
                }
            }
        }
    }
}
