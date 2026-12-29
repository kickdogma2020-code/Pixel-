package com.example.engine

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.example.data.EngineStatus
import com.example.data.FilterParams
import com.example.data.MakeupPalettes
import com.pixpark.gpupixel.FaceDetector
import com.pixpark.gpupixel.GPUPixel
import com.pixpark.gpupixel.GPUPixelFilter
import com.pixpark.gpupixel.GPUPixelSinkRawData
import com.pixpark.gpupixel.GPUPixelSourceRawData
import java.io.File
import kotlin.math.abs

data class ProcessedFrame(
  val rgbaBytes: ByteArray,
  val width: Int,
  val height: Int,
  val originalBytes: ByteArray?,
  val landmarks: FloatArray,
  val facePointCount: Int,
  val elapsedMs: Long,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ProcessedFrame) return false
    return width == other.width &&
      height == other.height &&
      facePointCount == other.facePointCount &&
      elapsedMs == other.elapsedMs &&
      rgbaBytes === other.rgbaBytes &&
      originalBytes === other.originalBytes &&
      landmarks.contentEquals(other.landmarks)
  }

  override fun hashCode(): Int {
    var result = width
    result = 31 * result + height
    result = 31 * result + facePointCount
    result = 31 * result + elapsedMs.hashCode()
    result = 31 * result + rgbaBytes.contentHashCode()
    result = 31 * result + (originalBytes?.contentHashCode() ?: 0)
    result = 31 * result + landmarks.contentHashCode()
    return result
  }
}

/**
 * Thread-affine wrapper around the native pixpark/gpupixel v1.3.1 OpenGL ES pipeline:
 * SourceRawData -> LipstickFilter -> BlusherFilter -> BeautyFaceFilter -> FaceReshapeFilter -> SinkRawData
 */
class GPUPixelEngine(private val appContext: Context) {

  private var isReady: Boolean = false
  private var sourceRawData: GPUPixelSourceRawData? = null
  private var lipstickFilter: GPUPixelFilter? = null
  private var blusherFilter: GPUPixelFilter? = null
  private var beautyFilter: GPUPixelFilter? = null
  private var faceReshapeFilter: GPUPixelFilter? = null
  private var sinkRawData: GPUPixelSinkRawData? = null
  private var faceDetector: FaceDetector? = null

  private var lastAppliedParams: FilterParams? = null
  private var appliedLipstickShadeId: String = "default"
  private var appliedBlusherShadeId: String = "default"
  private var resDir: File? = null
  private var smoothedLandmarks: FloatArray = FloatArray(0)
  private var hasActiveLandmarks: Boolean = false
  private var cameraFrameCounter: Long = 0L
  private var consecutiveMissedFaces: Int = 0
  private var flipScratchBuffer: ByteArray = ByteArray(0)

  fun initialize(): EngineStatus {
    if (isReady) return EngineStatus.Ready(Build.SUPPORTED_ABIS.firstOrNull().orEmpty())

    return try {
      GPUPixel.Init(appContext)
      val extDir = appContext.getExternalFilesDir(null)
      if (extDir != null) {
        val dir = File(extDir, "gpupixel/res")
        dir.mkdirs()
        resDir = dir
        // Always refresh backups & active masks directly from clean APK assets so an upgraded
        // install immediately overwrites any previously corrupted texture file.
        restoreAssetFromApk("mouth.png", File(dir, "mouth_orig.png"))
        restoreAssetFromApk("mouth.png", File(dir, "mouth.png"))
        restoreAssetFromApk("blusher.png", File(dir, "blusher_orig.png"))
        restoreAssetFromApk("blusher.png", File(dir, "blusher.png"))
      }

      val source = GPUPixelSourceRawData.Create()
      val lipstick = GPUPixelFilter.Create(GPUPixelFilter.LIPSTICK_FILTER)
      val blusher = GPUPixelFilter.Create(GPUPixelFilter.BLUSHER_FILTER)
      val beauty = GPUPixelFilter.Create(GPUPixelFilter.BEAUTY_FACE_FILTER)
      val reshape = GPUPixelFilter.Create(GPUPixelFilter.FACE_RESHAPE_FILTER)
      val sink = GPUPixelSinkRawData.Create()
      val detector = FaceDetector.Create()

      source.AddSink(lipstick)
      lipstick.AddSink(blusher)
      blusher.AddSink(beauty)
      beauty.AddSink(reshape)
      reshape.AddSink(sink)

      sourceRawData = source
      lipstickFilter = lipstick
      blusherFilter = blusher
      beautyFilter = beauty
      faceReshapeFilter = reshape
      sinkRawData = sink
      faceDetector = detector
      appliedLipstickShadeId = "default"
      appliedBlusherShadeId = "default"
      isReady = true

      val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
      Log.i(TAG, "GPUPixel v1.3.1 initialized on ABI: $abi")
      EngineStatus.Ready(abi)
    } catch (e: UnsatisfiedLinkError) {
      val abis = Build.SUPPORTED_ABIS.joinToString(", ")
      Log.e(TAG, "Native GPUPixel library unsupported on ABIs [$abis]", e)
      release()
      EngineStatus.UnsupportedAbi(deviceAbis = abis, reason = e.message ?: "UnsatisfiedLinkError")
    } catch (e: Throwable) {
      Log.e(TAG, "GPUPixel initialization failed", e)
      release()
      EngineStatus.Error(e.message ?: "GPUPixel init error")
    }
  }

  private fun restoreAssetFromApk(assetName: String, destination: File) {
    try {
      appContext.assets.open(assetName).use { input ->
        destination.outputStream().use { output -> input.copyTo(output) }
      }
    } catch (e: Exception) {
      Log.w(TAG, "Failed to restore asset $assetName", e)
    }
  }

  private fun rebuildMakeupChainIfNeeded(params: FilterParams) {
    val dir = resDir ?: return
    var relinkNeeded = false

    if (params.lipstickShadeId != appliedLipstickShadeId) {
      val shade = MakeupPalettes.findLipstick(params.lipstickShadeId)
      val orig = File(dir, "mouth_orig.png")
      val target = File(dir, "mouth.png")
      val updated =
        if (shade.isDefault && orig.exists()) {
          orig.copyTo(target, overwrite = true)
          true
        } else {
          ColorGradeProcessor.tintMakeupMaskPng(orig, target, shade.colorArgb)
        }
      if (updated) {
        val old = lipstickFilter
        lipstickFilter = GPUPixelFilter.Create(GPUPixelFilter.LIPSTICK_FILTER)
        try {
          old?.RemoveAllSinks()
          old?.Destroy()
        } catch (_: Throwable) {}
        appliedLipstickShadeId = params.lipstickShadeId
        relinkNeeded = true
      }
    }

    if (params.blusherShadeId != appliedBlusherShadeId) {
      val shade = MakeupPalettes.findBlusher(params.blusherShadeId)
      val orig = File(dir, "blusher_orig.png")
      val target = File(dir, "blusher.png")
      val updated =
        if (shade.isDefault && orig.exists()) {
          orig.copyTo(target, overwrite = true)
          true
        } else {
          ColorGradeProcessor.tintMakeupMaskPng(orig, target, shade.colorArgb)
        }
      if (updated) {
        val old = blusherFilter
        blusherFilter = GPUPixelFilter.Create(GPUPixelFilter.BLUSHER_FILTER)
        try {
          old?.RemoveAllSinks()
          old?.Destroy()
        } catch (_: Throwable) {}
        appliedBlusherShadeId = params.blusherShadeId
        relinkNeeded = true
      }
    }

    if (relinkNeeded) {
      val source = sourceRawData ?: return
      val lipstick = lipstickFilter ?: return
      val blusher = blusherFilter ?: return
      val beauty = beautyFilter ?: return
      val reshape = faceReshapeFilter ?: return
      val sink = sinkRawData ?: return

      source.RemoveAllSinks()
      lipstick.RemoveAllSinks()
      blusher.RemoveAllSinks()
      beauty.RemoveAllSinks()
      reshape.RemoveAllSinks()

      source.AddSink(lipstick)
      lipstick.AddSink(blusher)
      blusher.AddSink(beauty)
      beauty.AddSink(reshape)
      reshape.AddSink(sink)

      // Force full property + landmark re-push onto rebuilt filter node(s).
      lastAppliedParams = null
      hasActiveLandmarks = true
    }
  }

  /**
   * Resets cached landmark smoothing state (call when switching camera lens or loading a photo).
   */
  fun resetTracking() {
    cameraFrameCounter = 0L
    consecutiveMissedFaces = 0
    smoothedLandmarks = FloatArray(0)
    if (hasActiveLandmarks && isReady) {
      val empty = FloatArray(0)
      faceReshapeFilter?.SetProperty("face_landmark", empty)
      lipstickFilter?.SetProperty("face_landmark", empty)
      blusherFilter?.SetProperty("face_landmark", empty)
      hasActiveLandmarks = false
    }
  }

  fun detectPhotoLandmarks(rgbaBytes: ByteArray, width: Int, height: Int): FloatArray {
    if (!isReady) return FloatArray(0)
    val detector = faceDetector ?: return FloatArray(0)
    return try {
      detector.detect(
        rgbaBytes,
        width,
        height,
        width * 4,
        FaceDetector.GPUPIXEL_MODE_FMT_PICTURE,
        FaceDetector.GPUPIXEL_FRAME_TYPE_RGBA,
      ) ?: FloatArray(0)
    } catch (e: Throwable) {
      Log.e(TAG, "Photo face detection failed", e)
      FloatArray(0)
    }
  }

  fun processPhotoRgba(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    params: FilterParams,
    landmarks: FloatArray,
  ): ProcessedFrame? {
    if (!isReady) return null
    val source = sourceRawData ?: return null
    val sink = sinkRawData ?: return null

    val start = SystemClock.elapsedRealtime()
    return try {
      applyFilterParams(params)
      applyLandmarks(landmarks)
      source.ProcessData(rgbaBytes, width, height, width * 4, GPUPixelSourceRawData.FRAME_TYPE_RGBA)
      val processed = sink.GetRgbaBuffer() ?: return null
      val outW = sink.GetWidth().takeIf { it > 0 } ?: width
      val outH = sink.GetHeight().takeIf { it > 0 } ?: height
      if (processed.size < outW * outH * 4) return null

      val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
      ProcessedFrame(
        rgbaBytes = processed,
        width = outW,
        height = outH,
        originalBytes = null,
        landmarks = landmarks,
        facePointCount = landmarks.size / 2,
        elapsedMs = elapsed,
      )
    } catch (e: Throwable) {
      Log.e(TAG, "Photo processing failed", e)
      null
    }
  }

  /**
   * High-resolution photo export pass: detects MarsFace landmarks fresh on the export-size
   * buffer and returns the processed RGBA bytes without touching smoothed camera tracking state.
   */
  fun processPhotoForExport(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    params: FilterParams,
  ): ProcessedFrame? {
    if (!isReady) return null
    val landmarks = detectPhotoLandmarks(rgbaBytes, width, height)
    return processPhotoRgba(rgbaBytes, width, height, params, landmarks)
  }

  /**
   * Processes a live camera RGBA frame using native rotation, reusable mirror buffer, adaptive
   * MarsFace detection (every 2nd frame), EMA landmark smoothing, and raw RGBA output for direct
   * OpenGL texture upload.
   */
  fun processCameraRgba(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    rotationDegrees: Int,
    mirrorHorizontal: Boolean,
    params: FilterParams,
    includeOriginalForCompare: Boolean,
  ): ProcessedFrame? {
    if (!isReady) return null
    val source = sourceRawData ?: return null
    val sink = sinkRawData ?: return null
    val detector = faceDetector ?: return null

    val start = SystemClock.elapsedRealtime()
    return try {
      val rotated =
        if (rotationDegrees != 0) {
          GPUPixel.rotateRgbaImage(rgbaBytes, width, height, rotationDegrees)
        } else {
          rgbaBytes
        }
      val rotW = if (rotationDegrees == 90 || rotationDegrees == 270) height else width
      val rotH = if (rotationDegrees == 90 || rotationDegrees == 270) width else height
      val oriented =
        if (mirrorHorizontal) {
          val flipped = ImageUtils.flipRgbaHorizontalInto(rotated, flipScratchBuffer, rotW, rotH)
          flipScratchBuffer = flipped
          flipped
        } else {
          rotated
        }

      // Run MarsFace on even frames (or when tracking has no lock yet) to lower CPU usage.
      val shouldDetect = (cameraFrameCounter % DETECT_INTERVAL_FRAMES == 0L) || !hasActiveLandmarks
      cameraFrameCounter++

      val activeLandmarks: FloatArray =
        if (shouldDetect) {
          val raw =
            detector.detect(
              oriented,
              rotW,
              rotH,
              rotW * 4,
              FaceDetector.GPUPIXEL_MODE_FMT_VIDEO,
              FaceDetector.GPUPIXEL_FRAME_TYPE_RGBA,
            ) ?: FloatArray(0)

          if (raw.isNotEmpty()) {
            consecutiveMissedFaces = 0
            smoothLandmarks(raw)
          } else {
            consecutiveMissedFaces++
            if (consecutiveMissedFaces >= MAX_MISSED_FRAMES_BEFORE_CLEAR) {
              smoothedLandmarks = FloatArray(0)
              FloatArray(0)
            } else {
              smoothedLandmarks
            }
          }
        } else {
          smoothedLandmarks
        }

      applyFilterParams(params)
      applyLandmarks(activeLandmarks)

      source.ProcessData(oriented, rotW, rotH, rotW * 4, GPUPixelSourceRawData.FRAME_TYPE_RGBA)
      val processed = sink.GetRgbaBuffer() ?: return null
      val outW = sink.GetWidth().takeIf { it > 0 } ?: rotW
      val outH = sink.GetHeight().takeIf { it > 0 } ?: rotH
      if (processed.size < outW * outH * 4) return null

      val originalSnapshot = if (includeOriginalForCompare) oriented.copyOf(outW * outH * 4) else null
      val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
      ProcessedFrame(
        rgbaBytes = processed,
        width = outW,
        height = outH,
        originalBytes = originalSnapshot,
        landmarks = activeLandmarks.copyOf(),
        facePointCount = activeLandmarks.size / 2,
        elapsedMs = elapsed,
      )
    } catch (e: Throwable) {
      Log.e(TAG, "Camera frame processing failed", e)
      null
    }
  }

  /**
   * Exponential Moving Average smoothing with jump snap: eliminates micro-jitter on static faces
   * while remaining instantly responsive during fast head turns.
   */
  private fun smoothLandmarks(current: FloatArray): FloatArray {
    val prev = smoothedLandmarks
    if (prev.size != current.size) {
      smoothedLandmarks = current.copyOf()
      return smoothedLandmarks
    }

    var maxDelta = 0f
    for (i in current.indices) {
      val d = abs(current[i] - prev[i])
      if (d > maxDelta) maxDelta = d
    }

    // Snap immediately on large head movement (> 6% of frame dimension).
    if (maxDelta > SNAP_THRESHOLD) {
      System.arraycopy(current, 0, prev, 0, current.size)
    } else {
      val alpha = LANDMARK_EMA_ALPHA
      val inv = 1f - alpha
      for (i in current.indices) {
        prev[i] = prev[i] * inv + current[i] * alpha
      }
    }
    return prev
  }

  private fun applyFilterParams(params: FilterParams) {
    rebuildMakeupChainIfNeeded(params)
    if (params == lastAppliedParams) return
    beautyFilter?.SetProperty("skin_smoothing", params.skinSmoothing.coerceIn(0f, 1f))
    beautyFilter?.SetProperty("whiteness", params.whiteness.coerceIn(0f, 1f))
    faceReshapeFilter?.SetProperty("thin_face", params.toNativeThinFace())
    faceReshapeFilter?.SetProperty("big_eye", params.toNativeBigEye())
    lipstickFilter?.SetProperty("blend_level", params.lipstick.coerceIn(0f, 1f))
    blusherFilter?.SetProperty("blend_level", params.blusher.coerceIn(0f, 1f))
    lastAppliedParams = params
  }

  private fun applyLandmarks(landmarks: FloatArray) {
    if (landmarks.isNotEmpty()) {
      faceReshapeFilter?.SetProperty("face_landmark", landmarks)
      lipstickFilter?.SetProperty("face_landmark", landmarks)
      blusherFilter?.SetProperty("face_landmark", landmarks)
      hasActiveLandmarks = true
    } else if (hasActiveLandmarks) {
      val empty = FloatArray(0)
      faceReshapeFilter?.SetProperty("face_landmark", empty)
      lipstickFilter?.SetProperty("face_landmark", empty)
      blusherFilter?.SetProperty("face_landmark", empty)
      hasActiveLandmarks = false
    }
  }

  fun release() {
    isReady = false
    lastAppliedParams = null
    smoothedLandmarks = FloatArray(0)
    hasActiveLandmarks = false
    try {
      faceDetector?.destroy()
    } catch (_: Throwable) {}
    try {
      beautyFilter?.Destroy()
    } catch (_: Throwable) {}
    try {
      faceReshapeFilter?.Destroy()
    } catch (_: Throwable) {}
    try {
      lipstickFilter?.Destroy()
    } catch (_: Throwable) {}
    try {
      blusherFilter?.Destroy()
    } catch (_: Throwable) {}
    try {
      sourceRawData?.Destroy()
    } catch (_: Throwable) {}
    try {
      sinkRawData?.Destroy()
    } catch (_: Throwable) {}
    faceDetector = null
    beautyFilter = null
    faceReshapeFilter = null
    lipstickFilter = null
    blusherFilter = null
    sourceRawData = null
    sinkRawData = null
  }

  companion object {
    private const val TAG = "GPUPixelEngine"
    private const val DETECT_INTERVAL_FRAMES = 2L
    private const val MAX_MISSED_FRAMES_BEFORE_CLEAR = 3
    private const val LANDMARK_EMA_ALPHA = 0.45f
    private const val SNAP_THRESHOLD = 0.06f
  }
}
