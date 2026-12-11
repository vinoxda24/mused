package com.mused.multi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/**
 * Layar daftar perizinan saat aplikasi baru diinstal (v1.9.82): tampil
 * hanya sekali (flag "permissions_onboarded" di muse_multi_settings).
 * Tiap baris menjelaskan kenapa izin itu perlu; [Lanjut] menutup layar
 * tanpa memaksa semua izin diberikan — izin yang belum diberikan bisa
 * diminta lagi nanti (saat fiturnya dipakai, atau dari dialog Pengaturan).
 */
@Composable
fun PermissionsOnboardingDialog(
    notificationGranted: Boolean,
    onRequestNotifications: () -> Unit,
    batteryExempt: Boolean,
    onRequestBattery: () -> Unit,
    cameraGranted: Boolean,
    onRequestCamera: () -> Unit,
    mediaGranted: Boolean,
    onRequestMedia: () -> Unit,
    onContinue: () -> Unit
) {
    Dialog(onDismissRequest = onContinue) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MuseColors.SurfaceWhite,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Izin yang dibutuhkan",
                    style = MaterialTheme.typography.titleMedium,
                    color = MuseColors.Ink
                )
                Text(
                    text = "Supaya semua fitur Mused jalan dengan baik, aplikasi butuh izin berikut. Boleh dilewati — izin yang belum diberikan bisa diminta lagi nanti.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuseColors.TextSecondary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )
                PermissionRow(
                    title = "Notifikasi",
                    reason = "Tiap giliran rotasi masuk sebagai notifikasi, lengkap dengan tombol Berhenti.",
                    granted = notificationGranted,
                    onRequest = onRequestNotifications
                )
                PermissionRow(
                    title = "Abaikan optimasi baterai",
                    reason = "Biar rotasi tetap jalan setelah aplikasi di-swipe dari recents.",
                    granted = batteryExempt,
                    onRequest = onRequestBattery
                )
                PermissionRow(
                    title = "Kamera",
                    reason = "Buat ambil foto langsung untuk dilampirkan ke grup.",
                    granted = cameraGranted,
                    onRequest = onRequestCamera
                )
                PermissionRow(
                    title = "Membaca isi HP",
                    reason = "Foto, video, audio, dan file di HP bisa dilampirkan ke grup dalam berbagai format.",
                    granted = mediaGranted,
                    onRequest = onRequestMedia
                )
                PermissionInfoRow(
                    title = "Foto & file",
                    reason = "Dipilih lewat pemilih sistem, tidak butuh izin."
                )
                PermissionInfoRow(
                    title = "Internet + layanan latar",
                    reason = "Internet buat buka muse.ai; layanan latar buat rotasi jalan saat aplikasi diminimize."
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onContinue) {
                        Text("Lanjut", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    reason: String,
    granted: Boolean,
    onRequest: () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MuseColors.Ink
        )
        Text(
            text = reason,
            style = MaterialTheme.typography.bodyMedium,
            color = MuseColors.TextSecondary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (granted) "Sudah diizinkan" else "Belum diizinkan",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = if (granted) MuseColors.Teal else MuseColors.TextSecondary
            )
            if (!granted) {
                TextButton(onClick = onRequest) {
                    Text("Izinkan", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PermissionInfoRow(title: String, reason: String) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MuseColors.Ink
        )
        Text(
            text = reason,
            style = MaterialTheme.typography.bodyMedium,
            color = MuseColors.TextSecondary
        )
    }
}
