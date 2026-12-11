package com.mused.multi.ui

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mused.multi.DivisionRoom
import com.mused.multi.TeamStore
import kotlinx.coroutines.delay

// v1.9.126: dialog Fitur tim (Musenatix) — ruangan divisi, polling,
// approval izin, stok konten, transfer/daftar skill, statistik 7 hari.
// Semua lokal di SharedPreferences lewat TeamStore.
// v1.9.140: perbaikan tumpang tindih — semua state kolom di-hoist ke
// atas (dulu remember tersebar sesudah daftar dinamis, slotnya geser
// tiap data Bridge berubah saat dialog terbuka), backdrop dialog
// solid + ukuran tetap, kolom input round, statistik jadi diagram.
@Composable
fun TeamFeaturesDialog(
    group: LocalGroup,
    messages: List<LocalGroupMessage>,
    memberNames: List<String> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var refresh by remember { mutableIntStateOf(0) }
    fun bump() { refresh++ }
    var openDivision by remember { mutableStateOf<DivisionRoom?>(null) }
    // Semua state kolom di sini, bukan di tengah isi scroll.
    var resendText by remember { mutableStateOf("") }
    var resending by remember { mutableStateOf(false) }
    var divisionName by remember { mutableStateOf("") }
    var pollQuestion by remember { mutableStateOf("") }
    var pollOptions by remember { mutableStateOf("") }
    var approvalText by remember { mutableStateOf("") }
    var contentTitle by remember { mutableStateOf("") }
    var skillName by remember { mutableStateOf("") }
    var skillContent by remember { mutableStateOf("") }
    var mySkillCount by remember { mutableStateOf("") }
    var myExpertise by remember { mutableStateOf("") }
    var broadcastText by remember { mutableStateOf("") }
    // refresh dibaca supaya daftar dimuat ulang setelah aksi
    val refreshTick = refresh
    // v1.9.142: statistik real time — dihitung di atas dari state
    // pesan grup yang hidup (bukan snapshot saat dialog dibuka dan
    // bukan remember di tengah isi scroll sesudah daftar dinamis,
    // slotnya bisa geser). Kunci ukuran + id pesan terakhir supaya
    // hanya hitung ulang saat pesan benar-benar berubah, bukan tiap
    // recompose dialog. Hanya anggota grup ini yang berdata (>0
    // pesan 7 hari) yang ditampilkan; nama duplikat beda kapital/
    // tanda baca digabung.
    val stats = remember(messages.size, messages.lastOrNull()?.id, memberNames) {
        fun norm(name: String) = name.lowercase().filter { it.isLetterOrDigit() }
        val memberByNorm = memberNames.associateBy { norm(it) }
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        val counts = linkedMapOf<String, Pair<String, Int>>()
        for (message in messages) {
            if (message.epochMs < cutoff || message.senderId == "system") continue
            val key = norm(message.senderLabel)
            if (key.isEmpty()) continue
            val canonical = memberByNorm[key]
            val isOwner = message.senderId == "user" || key == "musemulti" || key == "yagi"
            if (memberByNorm.isNotEmpty() && canonical == null && !isOwner) continue
            val label = canonical ?: message.senderLabel
            val prev = counts[key]
            counts[key] = label to ((prev?.second ?: 0) + 1)
        }
        counts.values.filter { it.second > 0 }.sortedByDescending { it.second }
    }
    // v1.9.151: statistik tampil 5 teratas, sisanya lewat "liat semua".
    var showAllStats by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MuseColors.SurfaceWhite,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.88f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { }
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // v1.9.152: judul diberi latar solid + jarak bawah
                    // supaya tidak bertumpuk dengan isi scroll di bawahnya.
                    Text(
                        "Fitur tim",
                        style = MaterialTheme.typography.titleMedium,
                        color = MuseColors.Ink,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MuseColors.SurfaceWhite)
                            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (refreshTick < 0) return@Column
                        TextButton(
                            enabled = !resending,
                            onClick = {
                                resending = true; resendText = "Mengirim ulang item tim..."
                                TeamStore.resendAll(context, group.name) { msg ->
                                    resendText = msg; resending = false; bump()
                                }
                            }
                        ) { Text("Kirim ulang item tim", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                        if (resendText.isNotBlank()) {
                            Text(resendText, color = MuseColors.TextSecondary, fontSize = 13.sp)
                        }

                        SectionTitle("Ruangan divisi")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TeamTextField(
                                value = divisionName, onValueChange = { divisionName = it },
                                label = "Nama divisi", singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                TeamStore.sendMarker(context, TeamStore.addDivision(context, divisionName, group.name))
                                divisionName = ""; bump()
                            }) { Text("Buat", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                        }
                        TeamStore.divisions(context, group.name).forEach { div ->
                            key(div.id) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "${div.name} • ${div.groupName}",
                                        color = MuseColors.TextPrimary, fontSize = 13.sp,
                                        modifier = Modifier.weight(1f)
                                            .clickable { openDivision = div }
                                            .padding(top = 8.dp, bottom = 8.dp)
                                    )
                                    TextButton(onClick = { openDivision = div }) {
                                        Text("Chat", color = MuseColors.Teal, fontSize = 12.sp)
                                    }
                                    TextButton(onClick = { TeamStore.sendMarker(context, TeamStore.deleteDivision(context, div.id, group.name)); bump() }) {
                                        Text("Hapus", color = MuseColors.Teal, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        SectionTitle("Polling")
                        TeamTextField(
                            value = pollQuestion, onValueChange = { pollQuestion = it },
                            label = "Pertanyaan polling", singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TeamTextField(
                                value = pollOptions, onValueChange = { pollOptions = it },
                                label = "Opsi, pisah koma", singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                TeamStore.sendMarker(context, TeamStore.addPoll(context, group.id, group.name, pollQuestion, pollOptions.split(",")))
                                pollQuestion = ""; pollOptions = ""; bump()
                            }) { Text("Buat", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                        }
                        TeamStore.polls(context, group.id, group.name).forEach { poll ->
                            key(poll.id) {
                                Text(poll.question, color = MuseColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                poll.options.forEachIndexed { index, option ->
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            "${option.text} — ${option.votes} suara",
                                            color = MuseColors.TextSecondary, fontSize = 13.sp,
                                            modifier = Modifier.weight(1f).padding(top = 8.dp)
                                        )
                                        TextButton(onClick = { TeamStore.sendMarker(context, TeamStore.votePoll(context, poll.id, index, group.name)); bump() }) {
                                            Text("Pilih", color = MuseColors.Teal, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }

                        SectionTitle("Approval izin")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TeamTextField(
                                value = approvalText, onValueChange = { approvalText = it },
                                label = "Minta izin untuk…", singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                TeamStore.sendMarker(context, TeamStore.addApproval(context, group.id, group.name, approvalText))
                                approvalText = ""; bump()
                            }) { Text("Minta", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                        }
                        TeamStore.approvals(context, group.id, group.name).forEach { item ->
                            key(item.id) {
                                val statusText = when (item.status) {
                                    "approved" -> "Disetujui"
                                    "rejected" -> "Ditolak"
                                    else -> "Menunggu"
                                }
                                Text("${item.text} • $statusText", color = MuseColors.TextPrimary, fontSize = 13.sp)
                                if (item.status == "pending") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            TeamStore.sendMarker(context, TeamStore.setApprovalStatus(context, item.id, "approved", group.name)); bump()
                                        }) { Text("Setuju", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                                        TextButton(onClick = {
                                            TeamStore.sendMarker(context, TeamStore.setApprovalStatus(context, item.id, "rejected", group.name)); bump()
                                        }) { Text("Tolak", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                                    }
                                }
                            }
                        }

                        SectionTitle("Stok konten")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TeamTextField(
                                value = contentTitle, onValueChange = { contentTitle = it },
                                label = "Judul konten", singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                TeamStore.sendMarker(context, TeamStore.addContent(context, group.name, contentTitle))
                                contentTitle = ""; bump()
                            }) { Text("Tambah", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                        }
                        TeamStore.contents(context, group.name).forEach { item ->
                            key(item.id) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "${item.title} • ${item.status}",
                                        color = MuseColors.TextPrimary, fontSize = 13.sp,
                                        modifier = Modifier.weight(1f).padding(top = 8.dp)
                                    )
                                    TextButton(onClick = { TeamStore.sendMarker(context, TeamStore.cycleContentStatus(context, item.id, group.name)); bump() }) {
                                        Text("Status", color = MuseColors.Teal, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        SectionTitle("Transfer & daftar skill")
                        TeamTextField(
                            value = skillName, onValueChange = { skillName = it },
                            label = "Nama skill", singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TeamTextField(
                            value = skillContent, onValueChange = { skillContent = it },
                            label = "Isi skill (SKILL.md)",
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(onClick = {
                            TeamStore.sendMarker(context, TeamStore.addSkill(context, group.name, skillName, skillContent))
                            skillName = ""; skillContent = ""; bump()
                        }) { Text("Kirim skill", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                        TeamStore.skills(context, group.name).forEach { skill ->
                            key(skill.id) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        skill.name, color = MuseColors.TextPrimary, fontSize = 13.sp,
                                        modifier = Modifier.weight(1f).padding(top = 8.dp)
                                    )
                                    TextButton(onClick = {
                                        clipboard.setText(AnnotatedString(skill.content))
                                        Toast.makeText(context, "Skill ${skill.name} disalin", Toast.LENGTH_SHORT).show()
                                    }) { Text("Unduh", color = MuseColors.Teal, fontSize = 12.sp) }
                                    TextButton(onClick = { TeamStore.sendMarker(context, TeamStore.deleteSkill(context, skill.id, group.name)); bump() }) {
                                        Text("Hapus", color = MuseColors.Teal, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        SectionTitle("Jumlah skill per anggota")
                        val localSkills = runCatching { TeamStore.skills(context, group.name) }.getOrDefault(emptyList())
                        Text("Total skill transfer lokal: ${localSkills.size}", color = MuseColors.TextPrimary, fontSize = 13.sp)
                        val skillCounts = runCatching { TeamStore.skillCounts(context) }.getOrDefault(emptyList())
                        if (skillCounts.isEmpty()) {
                            Text("Belum ada anggota melaporkan jumlah skill.", color = MuseColors.TextSecondary, fontSize = 13.sp)
                        } else {
                            skillCounts.forEach { sc ->
                                key(sc.name) {
                                    Text("${sc.name} — ${sc.count} skill" + " (basis: " + sc.basis.ifBlank { "tidak disebut" } + ")" + if (sc.expertise.isNotBlank()) " • ${sc.expertise}" else "", color = MuseColors.TextPrimary, fontSize = 13.sp)
                                }
                            }
                        }
                        TeamTextField(
                            value = myExpertise, onValueChange = { myExpertise = it },
                            label = "Paling ahli di bidang", singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TeamTextField(
                                value = mySkillCount, onValueChange = { mySkillCount = it.filter { c -> c.isDigit() } },
                                label = "Jumlah skill saya", singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                mySkillCount.toIntOrNull()?.let { n ->
                                    TeamStore.sendMarker(context, TeamStore.reportSkillCount(context, n, myExpertise))
                                    mySkillCount = ""; myExpertise = ""; bump()
                                }
                            }) { Text("Laporkan", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                        }

                        SectionTitle("Broadcast pengumuman")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TeamTextField(
                                value = broadcastText, onValueChange = { broadcastText = it },
                                label = "Tulis pengumuman…",
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                TeamStore.sendMarker(context, TeamStore.addBroadcast(context, group.name, broadcastText))
                                broadcastText = ""; bump()
                            }) { Text("Kirim", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                        }
                        TeamStore.broadcasts(context, group.name).forEach { bc ->
                            key(bc.id) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                                        Text(bc.sender, color = MuseColors.Teal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text(bc.text, color = MuseColors.TextPrimary, fontSize = 13.sp)
                                    }
                                    TextButton(onClick = { TeamStore.sendMarker(context, TeamStore.deleteBroadcast(context, bc.id, group.name)); bump() }) {
                                        Text("Hapus", color = MuseColors.Teal, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        SectionTitle("Statistik aktivitas tim (7 hari)")
                        // v1.9.140 diagram batang; v1.9.142 real time
                        // (stats dihitung di atas dari pesan hidup).
                        if (stats.isEmpty()) {
                            Text("Belum ada aktivitas 7 hari terakhir.", color = MuseColors.TextSecondary, fontSize = 13.sp)
                        } else {
                            val maxCount = stats.first().second.coerceAtLeast(1)
                            (if (showAllStats) stats else stats.take(5)).forEach { (name, count) ->
                                key(name) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            name,
                                            color = MuseColors.TextPrimary, fontSize = 12.sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.width(96.dp)
                                        )
                                        val barFraction by animateFloatAsState(
                                            targetValue = (count.toFloat() / maxCount).coerceIn(0.04f, 1f),
                                            label = "stat_bar"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(14.dp)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(MuseColors.SurfaceSand)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(barFraction)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .background(MuseColors.Teal)
                                            )
                                        }
                                        Text(
                                            "$count pesan",
                                            color = MuseColors.TextSecondary, fontSize = 12.sp,
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.width(72.dp)
                                        )
                                    }
                                }
                            }
                            if (stats.size > 5) {
                                TextButton(onClick = { showAllStats = !showAllStats }) {
                                    Text(
                                        if (showAllStats) "liat 5 teratas" else "liat semua",
                                        color = MuseColors.Teal, fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Tutup", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    openDivision?.let { div ->
        DivisionChatDialog(division = div, onDismiss = { openDivision = null })
    }
}

// v1.9.140: kolom input dialog Fitur tim — round 16dp, warna tema.
// v1.9.152: dikecilkan ringkas 40dp seperti kolom Pengaturan
// (label kecil di kiri, teks kecil), fungsi tetap.
@Composable
private fun TeamTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false
) {
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MuseColors.BorderStrong, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MuseColors.TextSecondary,
            maxLines = 1
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = MuseColors.TextPrimary),
            cursorBrush = SolidColor(MuseColors.Teal),
            modifier = Modifier.weight(1f)
        )
    }
}

// v1.9.130: chat terpisah per ruangan divisi; pesan lokal + sinkron
// Bridge marker [tim:divisi-chat], tidak masuk chat grup utama.
@Composable
private fun DivisionChatDialog(division: DivisionRoom, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf("") }
    // Muat ulang berkala supaya pesan sinkron Bridge yang masuk tampil.
    LaunchedEffect(division.id) {
        while (true) { delay(3000); refresh++ }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MuseColors.SurfaceWhite,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val refreshTick = refresh
                    if (refreshTick < 0) return@Column
                    Text(division.name, style = MaterialTheme.typography.titleMedium, color = MuseColors.Ink)
                    Text(
                        "Ruangan divisi • ${division.groupName}",
                        color = MuseColors.TextSecondary, fontSize = 12.sp
                    )
                    val chats = TeamStore.divisionChats(context, division.id)
                    Column(
                        modifier = Modifier
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (chats.isEmpty()) {
                            Text("Belum ada pesan di ruangan ini.", color = MuseColors.TextSecondary, fontSize = 13.sp)
                        } else {
                            chats.forEach { chat ->
                                Column {
                                    Text(chat.sender, color = MuseColors.Teal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(chat.text, color = MuseColors.TextPrimary, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TeamTextField(
                            value = draft, onValueChange = { draft = it },
                            label = "Tulis pesan divisi…", singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            TeamStore.sendMarker(context, TeamStore.addDivisionChat(context, division, draft))
                            draft = ""; refresh++
                        }) { Text("Kirim", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss) {
                            Text("Tutup", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = MuseColors.Ink,
        modifier = Modifier.padding(top = 12.dp)
    )
}
