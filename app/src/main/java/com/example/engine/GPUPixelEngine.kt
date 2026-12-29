package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.example.data.EngineStatus
import com.example.data.FilterParams
import com.pixpark.gpupixel.FaceDetector
import com.pixpark.gpupixel.GPUPixel
import com.pixpark.gpupixel.GPUPixelFilter
import com.pixpark.gpupixel.GPUPixelSinkRawData
import com.pixpark.gpupixel.GPUPixelSourceRawData

data class ProcessedFrame(
  val bitmap: Bitmap,
  val landmarks: FloatArray,
  val facePointCount: Int,
  val elapsedMs: Long,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ProcessedFrame) return false
    return bitmap === other.bitmap &&
      facePointCount == other.facePointCount &&
      elapsedMs == other.elapsedMs &&
      landmarks.contentEquals(other.landmarks)
  }

  override fun hashCode(): Int {
    var result = bitmap.hashCode()
    result = 31 * result + landmarks.contentHashCode()
    result = 31 * result + facePointCount
    result = 31 * result + elapsedMs.hashCode()
    return result
  }
}

/**
 * Thread-affine wrapper around the native pixpark/gpupixel v1.3.1 OpenGL ES pipeline:
 * SourceRawData -> LipstickFilter -> BlusherFilter -> BeautyFaceFilter -> FaceReshapeFilter -> SinkRawData
 *
 * All public methods MUST be called on the same dedicated single-thread executor so the EGL/GL
 * context created internally by libgpupixel.so remains strictly thread-affine.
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
  private var lastDetectedLandmarks: FloatArray = FloatArray(0)
  private var hasActiveLandmarks: Boolean = false

  fun initialize(): EngineStatus {
    if (isReady) return EngineStatus.Ready(Build.SUPPORTED_ABIS.firstOrNull().orEmpty())

    return try {
      GPUPixel.Init(appContext)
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

  /**
   * Detects MarsFace facial landmarks on a static RGBA buffer using picture mode.
   * Call once when a photo is loaded, then reuse the returned landmarks during slider scrubs.
   */
  fun detectPhotoLandmarks(rgbaBytes: ByteArray, width: Int, height: Int): FloatArray {
    if (!isReady) return FloatArray(0)
    val detector = faceDetector ?: return FloatArray(0)
    return try {
      val result =
        detector.detect(
          rgbaBytes,
          width,
          height,
          width * 4,
          FaceDetector.GPUPIXEL_MODE_FMT_PICTURE,
          FaceDetector.GPUPIXEL_FRAME_TYPE_RGBA,
        )
      result ?: FloatArray(0)
    } catch (e: Throwable) {
      Log.e(TAG, "Photo face detection failed", e)
      FloatArray(0)
    }
  }

  /**
   * Processes a static photo RGBA buffer through the real GPUPixel v1.3.1 pipeline.
   */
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
      val expected = outW * outH * 4
      if (processed.size < expected) return null

      val bitmap = ImageUtils.rgbaBytesToBitmap(processed, outW, outH)
      val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
      ProcessedFrame(
        bitmap = bitmap,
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
   * Processes a live camera RGBA frame using GPUPixel native rotation, MarsFace video-mode
   * landmark detection, and the chained GPU beauty/makeup pipeline.
   */
  fun processCameraRgba(
    rgbaBytes: ByteArray,
    width: Int,
    height: Int,
    rotationDegrees: Int,
    mirrorHorizontal: Boolean,
    params: FilterParams,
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
        if (mirrorHorizontal) ImageUtils.flipRgbaHorizontal(rotated, rotW, rotH) else rotated

      val landmarks =
        detector.detect(
          oriented,
          rotW,
          rotH,
          rotW * 4,
          FaceDetector.GPUPIXEL_MODE_FMT_VIDEO,
          FaceDetector.GPUPIXEL_FRAME_TYPE_RGBA,
        ) ?: FloatArray(0)

      applyFilterParams(params)
      applyLandmarks(landmarks)

      source.ProcessData(oriented, rotW, rotH, rotW * 4, GPUPixelSourceRawData.FRAME_TYPE_RGBA)
      val processed = sink.GetRgbaBuffer() ?: return null
      val outW = sink.GetWidth().takeIf { it > 0 } ?: rotW
      val outH = sink.GetHeight().takeIf { it > 0 } ?: rotH
      if (processed.size < outW * outH * 4) return null

      val bitmap = ImageUtils.rgbaBytesToBitmap(processed, outW, outH)
      val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
      ProcessedFrame(
        bitmap = bitmap,
        landmarks = landmarks,
        facePointCount = landmarks.size / 2,
        elapsedMs = elapsed,
      )
    } catch (e: Throwable) {
      Log.e(TAG, "Camera frame processing failed", e)
      null
    }
  }

  private fun applyFilterParams(params: FilterParams) {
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
      lastDetectedLandmarks = landmarks
      hasActiveLandmarks = true
    } else if (hasActiveLandmarks) {
      // Clear cached landmarks cleanly when no face is present in a new image/frame.
      val empty = FloatArray(0)
      faceReshapeFilter?.SetProperty("face_landmark", empty)
      lipstickFilter?.SetProperty("face_landmark", empty)
      blusherFilter?.SetProperty("face_landmark", empty)
      lastDetectedLandmarks = empty
      hasActiveLandmarks = false
    }
  }

  fun release() {
    isReady = false
    lastAppliedParams = null
    lastDetectedLandmarks = FloatArray(0)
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
  }
}
