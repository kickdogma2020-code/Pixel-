package com.example.ui.components

import android.graphics.Bitmap
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.EngineStatus
import com.example.data.StudioMode
import com.example.data.StudioUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.MintActive
import com.example.ui.theme.ObsidianDeep
import java.util.concurrent.Executors
import kotlin.math.min

@Composable
fun StudioViewport(
  uiState: StudioUiState,
  onAnalyzeFrame: (ImageProxy) -> Unit,
  onSplitPositionChange: (Float) -> Unit,
  onRequestCameraPermission: () -> Unit,
  onSwitchToPhotoMode: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(ObsidianDeep, MaterialTheme.colorScheme.background, ObsidianDeep)
          )
        )
        .testTag("studio_viewport")
  ) {
    // Invisible CameraX ImageAnalysis pipeline feeding GPUPixel live frames.
    if (uiState.mode == StudioMode.CAMERA && uiState.hasCameraPermission) {
      CameraAnalysisHost(isFrontCamera = uiState.isFrontCamera, onAnalyzeFrame = onAnalyzeFrame)
    }

    if (uiState.mode == StudioMode.CAMERA && !uiState.hasCameraPermission) {
      CameraPermissionCard(
        deniedOnce = uiState.cameraPermissionDeniedOnce,
        onGrantClick = onRequestCameraPermission,
        onOpenPhotoMode = onSwitchToPhotoMode,
        modifier = Modifier.align(Alignment.Center).padding(24.dp),
      )
    } else {
      val processed = uiState.currentProcessedBitmap
      val original = uiState.currentOriginalBitmap
      val showOriginalOnly = uiState.isHoldingOriginal && original != null

      val displayBitmap =
        when {
          showOriginalOnly -> original
          processed != null -> processed
          original != null -> original
          else -> null
        }

      if (displayBitmap != null) {
        val contentScale =
          if (uiState.mode == StudioMode.CAMERA) ContentScale.Crop else ContentScale.Fit

        Box(modifier = Modifier.fillMaxSize()) {
          val imageBitmap = remember(displayBitmap) { displayBitmap.asImageBitmap() }

          if (uiState.isCompareMode && original != null && !showOriginalOnly) {
            val originalImageBitmap = remember(original) { original.asImageBitmap() }
            CompareSplitCanvas(
              originalBitmap = originalImageBitmap,
              processedBitmap = imageBitmap,
              splitFraction = uiState.splitPosition,
              contentScale = contentScale,
              onSplitChange = onSplitPositionChange,
            )
          } else {
            Image(
              bitmap = imageBitmap,
              contentDescription = stringResource(R.string.cd_preview),
              contentScale = contentScale,
              modifier = Modifier.fillMaxSize(),
            )
          }

          if (uiState.showLandmarks && uiState.landmarks.isNotEmpty() && !showOriginalOnly) {
            LandmarkOverlayCanvas(
              landmarks = uiState.landmarks,
              bitmapWidth = displayBitmap.width,
              bitmapHeight = displayBitmap.height,
              contentScale = contentScale,
              modifier = Modifier.fillMaxSize(),
            )
          }

          // Top/Bottom subtle studio vignette for legible HUD overlays.
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(140.dp)
                .align(Alignment.TopCenter)
                .background(
                  Brush.verticalGradient(
                    colors = listOf(ObsidianDeep.copy(alpha = 0.72f), Color.Transparent)
                  )
                )
          )
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(96.dp)
                .align(Alignment.BottomCenter)
                .background(
                  Brush.verticalGradient(
                    colors = listOf(Color.Transparent, ObsidianDeep.copy(alpha = 0.65f))
                  )
                )
          )

          // Hold-to-compare badge
          AnimatedVisibility(
            visible = showOriginalOnly,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = ObsidianDeep.copy(alpha = 0.85f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
              Text(
                text = stringResource(R.string.compare_before).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
              )
            }
          }
        }
      } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 3.dp,
            modifier = Modifier.size(36.dp),
          )
        }
      }

      // Honest warning strip if device ABI doesn't match arm64-v8a/armeabi-v7a prebuilt AAR.
      AnimatedVisibility(
        visible = uiState.engineStatus is EngineStatus.UnsupportedAbi,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 14.dp),
      ) {
        val abiStatus = uiState.engineStatus as? EngineStatus.UnsupportedAbi
        if (abiStatus != null) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = ObsidianDeep.copy(alpha = 0.90f),
            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }

      // Subtle processing spinner when applying initial photo decode/detection.
      AnimatedVisibility(
        visible = uiState.isProcessingPhoto && uiState.mode == StudioMode.PHOTO,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.Center),
      ) {
        Surface(
          shape = CircleShape,
          color = ObsidianDeep.copy(alpha = 0.65f),
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
              color = MaterialTheme.colorScheme.primary,
              strokeWidth = 2.5.dp,
              modifier = Modifier.size(24.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CompareSplitCanvas(
  originalBitmap: androidx.compose.ui.graphics.ImageBitmap,
  processedBitmap: androidx.compose.ui.graphics.ImageBitmap,
  splitFraction: Float,
  contentScale: ContentScale,
  onSplitChange: (Float) -> Unit,
) {
  Box(
    modifier =
      Modifier.fillMaxSize()
        .pointerInput(Unit) {
          detectHorizontalDragGestures { change, _ ->
            change.consume()
            val next = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
            onSplitChange(next)
          }
        }
        .testTag("compare_split_area")
  ) {
    // Full processed image underneath
    Image(
      bitmap = processedBitmap,
      contentDescription = stringResource(R.string.compare_after),
      contentScale = contentScale,
      modifier = Modifier.fillMaxSize(),
    )

    // Left clipped original image
    Image(
      bitmap = originalBitmap,
      contentDescription = stringResource(R.string.compare_before),
      contentScale = contentScale,
      modifier =
        Modifier.fillMaxSize().drawWithContent {
          clipRect(left = 0f, top = 0f, right = size.width * splitFraction, bottom = size.height) {
            this@drawWithContent.drawContent()
          }
        },
    )

    // Crisp hairline divider + tactile thumb handle
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val maxW = maxWidth
      val maxH = maxHeight
      Canvas(modifier = Modifier.fillMaxSize()) {
        val splitX = size.width * splitFraction
        drawLine(
          color = Color.White.copy(alpha = 0.92f),
          start = Offset(splitX, 0f),
          end = Offset(splitX, size.height),
          strokeWidth = 2.dp.toPx(),
        )
        val handleCenter = Offset(splitX, size.height * 0.5f)
        drawCircle(
          color = ObsidianDeep.copy(alpha = 0.85f),
          radius = 19.dp.toPx(),
          center = handleCenter,
        )
        drawCircle(color = CoralPrimary, radius = 17.dp.toPx(), center = handleCenter)
        drawCircle(color = Color.White, radius = 15.dp.toPx(), center = handleCenter)
      }
      Icon(
        imageVector = Icons.Rounded.CompareArrows,
        contentDescription = stringResource(R.string.cd_compare_slider),
        tint = ObsidianDeep,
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
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        CompareChip(label = stringResource(R.string.compare_before))
        CompareChip(label = stringResource(R.string.compare_after))
      }
    }
  }
}

@Composable
private fun CompareChip(label: String) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = ObsidianDeep.copy(alpha = 0.72f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
  ) {
    Text(
      text = label.uppercase(),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

/**
 * Renders normalized [x, y] MarsFace keypoints returned by GPUPixel FaceDetector accurately
 * aligned with either [ContentScale.Fit] or [ContentScale.Crop].
 */
@Composable
private fun LandmarkOverlayCanvas(
  landmarks: FloatArray,
  bitmapWidth: Int,
  bitmapHeight: Int,
  contentScale: ContentScale,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    if (bitmapWidth <= 0 || bitmapHeight <= 0 || landmarks.size < 2) return@Canvas
    val canvasW = size.width
    val canvasH = size.height
    val imgAspect = bitmapWidth.toFloat() / bitmapHeight.toFloat()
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
      val scale = min(canvasW / bitmapWidth.toFloat(), canvasH / bitmapHeight.toFloat())
      val w = bitmapWidth * scale
      val h = bitmapHeight * scale
      drawSize = Size(w, h)
      offsetX = (canvasW - w) / 2f
      offsetY = (canvasH - h) / 2f
    }

    val pointCount = landmarks.size / 2
    val haloRadius = 3.2.dp.toPx()
    val dotRadius = 1.6.dp.toPx()

    // Subtle soft glow points for MarsFace keypoints
    for (i in 0 until pointCount) {
      val nx = landmarks[i * 2]
      val ny = landmarks[i * 2 + 1]
      if (nx !in 0f..1f || ny !in 0f..1f) continue
      val px = offsetX + nx * drawSize.width
      val py = offsetY + ny * drawSize.height
      drawCircle(color = MintActive.copy(alpha = 0.25f), radius = haloRadius, center = Offset(px, py))
      drawCircle(color = MintActive.copy(alpha = 0.92f), radius = dotRadius, center = Offset(px, py))
    }
  }
}

@Composable
private fun CameraAnalysisHost(
  isFrontCamera: Boolean,
  onAnalyzeFrame: (ImageProxy) -> Unit,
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

      provider.bindToLifecycle(lifecycleOwner, selector, analysis)
    } catch (_: Exception) {
      // Gracefully ignore camera bind errors on emulators without matching lens.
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
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(64.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.CameraAlt,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(30.dp),
          )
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
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("grant_camera_button"),
        shape = RoundedCornerShape(14.dp),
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
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_photo_mode_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Icon(
          imageVector = Icons.Rounded.PhotoLibrary,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
          text = stringResource(R.string.action_open_photo_mode),
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}
