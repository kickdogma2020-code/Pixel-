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
import com.example.data.EngineStatus
import com.example.data.FilterParams
import com.example.data.PreferencesRepository
import com.example.data.StudioMode
import com.example.data.StudioUiState
import com.example.engine.GPUPixelEngine
import com.example.engine.ImageUtils
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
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

  private var photoRgbaBytes: ByteArray? = null
  private var photoWidth: Int = 0
  private var photoHeight: Int = 0
  private var photoLandmarks: FloatArray = FloatArray(0)

  private var cameraReusableBuffer: ByteArray? = null
  private val isProcessingCameraFrame = AtomicBoolean(false)
  private var lastFrameTimestampNs: Long = 0L
  private var photoRenderVersion: Long = 0L

  init {
    viewModelScope.launch {
      // Load persisted preferences before running initial photo render.
      val stored = prefsRepo.preferencesFlow.first()
      _uiState.update {
        it.copy(
          filterParams = stored.filterParams,
          selectedPresetId = stored.selectedPresetId,
          showLandmarks = stored.showLandmarks,
        )
      }

      // Initialize native GPUPixel v1.3.1 engine on dedicated single GL thread.
      val status = withContext(gpuDispatcher) { engine.initialize() }
      _uiState.update { it.copy(engineStatus = status) }

      // Load bundled studio portrait so the app is immediately interactive on first frame.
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
    _uiState.update {
      it.copy(
        mode = mode,
        isHoldingOriginal = false,
        fps = if (mode == StudioMode.PHOTO) 0f else it.fps,
      )
    }
    if (mode == StudioMode.PHOTO && _uiState.value.originalPhotoBitmap != null) {
      requestPhotoReprocess()
    }
  }

  fun setActiveTab(tab: ControlTab) {
    _uiState.update { it.copy(activeTab = tab) }
  }

  fun updateFilterParams(transform: (FilterParams) -> FilterParams) {
    val updated = transform(_uiState.value.filterParams)
    _uiState.update { it.copy(filterParams = updated, selectedPresetId = null) }
    viewModelScope.launch { prefsRepo.saveFilterParams(updated, null) }
    if (_uiState.value.mode == StudioMode.PHOTO) {
      requestPhotoReprocess()
    }
  }

  fun applyPreset(preset: BeautyPreset) {
    _uiState.update { it.copy(filterParams = preset.params, selectedPresetId = preset.id) }
    viewModelScope.launch { prefsRepo.saveFilterParams(preset.params, preset.id) }
    if (_uiState.value.mode == StudioMode.PHOTO) {
      requestPhotoReprocess()
    }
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
  }

  fun setShowEngineInfoSheet(show: Boolean) {
    _uiState.update { it.copy(showEngineInfoSheet = show) }
  }

  fun loadSamplePortrait() {
    viewModelScope.launch {
      _uiState.update { it.copy(isProcessingPhoto = true, isUsingSamplePhoto = true) }
      val bitmap =
        withContext(Dispatchers.IO) {
          ImageUtils.decodeSampleBitmap(appContext, R.drawable.img_sample_portrait, maxDimension = 1080)
        }
      prepareNewPhoto(bitmap, isSample = true)
    }
  }

  fun loadPhotoFromUri(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isProcessingPhoto = true) }
      val bitmap =
        withContext(Dispatchers.IO) { ImageUtils.decodeUriBitmap(appContext, uri, maxDimension = 1080) }
      if (bitmap != null) {
        prepareNewPhoto(bitmap, isSample = false)
      } else {
        _uiState.update { it.copy(isProcessingPhoto = false) }
        emitSnackbar(R.string.saved_error)
      }
    }
  }

  private suspend fun prepareNewPhoto(bitmap: Bitmap, isSample: Boolean) {
    val rgba = withContext(Dispatchers.Default) { ImageUtils.bitmapToRgbaBytes(bitmap) }
    photoRgbaBytes = rgba
    photoWidth = bitmap.width
    photoHeight = bitmap.height

    val detected =
      if (_uiState.value.engineStatus is EngineStatus.Ready) {
        withContext(gpuDispatcher) { engine.detectPhotoLandmarks(rgba, bitmap.width, bitmap.height) }
      } else {
        FloatArray(0)
      }
    photoLandmarks = detected

    _uiState.update {
      it.copy(
        mode = StudioMode.PHOTO,
        isUsingSamplePhoto = isSample,
        originalPhotoBitmap = bitmap,
        processedPhotoBitmap = bitmap,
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
        it.copy(processedPhotoBitmap = it.originalPhotoBitmap, isProcessingPhoto = false)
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
        _uiState.update {
          it.copy(
            processedPhotoBitmap = result?.bitmap ?: it.originalPhotoBitmap,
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
   * Called by CameraX ImageAnalysis on every frame. Non-blocking: drops frames cleanly if the
   * dedicated GPUPixel thread is still rendering the previous frame.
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
    val isFront = _uiState.value.isFrontCamera
    val params = _uiState.value.filterParams
    val engineReady = _uiState.value.engineStatus is EngineStatus.Ready

    val rgbaCopy =
      try {
        ImageUtils.extractPackedRgba(imageProxy, cameraReusableBuffer).also {
          cameraReusableBuffer = it
        }
      } catch (_: Exception) {
        imageProxy.close()
        isProcessingCameraFrame.set(false)
        return
      } finally {
        imageProxy.close()
      }

    // Clone buffer so next extraction can reuse safely while GPUPixel renders.
    val frameBytes = rgbaCopy.copyOf()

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
              )
            }
          val rawBitmap =
            if (_uiState.value.isCompareMode || _uiState.value.isHoldingOriginal) {
              withContext(Dispatchers.Default) {
                val base = ImageUtils.rgbaBytesToBitmap(frameBytes, width, height)
                ImageUtils.rotateBitmap(base, rotationDegrees, isFront).also {
                  if (it !== base) base.recycle()
                }
              }
            } else {
              null
            }

          if (processed != null && _uiState.value.mode == StudioMode.CAMERA) {
            val now = SystemClock.elapsedRealtimeNanos()
            val instantFps =
              if (lastFrameTimestampNs > 0L) {
                val deltaSec = (now - lastFrameTimestampNs) / 1_000_000_000f
                if (deltaSec > 0.001f) (1f / deltaSec).coerceIn(1f, 60f) else 0f
              } else {
                0f
              }
            lastFrameTimestampNs = now

            _uiState.update { state ->
              val smoothedFps =
                if (state.fps <= 0.1f) instantFps else state.fps * 0.78f + instantFps * 0.22f
              state.copy(
                liveCameraBitmap = processed.bitmap,
                rawCameraBitmap = rawBitmap ?: state.rawCameraBitmap,
                landmarks = processed.landmarks,
                detectedFacePoints = processed.facePointCount,
                frameTimeMs = processed.elapsedMs,
                fps = smoothedFps,
              )
            }
          }
        } else {
          // Architecture without arm64-v8a/armeabi-v7a support: show honest un-filtered camera feed.
          val rawBitmap =
            withContext(Dispatchers.Default) {
              val base = ImageUtils.rgbaBytesToBitmap(frameBytes, width, height)
              ImageUtils.rotateBitmap(base, rotationDegrees, isFront).also {
                if (it !== base) base.recycle()
              }
            }
          if (_uiState.value.mode == StudioMode.CAMERA) {
            _uiState.update { it.copy(liveCameraBitmap = rawBitmap, rawCameraBitmap = rawBitmap) }
          }
        }
      } finally {
        isProcessingCameraFrame.set(false)
      }
    }
  }

  fun saveCurrentImage() {
    val state = _uiState.value
    val bitmapToSave = state.currentProcessedBitmap ?: state.currentOriginalBitmap ?: return
    if (state.isSaving) return

    viewModelScope.launch {
      _uiState.update { it.copy(isSaving = true) }
      val success =
        withContext(Dispatchers.IO) { ImageUtils.saveBitmapToGallery(appContext, bitmapToSave) }
      _uiState.update { it.copy(isSaving = false) }
      emitSnackbar(if (success) R.string.saved_success else R.string.saved_error)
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
}
