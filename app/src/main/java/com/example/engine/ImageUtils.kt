package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {

  /**
   * Decodes a drawable resource or URI into an ARGB_8888 Bitmap scaled down to [maxDimension]
   * so GPUPixel real-time photo processing remains responsive on all devices.
   */
  fun decodeSampleBitmap(context: Context, resId: Int, maxDimension: Int = 1080): Bitmap {
    val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(context.resources, resId, boundsOptions)
    val sampleSize =
      calculateInSampleSize(boundsOptions.outWidth, boundsOptions.outHeight, maxDimension)
    val decodeOptions =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    val raw = BitmapFactory.decodeResource(context.resources, resId, decodeOptions)
    return scaleToMaxDimension(raw, maxDimension)
  }

  fun decodeUriBitmap(context: Context, uri: Uri, maxDimension: Int = 1080): Bitmap? {
    return try {
      val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, boundsOptions)
      }
      if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

      val sampleSize =
        calculateInSampleSize(boundsOptions.outWidth, boundsOptions.outHeight, maxDimension)
      val decodeOptions =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      val decoded =
        context.contentResolver.openInputStream(uri)?.use { input ->
          BitmapFactory.decodeStream(input, null, decodeOptions)
        } ?: return null

      val rotationDegrees = readExifRotation(context, uri)
      val oriented =
        if (rotationDegrees != 0) {
          val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
          Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
            if (it !== decoded) decoded.recycle()
          }
        } else {
          decoded
        }
      scaleToMaxDimension(oriented, maxDimension)
    } catch (_: Exception) {
      null
    }
  }

  private fun readExifRotation(context: Context, uri: Uri): Int {
    return try {
      context.contentResolver.openInputStream(uri)?.use { input ->
        val exif = ExifInterface(input)
        when (
          exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        ) {
          ExifInterface.ORIENTATION_ROTATE_90 -> 90
          ExifInterface.ORIENTATION_ROTATE_180 -> 180
          ExifInterface.ORIENTATION_ROTATE_270 -> 270
          else -> 0
        }
      } ?: 0
    } catch (_: Exception) {
      0
    }
  }

  private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
    var sample = 1
    var largest = max(width, height)
    while (largest / 2 >= maxDim) {
      sample *= 2
      largest /= 2
    }
    return sample
  }

  private fun scaleToMaxDimension(bitmap: Bitmap, maxDim: Int): Bitmap {
    val ensured =
      if (bitmap.config == Bitmap.Config.ARGB_8888) {
        bitmap
      } else {
        bitmap.copy(Bitmap.Config.ARGB_8888, false).also {
          if (it !== bitmap) bitmap.recycle()
        }
      }
    val largest = max(ensured.width, ensured.height)
    if (largest <= maxDim) return ensured
    val scale = maxDim.toFloat() / largest.toFloat()
    val targetW = (ensured.width * scale).roundToInt().coerceAtLeast(1)
    val targetH = (ensured.height * scale).roundToInt().coerceAtLeast(1)
    // Make dimensions even for cleaner GPU/MarsFace stride handling.
    val evenW = if (targetW % 2 == 0) targetW else targetW - 1
    val evenH = if (targetH % 2 == 0) targetH else targetH - 1
    return Bitmap.createScaledBitmap(ensured, evenW.coerceAtLeast(2), evenH.coerceAtLeast(2), true)
      .also { if (it !== ensured) ensured.recycle() }
  }

  fun bitmapToRgbaBytes(bitmap: Bitmap): ByteArray {
    val argb =
      if (bitmap.config == Bitmap.Config.ARGB_8888) {
        bitmap
      } else {
        bitmap.copy(Bitmap.Config.ARGB_8888, false)
      }
    val byteCount = argb.width * argb.height * 4
    val buffer = ByteBuffer.allocateDirect(byteCount)
    argb.copyPixelsToBuffer(buffer)
    val bytes = ByteArray(byteCount)
    buffer.rewind()
    buffer.get(bytes)
    if (argb !== bitmap) argb.recycle()
    return bytes
  }

  fun rgbaBytesToBitmap(rgba: ByteArray, width: Int, height: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val buffer = ByteBuffer.wrap(rgba)
    bitmap.copyPixelsFromBuffer(buffer)
    return bitmap
  }

  /**
   * Copies tightly-packed RGBA_8888 pixel bytes out of a CameraX [ImageProxy], stripping any
   * rowStride padding added by hardware image buffers.
   */
  fun extractPackedRgba(imageProxy: ImageProxy, reuseBuffer: ByteArray? = null): ByteArray {
    val plane = imageProxy.planes[0]
    val width = imageProxy.width
    val height = imageProxy.height
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    val rowBytes = width * 4
    val outSize = rowBytes * height
    val out =
      if (reuseBuffer != null && reuseBuffer.size == outSize) reuseBuffer else ByteArray(outSize)
    val buffer = plane.buffer
    buffer.rewind()

    if (rowStride == rowBytes && pixelStride == 4) {
      buffer.get(out, 0, outSize)
    } else {
      val rowScratch = ByteArray(rowStride)
      for (y in 0 until height) {
        val remaining = buffer.remaining()
        val toRead = minOf(rowStride, remaining)
        buffer.get(rowScratch, 0, toRead)
        if (pixelStride == 4) {
          System.arraycopy(rowScratch, 0, out, y * rowBytes, rowBytes)
        } else {
          val dstRowOffset = y * rowBytes
          for (x in 0 until width) {
            val srcIdx = x * pixelStride
            val dstIdx = dstRowOffset + x * 4
            out[dstIdx] = rowScratch[srcIdx]
            out[dstIdx + 1] = rowScratch[srcIdx + 1]
            out[dstIdx + 2] = rowScratch[srcIdx + 2]
            out[dstIdx + 3] = rowScratch[srcIdx + 3]
          }
        }
      }
    }
    return out
  }

  fun rotateBitmap(source: Bitmap, degrees: Int, mirrorHorizontal: Boolean): Bitmap {
    if (degrees == 0 && !mirrorHorizontal) return source
    val matrix = Matrix()
    if (degrees != 0) matrix.postRotate(degrees.toFloat())
    if (mirrorHorizontal) matrix.postScale(-1f, 1f)
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
  }

  /**
   * Flips a packed RGBA byte buffer horizontally into [dst] (reusing pre-allocated buffers for
   * zero GC churn in live camera mode) so front-camera previews mirror naturally.
   */
  fun flipRgbaHorizontalInto(src: ByteArray, dst: ByteArray, width: Int, height: Int): ByteArray {
    val needed = width * height * 4
    val out = if (dst.size >= needed) dst else ByteArray(needed)
    val rowBytes = width * 4
    for (y in 0 until height) {
      val rowOffset = y * rowBytes
      for (x in 0 until width) {
        val srcIdx = rowOffset + x * 4
        val dstIdx = rowOffset + (width - 1 - x) * 4
        out[dstIdx] = src[srcIdx]
        out[dstIdx + 1] = src[srcIdx + 1]
        out[dstIdx + 2] = src[srcIdx + 2]
        out[dstIdx + 3] = src[srcIdx + 3]
      }
    }
    return out
  }

  /**
   * Rotates a packed RGBA buffer by 0/90/180/270 degrees in pure Kotlin as a fallback when
   * libgpupixel.so isn't loaded (e.g. x86_64 emulator without ARM translation).
   */
  fun rotateRgbaFallback(src: ByteArray, width: Int, height: Int, degrees: Int): ByteArray {
    val norm = ((degrees % 360) + 360) % 360
    if (norm == 0) return src
    val outW = if (norm == 90 || norm == 270) height else width
    val outH = if (norm == 90 || norm == 270) width else height
    val dst = ByteArray(outW * outH * 4)
    for (y in 0 until height) {
      for (x in 0 until width) {
        val dstX: Int
        val dstY: Int
        when (norm) {
          90 -> {
            dstX = height - 1 - y
            dstY = x
          }
          180 -> {
            dstX = width - 1 - x
            dstY = height - 1 - y
          }
          270 -> {
            dstX = y
            dstY = width - 1 - x
          }
          else -> {
            dstX = x
            dstY = y
          }
        }
        val s = (y * width + x) * 4
        val d = (dstY * outW + dstX) * 4
        dst[d] = src[s]
        dst[d + 1] = src[s + 1]
        dst[d + 2] = src[s + 2]
        dst[d + 3] = src[s + 3]
      }
    }
    return dst
  }

  /**
   * Saves a processed Bitmap to Pictures/GPUPixel Studio using MediaStore without requiring
   * broad storage permissions on Android 10+.
   */
  fun saveBitmapToGallery(context: Context, bitmap: Bitmap): Uri? {
    val fileName = "GPUPixel_${System.currentTimeMillis()}.jpg"
    val resolver = context.contentResolver
    val values =
      ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          put(
            MediaStore.Images.Media.RELATIVE_PATH,
            "${Environment.DIRECTORY_PICTURES}/GPUPixel Studio",
          )
          put(MediaStore.Images.Media.IS_PENDING, 1)
        }
      }

    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    return try {
      resolver.openOutputStream(uri)?.use { stream ->
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) {
          throw IllegalStateException("JPEG compression failed")
        }
      } ?: throw IllegalStateException("Output stream null")

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
      }
      uri
    } catch (_: Exception) {
      resolver.delete(uri, null, null)
      null
    }
  }
}
