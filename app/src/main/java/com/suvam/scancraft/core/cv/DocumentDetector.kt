package com.suvam.scancraft.core.cv

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class QuadPoints(
    val topLeft: PointF,
    val topRight: PointF,
    val bottomRight: PointF,
    val bottomLeft: PointF
) {
    fun toNormalizedFloatArray(): FloatArray = floatArrayOf(
        topLeft.x, topLeft.y,
        topRight.x, topRight.y,
        bottomRight.x, bottomRight.y,
        bottomLeft.x, bottomLeft.y
    )

    fun toAbsoluteFloatArray(width: Int, height: Int): FloatArray = floatArrayOf(
        topLeft.x * width, topLeft.y * height,
        topRight.x * width, topRight.y * height,
        bottomRight.x * width, bottomRight.y * height,
        bottomLeft.x * width, bottomLeft.y * height
    )

    fun isValidConvexQuad(): Boolean {
        val pts = listOf(topLeft, topRight, bottomRight, bottomLeft)
        // Ensure all coordinates are within [0..1]
        if (pts.any { it.x !in 0f..1f || it.y !in 0f..1f }) return false
        // Compute polygon area via shoelace formula
        var area = 0f
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            area += (a.x * b.y - b.x * a.y)
        }
        val absArea = abs(area) * 0.5f
        if (absArea < 0.04f) return false // Reject degenerate tiny quads

        // Ensure consistent winding (convexity check)
        var sign = 0
        for (i in pts.indices) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 4]
            val p2 = pts[(i + 2) % 4]
            val cross = (p1.x - p0.x) * (p2.y - p1.y) - (p1.y - p0.y) * (p2.x - p1.x)
            val s = if (cross >= 0f) 1 else -1
            if (sign == 0) sign = s else if (s != sign) return false
        }
        return true
    }

    companion object {
        fun fullImage(): QuadPoints = QuadPoints(
            PointF(0f, 0f),
            PointF(1f, 0f),
            PointF(1f, 1f),
            PointF(0f, 1f)
        )

        fun defaultInset(): QuadPoints = QuadPoints(
            PointF(0.06f, 0.06f),
            PointF(0.94f, 0.06f),
            PointF(0.94f, 0.94f),
            PointF(0.06f, 0.94f)
        )

        fun fromFloatArray(arr: FloatArray): QuadPoints {
            if (arr.size != 8) return fullImage()
            return QuadPoints(
                PointF(arr[0].coerceIn(0f, 1f), arr[1].coerceIn(0f, 1f)),
                PointF(arr[2].coerceIn(0f, 1f), arr[3].coerceIn(0f, 1f)),
                PointF(arr[4].coerceIn(0f, 1f), arr[5].coerceIn(0f, 1f)),
                PointF(arr[6].coerceIn(0f, 1f), arr[7].coerceIn(0f, 1f))
            )
        }
    }
}

data class DetectionResult(
    val quad: QuadPoints,
    val confidence: Float,
    val detected: Boolean
)

/**
 * Genuine offline document-boundary detector using downsampled grayscale conversion,
 * Sobel gradient edge extraction, adaptive thresholding, and extreme-corner
 * quadrilateral estimation with convexity validation.
 */
object DocumentDetector {

    fun detectDocument(bitmap: Bitmap): DetectionResult {
        val targetMax = 320
        val scale = targetMax.toFloat() / max(bitmap.width, bitmap.height).coerceAtLeast(1)
        val w = max(32, (bitmap.width * scale).toInt())
        val h = max(32, (bitmap.height * scale).toInt())
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)

        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()

        // 1. Grayscale conversion
        val gray = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            gray[i] = (0.299f * r + 0.587f * g + 0.114f * b).toInt()
        }

        // 2. Simple 3x3 box blur for noise reduction
        val blurred = IntArray(w * h)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                var sum = 0
                for (dy in -1..1) {
                    val row = (y + dy) * w
                    for (dx in -1..1) {
                        sum += gray[row + x + dx]
                    }
                }
                blurred[y * w + x] = sum / 9
            }
        }

        // 3. Sobel edge magnitude + adaptive threshold
        val mag = IntArray(w * h)
        var magSum = 0L
        var count = 0
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val tl = blurred[(y - 1) * w + (x - 1)]
                val tc = blurred[(y - 1) * w + x]
                val tr = blurred[(y - 1) * w + (x + 1)]
                val ml = blurred[y * w + (x - 1)]
                val mr = blurred[y * w + (x + 1)]
                val bl = blurred[(y + 1) * w + (x - 1)]
                val bc = blurred[(y + 1) * w + x]
                val br = blurred[(y + 1) * w + (x + 1)]

                val gx = -tl - 2 * ml - bl + tr + 2 * mr + br
                val gy = -tl - 2 * tc - tr + bl + 2 * bc + br
                val m = min(255, sqrt((gx * gx + gy * gy).toFloat()).toInt())
                mag[y * w + x] = m
                magSum += m
                count++
            }
        }

        val meanMag = if (count > 0) (magSum / count).toInt() else 30
        val edgeThresh = max(48, meanMag * 2)

        // 4. Identify extreme document corners from strong edge pixels
        var bestTL = Float.MAX_VALUE
        var bestTR = -Float.MAX_VALUE
        var bestBR = -Float.MAX_VALUE
        var bestBL = Float.MAX_VALUE

        var ptTL = PointF(0f, 0f)
        var ptTR = PointF(w.toFloat(), 0f)
        var ptBR = PointF(w.toFloat(), h.toFloat())
        var ptBL = PointF(0f, h.toFloat())

        var strongEdges = 0
        val marginX = max(2, w / 40)
        val marginY = max(2, h / 40)

        for (y in marginY until h - marginY) {
            for (x in marginX until w - marginX) {
                if (mag[y * w + x] >= edgeThresh) {
                    strongEdges++
                    val sum = (x + y).toFloat()
                    val diff = (x - y).toFloat()
                    if (sum < bestTL) {
                        bestTL = sum
                        ptTL = PointF(x.toFloat(), y.toFloat())
                    }
                    if (diff > bestTR) {
                        bestTR = diff
                        ptTR = PointF(x.toFloat(), y.toFloat())
                    }
                    if (sum > bestBR) {
                        bestBR = sum
                        ptBR = PointF(x.toFloat(), y.toFloat())
                    }
                    if (diff < bestBL) {
                        bestBL = diff
                        ptBL = PointF(x.toFloat(), y.toFloat())
                    }
                }
            }
        }

        val edgeRatio = strongEdges.toFloat() / (w * h).coerceAtLeast(1)
        if (strongEdges < 80 || edgeRatio < 0.008f) {
            return DetectionResult(QuadPoints.fullImage(), 0f, false)
        }

        val quad = QuadPoints(
            topLeft = PointF((ptTL.x / w).coerceIn(0f, 1f), (ptTL.y / h).coerceIn(0f, 1f)),
            topRight = PointF((ptTR.x / w).coerceIn(0f, 1f), (ptTR.y / h).coerceIn(0f, 1f)),
            bottomRight = PointF((ptBR.x / w).coerceIn(0f, 1f), (ptBR.y / h).coerceIn(0f, 1f)),
            bottomLeft = PointF((ptBL.x / w).coerceIn(0f, 1f), (ptBL.y / h).coerceIn(0f, 1f))
        )

        if (!quad.isValidConvexQuad()) {
            return DetectionResult(QuadPoints.fullImage(), 0f, false)
        }

        val confidence = (edgeRatio * 8f).coerceIn(0.35f, 0.96f)
        return DetectionResult(quad, confidence, true)
    }

    /**
     * Applies a genuine perspective warp from the selected normalized quadrilateral
     * to a flat rectangular output Bitmap preserving aspect ratio and sharpness.
     */
    fun warpPerspective(source: Bitmap, quad: QuadPoints): Bitmap {
        val safeQuad = if (quad.isValidConvexQuad()) quad else QuadPoints.fullImage()
        val srcPts = safeQuad.toAbsoluteFloatArray(source.width, source.height)

        val topWidth = hypot(srcPts[2] - srcPts[0], srcPts[3] - srcPts[1])
        val bottomWidth = hypot(srcPts[4] - srcPts[6], srcPts[5] - srcPts[7])
        val leftHeight = hypot(srcPts[6] - srcPts[0], srcPts[7] - srcPts[1])
        val rightHeight = hypot(srcPts[4] - srcPts[2], srcPts[5] - srcPts[3])

        val outW = max(120f, max(topWidth, bottomWidth)).toInt().coerceAtMost(4096)
        val outH = max(120f, max(leftHeight, rightHeight)).toInt().coerceAtMost(4096)

        val dstPts = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )

        val matrix = Matrix()
        val ok = matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        if (!ok) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(output)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }
}
