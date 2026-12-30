package com.suvam.scancraft.core.cv

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import com.suvam.scancraft.data.local.db.ScanFilter
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Offline document enhancement engine inspired by OKEN Scanner:
 * - Original: untouched natural capture
 * - Magic Color: balanced exposure, gentle shadow lift, crisp ink & vivid colors (NO harsh white bleaching)
 * - Lighten: brightens dim pages gently while retaining full readability
 * - Grayscale: crisp neutral grayscale
 * - B&W: high-contrast black-and-white text scan
 * - Eco: ink-saving soft contrast scan
 */
object ImageEnhancer {

    fun applyFilter(source: Bitmap, filter: ScanFilter): Bitmap = when (filter) {
        ScanFilter.ORIGINAL -> source.copy(Bitmap.Config.ARGB_8888, false)
        ScanFilter.MAGIC_COLOR -> applyMagicColor(source)
        ScanFilter.LIGHTEN -> applyLighten(source)
        ScanFilter.GRAYSCALE -> applyGrayscale(source)
        ScanFilter.BW -> applyBlackAndWhite(source)
        ScanFilter.ECO -> applyEco(source)
    }

    fun rotate(source: Bitmap, degrees: Int): Bitmap {
        val norm = ((degrees % 360) + 360) % 360
        if (norm == 0) return source
        val m = Matrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
    }

    /**
     * Magic Color: soft illumination correction + gentle contrast + saturation preservation.
     * Keeps paper natural and colored stamps, ink, highlighters, and photos rich and clear.
     */
    fun applyMagicColor(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val bgW = max(8, w / 32)
        val bgH = max(8, h / 32)
        val tiny = Bitmap.createScaledBitmap(source, bgW, bgH, true)
        val tinyPx = IntArray(bgW * bgH)
        tiny.getPixels(tinyPx, 0, bgW, 0, 0, bgW, bgH)

        // Smooth local background luminance (ignore dark text via soft max)
        val bg = IntArray(bgW * bgH)
        for (y in 0 until bgH) {
            for (x in 0 until bgW) {
                var sumR = 0; var sumG = 0; var sumB = 0; var cnt = 0
                var maxLum = 0
                for (dy in -1..1) {
                    val ny = (y + dy).coerceIn(0, bgH - 1)
                    for (dx in -1..1) {
                        val nx = (x + dx).coerceIn(0, bgW - 1)
                        val c = tinyPx[ny * bgW + nx]
                        val r = (c shr 16) and 0xFF
                        val g = (c shr 8) and 0xFF
                        val b = c and 0xFF
                        val lum = (r + g + b) / 3
                        if (lum > maxLum) maxLum = lum
                        sumR += r; sumG += g; sumB += b; cnt++
                    }
                }
                val avgR = sumR / cnt
                val avgG = sumG / cnt
                val avgB = sumB / cnt
                // Blend softly toward bright estimate (avoids harsh white washout)
                val tr = (avgR * 0.65f + maxLum * 0.35f).toInt().coerceIn(90, 255)
                val tg = (avgG * 0.65f + maxLum * 0.35f).toInt().coerceIn(90, 255)
                val tb = (avgB * 0.65f + maxLum * 0.35f).toInt().coerceIn(90, 255)
                bg[y * bgW + x] = Color.rgb(tr, tg, tb)
            }
        }
        tiny.recycle()

        val bgSmall = Bitmap.createBitmap(bg, bgW, bgH, Bitmap.Config.ARGB_8888)
        val bgFull = Bitmap.createScaledBitmap(bgSmall, w, h, true)
        bgSmall.recycle()

        val srcPx = IntArray(w * h)
        val bgPx = IntArray(w * h)
        source.getPixels(srcPx, 0, w, 0, 0, w, h)
        bgFull.getPixels(bgPx, 0, w, 0, 0, w, h)
        bgFull.recycle()

        for (i in srcPx.indices) {
            val sc = srcPx[i]
            val bc = bgPx[i]

            val sr = (sc shr 16) and 0xFF
            val sg = (sc shr 8) and 0xFF
            val sb = sc and 0xFF

            val br = max(70, (bc shr 16) and 0xFF)
            val bgC = max(70, (bc shr 8) and 0xFF)
            val bb = max(70, bc and 0xFF)

            // Gentle illumination normalization blended 55% with original to keep natural tones
            val divR = (sr * 238f / br).coerceIn(0f, 255f)
            val divG = (sg * 238f / bgC).coerceIn(0f, 255f)
            val divB = (sb * 238f / bb).coerceIn(0f, 255f)

            var r = sr * 0.42f + divR * 0.58f
            var g = sg * 0.42f + divG * 0.58f
            var b = sb * 0.42f + divB * 0.58f

            // Subtle contrast punch
            r = (r - 128f) * 1.18f + 128f
            g = (g - 128f) * 1.18f + 128f
            b = (b - 128f) * 1.18f + 128f

            // Rich color preservation boost
            val avg = (r + g + b) / 3f
            r = avg + (r - avg) * 1.18f
            g = avg + (g - avg) * 1.18f
            b = avg + (b - avg) * 1.18f

            srcPx[i] = Color.argb(
                255,
                r.toInt().coerceIn(0, 255),
                g.toInt().coerceIn(0, 255),
                b.toInt().coerceIn(0, 255)
            )
        }
        return Bitmap.createBitmap(srcPx, w, h, Bitmap.Config.ARGB_8888)
    }

    fun applyLighten(source: Bitmap): Bitmap {
        val w = source.width; val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val lut = IntArray(256) { v -> ((v / 255.0).pow(0.76) * 255.0).toInt().coerceIn(0, 255) }
        for (i in px.indices) {
            val c = px[i]
            px[i] = Color.argb(255, lut[(c shr 16) and 0xFF], lut[(c shr 8) and 0xFF], lut[c and 0xFF])
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    fun applyGrayscale(source: Bitmap): Bitmap {
        val w = source.width; val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            var lum = (0.299f * r + 0.587f * g + 0.114f * b).toInt()
            lum = ((lum - 128) * 1.22f + 128f).toInt().coerceIn(0, 255)
            px[i] = Color.argb(255, lum, lum, lum)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    fun applyBlackAndWhite(source: Bitmap): Bitmap {
        val gray = applyGrayscale(source)
        val w = gray.width; val h = gray.height
        val px = IntArray(w * h)
        gray.getPixels(px, 0, w, 0, 0, w, h)
        gray.recycle()

        var sum = 0L
        for (c in px) sum += (c and 0xFF)
        val mean = (sum / px.size.coerceAtLeast(1)).toInt()
        val thresh = (mean * 0.86f).toInt().coerceIn(90, 175)

        for (i in px.indices) {
            val v = if ((px[i] and 0xFF) >= thresh) 255 else 24
            px[i] = Color.argb(255, v, v, v)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    fun applyEco(source: Bitmap): Bitmap {
        val gray = applyGrayscale(source)
        val w = gray.width; val h = gray.height
        val px = IntArray(w * h)
        gray.getPixels(px, 0, w, 0, 0, w, h)
        gray.recycle()
        for (i in px.indices) {
            val lum = px[i] and 0xFF
            val out = if (lum > 185) 255 else (lum * 0.82f + 46f).toInt().coerceIn(0, 255)
            px[i] = Color.argb(255, out, out, out)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}
