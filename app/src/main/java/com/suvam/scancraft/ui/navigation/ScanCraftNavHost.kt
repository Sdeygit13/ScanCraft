package com.suvam.scancraft.ui.navigation

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.suvam.scancraft.ui.screens.about.AboutDeveloperScreen
import com.suvam.scancraft.ui.screens.about.AppInfoScreen
import com.suvam.scancraft.ui.screens.container.ContainerDetailScreen
import com.suvam.scancraft.ui.screens.home.HomeScreen
import com.suvam.scancraft.ui.screens.scanner.CameraScannerScreen
import com.suvam.scancraft.ui.screens.scanner.CropScreen
import com.suvam.scancraft.ui.screens.settings.SettingsScreen
import com.suvam.scancraft.ui.screens.tools.DocumentConvertScreen
import com.suvam.scancraft.ui.screens.tools.OcrScreen
import com.suvam.scancraft.ui.screens.tools.PdfCompressScreen
import com.suvam.scancraft.ui.screens.tools.PdfMergeScreen
import com.suvam.scancraft.ui.screens.tools.PdfReorderScreen
import com.suvam.scancraft.ui.screens.tools.PdfSplitScreen
import com.suvam.scancraft.ui.screens.tools.PdfWatermarkScreen
import com.suvam.scancraft.ui.screens.tools.QrScannerScreen
import com.suvam.scancraft.ui.screens.viewer.PageViewerScreen

@Composable
fun ScanCraftNavHost() {
    val navController = rememberNavController()
    val context = LocalContext.current

    NavHost(navController = navController, startDestination = Screen.Home.route) {
        composable(Screen.Home.route) {
            HomeScreen(
                onOpenContainer = { id -> navController.navigate(Screen.ContainerDetail.createRoute(id)) },
                onStartScan = { containerId, idMode ->
                    navController.navigate(Screen.Scanner.createRoute(containerId = containerId, idMode = idMode))
                },
                onOpenTool = { route -> navController.navigate(route) },
                onOpenSettings = { section -> navController.navigate(Screen.Settings.createRoute(section)) },
                onOpenAboutDeveloper = { navController.navigate(Screen.AboutDeveloper.route) },
                onOpenAppInfo = { navController.navigate(Screen.AppInfo.route) },
                onExitApp = { (context as? Activity)?.finish() }
            )
        }

        composable(
            route = Screen.Scanner.route,
            arguments = listOf(
                navArgument("containerId") { type = NavType.StringType; defaultValue = "" },
                navArgument("replacePageId") { type = NavType.StringType; defaultValue = "" },
                navArgument("idMode") { type = NavType.BoolType; defaultValue = false }
            )
        ) { entry ->
            val containerId = entry.arguments?.getString("containerId")?.takeIf { it.isNotBlank() }
            val replacePageId = entry.arguments?.getString("replacePageId")?.takeIf { it.isNotBlank() }
            val idMode = entry.arguments?.getBoolean("idMode") ?: false
            CameraScannerScreen(
                initialContainerId = containerId,
                replacePageId = replacePageId,
                idCardMode = idMode,
                onBack = { navController.popBackStack() },
                onFinishToContainer = { cid ->
                    navController.navigate(Screen.ContainerDetail.createRoute(cid)) {
                        popUpTo(Screen.Home.route)
                    }
                },
                onOpenCrop = { pid -> navController.navigate(Screen.CropPage.createRoute(pid)) }
            )
        }

        composable(
            route = Screen.ContainerDetail.route,
            arguments = listOf(navArgument("containerId") { type = NavType.StringType })
        ) { entry ->
            val cid = entry.arguments?.getString("containerId") ?: return@composable
            ContainerDetailScreen(
                containerId = cid,
                onBack = { navController.popBackStack() },
                onAddFromCamera = { navController.navigate(Screen.Scanner.createRoute(containerId = cid)) },
                onOpenPage = { pageId -> navController.navigate(Screen.PageViewer.createRoute(cid, pageId)) },
                onRecropPage = { pageId -> navController.navigate(Screen.CropPage.createRoute(pageId)) },
                onRetakePage = { pageId -> navController.navigate(Screen.Scanner.createRoute(containerId = cid, replacePageId = pageId)) },
                onOpenOcr = { pageId -> navController.navigate(Screen.Ocr.createRoute(pageId)) }
            )
        }

        composable(
            route = Screen.PageViewer.route,
            arguments = listOf(
                navArgument("containerId") { type = NavType.StringType },
                navArgument("pageId") { type = NavType.StringType }
            )
        ) { entry ->
            val cid = entry.arguments?.getString("containerId") ?: return@composable
            val pid = entry.arguments?.getString("pageId") ?: return@composable
            PageViewerScreen(
                containerId = cid,
                initialPageId = pid,
                onBack = { navController.popBackStack() },
                onCrop = { pageId -> navController.navigate(Screen.CropPage.createRoute(pageId)) },
                onRetake = { pageId -> navController.navigate(Screen.Scanner.createRoute(containerId = cid, replacePageId = pageId)) },
                onOpenOcr = { pageId -> navController.navigate(Screen.Ocr.createRoute(pageId)) }
            )
        }

        composable(
            route = Screen.CropPage.route,
            arguments = listOf(navArgument("pageId") { type = NavType.StringType })
        ) { entry ->
            val pid = entry.arguments?.getString("pageId") ?: return@composable
            CropScreen(pageId = pid, onBack = { navController.popBackStack() })
        }

        composable(
            route = Screen.Ocr.route,
            arguments = listOf(navArgument("pageId") { type = NavType.StringType; defaultValue = "" })
        ) { entry ->
            val pid = entry.arguments?.getString("pageId")?.takeIf { it.isNotBlank() }
            OcrScreen(pageId = pid, onBack = { navController.popBackStack() })
        }

        composable(Screen.PdfMerge.route) { PdfMergeScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.PdfSplit.route) { PdfSplitScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.PdfReorder.route) { PdfReorderScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.PdfWatermark.route) { PdfWatermarkScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.PdfCompress.route) { PdfCompressScreen(onBack = { navController.popBackStack() }) }
        composable(
            route = Screen.Convert.route,
            arguments = listOf(navArgument("mode") { type = NavType.StringType })
        ) { entry ->
            val mode = entry.arguments?.getString("mode") ?: "PDF_TO_WORD"
            DocumentConvertScreen(mode = mode, onBack = { navController.popBackStack() })
        }
        composable(Screen.QrScanner.route) { QrScannerScreen(onBack = { navController.popBackStack() }) }

        composable(
            route = Screen.Settings.route,
            arguments = listOf(navArgument("section") { type = NavType.StringType; defaultValue = "all" })
        ) { entry ->
            val section = entry.arguments?.getString("section") ?: "all"
            SettingsScreen(initialSection = section, onBack = { navController.popBackStack() })
        }
        composable(Screen.AboutDeveloper.route) { AboutDeveloperScreen(onBack = { navController.popBackStack() }) }
        composable(Screen.AppInfo.route) { AppInfoScreen(onBack = { navController.popBackStack() }) }
    }
}
