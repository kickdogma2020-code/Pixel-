package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.example.data.ColorGradeParams
import com.example.data.LutFilter
import java.io.File
import java.io.FileOutputStream
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Shared asset loader & CPU parity processor for GPUPixel v1.3.1 512x512 3D LUTs,
 * color grading export parity, and alpha-preserving makeup PNG mask tinting.
 */
object ColorGradeProcessor {

  fun loadLutBitmap(context: Context, assetName: String): Bitmap? {
    return try {
      context.assets.open(assetName).use { input ->
        BitmapFactory.decodeStream(
          input,
          null,
          BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
          },
        )
      }
    } catch (_: Exception) {
      null
    }
  }

  /**
   * Re-tints a GPUPixel makeup texture PNG ([sourceFile]) using the target [colorArgb] while
   * preserving pure white (#FFFFFF) neutral background areas (GPUPixel v1.3.1 mouth.png and
   * blusher.png are opaque RGBA PNGs with alpha=255 everywhere and use multiply blending where
   * white means 0% coverage), saving to [targetFile].
   */
  fun tintMakeupMaskPng(sourceFile: File, targetFile: File, colorArgb: Long): Boolean {
    return try {
      if (!sourceFile.exists()) return false
      val opts =
        BitmapFactory.Options().apply {
          inScaled = false
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      val src = BitmapFactory.decodeFile(sourceFile.absolutePath, opts) ?: return false
      val w = src.width
      val h = src.height
      val pixels = IntArray(w * h)
      src.getPixels(pixels, 0, w, 0, 0, w, h)
      src.recycle()

      val targetR = ((colorArgb shr 16) and 0xFF).toFloat()
      val targetG = ((colorArgb shr 8) and 0xFF).toFloat()
      val targetB = (colorArgb and 0xFF).toFloat()

      var maxInk = 0f
      for (i in pixels.indices) {
        val px = pixels[i]
        val a = (px ushr 24) and 0xFF
        if (a == 0) continue
        val r = (px shr 16) and 0xFF
        val g = (px shr 8) and 0xFF
        val b = px and 0xFF
        val ink = 1f - min(r, min(g, b)) / 255f
        if (ink > maxInk) maxInk = ink
      }

      if (maxInk <= 0.005f) return false

      // Preserve soft cheek blush opacity (maxInk ~0.13) vs richer lipstick pigment (maxInk ~0.84).
      val peakBlend =
        if (maxInk < 0.35f) (maxInk * 1.8f).coerceAtMost(0.32f)
        else maxInk.coerceAtMost(0.92f)

      for (i in pixels.indices) {
        val px = pixels[i]
        val a = (px ushr 24) and 0xFF
        if (a == 0) continue
        val r = (px shr 16) and 0xFF
        val g = (px shr 8) and 0xFF
        val b = px and 0xFF
        val ink = 1f - min(r, min(g, b)) / 255f
        if (ink <= 0.004f) {
          // Keep background exact #FFFFFF so multiply blend leaves the rest of the face untouched.
          pixels[i] = Color.argb(a, 255, 255, 255)
          continue
        }
        val normalized = (ink / maxInk).coerceIn(0f, 1f)
        val blend = normalized * peakBlend
        val nr = (255f + (targetR - 255f) * blend).toInt().coerceIn(0, 255)
        val ng = (255f + (targetG - 255f) * blend).toInt().coerceIn(0, 255)
        val nb = (255f + (targetB - 255f) * blend).toInt().coerceIn(0, 255)
        pixels[i] = Color.argb(a, nr, ng, nb)
      }

      val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
      out.setPixels(pixels, 0, w, 0, 0, w, h)
      FileOutputStream(targetFile).use { stream -> out.compress(Bitmap.CompressFormat.PNG, 100, stream) }
      out.recycle()
      true
    } catch (_: Exception) {
      false
    }
  }

  /**
   * Applies the exact same LUT & color grade math as [GPUPixelGLRenderer]'s fragment shader so
   * saved JPEGs match the live OpenGL preview pixel-for-pixel.
   */
  fun applyToBitmap(context: Context, bitmap: Bitmap, grade: ColorGradeParams): Bitmap {
    if (grade.isNeutral) return bitmap

    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    val lut = grade.lutFilter
    val lutPixels: IntArray? =
      if (lut.shaderMode == 1 && lut.assetName != null) {
        loadLutBitmap(context, lut.assetName)?.let { lutBmp ->
          val arr = IntArray(lutBmp.width * lutBmp.height)
          if (lutBmp.width == 512 && lutBmp.height == 512) {
            lutBmp.getPixels(arr, 0, 512, 0, 0, 512, 512)
            lutBmp.recycle()
            arr
          } else {
            lutBmp.recycle()
            null
          }
        }
      } else {
        null
      }

    val intensity = grade.lutIntensity.coerceIn(0f, 1f)
    val brightness = grade.brightness
    val contrast = grade.contrast
    val saturation = grade.saturation
    val warmth = grade.warmth
    val vignette = grade.vignette
    val invW = 1f / w.toFloat()
    val invH = 1f / h.toFloat()

    for (y in 0 until h) {
      val ny = (y + 0.5f) * invH - 0.5f
      val rowOff = y * w
      for (x in 0 until w) {
        val px = pixels[rowOff + x]
        val a = (px ushr 24) and 0xFF
        var r = ((px shr 16) and 0xFF) / 255f
        var g = ((px shr 8) and 0xFF) / 255f
        var b = (px and 0xFF) / 255f

        // 1. LUT / Preset film grade
        when (lut.shaderMode) {
          1 -> {
            if (lutPixels != null && intensity > 0.001f) {
              val blueColor = b * 63f
              val q1 = floor(blueColor).toInt().coerceIn(0, 63)
              val q2 = (q1 + 1).coerceIn(0, 63)
              val frac = blueColor - q1

              val s1 = sampleLutTile(lutPixels, q1, r, g)
              val s2 = sampleLutTile(lutPixels, q2, r, g)
              val lr = s1[0] + (s2[0] - s1[0]) * frac
              val lg = s1[1] + (s2[1] - s1[1]) * frac
              val lb = s1[2] + (s2[2] - s1[2]) * frac
              r += (lr - r) * intensity
              g += (lg - g) * intensity
              b += (lb - b) * intensity
            }
          }
          2 -> { // Monochrome
            val gray = 0.2126f * r + 0.7152f * g + 0.0722f * b
            val filmGray = ((gray - 0.5f) * 1.12f + 0.5f).coerceIn(0f, 1f)
            r += (filmGray - r) * intensity
            g += (filmGray - g) * intensity
            b += (filmGray - b) * intensity
          }
          3 -> { // Warm film
            val wr = (r * 1.07f + 0.025f).coerceIn(0f, 1f)
            val wg = (g * 1.02f + 0.01f).coerceIn(0f, 1f)
            val wb = (b * 0.90f + 0.015f).coerceIn(0f, 1f)
            r += (wr - r) * intensity
            g += (wg - g) * intensity
            b += (wb - b) * intensity
          }
          4 -> { // Cool frost
            val cr = (r * 0.92f).coerceIn(0f, 1f)
            val cg = (g * 1.01f + 0.01f).coerceIn(0f, 1f)
            val cb = (b * 1.09f + 0.02f).coerceIn(0f, 1f)
            r += (cr - r) * intensity
            g += (cg - g) * intensity
            b += (cb - b) * intensity
          }
        }

        // 2. Brightness & contrast
        r = (r + brightness - 0.5f) * contrast + 0.5f
        g = (g + brightness - 0.5f) * contrast + 0.5f
        b = (b + brightness - 0.5f) * contrast + 0.5f

        // 3. Warmth
        r += warmth * 0.09f
        b -= warmth * 0.09f

        // 4. Saturation
        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        r = luma + (r - luma) * saturation
        g = luma + (g - luma) * saturation
        b = luma + (b - luma) * saturation

        // 5. Vignette
        if (vignette > 0.001f) {
          val nx = (x + 0.5f) * invW - 0.5f
          val dist = sqrt(nx * nx + ny * ny)
          val vig = smoothstep(0.75f, 0.28f, dist * (0.9f + vignette * 0.65f))
          val factor = 1f + (vig - 1f) * vignette
          r *= factor
          g *= factor
          b *= factor
        }

        pixels[rowOff + x] =
          Color.argb(
            a,
            (r * 255f).toInt().coerceIn(0, 255),
            (g * 255f).toInt().coerceIn(0, 255),
            (b * 255f).toInt().coerceIn(0, 255),
          )
      }
    }

    val out =
      if (bitmap.isMutable) bitmap else Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
  }

  private fun sampleLutTile(lut: IntArray, tile: Int, r: Float, g: Float): FloatArray {
    val row = tile / 8
    val col = tile - row * 8
    val px = ((col * 64f + 0.5f + r.coerceIn(0f, 1f) * 63f)).toInt().coerceIn(0, 511)
    val py = ((row * 64f + 0.5f + g.coerceIn(0f, 1f) * 63f)).toInt().coerceIn(0, 511)
    val c = lut[py * 512 + px]
    return floatArrayOf(
      ((c shr 16) and 0xFF) / 255f,
      ((c shr 8) and 0xFF) / 255f,
      (c and 0xFF) / 255f,
    )
  }

  private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
  }
}
