package com.suvam.scancraft.core.cv

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import com.suvam.scancraft.data.local.db.ScanFilter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Offline document enhancement engine.
 * Magic White uses illumination estimation & background division per luminance while
 * preserving chromaticity so colored stamps, blue/red ink signatures, and highlighters remain vivid.
 */
object ImageEnhancer {

    fun applyFilter(source: Bitmap, filter: ScanFilter): Bitmap = when (filter) {
        ScanFilter.ORIGINAL -> source.copy(Bitmap.Config.ARGB_8888, false)
        ScanFilter.GRAYSCALE -> applyGrayscale(source)
        ScanFilter.MAGIC_WHITE -> applyMagicWhite(source)
    }

    fun rotate(source: Bitmap, degrees: Int): Bitmap {
        val norm = ((degrees % 360) + 360) % 360
        if (norm == 0) return source
        val m = Matrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
    }

    fun applyGrayscale(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            var lum = (0.299f * r + 0.587f * g + 0.114f * b).toInt()
            // Gentle contrast S-curve for readable text
            lum = ((lum - 128) * 1.18f + 128f).toInt().coerceIn(0, 255)
            pixels[i] = Color.argb(255, lum, lum, lum)
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Magic White illumination-corrected enhancement:
     * 1. Estimate uneven page illumination using a heavily downsampled blurred background map.
     * 2. Divide each pixel by the estimated background luminance (shadow removal & whitening).
     * 3. Preserve colored ink/stamps/highlights using saturation-weighted blending.
     */
    fun applyMagicWhite(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height

        // Step 1: Downsampled illumination map (acts as large morphological background estimate)
        val bgW = max(8, w / 24)
        val bgH = max(8, h / 24)
        val tiny = Bitmap.createScaledBitmap(source, bgW, bgH, true)
        val tinyPixels = IntArray(bgW * bgH)
        tiny.getPixels(tinyPixels, 0, bgW, 0, 0, bgW, bgH)

        // Brighten background estimate via max-neighbor pass to ignore dark text strokes
        val dilated = IntArray(bgW * bgH)
        for (y in 0 until bgH) {
            for (x in 0 until bgW) {
                var maxR = 0
                var maxG = 0
                var maxB = 0
                for (dy in -1..1) {
                    val ny = (y + dy).coerceIn(0, bgH - 1)
                    for (dx in -1..1) {
                        val nx = (x + dx).coerceIn(0, bgW - 1)
                        val c = tinyPixels[ny * bgW + nx]
                        maxR = max(maxR, (c shr 16) and 0xFF)
                        maxG = max(maxG, (c shr 8) and 0xFF)
                        maxB = max(maxB, c and 0xFF)
                    }
                }
                dilated[y * bgW + x] = Color.rgb(maxR, maxG, maxB)
            }
        }
        tiny.recycle()

        val bgSmall = Bitmap.createBitmap(dilated, bgW, bgH, Bitmap.Config.ARGB_8888)
        val bgFull = Bitmap.createScaledBitmap(bgSmall, w, h, true)
        bgSmall.recycle()

        val srcPixels = IntArray(w * h)
        val bgPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        bgFull.getPixels(bgPixels, 0, w, 0, 0, w, h)
        bgFull.recycle()

        for (i in srcPixels.indices) {
            val sc = srcPixels[i]
            val bc = bgPixels[i]

            val sr = (sc shr 16) and 0xFF
            val sg = (sc shr 8) and 0xFF
            val sb = sc and 0xFF

            val br = max(40, (bc shr 16) and 0xFF)
            val bg = max(40, (bc shr 8) and 0xFF)
            val bb = max(40, bc and 0xFF)

            // Detect colorfulness (stamps, signatures, highlighters)
            val maxCh = max(sr, max(sg, sb))
            val minCh = min(sr, min(sg, sb))
            val chroma = maxCh - minCh

            // Illumination division
            var nr = (sr * 248) / br
            var ng = (sg * 248) / bg
            var nb = (sb * 248) / bb

            nr = nr.coerceIn(0, 255)
            ng = ng.coerceIn(0, 255)
            nb = nb.coerceIn(0, 255)

            // Whiten near-white paper regions while keeping ink & colored marks intact
            val lum = (nr + ng + nb) / 3
            if (chroma < 26 && lum > 205) {
                val lift = ((lum - 205) * 1.4f).toInt()
                nr = min(255, nr + lift)
                ng = min(255, ng + lift)
                nb = min(255, nb + lift)
            } else if (lum < 140) {
                // Gently deepen dark ink strokes for crisp print readability
                nr = (nr * 0.86f).toInt()
                ng = (ng * 0.86f).toInt()
                nb = (nb * 0.86f).toInt()
            } else if (chroma >= 26) {
                // Preserve colored stamps, blue ink, and highlighters naturally
                val boost = 1.12f
                val avg = (sr + sg + sb) / 3f
                nr = ((sr - avg) * boost + nr).toInt().coerceIn(0, 255)
                ng = ((sg - avg) * boost + ng).toInt().coerceIn(0, 255)
                nb = ((sb - avg) * boost + nb).toInt().coerceIn(0, 255)
            }

            // Guard against harsh binary clipping
            val outR = if (abs(nr - ng) < 6 && abs(ng - nb) < 6 && lum > 235) 255 else nr
            val outG = if (abs(nr - ng) < 6 && abs(ng - nb) < 6 && lum > 235) 255 else ng
            val outB = if (abs(nr - ng) < 6 && abs(ng - nb) < 6 && lum > 235) 255 else nb

            srcPixels[i] = Color.argb(255, outR, outG, outB)
        }

        return Bitmap.createBitmap(srcPixels, w, h, Bitmap.Config.ARGB_8888)
    }
}
