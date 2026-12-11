package com.mused.multi.ui

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mused.multi.R

/** Avatar akun: foto profil pilihan pengguna bila ada, selain itu logo M. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AccountAvatar(
    account: MuseAccount?,
    label: String,
    size: Dp,
    ringColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    uriOverride: String? = null,
    // v1.9.175: avatar di chat tanpa border ring (permintaan Bos);
    // daftar/kartu/popup profil tetap memakai ring.
    showRing: Boolean = true,
    shape: Shape = CircleShape,
    shadowElevation: Dp = 0.dp
) {
    val context = LocalContext.current
    // v1.9.177: baca revision state supaya avatar recompose begitu
    // marker [foto-profil] diterapkan, dan ambil foto tersimpan
    // langsung di sini (uriOverride dari parent bisa basi karena
    // parent tidak recompose saat foto berubah di latar belakang).
    val photoRevision = com.mused.multi.ProfilePhotoStore.revision
    val storedUri = remember(photoRevision, label, account?.detectedName) {
        com.mused.multi.ProfilePhotoStore.get(context, label)
            ?: account?.detectedName?.let {
                com.mused.multi.ProfilePhotoStore.get(context, it)
            }
    }
    val bitmap = remember(account?.avatarUri, uriOverride, storedUri) {
        val uriString = storedUri ?: uriOverride ?: account?.avatarUri
            ?: return@remember null
        // v1.9.174: decode tersampel maks ~256px — foto profil ukuran
        // penuh di-decode di thread utama bisa bikin jank/OOM (app
        // terasa restart sendiri).
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(Uri.parse(uriString))?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(Uri.parse(uriString))?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull()
    }
    Box(
        modifier = modifier
            .size(size)
            .shadow(shadowElevation, shape, clip = false)
            .clip(shape)
            .then(if (showRing) Modifier.border(2.dp, ringColor, shape) else Modifier)
            .then(
                if (onClick != null || onLongClick != null) Modifier.combinedClickable(
                    onClick = { onClick?.invoke() },
                    onLongClick = { onLongClick?.invoke() }
                ) else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        val uriString = storedUri ?: uriOverride ?: account?.avatarUri
        if (uriString != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        runCatching {
                            val source = ImageDecoder.createSource(ctx.contentResolver, Uri.parse(uriString))
                            val drawable = ImageDecoder.decodeDrawable(source)
                            setImageDrawable(drawable)
                            (drawable as? AnimatedImageDrawable)?.start()
                        }.onFailure { bitmap?.let { setImageBitmap(it) } }
                    }
                },
                update = { view ->
                    runCatching {
                        val source = ImageDecoder.createSource(view.context.contentResolver, Uri.parse(uriString))
                        val drawable = ImageDecoder.decodeDrawable(source)
                        view.setImageDrawable(drawable)
                        (drawable as? AnimatedImageDrawable)?.start()
                    }.onFailure { bitmap?.let { view.setImageBitmap(it) } }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = label,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Image(
                painter = painterResource(R.drawable.ic_muse_logo),
                contentDescription = label,
                modifier = Modifier.fillMaxSize().padding(2.dp),
                contentScale = ContentScale.Fit
            )
        }
    }
}
