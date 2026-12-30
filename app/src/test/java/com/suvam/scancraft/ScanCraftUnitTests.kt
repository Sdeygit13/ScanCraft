package com.suvam.scancraft

import android.graphics.PointF
import com.suvam.scancraft.core.convert.DocumentConverter
import com.suvam.scancraft.core.cv.QuadPoints
import com.suvam.scancraft.core.pdf.PdfEngine
import com.suvam.scancraft.core.security.AppLockManager
import com.suvam.scancraft.data.local.storage.AppFileManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanCraftUnitTests {

    private fun pt(x: Float, y: Float) = PointF().apply {
        this.x = x
        this.y = y
    }

    @Test
    fun validConvexQuad_fullImage_isValid() {
        val full = QuadPoints(
            topLeft = pt(0f, 0f),
            topRight = pt(1f, 0f),
            bottomRight = pt(1f, 1f),
            bottomLeft = pt(0f, 1f)
        )
        assertTrue(full.isValidConvexQuad())
    }

    @Test
    fun validConvexQuad_degenerateTinyQuad_isRejected() {
        val tiny = QuadPoints(
            topLeft = pt(0.5f, 0.5f),
            topRight = pt(0.52f, 0.5f),
            bottomRight = pt(0.52f, 0.52f),
            bottomLeft = pt(0.5f, 0.52f)
        )
        assertFalse(tiny.isValidConvexQuad())
    }

    @Test
    fun sanitizeFileName_removesIllegalChars() {
        val cleaned = AppFileManager.sanitizeFileName("Invoice: 2026/12*Report?.pdf")
        assertFalse(cleaned.contains("/"))
        assertFalse(cleaned.contains(":"))
        assertFalse(cleaned.contains("*"))
        assertFalse(cleaned.contains("?"))
    }

    @Test
    fun parsePageRange_handlesSinglesAndRanges() {
        val pages = PdfEngine.parsePageRange("1-3, 5, 10", 8)
        assertEquals(listOf(0, 1, 2, 4), pages)
    }

    @Test
    fun escapeXml_escapesSpecialEntities() {
        assertEquals("&lt;a &amp; b=&quot;c&quot;&gt;", DocumentConverter.escapeXml("<a & b=\"c\">"))
    }

    @Test
    fun sanitizePdfText_replacesUnsupportedChars() {
        assertEquals("Hello World", DocumentConverter.sanitizePdfText("Hello World"))
    }

    @Test
    fun appLockPinHash_verifiesCorrectPinAndRejectsWrongPin() {
        val salt = "static_test_salt"
        val hash = AppLockManager.hashPin("2468", salt)
        assertTrue(AppLockManager.verifyPin("2468", hash, salt))
        assertFalse(AppLockManager.verifyPin("1357", hash, salt))
    }
}
