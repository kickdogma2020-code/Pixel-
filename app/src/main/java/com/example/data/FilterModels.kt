package com.example.data

import android.graphics.Bitmap
import androidx.annotation.StringRes
import com.example.R

enum class StudioMode {
  PHOTO,
  CAMERA,
}

enum class ControlTab(@StringRes val labelRes: Int) {
  SKIN(R.string.tab_skin),
  FACE(R.string.tab_face),
  MAKEUP(R.string.tab_makeup),
  PRESETS(R.string.tab_presets),
}

/**
 * Normalized [0f..1f] beauty and makeup parameters mapped directly to GPUPixel v1.3.1 properties:
 * - BeautyFaceFilter: skin_smoothing (0..1), whiteness (0..1)
 * - FaceReshapeFilter: thin_face (0..0.0625), big_eye (0..0.25)
 * - LipstickFilter: blend_level (0..1)
 * - BlusherFilter: blend_level (0..1)
 */
data class FilterParams(
  val skinSmoothing: Float = 0.45f,
  val whiteness: Float = 0.20f,
  val thinFace: Float = 0.25f,
  val bigEye: Float = 0.18f,
  val lipstick: Float = 0.22f,
  val blusher: Float = 0.18f,
) {
  val isNeutral: Boolean
    get() =
      skinSmoothing <= 0.001f &&
        whiteness <= 0.001f &&
        thinFace <= 0.001f &&
        bigEye <= 0.001f &&
        lipstick <= 0.001f &&
        blusher <= 0.001f

  fun toNativeThinFace(): Float = thinFace.coerceIn(0f, 1f) * 0.0625f

  fun toNativeBigEye(): Float = bigEye.coerceIn(0f, 1f) * 0.25f

  companion object {
    val ZERO =
      FilterParams(
        skinSmoothing = 0f,
        whiteness = 0f,
        thinFace = 0f,
        bigEye = 0f,
        lipstick = 0f,
        blusher = 0f,
      )
  }
}

data class BeautyPreset(
  val id: String,
  @StringRes val nameRes: Int,
  val params: FilterParams,
)

object StudioPresets {
  val all: List<BeautyPreset> =
    listOf(
      BeautyPreset(
        id = "original",
        nameRes = R.string.preset_original,
        params = FilterParams.ZERO,
      ),
      BeautyPreset(
        id = "natural",
        nameRes = R.string.preset_natural,
        params =
          FilterParams(
            skinSmoothing = 0.45f,
            whiteness = 0.20f,
            thinFace = 0.25f,
            bigEye = 0.18f,
            lipstick = 0.22f,
            blusher = 0.18f,
          ),
      ),
      BeautyPreset(
        id = "studio",
        nameRes = R.string.preset_studio,
        params =
          FilterParams(
            skinSmoothing = 0.72f,
            whiteness = 0.35f,
            thinFace = 0.40f,
            bigEye = 0.28f,
            lipstick = 0.35f,
            blusher = 0.30f,
          ),
      ),
      BeautyPreset(
        id = "glamour",
        nameRes = R.string.preset_glamour,
        params =
          FilterParams(
            skinSmoothing = 0.85f,
            whiteness = 0.45f,
            thinFace = 0.65f,
            bigEye = 0.48f,
            lipstick = 0.75f,
            blusher = 0.55f,
          ),
      ),
      BeautyPreset(
        id = "portrait",
        nameRes = R.string.preset_portrait,
        params =
          FilterParams(
            skinSmoothing = 0.58f,
            whiteness = 0.15f,
            thinFace = 0.30f,
            bigEye = 0.12f,
            lipstick = 0.15f,
            blusher = 0.22f,
          ),
      ),
      BeautyPreset(
        id = "fresh",
        nameRes = R.string.preset_fresh,
        params =
          FilterParams(
            skinSmoothing = 0.50f,
            whiteness = 0.55f,
            thinFace = 0.20f,
            bigEye = 0.32f,
            lipstick = 0.42f,
            blusher = 0.62f,
          ),
      ),
    )
}

sealed interface EngineStatus {
  data object Initializing : EngineStatus

  data class Ready(val primaryAbi: String) : EngineStatus

  data class UnsupportedAbi(val deviceAbis: String, val reason: String) : EngineStatus

  data class Error(val message: String) : EngineStatus
}

data class StudioUiState(
  val mode: StudioMode = StudioMode.PHOTO,
  val activeTab: ControlTab = ControlTab.SKIN,
  val filterParams: FilterParams = FilterParams(),
  val selectedPresetId: String? = "natural",
  val engineStatus: EngineStatus = EngineStatus.Initializing,
  val showLandmarks: Boolean = false,
  val isCompareMode: Boolean = false,
  val isHoldingOriginal: Boolean = false,
  val splitPosition: Float = 0.5f,
  val isFrontCamera: Boolean = true,
  val hasCameraPermission: Boolean = false,
  val cameraPermissionDeniedOnce: Boolean = false,
  val showEngineInfoSheet: Boolean = false,
  val isUsingSamplePhoto: Boolean = true,
  val isProcessingPhoto: Boolean = false,
  val isSaving: Boolean = false,
  val fps: Float = 0f,
  val frameTimeMs: Long = 0L,
  val detectedFacePoints: Int = 0,
  val landmarks: FloatArray = FloatArray(0),
  val originalPhotoBitmap: Bitmap? = null,
  val processedPhotoBitmap: Bitmap? = null,
  val liveCameraBitmap: Bitmap? = null,
  val rawCameraBitmap: Bitmap? = null,
  val snackbarMessageRes: Int? = null,
  val snackbarSeq: Int = 0,
) {
  val currentOriginalBitmap: Bitmap?
    get() = if (mode == StudioMode.CAMERA) rawCameraBitmap else originalPhotoBitmap

  val currentProcessedBitmap: Bitmap?
    get() = if (mode == StudioMode.CAMERA) liveCameraBitmap else processedPhotoBitmap

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is StudioUiState) return false
    return mode == other.mode &&
      activeTab == other.activeTab &&
      filterParams == other.filterParams &&
      selectedPresetId == other.selectedPresetId &&
      engineStatus == other.engineStatus &&
      showLandmarks == other.showLandmarks &&
      isCompareMode == other.isCompareMode &&
      isHoldingOriginal == other.isHoldingOriginal &&
      splitPosition == other.splitPosition &&
      isFrontCamera == other.isFrontCamera &&
      hasCameraPermission == other.hasCameraPermission &&
      cameraPermissionDeniedOnce == other.cameraPermissionDeniedOnce &&
      showEngineInfoSheet == other.showEngineInfoSheet &&
      isUsingSamplePhoto == other.isUsingSamplePhoto &&
      isProcessingPhoto == other.isProcessingPhoto &&
      isSaving == other.isSaving &&
      fps == other.fps &&
      frameTimeMs == other.frameTimeMs &&
      detectedFacePoints == other.detectedFacePoints &&
      landmarks.contentEquals(other.landmarks) &&
      originalPhotoBitmap === other.originalPhotoBitmap &&
      processedPhotoBitmap === other.processedPhotoBitmap &&
      liveCameraBitmap === other.liveCameraBitmap &&
      rawCameraBitmap === other.rawCameraBitmap &&
      snackbarMessageRes == other.snackbarMessageRes &&
      snackbarSeq == other.snackbarSeq
  }

  override fun hashCode(): Int {
    var result = mode.hashCode()
    result = 31 * result + activeTab.hashCode()
    result = 31 * result + filterParams.hashCode()
    result = 31 * result + (selectedPresetId?.hashCode() ?: 0)
    result = 31 * result + engineStatus.hashCode()
    result = 31 * result + showLandmarks.hashCode()
    result = 31 * result + isCompareMode.hashCode()
    result = 31 * result + isHoldingOriginal.hashCode()
    result = 31 * result + splitPosition.hashCode()
    result = 31 * result + isFrontCamera.hashCode()
    result = 31 * result + hasCameraPermission.hashCode()
    result = 31 * result + cameraPermissionDeniedOnce.hashCode()
    result = 31 * result + showEngineInfoSheet.hashCode()
    result = 31 * result + isUsingSamplePhoto.hashCode()
    result = 31 * result + isProcessingPhoto.hashCode()
    result = 31 * result + isSaving.hashCode()
    result = 31 * result + fps.hashCode()
    result = 31 * result + frameTimeMs.hashCode()
    result = 31 * result + detectedFacePoints
    result = 31 * result + landmarks.contentHashCode()
    result = 31 * result + (snackbarMessageRes ?: 0)
    result = 31 * result + snackbarSeq
    return result
  }
}
