package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.StudioMode
import com.example.ui.components.EngineInfoSheet
import com.example.ui.components.StudioControlDeck
import com.example.ui.components.StudioHud
import com.example.ui.components.StudioViewport

@Composable
fun StudioScreen(viewModel: StudioViewModel = viewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }

  // Check initial camera permission state on launch.
  LaunchedEffect(Unit) {
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    viewModel.onCameraPermissionResult(granted)
  }

  // Runtime CAMERA permission launcher.
  val cameraPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.onCameraPermissionResult(granted)
    }

  // Zero-permission Android Photo Picker launcher.
  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        viewModel.loadPhotoFromUri(uri)
      }
    }

  // Show localized snackbar notifications.
  val msgRes = uiState.snackbarMessageRes
  LaunchedEffect(uiState.snackbarSeq, msgRes) {
    if (msgRes != null) {
      snackbarHostState.showSnackbar(context.getString(msgRes))
      viewModel.clearSnackbar()
    }
  }

  val onSelectMode: (StudioMode) -> Unit = { targetMode ->
    viewModel.setMode(targetMode)
    if (targetMode == StudioMode.CAMERA) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
          PackageManager.PERMISSION_GRANTED
      viewModel.onCameraPermissionResult(granted)
      if (!granted && !uiState.cameraPermissionDeniedOnce) {
        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
      }
    }
  }

  val onPickPhoto: () -> Unit = {
    photoPickerLauncher.launch(
      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    )
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = {
      SnackbarHost(hostState = snackbarHostState) { data ->
        Snackbar(
          snackbarData = data,
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          contentColor = MaterialTheme.colorScheme.onSurface,
        )
      }
    },
  ) { _ ->
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    ) {
      val isWideLayout = maxWidth >= 700.dp

      if (isWideLayout) {
        // Adaptive side-by-side layout for tablets/foldables.
        Row(modifier = Modifier.fillMaxSize()) {
          Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            StudioViewport(
              uiState = uiState,
              onAnalyzeFrame = viewModel::analyzeCameraFrame,
              onSplitPositionChange = viewModel::setSplitPosition,
              onRequestCameraPermission = {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
              },
              onSwitchToPhotoMode = { viewModel.setMode(StudioMode.PHOTO) },
            )
            StudioHud(
              mode = uiState.mode,
              engineStatus = uiState.engineStatus,
              showLandmarks = uiState.showLandmarks,
              detectedFacePoints = uiState.detectedFacePoints,
              fps = uiState.fps,
              frameTimeMs = uiState.frameTimeMs,
              onSelectMode = onSelectMode,
              onToggleLandmarks = viewModel::toggleLandmarks,
              onOpenEngineInfo = { viewModel.setShowEngineInfoSheet(true) },
              modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding(),
            )
          }

          Box(
            modifier =
              Modifier.width(360.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surface)
                .statusBarsPadding(),
            contentAlignment = Alignment.BottomCenter,
          ) {
            StudioControlDeck(
              mode = uiState.mode,
              activeTab = uiState.activeTab,
              filterParams = uiState.filterParams,
              selectedPresetId = uiState.selectedPresetId,
              isCompareMode = uiState.isCompareMode,
              isSaving = uiState.isSaving,
              isUsingSamplePhoto = uiState.isUsingSamplePhoto,
              onSelectTab = viewModel::setActiveTab,
              onUpdateParams = viewModel::updateFilterParams,
              onApplyPreset = viewModel::applyPreset,
              onResetFilters = viewModel::resetFilters,
              onToggleCompare = viewModel::toggleCompareMode,
              onHoldOriginalChange = viewModel::setHoldingOriginal,
              onPrimaryAction = viewModel::saveCurrentImage,
              onPickPhoto = onPickPhoto,
              onLoadSample = viewModel::loadSamplePortrait,
              onSwitchCamera = viewModel::switchCamera,
            )
          }
        }
      } else {
        // Handheld portrait vertical studio layout.
        Column(modifier = Modifier.fillMaxSize()) {
          Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            StudioViewport(
              uiState = uiState,
              onAnalyzeFrame = viewModel::analyzeCameraFrame,
              onSplitPositionChange = viewModel::setSplitPosition,
              onRequestCameraPermission = {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
              },
              onSwitchToPhotoMode = { viewModel.setMode(StudioMode.PHOTO) },
            )
            StudioHud(
              mode = uiState.mode,
              engineStatus = uiState.engineStatus,
              showLandmarks = uiState.showLandmarks,
              detectedFacePoints = uiState.detectedFacePoints,
              fps = uiState.fps,
              frameTimeMs = uiState.frameTimeMs,
              onSelectMode = onSelectMode,
              onToggleLandmarks = viewModel::toggleLandmarks,
              onOpenEngineInfo = { viewModel.setShowEngineInfoSheet(true) },
              modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 4.dp),
            )
          }

          StudioControlDeck(
            mode = uiState.mode,
            activeTab = uiState.activeTab,
            filterParams = uiState.filterParams,
            selectedPresetId = uiState.selectedPresetId,
            isCompareMode = uiState.isCompareMode,
            isSaving = uiState.isSaving,
            isUsingSamplePhoto = uiState.isUsingSamplePhoto,
            onSelectTab = viewModel::setActiveTab,
            onUpdateParams = viewModel::updateFilterParams,
            onApplyPreset = viewModel::applyPreset,
            onResetFilters = viewModel::resetFilters,
            onToggleCompare = viewModel::toggleCompareMode,
            onHoldOriginalChange = viewModel::setHoldingOriginal,
            onPrimaryAction = viewModel::saveCurrentImage,
            onPickPhoto = onPickPhoto,
            onLoadSample = viewModel::loadSamplePortrait,
            onSwitchCamera = viewModel::switchCamera,
          )
        }
      }
    }

    if (uiState.showEngineInfoSheet) {
      EngineInfoSheet(
        engineStatus = uiState.engineStatus,
        onDismiss = { viewModel.setShowEngineInfoSheet(false) },
      )
    }
  }
}
