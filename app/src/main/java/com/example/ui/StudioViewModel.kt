package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.BeautyPreset
import com.example.data.ControlTab
import com.example.data.CustomPreset
import com.example.data.EngineStatus
import com.example.data.FilterParams
import com.example.data.PreferencesRepository
import com.example.data.RgbaFrame
import com.example.data.StudioMode
import com.example.data.StudioUiState
import com.example.engine.ColorGradeProcessor
import com.example.engine.GPUPixelEngine
import com.example.engine.ImageUtils
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class StudioViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val prefsRepo = PreferencesRepository(appContext)
  private val gpuExecutor = Executors.newSingleThreadExecutor { runnable ->
    Thread(runnable, "GPUPixel-GL-Thread").apply { isDaemon = true }
  }
  private val gpuDispatcher = gpuExecutor.asCoroutineDispatcher()
  private val engine = GPUPixelEngine(appContext)

  private val _uiState = MutableStateFlow(StudioUiState())
  val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

  private var currentPhotoUri: Uri? = null
  private var photoRgbaBytes: ByteArray? = null
  private var photoWidth: Int = 0
  private var photoHeight: Int = 0
  private var photoLandmarks: FloatArray = FloatArray(0)

  // Ping-pong dual reusable buffers for zero-allocation camera frame extraction.
  private val cameraBuffers = arrayOfNulls<ByteArray>(2)
  private var cameraBufferIdx = 0
  private var fallbackFlipBuffer: ByteArray = ByteArray(0)

  private val frameVersionSeq = AtomicLong(1L)
  private val isProcessingCameraFrame = AtomicBoolean(false)
  private var lastFrameTimestampNs: Long = 0L
  private var lastTelemetryUpdateMs: Long = 0L
  private var smoothedFps: Float = 0f
  private var photoRenderVersion: Long = 0L

  init {
    viewModelScope.launch {
      val stored = prefsRepo.preferencesFlow.first()
      _uiState.update {
        it.copy(
          filterParams = stored.filterParams,
          selectedPresetId = stored.selectedPresetId,
          showLandmarks = stored.showLandmarks,
          customPresets = stored.customPresets,
          lastSavedUri = stored.lastSavedUri,
        )
      }

      val status = withContext(gpuDispatcher) { engine.initialize() }
      _uiState.update { it.copy(engineStatus = status) }

      loadSamplePortrait()
    }
  }

  fun onCameraPermissionResult(granted: Boolean) {
    _uiState.update {
      it.copy(
        hasCameraPermission = granted,
        cameraPermissionDeniedOnce = if (!granted) true else it.cameraPermissionDeniedOnce,
      )
    }
  }

  fun setMode(mode: StudioMode) {
    val switchingToCamera = mode == StudioMode.CAMERA && _uiState.value.mode != StudioMode.CAMERA
    if (switchingToCamera) {
      smoothedFps = 0f
      lastFrameTimestampNs = 0L
      viewModelScope.launch { withContext(gpuDispatcher) { engine.resetTracking() } }
    }
    _uiState.update {
      it.copy(
        mode = mode,
        isHoldingOriginal = false,
        fps = if (mode == StudioMode.PHOTO) 0f else it.fps,
      )
    }
    if (mode == StudioMode.PHOTO && photoRgbaBytes != null) {
      requestPhotoReprocess()
    }
  }

  fun setActiveTab(tab: ControlTab) {
    _uiState.update { it.copy(activeTab = tab) }
  }

  fun updateFilterParams(transform: (FilterParams) -> FilterParams) {
    val previous = _uiState.value.filterParams
    val updated = transform(previous)
    val nativeChanged =
      updated.skinSmoothing != previous.skinSmoothing ||
        updated.whiteness != previous.whiteness ||
        updated.thinFace != previous.thinFace ||
        updated.bigEye != previous.bigEye ||
        updated.lipstick != previous.lipstick ||
        updated.blusher != previous.blusher ||
        updated.lipstickShadeId != previous.lipstickShadeId ||
        updated.blusherShadeId != previous.blusherShadeId
    _uiState.update { it.copy(filterParams = updated, selectedPresetId = null) }
    viewModelScope.launch { prefsRepo.saveFilterParams(updated, null) }
    if (_uiState.value.mode == StudioMode.PHOTO && nativeChanged) {
      requestPhotoReprocess()
    }
  }

  fun applyPreset(preset: BeautyPreset) {
    val previous = _uiState.value.filterParams
    val updated = preset.params
    val nativeChanged =
      updated.skinSmoothing != previous.skinSmoothing ||
        updated.whiteness != previous.whiteness ||
        updated.thinFace != previous.thinFace ||
        updated.bigEye != previous.bigEye ||
        updated.lipstick != previous.lipstick ||
        updated.blusher != previous.blusher ||
        updated.lipstickShadeId != previous.lipstickShadeId ||
        updated.blusherShadeId != previous.blusherShadeId
    _uiState.update { it.copy(filterParams = updated, selectedPresetId = preset.id) }
    viewModelScope.launch { prefsRepo.saveFilterParams(updated, preset.id) }
    if (_uiState.value.mode == StudioMode.PHOTO && nativeChanged) {
      requestPhotoReprocess()
    }
  }

  fun applyCustomPreset(preset: CustomPreset) {
    val previous = _uiState.value.filterParams
    val updated = preset.params
    val nativeChanged =
      updated.skinSmoothing != previous.skinSmoothing ||
        updated.whiteness != previous.whiteness ||
        updated.thinFace != previous.thinFace ||
        updated.bigEye != previous.bigEye ||
        updated.lipstick != previous.lipstick ||
        updated.blusher != previous.blusher ||
        updated.lipstickShadeId != previous.lipstickShadeId ||
        updated.blusherShadeId != previous.blusherShadeId
    _uiState.update { it.copy(filterParams = updated, selectedPresetId = preset.id) }
    viewModelScope.launch { prefsRepo.saveFilterParams(updated, preset.id) }
    if (_uiState.value.mode == StudioMode.PHOTO && nativeChanged) {
      requestPhotoReprocess()
    }
  }

  fun saveCustomPreset(name: String) {
    val cleanName = name.trim().ifEmpty { appContext.getString(R.string.preset_default_name) }
    val newPreset =
      CustomPreset(
        id = "custom_${UUID.randomUUID()}",
        name = cleanName,
        params = _uiState.value.filterParams,
      )
    val updatedList = listOf(newPreset) + _uiState.value.customPresets
    _uiState.update {
      it.copy(
        customPresets = updatedList,
        selectedPresetId = newPreset.id,
        showSavePresetDialog = false,
      )
    }
    viewModelScope.launch {
      prefsRepo.saveCustomPresets(updatedList)
      prefsRepo.saveFilterParams(newPreset.params, newPreset.id)
    }
    emitSnackbar(R.string.preset_saved_msg)
  }

  fun renameCustomPreset(id: String, newName: String) {
    val cleanName = newName.trim()
    if (cleanName.isEmpty()) {
      _uiState.update { it.copy(presetToEdit = null) }
      return
    }
    val updatedList =
      _uiState.value.customPresets.map { if (it.id == id) it.copy(name = cleanName) else it }
    _uiState.update { it.copy(customPresets = updatedList, presetToEdit = null) }
    viewModelScope.launch { prefsRepo.saveCustomPresets(updatedList) }
  }

  fun deleteCustomPreset(id: String) {
    val updatedList = _uiState.value.customPresets.filterNot { it.id == id }
    _uiState.update {
      it.copy(
        customPresets = updatedList,
        selectedPresetId = if (it.selectedPresetId == id) null else it.selectedPresetId,
        presetToEdit = null,
      )
    }
    viewModelScope.launch { prefsRepo.saveCustomPresets(updatedList) }
    emitSnackbar(R.string.preset_deleted_msg)
  }

  fun setShowSavePresetDialog(show: Boolean) {
    _uiState.update { it.copy(showSavePresetDialog = show) }
  }

  fun setPresetToEdit(preset: CustomPreset?) {
    _uiState.update { it.copy(presetToEdit = preset) }
  }

  fun setShowSavedPreviewDialog(show: Boolean) {
    _uiState.update { it.copy(showSavedPreviewDialog = show) }
  }

  private var countdownJob: kotlinx.coroutines.Job? = null

  fun cycleTimer() {
    val next =
      when (_uiState.value.timerSeconds) {
        0 -> 3
        3 -> 5
        5 -> 10
        else -> 0
      }
    _uiState.update { it.copy(timerSeconds = next) }
  }

  fun toggleFlash() {
    _uiState.update { it.copy(isFlashEnabled = !it.isFlashEnabled) }
  }

  fun updateZoomRatio(ratio: Float) {
    _uiState.update { it.copy(zoomRatio = ratio) }
  }

  fun cancelCountdown() {
    countdownJob?.cancel()
    countdownJob = null
    _uiState.update { it.copy(countdownRemaining = 0, isSelfieFlashActive = false) }
  }

  fun triggerCaptureOrSave() {
    val state = _uiState.value
    if (state.isSaving) return
    if (state.countdownRemaining > 0) {
      cancelCountdown()
      return
    }
    if (state.mode == StudioMode.CAMERA && state.timerSeconds > 0) {
      countdownJob?.cancel()
      countdownJob =
        viewModelScope.launch {
          for (sec in state.timerSeconds downTo 1) {
            _uiState.update { it.copy(countdownRemaining = sec) }
            kotlinx.coroutines.delay(1000L)
          }
          _uiState.update { it.copy(countdownRemaining = 0) }
          performCaptureWithOptionalFlash()
        }
    } else if (state.mode == StudioMode.CAMERA) {
      viewModelScope.launch { performCaptureWithOptionalFlash() }
    } else {
      saveCurrentImage()
    }
  }

  private suspend fun performCaptureWithOptionalFlash() {
    val state = _uiState.value
    val useSelfieFlash = state.mode == StudioMode.CAMERA && state.isFrontCamera && state.isFlashEnabled
    if (useSelfieFlash) {
      _uiState.update { it.copy(isSelfieFlashActive = true) }
      kotlinx.coroutines.delay(240L)
    }
    _uiState.update { it.copy(isShutterFlashVisible = true) }
    saveCurrentImage()
    kotlinx.coroutines.delay(140L)
    _uiState.update { it.copy(isShutterFlashVisible = false, isSelfieFlashActive = false) }
  }

  fun resetFilters() {
    _uiState.update { it.copy(filterParams = FilterParams.ZERO, selectedPresetId = "original") }
    viewModelScope.launch { prefsRepo.saveFilterParams(FilterParams.ZERO, "original") }
    if (_uiState.value.mode == StudioMode.PHOTO) {
      requestPhotoReprocess()
    }
  }

  fun toggleLandmarks() {
    val next = !_uiState.value.showLandmarks
    _uiState.update { it.copy(showLandmarks = next) }
    viewModelScope.launch { prefsRepo.saveShowLandmarks(next) }
  }

  fun toggleCompareMode() {
    _uiState.update { it.copy(isCompareMode = !it.isCompareMode, isHoldingOriginal = false) }
  }

  fun setHoldingOriginal(holding: Boolean) {
    _uiState.update { it.copy(isHoldingOriginal = holding) }
  }

  fun setSplitPosition(fraction: Float) {
    _uiState.update { it.copy(splitPosition = fraction.coerceIn(0.05f, 0.95f)) }
  }

  fun switchCamera() {
    _uiState.update { it.copy(isFrontCamera = !it.isFrontCamera) }
    viewModelScope.launch { withContext(gpuDispatcher) { engine.resetTracking() } }
  }

  fun setShowEngineInfoSheet(show: Boolean) {
    _uiState.update { it.copy(showEngineInfoSheet = show) }
  }

  fun loadSamplePortrait() {
    currentPhotoUri = null
    viewModelScope.launch {
      _uiState.update { it.copy(isProcessingPhoto = true, isUsingSamplePhoto = true) }
      val bitmap =
        withContext(Dispatchers.IO) {
          ImageUtils.decodeSampleBitmap(
            appContext,
            R.drawable.img_sample_portrait,
            maxDimension = PREVIEW_MAX_DIMENSION,
          )
        }
      prepareNewPhoto(bitmap, isSample = true)
    }
  }

  fun loadPhotoFromUri(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isProcessingPhoto = true) }
      val bitmap =
        withContext(Dispatchers.IO) {
          ImageUtils.decodeUriBitmap(appContext, uri, maxDimension = PREVIEW_MAX_DIMENSION)
        }
      if (bitmap != null) {
        currentPhotoUri = uri
        prepareNewPhoto(bitmap, isSample = false)
      } else {
        _uiState.update { it.copy(isProcessingPhoto = false) }
        emitSnackbar(R.string.saved_error)
      }
    }
  }

  private suspend fun prepareNewPhoto(bitmap: Bitmap, isSample: Boolean) {
    val rgba = withContext(Dispatchers.Default) { ImageUtils.bitmapToRgbaBytes(bitmap) }
    val width = bitmap.width
    val height = bitmap.height
    bitmap.recycle()

    photoRgbaBytes = rgba
    photoWidth = width
    photoHeight = height

    val detected =
      withContext(gpuDispatcher) {
        engine.resetTracking()
        if (_uiState.value.engineStatus is EngineStatus.Ready) {
          engine.detectPhotoLandmarks(rgba, width, height)
        } else {
          FloatArray(0)
        }
      }
    photoLandmarks = detected

    val originalFrame = RgbaFrame(rgba, width, height, frameVersionSeq.incrementAndGet())
    _uiState.update {
      it.copy(
        mode = StudioMode.PHOTO,
        isUsingSamplePhoto = isSample,
        originalPhotoFrame = originalFrame,
        processedPhotoFrame = originalFrame,
        landmarks = detected,
        detectedFacePoints = detected.size / 2,
      )
    }
    requestPhotoReprocess()
  }

  private fun requestPhotoReprocess() {
    val rgba = photoRgbaBytes ?: return
    val width = photoWidth
    val height = photoHeight
    val params = _uiState.value.filterParams
    val landmarks = photoLandmarks
    val version = ++photoRenderVersion

    if (_uiState.value.engineStatus !is EngineStatus.Ready) {
      _uiState.update {
        it.copy(processedPhotoFrame = it.originalPhotoFrame, isProcessingPhoto = false)
      }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isProcessingPhoto = true) }
      val result =
        withContext(gpuDispatcher) {
          if (version != photoRenderVersion) return@withContext null
          engine.processPhotoRgba(rgba, width, height, params, landmarks)
        }
      if (version == photoRenderVersion) {
        val nextFrame =
          result?.let {
            RgbaFrame(it.rgbaBytes, it.width, it.height, frameVersionSeq.incrementAndGet())
          }
        _uiState.update {
          it.copy(
            processedPhotoFrame = nextFrame ?: it.originalPhotoFrame,
            frameTimeMs = result?.elapsedMs ?: it.frameTimeMs,
            detectedFacePoints = result?.facePointCount ?: it.detectedFacePoints,
            landmarks = result?.landmarks ?: it.landmarks,
            isProcessingPhoto = false,
          )
        }
      }
    }
  }

  /**
   * Non-blocking CameraX RGBA analyzer using ping-pong pre-allocated buffers so live camera
   * capture produces zero per-frame ByteArray allocations.
   */
  fun analyzeCameraFrame(imageProxy: ImageProxy) {
    if (_uiState.value.mode != StudioMode.CAMERA) {
      imageProxy.close()
      return
    }
    if (!isProcessingCameraFrame.compareAndSet(false, true)) {
      imageProxy.close()
      return
    }

    val width = imageProxy.width
    val height = imageProxy.height
    val rotationDegrees = imageProxy.imageInfo.rotationDegrees
    val stateSnapshot = _uiState.value
    val isFront = stateSnapshot.isFrontCamera
    val params = stateSnapshot.filterParams
    val engineReady = stateSnapshot.engineStatus is EngineStatus.Ready
    val needOriginal = stateSnapshot.isCompareMode || stateSnapshot.isHoldingOriginal

    val slot = cameraBufferIdx
    cameraBufferIdx = 1 - cameraBufferIdx
    val frameBytes =
      try {
        ImageUtils.extractPackedRgba(imageProxy, cameraBuffers[slot]).also {
          cameraBuffers[slot] = it
        }
      } catch (_: Exception) {
        imageProxy.close()
        isProcessingCameraFrame.set(false)
        return
      } finally {
        imageProxy.close()
      }

    viewModelScope.launch {
      try {
        if (engineReady) {
          val processed =
            withContext(gpuDispatcher) {
              engine.processCameraRgba(
                rgbaBytes = frameBytes,
                width = width,
                height = height,
                rotationDegrees = rotationDegrees,
                mirrorHorizontal = isFront,
                params = params,
                includeOriginalForCompare = needOriginal,
              )
            }

          if (processed != null && _uiState.value.mode == StudioMode.CAMERA) {
            val nowNs = SystemClock.elapsedRealtimeNanos()
            val instantFps =
              if (lastFrameTimestampNs > 0L) {
                val deltaSec = (nowNs - lastFrameTimestampNs) / 1_000_000_000f
                if (deltaSec > 0.001f) (1f / deltaSec).coerceIn(1f, 60f) else 0f
              } else {
                0f
              }
            lastFrameTimestampNs = nowNs
            if (instantFps > 0f) {
              smoothedFps =
                if (smoothedFps <= 0.1f) instantFps else smoothedFps * 0.8f + instantFps * 0.2f
            }

            val processedFrame =
              RgbaFrame(
                bytes = processed.rgbaBytes,
                width = processed.width,
                height = processed.height,
                version = frameVersionSeq.incrementAndGet(),
              )
            val originalFrame =
              processed.originalBytes?.let { raw ->
                RgbaFrame(raw, processed.width, processed.height, frameVersionSeq.incrementAndGet())
              }

            val nowMs = SystemClock.elapsedRealtime()
            val updateHudNumbers = (nowMs - lastTelemetryUpdateMs) >= TELEMETRY_INTERVAL_MS
            if (updateHudNumbers) lastTelemetryUpdateMs = nowMs

            _uiState.update { state ->
              state.copy(
                liveCameraFrame = processedFrame,
                rawCameraFrame = originalFrame ?: state.rawCameraFrame,
                landmarks = processed.landmarks,
                detectedFacePoints =
                  if (updateHudNumbers) processed.facePointCount else state.detectedFacePoints,
                frameTimeMs = if (updateHudNumbers) processed.elapsedMs else state.frameTimeMs,
                fps = if (updateHudNumbers) smoothedFps else state.fps,
              )
            }
          }
        } else {
          // Honest fallback preview on x86_64 emulators without ARM translation.
          val rotated =
            withContext(Dispatchers.Default) {
              val rot = ImageUtils.rotateRgbaFallback(frameBytes, width, height, rotationDegrees)
              val outW = if (rotationDegrees == 90 || rotationDegrees == 270) height else width
              val outH = if (rotationDegrees == 90 || rotationDegrees == 270) width else height
              val oriented =
                if (isFront) {
                  val flipped =
                    ImageUtils.flipRgbaHorizontalInto(rot, fallbackFlipBuffer, outW, outH)
                  fallbackFlipBuffer = flipped
                  flipped
                } else {
                  rot
                }
              RgbaFrame(oriented, outW, outH, frameVersionSeq.incrementAndGet())
            }
          if (_uiState.value.mode == StudioMode.CAMERA) {
            _uiState.update { it.copy(liveCameraFrame = rotated, rawCameraFrame = rotated) }
          }
        }
      } finally {
        isProcessingCameraFrame.set(false)
      }
    }
  }

  /**
   * Saves the current view to MediaStore. In Photo mode when GPUPixel is active, performs a
   * high-resolution export pass (up to 2160px) instead of exporting the preview-sized buffer.
   */
  fun saveCurrentImage() {
    val state = _uiState.value
    if (state.isSaving) return

    viewModelScope.launch {
      _uiState.update { it.copy(isSaving = true) }
      val savedUri: Uri? =
        try {
          val exportBitmap: Bitmap? =
            if (state.mode == StudioMode.PHOTO && state.engineStatus is EngineStatus.Ready) {
              val hiResSource =
                withContext(Dispatchers.IO) {
                  val uri = currentPhotoUri
                  if (uri != null) {
                    ImageUtils.decodeUriBitmap(
                      appContext,
                      uri,
                      maxDimension = EXPORT_MAX_DIMENSION,
                    )
                  } else {
                    ImageUtils.decodeSampleBitmap(
                      appContext,
                      R.drawable.img_sample_portrait,
                      maxDimension = EXPORT_MAX_DIMENSION,
                    )
                  }
                }
              if (hiResSource != null) {
                val srcRgba =
                  withContext(Dispatchers.Default) { ImageUtils.bitmapToRgbaBytes(hiResSource) }
                val hiW = hiResSource.width
                val hiH = hiResSource.height
                hiResSource.recycle()
                val processed =
                  withContext(gpuDispatcher) {
                    engine.processPhotoForExport(srcRgba, hiW, hiH, state.filterParams)
                  }
                requestPhotoReprocess()
                if (processed != null) {
                  ImageUtils.rgbaBytesToBitmap(processed.rgbaBytes, processed.width, processed.height)
                } else {
                  ImageUtils.rgbaBytesToBitmap(srcRgba, hiW, hiH)
                }
              } else {
                state.currentProcessedFrame?.let {
                  ImageUtils.rgbaBytesToBitmap(it.bytes, it.width, it.height)
                }
              }
            } else {
              state.currentProcessedFrame?.let {
                ImageUtils.rgbaBytesToBitmap(it.bytes, it.width, it.height)
              }
            }

          if (exportBitmap != null) {
            withContext(Dispatchers.IO) {
              val graded =
                ColorGradeProcessor.applyToBitmap(appContext, exportBitmap, state.filterParams.colorGrade)
              try {
                ImageUtils.saveBitmapToGallery(appContext, graded)
              } finally {
                if (graded !== exportBitmap) graded.recycle()
                exportBitmap.recycle()
              }
            }
          } else {
            null
          }
        } catch (_: Throwable) {
          null
        }

      if (savedUri != null) {
        val uriString = savedUri.toString()
        _uiState.update { it.copy(isSaving = false, lastSavedUri = uriString) }
        viewModelScope.launch { prefsRepo.saveLastSavedUri(uriString) }
        emitSnackbar(R.string.saved_success)
      } else {
        _uiState.update { it.copy(isSaving = false) }
        emitSnackbar(R.string.saved_error)
      }
    }
  }

  fun clearSnackbar() {
    _uiState.update { it.copy(snackbarMessageRes = null) }
  }

  private fun emitSnackbar(messageRes: Int) {
    _uiState.update { it.copy(snackbarMessageRes = messageRes, snackbarSeq = it.snackbarSeq + 1) }
  }

  override fun onCleared() {
    gpuExecutor.execute { engine.release() }
    gpuExecutor.shutdown()
    super.onCleared()
  }

  companion object {
    private const val PREVIEW_MAX_DIMENSION = 1080
    private const val EXPORT_MAX_DIMENSION = 2160
    private const val TELEMETRY_INTERVAL_MS = 180L
  }
}
