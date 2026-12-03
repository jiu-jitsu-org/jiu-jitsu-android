package kr.bjj_oss.web

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

internal fun encodeWebPhoto(context: Context, uri: Uri): String? = runCatching {
    val resolver = context.contentResolver
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    val longest = maxOf(options.outWidth, options.outHeight)
    require(longest > 0)
    options.inJustDecodeBounds = false
    while (longest / options.inSampleSize.coerceAtLeast(1) > 4800) {
        options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
    }
    val source = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
    try {
        val scale = minOf(1.0, 2400.0 / maxOf(source.width, source.height))
        val image = Bitmap.createScaledBitmap(source, (source.width * scale).roundToInt().coerceAtLeast(1),
            (source.height * scale).roundToInt().coerceAtLeast(1), true)
        try {
            val output = ByteArrayOutputStream()
            check(image.compress(Bitmap.CompressFormat.JPEG, 90, output))
            Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (image !== source) image.recycle()
        }
    } finally {
        source.recycle()
    }
}.getOrNull()
