package com.ytmusic.rust.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import coil.transform.Transformation
import com.ytmusic.rust.data.LocalPerformanceProfile
import com.ytmusic.rust.ui.theme.YtBlack
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Single wrapper around Haze's source modifier so all screens register their scrollable/backdrop
 * content uniformly for real-time Liquid Glass sampling.
 */
fun Modifier.liquidGlassSource(state: HazeState): Modifier = this.haze(state = state)

/**
 * Fast, deterministic wide-radius Gaussian approximation via 3-pass separable O(W*H) box blur
 * on a downscaled software bitmap. Works identically on every Android GPU / MIUI / HyperOS driver
 * and is cached by Coil via [cacheKey].
 */
class DeepBlurTransformation(
    private val blurPercent: Int,
    private val lightweight: Boolean = false
) : Transformation {

    override val cacheKey: String = "deep_blur_v3_${blurPercent}_$lightweight"

    override suspend fun transform(input: Bitmap, size: CoilSize): Bitmap {
        val pct = blurPercent.coerceIn(0, 100)
        if (pct <= 0) return input

        val src = if (input.config == Bitmap.Config.ARGB_8888) {
            input
        } else {
            input.copy(Bitmap.Config.ARGB_8888, false)
        }

        val t = pct / 100f
        // Perceptual curve: keeps high resolution for low percentages and scales smoothly down to 48px
        val maxBase = if (lightweight) 160f else 540f
        val minBase = if (lightweight) 32f else 48f
        val targetMax = (maxBase * (1f - t).pow(1.45f) + minBase).roundToInt().coerceIn(minBase.toInt(), maxBase.toInt())

        val inMax = max(src.width, src.height).coerceAtLeast(1)
        val scale = (targetMax.toFloat() / inMax.toFloat()).coerceAtMost(1f)
        val w = (src.width * scale).roundToInt().coerceAtLeast(16)
        val h = (src.height * scale).roundToInt().coerceAtLeast(16)

        val work = Bitmap.createScaledBitmap(src, w, h, true)
        if (src !== input) src.recycle()

        val pixels = IntArray(w * h)
        val scratch = IntArray(w * h)
        work.getPixels(pixels, 0, w, 0, 0, w, h)

        if (pct <= 8) {
            // Ultra-gradual blend from 0% to 8% so 1% feels barely softened instead of abrupt
            val origPixels = pixels.copyOf()
            boxBlurHorizontal(pixels, scratch, w, h, 1)
            boxBlurVertical(scratch, pixels, w, h, 1)
            val blendInt = ((pct / 8f) * 256f).roundToInt().coerceIn(1, 256)
            val invBlend = 256 - blendInt
            for (i in pixels.indices) {
                val o = origPixels[i]
                val b = pixels[i]
                val a = ((((o ushr 24) and 0xFF) * invBlend) + (((b ushr 24) and 0xFF) * blendInt)) ushr 8
                val r = ((((o ushr 16) and 0xFF) * invBlend) + (((b ushr 16) and 0xFF) * blendInt)) ushr 8
                val g = ((((o ushr 8) and 0xFF) * invBlend) + (((b ushr 8) and 0xFF) * blendInt)) ushr 8
                val bl = (((o and 0xFF) * invBlend) + ((b and 0xFF) * blendInt)) ushr 8
                pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or bl
            }
        } else {
            val u = ((pct - 8f) / 92f).coerceIn(0f, 1f)
            val passes = when {
                lightweight -> if (pct < 24) 1 else 2
                pct < 18 -> 1
                pct < 34 -> 2
                else -> 3
            }
            val radius = (1f + (if (lightweight) 6f else 11f) * u.pow(1.25f)).roundToInt().coerceIn(1, if (lightweight) 7 else 12)
            repeat(passes) {
                boxBlurHorizontal(pixels, scratch, w, h, radius)
                boxBlurVertical(scratch, pixels, w, h, radius)
            }
        }

        work.setPixels(pixels, 0, w, 0, 0, w, h)
        return work
    }
}

private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val div = (r * 2 + 1)
    for (y in 0 until h) {
        val rowOff = y * w
        var rSum = 0
        var gSum = 0
        var bSum = 0
        var aSum = 0
        for (i in -r..r) {
            val px = src[rowOff + i.coerceIn(0, w - 1)]
            aSum += (px ushr 24) and 0xFF
            rSum += (px ushr 16) and 0xFF
            gSum += (px ushr 8) and 0xFF
            bSum += px and 0xFF
        }
        for (x in 0 until w) {
            dst[rowOff + x] =
                ((aSum / div) shl 24) or
                    ((rSum / div) shl 16) or
                    ((gSum / div) shl 8) or
                    (bSum / div)

            val outIdx = (x - r).coerceIn(0, w - 1)
            val inIdx = (x + r + 1).coerceIn(0, w - 1)
            val pOut = src[rowOff + outIdx]
            val pIn = src[rowOff + inIdx]

            aSum += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
            rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
            gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
            bSum += (pIn and 0xFF) - (pOut and 0xFF)
        }
    }
}

private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val div = (r * 2 + 1)
    for (x in 0 until w) {
        var rSum = 0
        var gSum = 0
        var bSum = 0
        var aSum = 0
        for (i in -r..r) {
            val px = src[i.coerceIn(0, h - 1) * w + x]
            aSum += (px ushr 24) and 0xFF
            rSum += (px ushr 16) and 0xFF
            gSum += (px ushr 8) and 0xFF
            bSum += px and 0xFF
        }
        for (y in 0 until h) {
            dst[y * w + x] =
                ((aSum / div) shl 24) or
                    ((rSum / div) shl 16) or
                    ((gSum / div) shl 8) or
                    (bSum / div)

            val outIdx = (y - r).coerceIn(0, h - 1)
            val inIdx = (y + r + 1).coerceIn(0, h - 1)
            val pOut = src[outIdx * w + x]
            val pIn = src[inIdx * w + x]

            aSum += ((pIn ushr 24) and 0xFF) - ((pOut ushr 24) and 0xFF)
            rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
            gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
            bSum += (pIn and 0xFF) - (pOut and 0xFF)
        }
    }
}

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val span = (edge1 - edge0).coerceAtLeast(1e-5f)
    val t = ((x - edge0) / span).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun lerpArgb(c0: Int, c1: Int, t: Float): Int {
    val b = (t.coerceIn(0f, 1f) * 256f).roundToInt().coerceIn(0, 256)
    val a = 256 - b
    val rOut = ((((c0 ushr 16) and 0xFF) * a) + (((c1 ushr 16) and 0xFF) * b)) ushr 8
    val gOut = ((((c0 ushr 8) and 0xFF) * a) + (((c1 ushr 8) and 0xFF) * b)) ushr 8
    val bOut = (((c0 and 0xFF) * a) + ((c1 and 0xFF) * b)) ushr 8
    return (0xFF shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
}

/**
 * Single pixel-aligned outward progressive variable-blur transformation inspired by Apple Music iOS:
 * keeps the main cover crisp and opaque (never eats inward), extends a mirror-reflected continuation
 * canvas strictly below the artwork edge, blurs seamlessly across the boundary, and feathers alpha
 * smoothly to zero at the bottom edge with zero separating line.
 */
class AppleOutwardCoverTransformation(
    private val fadeIntensityPct: Int,
    private val backdropBlurPct: Int,
    private val aspectHeightOverWidthPct: Int
) : Transformation {

    override val cacheKey: String =
        "apple_outward_cover_v2_${fadeIntensityPct}_${backdropBlurPct}_${aspectHeightOverWidthPct}"

    override suspend fun transform(input: Bitmap, size: CoilSize): Bitmap {
        val src = if (input.config == Bitmap.Config.ARGB_8888) {
            input
        } else {
            input.copy(Bitmap.Config.ARGB_8888, false)
        }

        val targetHOverW = aspectHeightOverWidthPct.coerceIn(70, 145) / 100f
        val cropW: Int
        val cropH: Int
        val cropX: Int
        val cropY: Int
        if (src.height.toFloat() / src.width.toFloat() > targetHOverW) {
            cropW = src.width
            cropH = (src.width * targetHOverW).roundToInt().coerceIn(1, src.height)
            cropX = 0
            cropY = ((src.height - cropH) / 2).coerceAtLeast(0)
        } else {
            cropH = src.height
            cropW = (src.height / targetHOverW).roundToInt().coerceIn(1, src.width)
            cropX = ((src.width - cropW) / 2).coerceAtLeast(0)
            cropY = 0
        }

        val cropped = Bitmap.createBitmap(src, cropX, cropY, cropW, cropH)
        if (src !== input) src.recycle()

        val w = 480.coerceAtMost(cropW).coerceAtLeast(32)
        val coverH = (w * targetHOverW).roundToInt().coerceAtLeast(32)
        val scaled = Bitmap.createScaledBitmap(cropped, w, coverH, true)
        if (cropped !== scaled) cropped.recycle()

        val coverPx = IntArray(w * coverH)
        scaled.getPixels(coverPx, 0, w, 0, 0, w, coverH)
        scaled.recycle()

        val f = fadeIntensityPct.coerceIn(0, 100) / 100f
        val extFraction = 0.16f + 0.42f * f
        val extH = (coverH * extFraction).roundToInt().coerceAtLeast(24)
        val totalH = coverH + extH

        val extPx = IntArray(w * totalH)
        System.arraycopy(coverPx, 0, extPx, 0, coverPx.size)

        val bandH = (coverH * 0.10f).roundToInt().coerceAtLeast(4).coerceAtMost(coverH)
        val edgeColAvg = IntArray(w)
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (y in (coverH - bandH) until coverH) {
                val p = coverPx[y * w + x]
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }
            edgeColAvg[x] = (0xFF shl 24) or
                ((rSum / bandH) shl 16) or
                ((gSum / bandH) shl 8) or
                (bSum / bandH)
        }

        val extDenom = (extH - 1).coerceAtLeast(1).toFloat()
        for (y in coverH until totalH) {
            val dy = y - coverH
            val srcY = (coverH - 1 - dy).coerceIn(0, coverH - 1)
            val t = dy.toFloat() / extDenom
            val avgBlend = smoothstep(0.15f, 0.85f, t) * 0.55f
            val dstOff = y * w
            val srcOff = srcY * w
            for (x in 0 until w) {
                extPx[dstOff + x] = lerpArgb(coverPx[srcOff + x], edgeColAvg[x], avgBlend)
            }
        }

        val extBmp = Bitmap.createBitmap(w, totalH, Bitmap.Config.ARGB_8888)
        extBmp.setPixels(extPx, 0, w, 0, 0, w, totalH)

        val bgT = backdropBlurPct.coerceIn(0, 100) / 100f
        val extMax = max(w, totalH).coerceAtLeast(1).toFloat()

        // Medium blur across the entire extended canvas so blur crosses y = coverH continuously
        val mScale = (200f / extMax).coerceAtMost(1f)
        val mw = (w * mScale).roundToInt().coerceAtLeast(24)
        val mh = (totalH * mScale).roundToInt().coerceAtLeast(24)
        val midSmall = Bitmap.createScaledBitmap(extBmp, mw, mh, true)
        val mBuf = IntArray(mw * mh)
        val mScratch = IntArray(mw * mh)
        midSmall.getPixels(mBuf, 0, mw, 0, 0, mw, mh)
        val mRadius = (4f + 4f * bgT).roundToInt().coerceIn(4, 8)
        repeat(2) {
            boxBlurHorizontal(mBuf, mScratch, mw, mh, mRadius)
            boxBlurVertical(mScratch, mBuf, mw, mh, mRadius)
        }
        midSmall.setPixels(mBuf, 0, mw, 0, 0, mw, mh)
        val midFull = Bitmap.createScaledBitmap(midSmall, w, totalH, true)
        midSmall.recycle()
        val midPx = IntArray(w * totalH)
        midFull.getPixels(midPx, 0, w, 0, 0, w, totalH)
        midFull.recycle()

        // Deep blur across the entire extended canvas
        val dScale = (80f / extMax).coerceAtMost(1f)
        val dw = (w * dScale).roundToInt().coerceAtLeast(16)
        val dh = (totalH * dScale).roundToInt().coerceAtLeast(16)
        val deepSmall = Bitmap.createScaledBitmap(extBmp, dw, dh, true)
        val dBuf = IntArray(dw * dh)
        val dScratch = IntArray(dw * dh)
        deepSmall.getPixels(dBuf, 0, dw, 0, 0, dw, dh)
        val dRadius = (6f + 6f * bgT).roundToInt().coerceIn(6, 12)
        repeat(3) {
            boxBlurHorizontal(dBuf, dScratch, dw, dh, dRadius)
            boxBlurVertical(dScratch, dBuf, dw, dh, dRadius)
        }
        deepSmall.setPixels(dBuf, 0, dw, 0, 0, dw, dh)
        val deepFull = Bitmap.createScaledBitmap(deepSmall, w, totalH, true)
        deepSmall.recycle()
        val deepPx = IntArray(w * totalH)
        deepFull.getPixels(deepPx, 0, w, 0, 0, w, totalH)
        deepFull.recycle()

        val outPx = IntArray(w * totalH)
        val sharpEndY = (coverH * 0.94f).roundToInt()
        val lipSpan = (coverH - sharpEndY).coerceAtLeast(1).toFloat()

        for (y in 0 until totalH) {
            val rowOff = y * w
            when {
                y < sharpEndY -> {
                    System.arraycopy(extPx, rowOff, outPx, rowOff, w)
                }
                y < coverH -> {
                    val lipT = (y - sharpEndY).toFloat() / lipSpan
                    val s1 = smoothstep(0f, 1f, lipT) * 0.40f
                    for (x in 0 until w) {
                        val idx = rowOff + x
                        outPx[idx] = lerpArgb(extPx[idx], midPx[idx], s1)
                    }
                }
                else -> {
                    val t = (y - coverH).toFloat() / extDenom
                    val midBlend = 0.40f + 0.60f * smoothstep(0.0f, 0.32f, t)
                    val deepBlend = smoothstep(0.14f, 0.78f, t)
                    val alphaF = (1f - smoothstep(0.02f, 1.0f, t)).pow(1.45f)
                    val alphaOut = (alphaF * 255f).roundToInt().coerceIn(0, 255)
                    for (x in 0 until w) {
                        val idx = rowOff + x
                        val sm = lerpArgb(extPx[idx], midPx[idx], midBlend)
                        val md = lerpArgb(sm, deepPx[idx], deepBlend)
                        outPx[idx] = (alphaOut shl 24) or (md and 0x00FFFFFF)
                    }
                }
            }
        }

        extBmp.setPixels(outPx, 0, w, 0, 0, w, totalH)
        return extBmp
    }
}

/**
 * Multi-layered Liquid Glass surface backed by real-time Haze backdrop sampling when
 * [hazeState] is provided.
 *
 * [transparency] ranges from 0.10f (heavily frosted smoked glass) to 0.95f (ultra-clear crystal).
 */
fun Modifier.liquidGlass(
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(24.dp),
    hazeState: HazeState? = null,
    blurDp: Float = 18f,
    transparency: Float = 0.65f,
    elevated: Boolean = false,
    borderWidth: Dp = 1.1.dp,
    fallbackColor: Color = Color(0xFF1F1F1F)
): Modifier {
    if (!enabled) {
        return this
            .clip(shape)
            .background(fallbackColor, shape)
    }
    val tr = transparency.coerceIn(0.10f, 0.95f)
    val frost = (1f - tr).coerceIn(0.05f, 0.90f)
    val tintAlpha = (0.04f + 0.72f * frost + if (elevated) 0.03f else 0f).coerceIn(0.04f, 0.84f)
    val effectiveBlur = blurDp.coerceIn(0f, 32f)

    val sheenTop = (0.06f + (if (elevated) 0.16f else 0.11f) * (0.45f + 0.55f * frost)).coerceAtMost(0.28f)
    val sheenMid = (0.015f + (if (elevated) 0.05f else 0.03f) * frost).coerceAtMost(0.11f)
    val sheenBot = (0.035f + (if (elevated) 0.10f else 0.07f) * (0.45f + 0.55f * frost)).coerceAtMost(0.20f)
    val glossAlpha = (0.05f + (if (elevated) 0.14f else 0.09f) * (0.40f + 0.60f * tr)).coerceAtMost(0.24f)

    val rimTL = (0.28f + 0.34f * tr + if (elevated) 0.10f else 0f).coerceAtMost(0.84f)
    val rimMid = (0.08f + 0.12f * tr).coerceAtMost(0.28f)
    val rimBR = (0.16f + 0.22f * tr + if (elevated) 0.06f else 0f).coerceAtMost(0.55f)

    val sheenBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = sheenTop),
            Color.White.copy(alpha = sheenMid),
            Color.White.copy(alpha = sheenBot)
        )
    )
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = rimTL),
            Color.White.copy(alpha = rimMid),
            Color.White.copy(alpha = rimBR)
        )
    )

    val base = this.clip(shape)
    val backdropMod = if (hazeState != null) {
        base.hazeChild(
            state = hazeState,
            shape = shape,
            style = HazeStyle(
                backgroundColor = Color(0xFF0A0C14),
                tint = HazeTint(Color(0xFF0C0F1A).copy(alpha = tintAlpha)),
                blurRadius = effectiveBlur.dp,
                noiseFactor = 0f
            )
        )
    } else {
        base.background(Color(0xFF0C0F1A).copy(alpha = tintAlpha), shape)
    }

    return backdropMod
        .background(sheenBrush, shape)
        .drawWithContent {
            // Subtle curved caustic specular gloss along upper ~26%
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = glossAlpha),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.26f
                ),
                topLeft = Offset.Zero,
                size = Size(size.width, size.height * 0.26f)
            )
            drawContent()
        }
        .border(borderWidth, rimBrush, shape)
}

/**
 * Full-bleed deeply blurred album backdrop using [DeepBlurTransformation] so the background
 * album copy blurs smoothly and reliably across all Android GPUs and densities.
 */
@Composable
fun BlurredAlbumBackdrop(
    artworkUrl: String?,
    backdropBlurPercent: Float,
    transparency: Float,
    liquidGlassEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val vibrantFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.32f) })
    }
    val blurPct = backdropBlurPercent.roundToInt().coerceIn(0, 100)
    val tr = transparency.coerceIn(0.10f, 0.95f)
    val frost = (1f - tr).coerceIn(0.05f, 0.90f)

    val perf = LocalPerformanceProfile.current
    val lightweight = perf.reducedEffects
    Box(modifier = modifier.background(YtBlack)) {
        val topAlpha = (0.06f + 0.08f * frost).coerceIn(0.05f, 0.18f)
        val midAlpha = (0.10f + 0.14f * frost).coerceIn(0.08f, 0.28f)
        val botAlpha = (0.16f + 0.22f * frost).coerceIn(0.14f, 0.42f)
        val fallbackAlpha = (0.10f + 0.22f * frost).coerceIn(0.08f, 0.36f)
        Crossfade(
            targetState = artworkUrl,
            animationSpec = tween(durationMillis = if (perf.disableAnimations) 0 else 460),
            label = "backdropCrossfade",
            modifier = Modifier.fillMaxSize()
        ) { url ->
            if (!url.isNullOrBlank()) {
                val request = remember(url, blurPct, lightweight) {
                    ImageRequest.Builder(context)
                        .data(url)
                        .allowHardware(false)
                        .transformations(DeepBlurTransformation(blurPct, lightweight))
                        .crossfade(false)
                        .build()
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.High,
                        colorFilter = vibrantFilter,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Gentle atmospheric veil keeping vivid colors glowing through glass
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = topAlpha),
                                    0.45f to Color.Black.copy(alpha = midAlpha),
                                    1.0f to Color.Black.copy(alpha = botAlpha)
                                )
                            )
                    )
                }
            } else {
                val fallbackBlurMod = if (blurPct > 0) {
                    Modifier.blur(
                        radius = (blurPct * 0.22f).dp,
                        edgeTreatment = BlurredEdgeTreatment.Unbounded
                    )
                } else {
                    Modifier
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(fallbackBlurMod)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF3E1860),
                                        Color(0xFF8C1D59),
                                        Color(0xFF134B6E),
                                        Color(0xFF0A0D18)
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = fallbackAlpha))
                    )
                }
            }
        }
    }
}

/**
 * Full-bleed Apple Music-style album artwork using a single outward-extended progressive blur
 * canvas so the artwork stays crisp and melts seamlessly downward with zero separating line.
 */
@Composable
fun AppleFullBleedCover(
    artworkUrl: String?,
    backdropBlurPercent: Float,
    heroHeight: Dp,
    coverFadeIntensity: Float = 0.30f,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val f = coverFadeIntensity.coerceIn(0f, 1f)
    val fadePct = (f * 100f).roundToInt()
    val bgBlurPct = backdropBlurPercent.roundToInt().coerceIn(0, 100)
    val extFraction = 0.16f + 0.42f * f
    val totalHeight = heroHeight * (1f + extFraction)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
    ) {
        val coverAspect = if (maxWidth > 0.dp) (heroHeight / maxWidth).coerceIn(0.70f, 1.45f) else 1.15f
        val aspectPct = ((coverAspect * 20f).roundToInt() * 5).coerceIn(70, 145)

        if (!artworkUrl.isNullOrBlank()) {
            val outwardRequest = remember(artworkUrl, fadePct, bgBlurPct, aspectPct) {
                ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .allowHardware(false)
                    .transformations(AppleOutwardCoverTransformation(fadePct, bgBlurPct, aspectPct))
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = outwardRequest,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroHeight)
                    .align(Alignment.TopCenter),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(96.dp)
                )
            }
        }

        // Gentle top status-bar contrast scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent)
                    )
                )
        )
    }
}

/**
 * Custom Apple-style Liquid Glass capsule scrubber used for both seek and volume bars.
 * Animates track thickness from 7.dp idle to 11.dp while dragging and displays a
 * glowing pill thumb only during active interaction.
 */
@Composable
fun LiquidGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    glassEnabled: Boolean = true,
    transparency: Float = 0.65f,
    accentColor: Color = Color.White,
    expressiveM3: Boolean = false,
    inactiveTrackColor: Color = Color.White.copy(alpha = 0.22f),
    modifier: Modifier = Modifier
) {
    val clamped = value.coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    var widthPx by remember { mutableIntStateOf(1) }
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val density = LocalDensity.current

    if (expressiveM3 && !glassEnabled) {
        val m3TrackHeight by animateDpAsState(
            targetValue = if (isDragging) 14.dp else 10.dp,
            label = "m3SliderTrackHeight"
        )
        val m3ThumbHeight by animateDpAsState(
            targetValue = if (isDragging) 26.dp else 22.dp,
            label = "m3SliderThumbHeight"
        )
        val thumbW = 4.5.dp
        val gap = 4.5.dp
        val thumbWPx = with(density) { thumbW.toPx() }
        val gapPx = with(density) { gap.toPx() }
        val usableW = (widthPx - thumbWPx).coerceAtLeast(0f)
        val thumbX = (clamped * usableW).coerceIn(0f, usableW)
        val leftW = (thumbX - gapPx).coerceAtLeast(0f)
        val rightStart = thumbX + thumbWPx + gapPx
        val rightW = (widthPx - rightStart).coerceAtLeast(0f)

        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(30.dp)
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        currentOnValueChange(frac)
                        currentOnFinished?.invoke()
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val frac = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                            currentOnValueChange(frac)
                        },
                        onDragEnd = {
                            isDragging = false
                            currentOnFinished?.invoke()
                        },
                        onDragCancel = {
                            isDragging = false
                            currentOnFinished?.invoke()
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val frac = (change.position.x / widthPx.toFloat()).coerceIn(0f, 1f)
                            currentOnValueChange(frac)
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            if (leftW > 1f) {
                Box(
                    modifier = Modifier
                        .width(with(density) { leftW.toDp() })
                        .height(m3TrackHeight)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbX.roundToInt(), 0) }
                    .width(thumbW)
                    .height(m3ThumbHeight)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            if (rightW > 1f) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(rightStart.roundToInt(), 0) }
                        .width(with(density) { rightW.toDp() })
                        .height(m3TrackHeight)
                        .clip(CircleShape)
                        .background(inactiveTrackColor)
                )
            }
        }
        return
    }

    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 11.dp else 7.dp,
        label = "glassSliderHeight"
    )
    val thumbSize = 16.dp
    val thumbSizePx = with(density) { thumbSize.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                    currentOnValueChange(frac)
                    currentOnFinished?.invoke()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val frac = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        currentOnValueChange(frac)
                    },
                    onDragEnd = {
                        isDragging = false
                        currentOnFinished?.invoke()
                    },
                    onDragCancel = {
                        isDragging = false
                        currentOnFinished?.invoke()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        currentOnValueChange(frac)
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Frosted glass capsule trough
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .liquidGlass(
                    enabled = glassEnabled,
                    shape = CircleShape,
                    hazeState = null,
                    transparency = transparency,
                    elevated = false,
                    borderWidth = 0.8.dp,
                    fallbackColor = Color.White.copy(alpha = 0.22f)
                )
        ) {
            if (clamped > 0.002f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(clamped)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = if (isDragging) 0.96f else 0.86f),
                                    accentColor.copy(alpha = if (isDragging) 1.0f else 0.95f)
                                )
                            )
                        )
                        .border(
                            width = 0.5.dp,
                            color = accentColor.copy(alpha = 0.55f),
                            shape = CircleShape
                        )
                )
            }
        }

        if (isDragging) {
            val rawX = (clamped * widthPx) - (thumbSizePx / 2f)
            val clampedX = rawX.coerceIn(0f, (widthPx - thumbSizePx).coerceAtLeast(0f))
            Box(
                modifier = Modifier
                    .offset { IntOffset(clampedX.roundToInt(), 0) }
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(accentColor)
                    .border(1.2.dp, accentColor.copy(alpha = 0.7f), CircleShape)
            )
        }
    }
}
