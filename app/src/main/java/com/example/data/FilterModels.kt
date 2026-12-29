package com.example.data

import androidx.annotation.StringRes
import com.example.R

/**
 * Tightly-packed RGBA_8888 frame wrapper with an explicit [version] sequence number so Compose
 * and GLSurfaceView detect updates in O(1) without hashing megabytes of pixel data.
 */
class RgbaFrame(
  val bytes: ByteArray,
  val width: Int,
  val height: Int,
  val version: Long,
)

enum class StudioMode {
  PHOTO,
  CAMERA,
}

enum class ControlTab(@StringRes val labelRes: Int) {
  SKIN(R.string.tab_skin),
  FACE(R.string.tab_face),
  MAKEUP(R.string.tab_makeup),
  COLOR(R.string.tab_color),
  PRESETS(R.string.tab_presets),
}

enum class LutFilter(
  val id: String,
  @StringRes val labelRes: Int,
  val assetName: String?,
  val shaderMode: Int,
) {
  NONE("none", R.string.lut_none, null, 0),
  LIGHT("light", R.string.lut_light, "lookup_light.png", 1),
  CINEMA("cinema", R.string.lut_cinema, "lookup_custom.png", 1),
  MONO("mono", R.string.lut_mono, null, 2),
  WARM_FILM("warm", R.string.lut_warm, null, 3),
  COOL_FROST("cool", R.string.lut_cool, null, 4),
}

data class MakeupShade(
  val id: String,
  @StringRes val labelRes: Int,
  val colorArgb: Long,
  val isDefault: Boolean = false,
)

object MakeupPalettes {
  val lipsticks: List<MakeupShade> =
    listOf(
      MakeupShade("default", R.string.shade_default, 0xFFD9536FL, isDefault = true),
      MakeupShade("rose", R.string.shade_rose, 0xFFE05279L),
      MakeupShade("berry", R.string.shade_berry, 0xFFA62C56L),
      MakeupShade("coral", R.string.shade_coral, 0xFFF26C52L),
      MakeupShade("nude", R.string.shade_nude, 0xFFC87A72L),
      MakeupShade("plum", R.string.shade_plum, 0xFF7D3558L),
    )

  val blushers: List<MakeupShade> =
    listOf(
      MakeupShade("default", R.string.shade_default, 0xFFEC8A96L, isDefault = true),
      MakeupShade("peach", R.string.shade_peach, 0xFFF29A7AL),
      MakeupShade("sakura", R.string.shade_sakura, 0xFFF28FB0L),
      MakeupShade("terracotta", R.string.shade_terracotta, 0xFFC9735BL),
      MakeupShade("peony", R.string.shade_peony, 0xFFE06B92L),
      MakeupShade("bronze", R.string.shade_bronze, 0xFFBA805EL),
    )

  fun findLipstick(id: String): MakeupShade =
    lipsticks.firstOrNull { it.id == id } ?: lipsticks.first()

  fun findBlusher(id: String): MakeupShade =
    blushers.firstOrNull { it.id == id } ?: blushers.first()
}

/**
 * Real-time GPU GLSL post-processing color grading & LUT parameters.
 */
data class ColorGradeParams(
  val lutId: String = LutFilter.NONE.id,
  val lutIntensity: Float = 0.75f,
  val brightness: Float = 0f, // -0.4..0.4
  val contrast: Float = 1.0f, // 0.5..1.6
  val saturation: Float = 1.0f, // 0.0..1.8
  val warmth: Float = 0f, // -1.0..1.0
  val vignette: Float = 0f, // 0.0..1.0
) {
  val lutFilter: LutFilter
    get() = LutFilter.entries.firstOrNull { it.id == lutId } ?: LutFilter.NONE

  val isNeutral: Boolean
    get() =
      lutId == LutFilter.NONE.id &&
        kotlin.math.abs(brightness) <= 0.005f &&
        kotlin.math.abs(contrast - 1.0f) <= 0.01f &&
        kotlin.math.abs(saturation - 1.0f) <= 0.01f &&
        kotlin.math.abs(warmth) <= 0.01f &&
        vignette <= 0.01f

  companion object {
    val NEUTRAL = ColorGradeParams()
  }
}

/**
 * Normalized [0f..1f] beauty and makeup parameters mapped directly to GPUPixel v1.3.1 properties.
 */
data class FilterParams(
  val skinSmoothing: Float = 0.45f,
  val whiteness: Float = 0.20f,
  val thinFace: Float = 0.25f,
  val bigEye: Float = 0.18f,
  val lipstick: Float = 0.22f,
  val blusher: Float = 0.18f,
  val lipstickShadeId: String = "default",
  val blusherShadeId: String = "default",
  val colorGrade: ColorGradeParams = ColorGradeParams.NEUTRAL,
) {
  val isNeutral: Boolean
    get() =
      skinSmoothing <= 0.001f &&
        whiteness <= 0.001f &&
        thinFace <= 0.001f &&
        bigEye <= 0.001f &&
        lipstick <= 0.001f &&
        blusher <= 0.001f &&
        colorGrade.isNeutral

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
        lipstickShadeId = "default",
        blusherShadeId = "default",
        colorGrade = ColorGradeParams.NEUTRAL,
      )
  }
}

data class BeautyPreset(
  val id: String,
  @StringRes val nameRes: Int,
  val params: FilterParams,
)

data class CustomPreset(
  val id: String,
  val name: String,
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
            lipstickShadeId = "rose",
            blusherShadeId = "peach",
            colorGrade = ColorGradeParams(contrast = 1.04f, saturation = 1.06f, warmth = 0.08f),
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
            lipstickShadeId = "default",
            blusherShadeId = "sakura",
            colorGrade =
              ColorGradeParams(
                lutId = LutFilter.LIGHT.id,
                lutIntensity = 0.55f,
                contrast = 1.08f,
                vignette = 0.18f,
              ),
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
            lipstickShadeId = "berry",
            blusherShadeId = "peony",
            colorGrade =
              ColorGradeParams(
                lutId = LutFilter.CINEMA.id,
                lutIntensity = 0.55f,
                contrast = 1.12f,
                saturation = 1.14f,
                vignette = 0.28f,
              ),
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
            lipstick = 0.18f,
            blusher = 0.22f,
            lipstickShadeId = "nude",
            blusherShadeId = "terracotta",
            colorGrade =
              ColorGradeParams(
                lutId = LutFilter.WARM_FILM.id,
                lutIntensity = 0.65f,
                contrast = 1.06f,
                warmth = 0.18f,
                vignette = 0.25f,
              ),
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
            lipstickShadeId = "coral",
            blusherShadeId = "peach",
            colorGrade =
              ColorGradeParams(
                lutId = LutFilter.COOL_FROST.id,
                lutIntensity = 0.45f,
                brightness = 0.04f,
                saturation = 1.10f,
              ),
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
  val originalPhotoFrame: RgbaFrame? = null,
  val processedPhotoFrame: RgbaFrame? = null,
  val liveCameraFrame: RgbaFrame? = null,
  val rawCameraFrame: RgbaFrame? = null,
  val snackbarMessageRes: Int? = null,
  val snackbarSeq: Int = 0,
  val customPresets: List<CustomPreset> = emptyList(),
  val lastSavedUri: String? = null,
  val showSavePresetDialog: Boolean = false,
  val presetToEdit: CustomPreset? = null,
  val showSavedPreviewDialog: Boolean = false,
  val timerSeconds: Int = 0, // 0, 3, 5, 10
  val countdownRemaining: Int = 0,
  val isFlashEnabled: Boolean = false,
  val isSelfieFlashActive: Boolean = false,
  val isShutterFlashVisible: Boolean = false,
  val zoomRatio: Float = 1.0f,
) {
  val currentOriginalFrame: RgbaFrame?
    get() = if (mode == StudioMode.CAMERA) rawCameraFrame else originalPhotoFrame

  val currentProcessedFrame: RgbaFrame?
    get() = if (mode == StudioMode.CAMERA) liveCameraFrame else processedPhotoFrame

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
      originalPhotoFrame?.version == other.originalPhotoFrame?.version &&
      processedPhotoFrame?.version == other.processedPhotoFrame?.version &&
      liveCameraFrame?.version == other.liveCameraFrame?.version &&
      rawCameraFrame?.version == other.rawCameraFrame?.version &&
      snackbarMessageRes == other.snackbarMessageRes &&
      snackbarSeq == other.snackbarSeq &&
      customPresets == other.customPresets &&
      lastSavedUri == other.lastSavedUri &&
      showSavePresetDialog == other.showSavePresetDialog &&
      presetToEdit == other.presetToEdit &&
      showSavedPreviewDialog == other.showSavedPreviewDialog &&
      timerSeconds == other.timerSeconds &&
      countdownRemaining == other.countdownRemaining &&
      isFlashEnabled == other.isFlashEnabled &&
      isSelfieFlashActive == other.isSelfieFlashActive &&
      isShutterFlashVisible == other.isShutterFlashVisible &&
      zoomRatio == other.zoomRatio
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
    result = 31 * result + (originalPhotoFrame?.version?.hashCode() ?: 0)
    result = 31 * result + (processedPhotoFrame?.version?.hashCode() ?: 0)
    result = 31 * result + (liveCameraFrame?.version?.hashCode() ?: 0)
    result = 31 * result + (rawCameraFrame?.version?.hashCode() ?: 0)
    result = 31 * result + (snackbarMessageRes ?: 0)
    result = 31 * result + snackbarSeq
    result = 31 * result + customPresets.hashCode()
    result = 31 * result + (lastSavedUri?.hashCode() ?: 0)
    result = 31 * result + showSavePresetDialog.hashCode()
    result = 31 * result + (presetToEdit?.hashCode() ?: 0)
    result = 31 * result + showSavedPreviewDialog.hashCode()
    result = 31 * result + timerSeconds
    result = 31 * result + countdownRemaining
    result = 31 * result + isFlashEnabled.hashCode()
    result = 31 * result + isSelfieFlashActive.hashCode()
    result = 31 * result + isShutterFlashVisible.hashCode()
    result = 31 * result + zoomRatio.hashCode()
    return result
  }
}
