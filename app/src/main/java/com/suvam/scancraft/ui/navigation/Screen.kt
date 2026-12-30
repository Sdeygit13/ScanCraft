package com.suvam.scancraft.ui.navigation

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Scanner : Screen("scanner?containerId={containerId}&replacePageId={replacePageId}&idMode={idMode}") {
        fun createRoute(containerId: String? = null, replacePageId: String? = null, idMode: Boolean = false): String {
            return "scanner?containerId=${containerId ?: ""}&replacePageId=${replacePageId ?: ""}&idMode=$idMode"
        }
    }
    data object ContainerDetail : Screen("container/{containerId}") {
        fun createRoute(containerId: String) = "container/$containerId"
    }
    data object PageViewer : Screen("viewer/{containerId}/{pageId}") {
        fun createRoute(containerId: String, pageId: String) = "viewer/$containerId/$pageId"
    }
    data object CropPage : Screen("crop/{pageId}") {
        fun createRoute(pageId: String) = "crop/$pageId"
    }
    data object Ocr : Screen("ocr?pageId={pageId}") {
        fun createRoute(pageId: String? = null) = "ocr?pageId=${pageId ?: ""}"
    }
    data object PdfMerge : Screen("tool/merge")
    data object PdfSplit : Screen("tool/split")
    data object PdfReorder : Screen("tool/reorder")
    data object PdfWatermark : Screen("tool/watermark")
    data object PdfCompress : Screen("tool/compress")
    data object Convert : Screen("tool/convert/{mode}") {
        fun createRoute(mode: String) = "tool/convert/$mode" // PDF_TO_WORD, WORD_TO_PDF, PPT_TO_PDF
    }
    data object QrScanner : Screen("tool/qr")
    data object Settings : Screen("settings/{section}") {
        fun createRoute(section: String = "all") = "settings/$section"
    }
    data object AboutDeveloper : Screen("about/developer")
    data object AppInfo : Screen("about/info")
}
