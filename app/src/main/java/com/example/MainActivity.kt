package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppScreen
import com.example.model.CaptureMode
import com.example.ui.HueLensViewModel
import com.example.ui.screens.CaptureScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProcessingScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.HueLensTheme
import com.example.util.ImageUtils

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            HueLensTheme {
                HueLensApp()
            }
        }
    }
}

@Composable
private fun HueLensApp(
    viewModel: HueLensViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var pendingCanvasUri by remember { mutableStateOf<Uri?>(null) }
    var pendingKeyUri by remember { mutableStateOf<Uri?>(null) }

    val canvasCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCanvasUri
        if (success && uri != null) {
            viewModel.onCanvasSelected(uri)
        }
    }

    val keyCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingKeyUri
        if (success && uri != null) {
            viewModel.onKeySelected(uri)
        }
    }

    val canvasPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onCanvasSelected(uri)
        }
    }

    val keyPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onKeySelected(uri)
        }
    }

    fun launchCanvasCamera() {
        val uri = ImageUtils.createCaptureUri(context, "canvas")
        pendingCanvasUri = uri
        canvasCameraLauncher.launch(uri)
    }

    fun launchKeyCamera() {
        val uri = ImageUtils.createCaptureUri(context, "colorkey")
        pendingKeyUri = uri
        keyCameraLauncher.launch(uri)
    }

    fun launchCanvasPicker() {
        canvasPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun launchKeyPicker() {
        keyPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Crossfade(
                targetState = state.currentScreen,
                animationSpec = tween(durationMillis = 260),
                label = "screen_crossfade"
            ) { screen ->
                when (screen) {
                    AppScreen.Home -> {
                        HomeScreen(
                            captureMode = state.captureMode,
                            samples = state.samples,
                            sampleThumbnails = state.sampleThumbnails,
                            errorMessage = state.errorMessage,
                            onSelectCaptureMode = viewModel::setCaptureMode,
                            onTakePhotoClick = ::launchCanvasCamera,
                            onPickPhotoClick = ::launchCanvasPicker,
                            onOpenSampleClick = viewModel::openSampleWorksheet,
                            onDismissError = viewModel::dismissError
                        )
                    }

                    AppScreen.Capture -> {
                        CaptureScreen(
                            captureMode = state.captureMode,
                            canvasBitmap = state.canvasPreviewBitmap,
                            keyBitmap = state.keyPreviewBitmap,
                            errorMessage = state.errorMessage,
                            onBack = viewModel::navigateBack,
                            onToggleSeparateKey = { separate ->
                                viewModel.setCaptureMode(
                                    if (separate) CaptureMode.SEPARATE_KEY else CaptureMode.SINGLE_SHEET
                                )
                            },
                            onCaptureCanvasCamera = ::launchCanvasCamera,
                            onPickCanvasGallery = ::launchCanvasPicker,
                            onCaptureKeyCamera = ::launchKeyCamera,
                            onPickKeyGallery = ::launchKeyPicker,
                            onAnalyzeClick = viewModel::startAnalysis,
                            onDismissError = viewModel::dismissError
                        )
                    }

                    AppScreen.Processing -> {
                        ProcessingScreen(
                            previewBitmap = state.canvasPreviewBitmap,
                            stage = state.processingStage,
                            progress = state.processingProgress,
                            onCancel = viewModel::cancelAnalysis
                        )
                    }

                    AppScreen.Studio -> {
                        val project = state.activeProject
                        if (project != null) {
                            StudioScreen(
                                project = project,
                                viewMode = state.studioViewMode,
                                splitFraction = state.splitFraction,
                                selectedSwatchNumber = state.selectedSwatchNumber,
                                canUndo = state.editHistory.isNotEmpty(),
                                isRecomputing = state.isRecomputingCv,
                                showCvSheet = state.showCvSheet,
                                editingSwatch = state.editingSwatch,
                                infoBanner = state.infoBanner,
                                onBack = viewModel::navigateBack,
                                onViewModeChange = viewModel::setStudioViewMode,
                                onSplitChange = viewModel::setSplitFraction,
                                onCanvasTap = viewModel::onCanvasTap,
                                onSelectSwatch = viewModel::selectSwatch,
                                onEditSwatch = viewModel::openSwatchEditor,
                                onApplySwatchEdit = viewModel::applySwatchEdit,
                                onDismissSwatchEditor = viewModel::closeSwatchEditor,
                                onUndo = viewModel::undoEdit,
                                onOpenCvSheet = { viewModel.setShowCvSheet(true) },
                                onDismissCvSheet = { viewModel.setShowCvSheet(false) },
                                onUpdateCvParams = viewModel::updateCvParameters,
                                onResetEdits = viewModel::resetEdits,
                                onShare = {
                                    ImageUtils.sharePreviewBitmap(
                                        context = context,
                                        bitmap = project.paintedBitmap,
                                        title = project.title
                                    )
                                },
                                onDismissInfoBanner = viewModel::dismissInfoBanner
                            )
                        }
                    }
                }
            }
        }
    }
}
