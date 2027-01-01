package com.ytmusic.rust.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import coil.Coil
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class CoverColorPalette(
    val primaryAccent: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val surfaceTint: Color,
    val isExtracted: Boolean = false
)

private val paletteCache = LruCache<String, CoverColorPalette>(48)

suspend fun extractCoverPalette(context: Context, artworkUrl: String?): CoverColorPalette? {
    if (artworkUrl.isNullOrBlank()) return null
    paletteCache.get(artworkUrl)?.let { return it }

    return withContext(Dispatchers.IO) {
        val result = runCatching {
            val req = ImageRequest.Builder(context.applicationContext)
                .data(artworkUrl)
                .size(48, 48)
                .allowHardware(false)
                .build()
            val drawable = Coil.imageLoader(context.applicationContext).execute(req).drawable
            val rawBitmap = (drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
            val bitmap = if (rawBitmap.config == Bitmap.Config.ARGB_8888) {
                rawBitmap
            } else {
                rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
            }
            val palette = buildPaletteFromBitmap(bitmap)
            if (bitmap !== rawBitmap) bitmap.recycle()
            palette
        }.getOrNull()

        if (result != null) {
            paletteCache.put(artworkUrl, result)
        }
        result
    }
}

private fun buildPaletteFromBitmap(bitmap: Bitmap): CoverColorPalette {
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    val numBuckets = 24
    val bucketWeight = FloatArray(numBuckets)
    val bucketSatSum = FloatArray(numBuckets)
    val bucketHueSum = FloatArray(numBuckets)
    val hsv = FloatArray(3)
    var totalWeight = 0f

    for (px in pixels) {
        val a = (px ushr 24) and 0xFF
        if (a < 180) continue
        AndroidColor.colorToHSV(px, hsv)
        val hue = hsv[0]
        val sat = hsv[1]
        val value = hsv[2]
        // Ignore near-black and near-white neutral pixels
        if (value < 0.14f || (value > 0.96f && sat < 0.08f)) continue
        val weight = (sat * sat * 0.8f + sat * 0.2f) * value
        if (weight < 0.02f) continue
        val idx = ((hue / 360f) * numBuckets).roundToInt() % numBuckets
        bucketWeight[idx] += weight
        bucketSatSum[idx] += sat * weight
        bucketHueSum[idx] += hue * weight
        totalWeight += weight
    }

    if (totalWeight < 0.25f) {
        // Monochrome / grayscale cover fallback: refined silver-slate Material You tone
        return CoverColorPalette(
            primaryAccent = Color(0xFFC9D1DF),
            onPrimary = Color(0xFF101218),
            primaryContainer = Color(0xFF282D38),
            surfaceTint = Color(0xFF171A21),
            isExtracted = true
        )
    }

    var bestIdx = 0
    for (i in 1 until numBuckets) {
        if (bucketWeight[i] > bucketWeight[bestIdx]) bestIdx = i
    }
    val bw = bucketWeight[bestIdx].coerceAtLeast(1e-4f)
    val domHue = (bucketHueSum[bestIdx] / bw).coerceIn(0f, 360f)
    val domSat = (bucketSatSum[bestIdx] / bw).coerceIn(0f, 1f)

    val accent = Color(AndroidColor.HSVToColor(floatArrayOf(domHue, domSat.coerceIn(0.45f, 0.78f), 0.92f)))
    val container = Color(AndroidColor.HSVToColor(floatArrayOf(domHue, (domSat * 0.55f).coerceIn(0.22f, 0.48f), 0.28f)))
    val surfaceTint = Color(AndroidColor.HSVToColor(floatArrayOf(domHue, (domSat * 0.45f).coerceIn(0.16f, 0.36f), 0.12f)))

    return CoverColorPalette(
        primaryAccent = accent,
        onPrimary = Color(0xFF101218),
        primaryContainer = container,
        surfaceTint = surfaceTint,
        isExtracted = true
    )
}

fun buildAccentFallbackPalette(accentHex: Long): CoverColorPalette {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(accentHex.toInt(), hsv)
    val domHue = hsv[0].coerceIn(0f, 360f)
    val domSat = hsv[1].coerceIn(0f, 1f)

    if (domSat < 0.08f) {
        return CoverColorPalette(
            primaryAccent = Color(0xFFC9D1DF),
            onPrimary = Color(0xFF101218),
            primaryContainer = Color(0xFF282D38),
            surfaceTint = Color(0xFF171A21),
            isExtracted = false
        )
    }

    val accent = Color(AndroidColor.HSVToColor(floatArrayOf(domHue, domSat.coerceIn(0.45f, 0.78f), 0.92f)))
    val container = Color(AndroidColor.HSVToColor(floatArrayOf(domHue, (domSat * 0.55f).coerceIn(0.22f, 0.48f), 0.28f)))
    val surfaceTint = Color(AndroidColor.HSVToColor(floatArrayOf(domHue, (domSat * 0.45f).coerceIn(0.16f, 0.36f), 0.12f)))

    return CoverColorPalette(
        primaryAccent = accent,
        onPrimary = Color(0xFF101218),
        primaryContainer = container,
        surfaceTint = surfaceTint,
        isExtracted = false
    )
}
