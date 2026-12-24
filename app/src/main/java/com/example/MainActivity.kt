package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.PdfPagePickerDialog
import com.example.ui.screens.DatabaseScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.HomeFilterMode
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PassportWorkbenchScreen
import com.example.ui.screens.PdfToJpgScreen
import com.example.ui.screens.PdfUtilityToolScreen
import com.example.ui.screens.PhotoResizerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SignatureCropScreen
import com.example.ui.screens.SignatureResizerScreen
import com.example.ui.theme.SnapIDStudioTheme
import com.example.viewmodel.ImportTarget
import com.example.viewmodel.StudioViewModel

private data class TopTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopTabs = listOf(
    TopTab("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    TopTab("tab_photo", "Photo", Icons.Filled.Badge, Icons.Outlined.Badge),
    TopTab("tab_signature", "Signature", Icons.Filled.Draw, Icons.Outlined.Draw),
    TopTab("export", "Export", Icons.Filled.Folder, Icons.Outlined.Folder),
    TopTab("database", "DB", Icons.Filled.Storage, Icons.Outlined.Storage)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: StudioViewModel = viewModel()
            val prefs by vm.preferences.collectAsStateWithLifecycle()

            SnapIDStudioTheme(preferences = prefs) {
                DLResizeApp(vm)
            }
        }
    }
}

@Composable
private fun DLResizeApp(vm: StudioViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "home"
    val showChrome = currentRoute in TopTabs.map { it.route }

    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val jobs by vm.allJobs.collectAsStateWithLifecycle()
    val totalJobCount by vm.totalJobCount.collectAsStateWithLifecycle()
    val verifiedCount by vm.verifiedCount.collectAsStateWithLifecycle()
    val storageStats by vm.storageStats.collectAsStateWithLifecycle()
    val latestSigCrop by vm.latestSignatureCrop.collectAsStateWithLifecycle()
    val snackbarMessage by vm.snackbarMessage.collectAsStateWithLifecycle()
    val pendingPdf by vm.pendingPdf.collectAsStateWithLifecycle()

    val photoResizerState by vm.photoResizer.collectAsStateWithLifecycle()
    val photoEditingState by vm.photoEditing.collectAsStateWithLifecycle()
    val sigCropState by vm.signatureCrop.collectAsStateWithLifecycle()
    val sigResizerState by vm.signatureResizer.collectAsStateWithLifecycle()
    val passportEditorState by vm.passportEditor.collectAsStateWithLifecycle()
    val pdfToJpgState by vm.pdfToJpg.collectAsStateWithLifecycle()
    val utilityToolState by vm.utilityTool.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearSnackbar()
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo("home") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (showChrome && currentRoute != "database" && currentRoute != "export") {
                    FloatingActionButton(
                        onClick = { navigateTo("passport_editor") },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("fab_quick_passport")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPasteGo,
                            contentDescription = "Open Passport Photo Editor",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo("home") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize().weight(1f)) {
                    NavHost(navController = navController, startDestination = "home") {
                        composable("home") {
                            HomeScreen(
                                filterMode = HomeFilterMode.ALL,
                                totalJobCount = totalJobCount,
                                verifiedCount = verifiedCount,
                                onNavigate = navigateTo,
                                onOpenSettings = { navigateTo("settings") }
                            )
                        }
                        composable("tab_photo") {
                            HomeScreen(
                                filterMode = HomeFilterMode.PHOTO,
                                totalJobCount = totalJobCount,
                                verifiedCount = verifiedCount,
                                onNavigate = navigateTo,
                                onOpenSettings = { navigateTo("settings") }
                            )
                        }
                        composable("tab_signature") {
                            HomeScreen(
                                filterMode = HomeFilterMode.SIGNATURE,
                                totalJobCount = totalJobCount,
                                verifiedCount = verifiedCount,
                                onNavigate = navigateTo,
                                onOpenSettings = { navigateTo("settings") }
                            )
                        }
                        composable("export") {
                            ExportScreen(
                                jobs = jobs,
                                storageStats = storageStats,
                                onDownloadAgain = { vm.downloadExportAgain(it) },
                                onSaveToCustomUri = { job, uri -> vm.saveExportToCustomUri(job, uri) },
                                onShareJob = { vm.shareExportedJob(it) },
                                onDeleteJob = { vm.deleteJob(it) },
                                onOpenSettings = { navigateTo("settings") }
                            )
                        }
                        composable("database") {
                            DatabaseScreen(
                                jobs = jobs,
                                verifiedCount = verifiedCount,
                                storageStats = storageStats,
                                onRefreshStats = { vm.refreshStorageStats() },
                                onDeleteJob = { vm.deleteJob(it) },
                                onClearAllJobs = { vm.clearAllJobs() },
                                onClearTempCache = { vm.clearTempCache() },
                                onShareLogs = { vm.shareDiagnosticLogs() },
                                onOpenSettings = { navigateTo("settings") }
                            )
                        }
                        composable("photo_resizer") {
                            PhotoResizerScreen(
                                state = photoResizerState,
                                onPickUri = { vm.importUriForTarget(it, ImportTarget.PHOTO_RESIZER) },
                                onSave = { vm.savePhotoResizerExport() },
                                onShare = { vm.shareCurrentPhotoResizer() },
                                onSendToPhotoEditing = {
                                    if (vm.sendCurrentPhotoToPhotoEditing()) {
                                        navigateTo("photo_editing")
                                    }
                                },
                                onReset = { vm.resetPhotoResizer() },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("photo_editing") {
                            PassportWorkbenchScreen(
                                isPassportMode = false,
                                state = photoEditingState,
                                onPickUri = { uri ->
                                    vm.importUriForTarget(uri, ImportTarget.PHOTO_EDITING)
                                },
                                onPickPdfDirect = { uri ->
                                    vm.loadPdfIntoConverter(uri)
                                    navigateTo("pdf_to_jpg")
                                },
                                onToggleBgRemoval = { vm.updateWorkbenchToggleBgRemoval(false, it) },
                                onSelectBgColor = { vm.updateWorkbenchBackgroundColor(false, it) },
                                onBgMatchChange = { vm.updateWorkbenchBgMatch(false, it) },
                                onCropChange = { z, x, y -> vm.updateWorkbenchCrop(false, z, x, y) },
                                onEdgeCropChange = { vm.updateWorkbenchEdgeCrop(false, it) },
                                onResetCrop = { vm.resetWorkbenchCrop(false) },
                                onAutoAlign = { vm.autoAlignWorkbench(false) },
                                onEnhancementChange = { vm.updateWorkbenchEnhancement(false, it) },
                                onToggleGrid = { vm.toggleWorkbenchGrid(false) },
                                onToggleBeforeAfter = { vm.toggleWorkbenchBeforeAfter(false) },
                                onToggleStrict19Kb = { vm.toggleWorkbenchStrict19Kb(false, it) },
                                onSave = { vm.saveWorkbenchExport(false) },
                                onShare = { vm.shareCurrentWorkbench(false) },
                                onSendToResizer = {
                                    if (vm.sendEditedPhotoToResizer(false)) {
                                        navigateTo("photo_resizer")
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("passport_editor") {
                            PassportWorkbenchScreen(
                                isPassportMode = true,
                                state = passportEditorState,
                                onPickUri = { vm.importUriForTarget(it, ImportTarget.PASSPORT_EDITOR) },
                                onToggleBgRemoval = { vm.updateWorkbenchToggleBgRemoval(true, it) },
                                onSelectBgColor = { vm.updateWorkbenchBackgroundColor(true, it) },
                                onBgMatchChange = { vm.updateWorkbenchBgMatch(true, it) },
                                onCropChange = { z, x, y -> vm.updateWorkbenchCrop(true, z, x, y) },
                                onEdgeCropChange = { vm.updateWorkbenchEdgeCrop(true, it) },
                                onResetCrop = { vm.resetWorkbenchCrop(true) },
                                onAutoAlign = { vm.autoAlignWorkbench(true) },
                                onEnhancementChange = { vm.updateWorkbenchEnhancement(true, it) },
                                onToggleGrid = { vm.toggleWorkbenchGrid(true) },
                                onToggleBeforeAfter = { vm.toggleWorkbenchBeforeAfter(true) },
                                onToggleStrict19Kb = { vm.toggleWorkbenchStrict19Kb(true, it) },
                                onSave = { vm.saveWorkbenchExport(true) },
                                onShare = { vm.shareCurrentWorkbench(true) },
                                onSendToResizer = {
                                    if (vm.sendEditedPhotoToResizer(true)) {
                                        navigateTo("photo_resizer")
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("signature_crop") {
                            SignatureCropScreen(
                                state = sigCropState,
                                onPickUri = { vm.importUriForTarget(it, ImportTarget.SIGNATURE_CROP) },
                                onAutoDetect = { vm.autoDetectSignatureCrop() },
                                onUpdateCropRect = { vm.updateSignatureCropRect(it) },
                                onToggleCleanPaper = { vm.toggleSignatureCleanPaper(it) },
                                onSave = { vm.saveCroppedSignatureExport() },
                                onShare = { vm.shareCurrentSignatureCrop() },
                                onSendToResizer = {
                                    if (vm.sendCurrentCropToSignatureResizer()) {
                                        navigateTo("signature_resizer")
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("signature_resizer") {
                            SignatureResizerScreen(
                                state = sigResizerState,
                                hasLastCrop = latestSigCrop != null,
                                onPickUri = { vm.importUriForTarget(it, ImportTarget.SIGNATURE_RESIZER) },
                                onUseLastCrop = { vm.useLastSavedSignatureCrop() },
                                onToggleAspectFit = { vm.toggleSignatureFillMode(it) },
                                onSave = { vm.saveSignatureResizerExport() },
                                onShare = { vm.shareCurrentSignatureResizer() },
                                onReset = { vm.resetSignatureResizer() },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("pdf_to_jpg") {
                            PdfToJpgScreen(
                                state = pdfToJpgState,
                                onPickPdfUri = { vm.loadPdfIntoConverter(it) },
                                onTogglePageSelected = { vm.togglePdfPageSelected(it) },
                                onSetAllSelected = { vm.setAllPdfPagesSelected(it) },
                                onSelectPreset = { vm.setPdfRenderPreset(it) },
                                onConvertSelected = { vm.convertSelectedPdfPages() },
                                onConvertAll = { vm.convertAllPdfPages() },
                                onDownloadPage = { vm.downloadConvertedPdfPage(it) },
                                onDownloadAll = { vm.downloadAllConvertedPdfPages() },
                                onSharePage = { vm.shareConvertedPdfPage(it) },
                                onOpenPreview = { vm.openPdfPagePreview(it) },
                                onSendToPhotoEditing = { idx ->
                                    if (vm.sendPdfPageToPhotoEditing(idx)) {
                                        navigateTo("photo_editing")
                                    }
                                },
                                onSendToPhotoResizer = { idx ->
                                    if (vm.sendPdfPageToPhotoResizer(idx)) {
                                        navigateTo("photo_resizer")
                                    }
                                },
                                onSendToSignatureCrop = { idx ->
                                    if (vm.sendPdfPageToSignatureCrop(idx)) {
                                        navigateTo("signature_crop")
                                    }
                                },
                                onOpenUtilityTool = { tool ->
                                    if (vm.openUtilityToolFromPdfResults(tool)) {
                                        navigateTo("pdf_utility_tool")
                                    }
                                },
                                onReset = { vm.resetPdfToJpg() },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("pdf_utility_tool") {
                            PdfUtilityToolScreen(
                                state = utilityToolState,
                                onAddImages = { vm.addImagesToUtilityTool(it) },
                                onRemoveSourceImage = { vm.removeUtilitySourceImage(it) },
                                onQualityChange = { vm.updateUtilityQuality(it) },
                                onCompressToTargetKb = { vm.compressUtilityToTargetKb(it) },
                                onApplyResize = { w, h -> vm.applyUtilityResize(w, h) },
                                onToggleLockAspect = { vm.toggleUtilityLockAspect(it) },
                                onToggleMergeVertical = { vm.toggleUtilityMergeVertical(it) },
                                onMergeSpacingChange = { vm.updateUtilityMergeSpacing(it) },
                                onCropRectChange = { vm.updateUtilityCropRect(it) },
                                onCropRectLiveChange = { vm.updateUtilityCropRectLive(it) },
                                onCropRectCommit = { vm.commitUtilityCrop(it) },
                                onSetCropAspect = { vm.setUtilityCropAspect(it) },
                                onRotate90 = { vm.rotateUtility90() },
                                onFlipHorizontal = { vm.flipUtilityHorizontal() },
                                onFlipVertical = { vm.flipUtilityVertical() },
                                onResetCrop = { vm.resetUtilityCrop() },
                                onRebuildPdf = { vm.rebuildUtilityPdf() },
                                onDownload = { vm.saveUtilityOutput() },
                                onShare = { vm.shareUtilityOutput() },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                preferences = prefs,
                                storageStats = storageStats,
                                onUpdatePreferences = { vm.updatePreferences(it) },
                                onResetTheme = { vm.resetThemePreferences() },
                                onShareLogs = { vm.shareDiagnosticLogs() },
                                onOpenDatabase = {
                                    navController.navigate("database") {
                                        popUpTo("home") { saveState = true }
                                        launchSingleTop = true
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }

        pendingPdf?.let { pending ->
            PdfPagePickerDialog(
                pending = pending,
                onSelectPage = { vm.confirmPdfPageSelection(it) },
                onDismiss = { vm.dismissPendingPdf() }
            )
        }
    }
}
