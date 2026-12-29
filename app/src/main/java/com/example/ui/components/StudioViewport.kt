package com.example.ui.components

import android.app.Activity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.EngineStatus
import com.example.data.StudioMode
import com.example.data.StudioUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.GlassScrim
import com.example.ui.theme.GlassScrimDeep
import com.example.ui.theme.HairlineGold
import com.example.ui.theme.HairlineIvory
import com.example.ui.theme.MintActive
import com.example.ui.theme.ObsidianDeep
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlinx.coroutines.delay

@Composable
fun StudioViewport(
  uiState: StudioUiState,
  onAnalyzeFrame: (ImageProxy) -> Unit,
  onSplitPositionChange: (Float) -> Unit,
  onZoomChange: (Float) -> Unit,
  onCancelCountdown: () -> Unit,
  onRequestCameraPermission: () -> Unit,
  onSwitchToPhotoMode: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  var boundCamera by remember { mutableStateOf<Camera?>(null) }
  var focusPoint by remember { mutableStateOf<Offset?>(null) }
  var showZoomPill by remember { mutableStateOf(false) }

  // Temporarily boost screen brightness for selfie flash illumination.
  LaunchedEffect(uiState.isSelfieFlashActive) {
    val window = (context as? Activity)?.window ?: return@LaunchedEffect
    val lp = window.attributes
    lp.screenBrightness = if (uiState.isSelfieFlashActive) 1.0f else -1.0f
    window.attributes = lp
  }

  // Toggle hardware rear torch when flash is enabled on the back camera.
  LaunchedEffect(boundCamera, uiState.isFlashEnabled, uiState.isFrontCamera, uiState.mode) {
    val cam = boundCamera ?: return@LaunchedEffect
    try {
      val enableTorch =
        uiState.mode == StudioMode.CAMERA && !uiState.isFrontCamera && uiState.isFlashEnabled
      if (cam.cameraInfo.hasFlashUnit()) {
        cam.cameraControl.enableTorch(enableTorch)
      }
    } catch (_: Exception) {}
  }

  // Auto-hide focus ring.
  LaunchedEffect(focusPoint) {
    if (focusPoint != null) {
      delay(950L)
      focusPoint = null
    }
  }

  // Auto-hide zoom pill after gesture settles.
  LaunchedEffect(uiState.zoomRatio) {
    if (uiState.zoomRatio > 1.02f) {
      showZoomPill = true
      delay(1400L)
      showZoomPill = false
    } else {
      showZoomPill = false
    }
  }

  // Haptic tick on each countdown second.
  LaunchedEffect(uiState.countdownRemaining) {
    if (uiState.countdownRemaining > 0) {
      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.radialGradient(
            colors =
              listOf(
                MaterialTheme.colorScheme.surfaceContainer,
                MaterialTheme.colorScheme.background,
                ObsidianDeep,
              )
          )
        )
        .testTag("studio_viewport")
  ) {
    if (uiState.mode == StudioMode.CAMERA && uiState.hasCameraPermission) {
      CameraAnalysisHost(
        isFrontCamera = uiState.isFrontCamera,
        onAnalyzeFrame = onAnalyzeFrame,
        onCameraBound = { boundCamera = it },
      )
    } else {
      boundCamera = null
    }

    if (uiState.mode == StudioMode.CAMERA && !uiState.hasCameraPermission) {
      CameraPermissionCard(
        deniedOnce = uiState.cameraPermissionDeniedOnce,
        onGrantClick = onRequestCameraPermission,
        onOpenPhotoMode = onSwitchToPhotoMode,
        modifier = Modifier.align(Alignment.Center).padding(24.dp),
      )
    } else {
      val processed = uiState.currentProcessedFrame
      val original = uiState.currentOriginalFrame
      val activeFrame = processed ?: original
      val showOriginalOnly = uiState.isHoldingOriginal && original != null

      if (activeFrame != null) {
        val contentScale =
          if (uiState.mode == StudioMode.CAMERA) ContentScale.Crop else ContentScale.Fit

        Box(modifier = Modifier.fillMaxSize()) {
          GPUPixelGLViewport(
            processedFrame = processed,
            originalFrame = original,
            contentScale = contentScale,
            isCompareMode = uiState.isCompareMode,
            isHoldingOriginal = showOriginalOnly,
            splitFraction = uiState.splitPosition,
            colorGrade = uiState.filterParams.colorGrade,
            modifier = Modifier.fillMaxSize(),
          )

          // Camera pinch-to-zoom & tap-to-focus gesture layer (disabled during split compare drag).
          if (uiState.mode == StudioMode.CAMERA && !uiState.isCompareMode) {
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .pointerInput(boundCamera) {
                    detectTransformGestures { _, _, zoom, _ ->
                      val cam = boundCamera ?: return@detectTransformGestures
                      val zoomState = cam.cameraInfo.zoomState.value ?: return@detectTransformGestures
                      val next =
                        (zoomState.zoomRatio * zoom).coerceIn(
                          zoomState.minZoomRatio,
                          zoomState.maxZoomRatio,
                        )
                      cam.cameraControl.setZoomRatio(next)
                      onZoomChange(next)
                    }
                  }
                  .pointerInput(boundCamera) {
                    detectTapGestures { offset ->
                      val cam = boundCamera ?: return@detectTapGestures
                      focusPoint = offset
                      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      try {
                        val factory =
                          SurfaceOrientedMeteringPointFactory(
                            size.width.toFloat().coerceAtLeast(1f),
                            size.height.toFloat().coerceAtLeast(1f),
                          )
                        val pt = factory.createPoint(offset.x, offset.y)
                        val action =
                          FocusMeteringAction.Builder(
                              pt,
                              FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                            )
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        cam.cameraControl.startFocusAndMetering(action)
                      } catch (_: Exception) {}
                    }
                  }
            )
          }

          // Delicate optical viewfinder corner brackets in camera mode
          if (uiState.mode == StudioMode.CAMERA && !uiState.isCompareMode && !showOriginalOnly) {
            OpticalFrameBrackets(
              modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 104.dp)
            )
          }

          if (uiState.isCompareMode && !showOriginalOnly) {
            CompareSplitOverlay(
              splitFraction = uiState.splitPosition,
              onSplitChange = onSplitPositionChange,
              modifier = Modifier.fillMaxSize(),
            )
          }

          if (uiState.showLandmarks && uiState.landmarks.isNotEmpty() && !showOriginalOnly) {
            LandmarkOverlayCanvas(
              landmarks = uiState.landmarks,
              frameWidth = activeFrame.width,
              frameHeight = activeFrame.height,
              contentScale = contentScale,
              modifier = Modifier.fillMaxSize(),
            )
          }

          // Optical tap-to-focus bracket reticle
          val ringOffset = focusPoint
          if (ringOffset != null) {
            OpticalFocusReticle(center = ringOffset)
          }

          // Top/Bottom subtle studio vignette for legible HUD overlays.
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(148.dp)
                .align(Alignment.TopCenter)
                .background(
                  Brush.verticalGradient(
                    colors = listOf(ObsidianDeep.copy(alpha = 0.80f), Color.Transparent)
                  )
                )
          )
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(104.dp)
                .align(Alignment.BottomCenter)
                .background(
                  Brush.verticalGradient(
                    colors = listOf(Color.Transparent, ObsidianDeep.copy(alpha = 0.72f))
                  )
                )
          )

          // Zoom pill badge
          AnimatedVisibility(
            visible = showZoomPill && uiState.mode == StudioMode.CAMERA,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = GlassScrim,
              border = BorderStroke(0.75.dp, HairlineGold),
            ) {
              Text(
                text = String.format(Locale.US, "%.1f×", uiState.zoomRatio),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
              )
            }
          }

          // Hold-to-compare badge
          AnimatedVisibility(
            visible = showOriginalOnly,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = GlassScrimDeep,
              border = BorderStroke(0.75.dp, HairlineGold),
            ) {
              Text(
                text = stringResource(R.string.compare_before).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
              )
            }
          }
        }
      } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Box(
            modifier =
              Modifier.size(88.dp)
                .background(
                  Brush.radialGradient(
                    colors = listOf(CoralPrimary.copy(alpha = 0.16f), Color.Transparent)
                  )
                ),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(
              color = MaterialTheme.colorScheme.primary,
              trackColor = HairlineIvory,
              strokeWidth = 2.dp,
              modifier = Modifier.size(34.dp),
            )
          }
        }
      }

      // Countdown timer overlay
      AnimatedVisibility(
        visible = uiState.countdownRemaining > 0,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.Center),
      ) {
        Surface(
          shape = CircleShape,
          color = GlassScrimDeep,
          border = BorderStroke(1.25.dp, HairlineGold),
          modifier =
            Modifier.size(124.dp)
              .clickable(onClick = onCancelCountdown)
              .testTag("countdown_overlay"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
              drawCircle(
                color = CoralPrimary.copy(alpha = 0.25f),
                style = Stroke(width = 1.dp.toPx()),
              )
            }
            Text(
              text = uiState.countdownRemaining.toString(),
              style = MaterialTheme.typography.displaySmall.copy(fontSize = 56.sp),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      // Selfie warm-white screen flash overlay
      AnimatedVisibility(
        visible = uiState.isSelfieFlashActive,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFFFFF6EA).copy(alpha = 0.86f)))
      }

      // Brief shutter capture flash
      AnimatedVisibility(
        visible = uiState.isShutterFlashVisible,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.45f)))
      }

      AnimatedVisibility(
        visible = uiState.engineStatus is EngineStatus.UnsupportedAbi,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 14.dp),
      ) {
        val abiStatus = uiState.engineStatus as? EngineStatus.UnsupportedAbi
        if (abiStatus != null) {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = GlassScrimDeep,
            border = BorderStroke(0.75.dp, AmberWarning.copy(alpha = 0.45f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = AmberWarning,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = stringResource(R.string.engine_abi_warning, abiStatus.deviceAbis),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
              )
            }
          }
        }
      }

      AnimatedVisibility(
        visible = uiState.isProcessingPhoto && uiState.mode == StudioMode.PHOTO,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.Center),
      ) {
        Surface(
          shape = CircleShape,
          color = GlassScrimDeep,
          border = BorderStroke(0.75.dp, HairlineGold),
          modifier = Modifier.size(52.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
              color = MaterialTheme.colorScheme.primary,
              trackColor = HairlineIvory,
              strokeWidth = 2.dp,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun OpticalFrameBrackets(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val len = 16.dp.toPx()
    val stroke = 1.dp.toPx()
    val color = Color(0x52F6F3EC)
    val w = size.width
    val h = size.height

    // Top-left
    drawLine(color, Offset(0f, 0f), Offset(len, 0f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(color, Offset(0f, 0f), Offset(0f, len), strokeWidth = stroke, cap = StrokeCap.Round)
    // Top-right
    drawLine(color, Offset(w, 0f), Offset(w - len, 0f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(color, Offset(w, 0f), Offset(w, len), strokeWidth = stroke, cap = StrokeCap.Round)
    // Bottom-left
    drawLine(color, Offset(0f, h), Offset(len, h), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(color, Offset(0f, h), Offset(0f, h - len), strokeWidth = stroke, cap = StrokeCap.Round)
    // Bottom-right
    drawLine(color, Offset(w, h), Offset(w - len, h), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(color, Offset(w, h), Offset(w, h - len), strokeWidth = stroke, cap = StrokeCap.Round)
  }
}

@Composable
private fun OpticalFocusReticle(center: Offset) {
  val animScale = remember(center) { Animatable(1.32f) }
  LaunchedEffect(center) {
    animScale.animateTo(1f, animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f))
  }
  Canvas(modifier = Modifier.fillMaxSize()) {
    val half = 28.dp.toPx() * animScale.value
    val tick = 9.dp.toPx()
    val stroke = 1.5.dp.toPx()
    val gold = CoralPrimary.copy(alpha = 0.94f)
    val left = center.x - half
    val right = center.x + half
    val top = center.y - half
    val bottom = center.y + half

    drawLine(gold, Offset(left, top), Offset(left + tick, top), stroke, StrokeCap.Round)
    drawLine(gold, Offset(left, top), Offset(left, top + tick), stroke, StrokeCap.Round)
    drawLine(gold, Offset(right, top), Offset(right - tick, top), stroke, StrokeCap.Round)
    drawLine(gold, Offset(right, top), Offset(right, top + tick), stroke, StrokeCap.Round)
    drawLine(gold, Offset(left, bottom), Offset(left + tick, bottom), stroke, StrokeCap.Round)
    drawLine(gold, Offset(left, bottom), Offset(left, bottom - tick), stroke, StrokeCap.Round)
    drawLine(gold, Offset(right, bottom), Offset(right - tick, bottom), stroke, StrokeCap.Round)
    drawLine(gold, Offset(right, bottom), Offset(right, bottom - tick), stroke, StrokeCap.Round)

    drawCircle(color = gold, radius = 2.5.dp.toPx(), center = center)
  }
}

@Composable
private fun CompareSplitOverlay(
  splitFraction: Float,
  onSplitChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(
    modifier =
      modifier
        .pointerInput(Unit) {
          detectHorizontalDragGestures { change, _ ->
            change.consume()
            val next = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
            onSplitChange(next)
          }
        }
        .testTag("compare_split_area")
  ) {
    val maxW = maxWidth
    val maxH = maxHeight
    Canvas(modifier = Modifier.fillMaxSize()) {
      val splitX = size.width * splitFraction
      val handleCenter = Offset(splitX, size.height * 0.5f)
      // Razor-thin vertical champagne-gold split line
      drawLine(
        color = CoralPrimary.copy(alpha = 0.85f),
        start = Offset(splitX, 0f),
        end = Offset(splitX, size.height),
        strokeWidth = 1.25.dp.toPx(),
      )
      // Soft ambient halo behind thumb
      drawCircle(
        color = CoralPrimary.copy(alpha = 0.22f),
        radius = 25.dp.toPx(),
        center = handleCenter,
      )
      // Frosted obsidian handle with champagne ring
      drawCircle(
        color = GlassScrimDeep,
        radius = 19.dp.toPx(),
        center = handleCenter,
      )
      drawCircle(
        color = CoralPrimary,
        radius = 19.dp.toPx(),
        center = handleCenter,
        style = Stroke(width = 1.5.dp.toPx()),
      )
    }
    Icon(
      imageVector = Icons.Rounded.CompareArrows,
      contentDescription = stringResource(R.string.cd_compare_slider),
      tint = CoralPrimary,
      modifier =
        Modifier.padding(
            start = (maxW * splitFraction - 10.dp).coerceAtLeast(0.dp),
            top = (maxH * 0.5f - 10.dp).coerceAtLeast(0.dp),
          )
          .size(20.dp),
    )
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .align(Alignment.BottomCenter)
          .padding(horizontal = 16.dp, vertical = 16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      CompareChip(label = stringResource(R.string.compare_before))
      CompareChip(label = stringResource(R.string.compare_after))
    }
  }
}

@Composable
private fun CompareChip(label: String) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = GlassScrim,
    border = BorderStroke(0.75.dp, HairlineIvory),
  ) {
    Text(
      text = label.uppercase(),
      style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
    )
  }
}

@Composable
private fun LandmarkOverlayCanvas(
  landmarks: FloatArray,
  frameWidth: Int,
  frameHeight: Int,
  contentScale: ContentScale,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    if (frameWidth <= 0 || frameHeight <= 0 || landmarks.size < 2) return@Canvas
    val canvasW = size.width
    val canvasH = size.height
    val imgAspect = frameWidth.toFloat() / frameHeight.toFloat()
    val viewAspect = canvasW / canvasH

    val drawSize: Size
    val offsetX: Float
    val offsetY: Float
    if (contentScale == ContentScale.Crop) {
      if (imgAspect > viewAspect) {
        val w = canvasH * imgAspect
        drawSize = Size(w, canvasH)
        offsetX = (canvasW - w) / 2f
        offsetY = 0f
      } else {
        val h = canvasW / imgAspect
        drawSize = Size(canvasW, h)
        offsetX = 0f
        offsetY = (canvasH - h) / 2f
      }
    } else {
      val scale = min(canvasW / frameWidth.toFloat(), canvasH / frameHeight.toFloat())
      val w = frameWidth * scale
      val h = frameHeight * scale
      drawSize = Size(w, h)
      offsetX = (canvasW - w) / 2f
      offsetY = (canvasH - h) / 2f
    }

    val pointCount = landmarks.size / 2
    val haloRadius = 3.dp.toPx()
    val dotRadius = 1.4.dp.toPx()

    for (i in 0 until pointCount) {
      val nx = landmarks[i * 2]
      val ny = landmarks[i * 2 + 1]
      if (nx !in 0f..1f || ny !in 0f..1f) continue
      val px = offsetX + nx * drawSize.width
      val py = offsetY + ny * drawSize.height
      drawCircle(color = CoralPrimary.copy(alpha = 0.25f), radius = haloRadius, center = Offset(px, py))
      drawCircle(color = CoralPrimary.copy(alpha = 0.94f), radius = dotRadius, center = Offset(px, py))
    }
  }
}

@Composable
private fun CameraAnalysisHost(
  isFrontCamera: Boolean,
  onAnalyzeFrame: (ImageProxy) -> Unit,
  onCameraBound: (Camera?) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
  var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

  DisposableEffect(Unit) {
    val future = ProcessCameraProvider.getInstance(context)
    val mainExecutor = ContextCompat.getMainExecutor(context)
    future.addListener({ cameraProvider = future.get() }, mainExecutor)
    onDispose {
      cameraProvider?.unbindAll()
      onCameraBound(null)
      analysisExecutor.shutdown()
    }
  }

  LaunchedEffect(cameraProvider, isFrontCamera, lifecycleOwner) {
    val provider = cameraProvider ?: return@LaunchedEffect
    try {
      provider.unbindAll()
      val resolutionSelector =
        ResolutionSelector.Builder()
          .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
          .setResolutionStrategy(
            ResolutionStrategy(
              android.util.Size(640, 480),
              ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
            )
          )
          .build()

      val analysis =
        ImageAnalysis.Builder()
          .setResolutionSelector(resolutionSelector)
          .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
          .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
          .build()
          .also { it.setAnalyzer(analysisExecutor, onAnalyzeFrame) }

      val selector =
        if (isFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA
        else CameraSelector.DEFAULT_BACK_CAMERA

      val camera = provider.bindToLifecycle(lifecycleOwner, selector, analysis)
      onCameraBound(camera)
    } catch (_: Exception) {
      onCameraBound(null)
    }
  }
}

@Composable
private fun CameraPermissionCard(
  deniedOnce: Boolean,
  onGrantClick: () -> Unit,
  onOpenPhotoMode: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.widthIn(max = 360.dp),
    shape = RoundedCornerShape(28.dp),
    color = GlassScrimDeep,
    border = BorderStroke(0.75.dp, HairlineIvory),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 26.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(
        modifier =
          Modifier.size(84.dp)
            .background(
              Brush.radialGradient(
                colors = listOf(CoralPrimary.copy(alpha = 0.24f), Color.Transparent)
              )
            ),
        contentAlignment = Alignment.Center,
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primaryContainer,
          border = BorderStroke(1.dp, HairlineGold),
          modifier = Modifier.size(62.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.CameraAlt,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(28.dp),
            )
          }
        }
      }
      Text(
        text = stringResource(R.string.camera_permission_title),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Text(
        text =
          if (deniedOnce) stringResource(R.string.camera_denied_hint)
          else stringResource(R.string.camera_permission_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Button(
        onClick = onGrantClick,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("grant_camera_button"),
        shape = RoundedCornerShape(999.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      ) {
        Text(
          text = stringResource(R.string.action_grant_camera),
          style = MaterialTheme.typography.labelLarge,
        )
      }
      OutlinedButton(
        onClick = onOpenPhotoMode,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("open_photo_mode_button"),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(0.75.dp, HairlineIvory),
      ) {
        Icon(
          imageVector = Icons.Rounded.PhotoLibrary,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
          tint = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
          text = stringResource(R.string.action_open_photo_mode),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}
