package com.mused.multi.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AddAccountSheet(
    suggestedLabel: String,
    groups: List<LocalGroup>,
    accounts: List<MuseAccount>,
    onDismiss: () -> Unit,
    onCreateAndOpen: (label: String, accentId: String) -> Unit,
    onCreateGroup: (name: String) -> Unit,
    onOpenGroup: (LocalGroup) -> Unit,
    onToggleGroupPin: (LocalGroup) -> Unit,
    onUpdateGroup: (LocalGroup, String, List<String>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var label by remember(suggestedLabel) { mutableStateOf(suggestedLabel) }
    var selectedAccent by remember { mutableStateOf(AccentPreset.TEAL) }
    var groupName by remember { mutableStateOf("") }
    val trimmedLabel = label.trim()
    val trimmedGroupName = groupName.trim()
    var menuGroup by remember { mutableStateOf<LocalGroup?>(null) }
    var editGroup by remember { mutableStateOf<LocalGroup?>(null) }
    var editGroupName by remember { mutableStateOf("") }
    var editMemberIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MuseColors.CanvasBg,
        contentColor = MuseColors.Ink,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Tambah Akun / Grup",
                    style = MaterialTheme.typography.titleLarge,
                    color = MuseColors.Ink
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Warna aksen",
                    style = MaterialTheme.typography.labelLarge,
                    color = MuseColors.Ink
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccentPreset.entries.forEach { preset ->
                        val isSelected = preset == selectedAccent
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(preset.color.copy(alpha = if (isSelected) 0.28f else 0.16f))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MuseColors.Ink else MuseColors.BorderSubtle,
                                    shape = CircleShape
                                )
                                .clickable(role = Role.RadioButton) {
                                    selectedAccent = preset
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${preset.ordinal + 1}",
                                color = MuseColors.Ink,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }


            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            OutlinedTextField(
                value = label,
                onValueChange = { if (it.length <= 32) label = it },
                singleLine = true,
                label = { Text("Nama muse") },
                placeholder = { Text("Contoh: Muse 1, Studio A", color = MuseColors.TextMuted) },
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MuseColors.Teal,
                    unfocusedBorderColor = MuseColors.BorderStrong,
                    focusedContainerColor = MuseColors.SurfaceWhite,
                    unfocusedContainerColor = MuseColors.SurfaceWhite,
                    focusedTextColor = MuseColors.Ink,
                    unfocusedTextColor = MuseColors.Ink,
                    focusedLabelColor = MuseColors.Teal,
                    unfocusedLabelColor = MuseColors.TextSecondary,
                    cursorColor = MuseColors.Teal
                ),
                modifier = Modifier.weight(1f).height(52.dp)
            )
            Button(
                onClick = { onCreateAndOpen(trimmedLabel, selectedAccent.id) },
                enabled = trimmedLabel.isNotEmpty(),
                shape = CircleShape,
                border = BorderStroke(2.dp, MuseColors.Ink),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MuseColors.Yellow,
                    contentColor = MuseColors.Ink,
                    disabledContainerColor = MuseColors.SurfaceSand,
                    disabledContentColor = MuseColors.TextMuted
                )
            ) { Text("Buat") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { if (it.length <= 40) groupName = it },
                    singleLine = true,
                    label = { Text("Nama Grup") },
                    placeholder = { Text("Contoh: Kerja", color = MuseColors.TextMuted) },
                    shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MuseColors.Teal,
                        unfocusedBorderColor = MuseColors.BorderStrong,
                        focusedContainerColor = MuseColors.SurfaceWhite,
                        unfocusedContainerColor = MuseColors.SurfaceWhite,
                        focusedTextColor = MuseColors.Ink,
                        unfocusedTextColor = MuseColors.Ink,
                        focusedLabelColor = MuseColors.Teal,
                        unfocusedLabelColor = MuseColors.TextSecondary,
                        cursorColor = MuseColors.Teal
                    ),
                    modifier = Modifier.weight(1f).height(52.dp)
                )
                Button(
                    onClick = { onCreateGroup(trimmedGroupName) },
                    enabled = trimmedGroupName.isNotEmpty(),
                    shape = CircleShape,
                    border = BorderStroke(2.dp, MuseColors.Ink),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MuseColors.Yellow,
                        contentColor = MuseColors.Ink,
                        disabledContainerColor = MuseColors.SurfaceSand,
                        disabledContentColor = MuseColors.TextMuted
                    )
                ) { Text("Buat") }
            }

            if (groups.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groups.forEach { group ->
                        Box {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MuseColors.SurfaceWhite,
                                border = BorderStroke(1.dp, MuseColors.Teal),
                                modifier = Modifier.combinedClickable(
                                    onClick = { onOpenGroup(group) },
                                    onLongClick = { menuGroup = group }
                                )
                            ) {
                                Text(
                                    text = "Buka grup ${group.name}",
                                    color = MuseColors.Ink,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = menuGroup?.id == group.id,
                                onDismissRequest = { menuGroup = null },
                                containerColor = MuseColors.CanvasBg
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (group.pinned) "Lepas pin" else "Pin") },
                                    onClick = {
                                        menuGroup = null
                                        onToggleGroupPin(group)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Edit") },
                                    onClick = {
                                        menuGroup = null
                                        editGroup = group
                                        editGroupName = group.name
                                        editMemberIds = group.memberIds.toSet()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        editGroup?.let { group ->
            AlertDialog(
                onDismissRequest = { editGroup = null },
                title = { Text("Edit grup") },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = editGroupName,
                            onValueChange = { if (it.length <= 40) editGroupName = it },
                            singleLine = true,
                            label = { Text("Nama Grup") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Anggota (${editMemberIds.size} dipilih)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MuseColors.Ink
                        )
                        accounts.forEach { account ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        editMemberIds = if (account.id in editMemberIds) {
                                            editMemberIds - account.id
                                        } else {
                                            editMemberIds + account.id
                                        }
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = account.id in editMemberIds,
                                    onCheckedChange = { checked ->
                                        editMemberIds = if (checked) {
                                            editMemberIds + account.id
                                        } else {
                                            editMemberIds - account.id
                                        }
                                    }
                                )
                                Text(
                                    text = account.label,
                                    color = MuseColors.Ink,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (editGroupName.isNotBlank() && editMemberIds.isNotEmpty()) {
                                onUpdateGroup(
                                    group,
                                    editGroupName.trim(),
                                    accounts.map { it.id }.filter { it in editMemberIds }
                                )
                            }
                            editGroup = null
                        }
                    ) { Text("Simpan") }
                },
                dismissButton = {
                    TextButton(onClick = { editGroup = null }) { Text("Batal") }
                }
            )
        }
    }
}
