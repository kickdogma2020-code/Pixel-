package com.example.ui.components

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ColorGradeParams
import com.example.data.RgbaFrame
import com.example.engine.ColorGradeProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.min

/**
 * OpenGL ES 2.0 renderer that:
 * 1. Uploads raw RGBA frames directly via glTexSubImage2D (reusing GPU textures and ByteBuffers).
 * 2. Applies real-time 512x512 3D LUT filters (lookup_light.png, lookup_custom.png from GPUPixel
 *    AAR assets) plus film grades, brightness, contrast, saturation, warmth, and vignette in GLSL.
 * 3. Renders zero-latency before/after split comparison right in the fragment shader.
 */
class GPUPixelGLRenderer(private val context: Context) : GLSurfaceView.Renderer {

  private val lock = Any()

  private var programId = 0
  private var aPosition = 0
  private var aTexCoord = 0
  private var uTexProcessed = 0
  private var uTexOriginal = 0
  private var uTexLut = 0
  private var uCompareMode = 0
  private var uSplitX = 0
  private var uShowDivider = 0

  private var uLutMode = 0
  private var uLutIntensity = 0
  private var uBrightness = 0
  private var uContrast = 0
  private var uSaturation = 0
  private var uWarmth = 0
  private var uVignette = 0

  private var processedTexId = 0
  private var originalTexId = 0
  private var lutTexId = 0
  private var processedTexW = 0
  private var processedTexH = 0
  private var originalTexW = 0
  private var originalTexH = 0
  private var loadedLutAsset: String? = null

  private var pendingProcessed: RgbaFrame? = null
  private var pendingOriginal: RgbaFrame? = null
  private var processedBuffer: ByteBuffer? = null
  private var originalBuffer: ByteBuffer? = null
  private var processedDirty = false
  private var originalDirty = false

  @Volatile private var viewWidth = 1
  @Volatile private var viewHeight = 1
  @Volatile private var contentScaleMode = SCALE_FIT
  @Volatile private var compareMode = COMPARE_PROCESSED
  @Volatile private var splitFraction = 0.5f
  @Volatile private var activeFrameWidth = 0
  @Volatile private var activeFrameHeight = 0
  @Volatile private var colorGrade: ColorGradeParams = ColorGradeParams.NEUTRAL

  private var geometryDirty = true

  private val vertexBuffer: FloatBuffer =
    ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
      put(FULL_QUAD_VERTICES)
      position(0)
    }

  private val texCoordBuffer: FloatBuffer =
    ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
      put(FULL_QUAD_TEXCOORDS)
      position(0)
    }

  fun updateFrames(processed: RgbaFrame?, original: RgbaFrame?) {
    synchronized(lock) {
      if (processed != null && processed !== pendingProcessed) {
        pendingProcessed = processed
        processedDirty = true
        if (activeFrameWidth != processed.width || activeFrameHeight != processed.height) {
          activeFrameWidth = processed.width
          activeFrameHeight = processed.height
          geometryDirty = true
        }
      }
      if (original != null && original !== pendingOriginal) {
        pendingOriginal = original
        originalDirty = true
        if (activeFrameWidth == 0 && activeFrameHeight == 0) {
          activeFrameWidth = original.width
          activeFrameHeight = original.height
          geometryDirty = true
        }
      }
    }
  }

  fun updateDisplayParams(
    isCrop: Boolean,
    isCompareMode: Boolean,
    isHoldingOriginal: Boolean,
    splitPos: Float,
    grade: ColorGradeParams,
  ) {
    val nextScale = if (isCrop) SCALE_CROP else SCALE_FIT
    if (nextScale != contentScaleMode) {
      contentScaleMode = nextScale
      geometryDirty = true
    }
    compareMode =
      when {
        isHoldingOriginal -> COMPARE_ORIGINAL
        isCompareMode -> COMPARE_SPLIT
        else -> COMPARE_PROCESSED
      }
    splitFraction = splitPos.coerceIn(0.05f, 0.95f)
    colorGrade = grade
  }

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES20.glClearColor(0.024f, 0.024f, 0.035f, 1.0f)
    programId = linkProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    aPosition = GLES20.glGetAttribLocation(programId, "aPosition")
    aTexCoord = GLES20.glGetAttribLocation(programId, "aTexCoord")
    uTexProcessed = GLES20.glGetUniformLocation(programId, "uTexProcessed")
    uTexOriginal = GLES20.glGetUniformLocation(programId, "uTexOriginal")
    uTexLut = GLES20.glGetUniformLocation(programId, "uTexLut")
    uCompareMode = GLES20.glGetUniformLocation(programId, "uCompareMode")
    uSplitX = GLES20.glGetUniformLocation(programId, "uSplitX")
    uShowDivider = GLES20.glGetUniformLocation(programId, "uShowDivider")
    uLutMode = GLES20.glGetUniformLocation(programId, "uLutMode")
    uLutIntensity = GLES20.glGetUniformLocation(programId, "uLutIntensity")
    uBrightness = GLES20.glGetUniformLocation(programId, "uBrightness")
    uContrast = GLES20.glGetUniformLocation(programId, "uContrast")
    uSaturation = GLES20.glGetUniformLocation(programId, "uSaturation")
    uWarmth = GLES20.glGetUniformLocation(programId, "uWarmth")
    uVignette = GLES20.glGetUniformLocation(programId, "uVignette")

    val textures = IntArray(3)
    GLES20.glGenTextures(3, textures, 0)
    processedTexId = textures[0]
    originalTexId = textures[1]
    lutTexId = textures[2]
    configureTexture(processedTexId)
    configureTexture(originalTexId)
    configureTexture(lutTexId)

    loadedLutAsset = null
    synchronized(lock) {
      processedTexW = 0
      processedTexH = 0
      originalTexW = 0
      originalTexH = 0
      if (pendingProcessed != null) processedDirty = true
      if (pendingOriginal != null) originalDirty = true
      geometryDirty = true
    }
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    viewWidth = width.coerceAtLeast(1)
    viewHeight = height.coerceAtLeast(1)
    GLES20.glViewport(0, 0, viewWidth, viewHeight)
    geometryDirty = true
  }

  override fun onDrawFrame(gl: GL10?) {
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

    var hasFrame = false
    synchronized(lock) {
      if (processedDirty && pendingProcessed != null) {
        uploadTexture(texId = processedTexId, frame = pendingProcessed!!, isProcessed = true)
        processedDirty = false
      }
      if (originalDirty && pendingOriginal != null) {
        uploadTexture(texId = originalTexId, frame = pendingOriginal!!, isProcessed = false)
        originalDirty = false
      }
      hasFrame = processedTexW > 0 || originalTexW > 0
      if (geometryDirty && activeFrameWidth > 0 && activeFrameHeight > 0) {
        updateQuadVertices(activeFrameWidth, activeFrameHeight)
        geometryDirty = false
      }
    }

    if (!hasFrame || programId == 0) return

    val grade = colorGrade
    val lut = grade.lutFilter
    val desiredAsset = if (lut.shaderMode == 1) lut.assetName else null
    if (desiredAsset != null && desiredAsset != loadedLutAsset) {
      val bmp = ColorGradeProcessor.loadLutBitmap(context, desiredAsset)
      if (bmp != null) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        loadedLutAsset = desiredAsset
      }
    }

    GLES20.glUseProgram(programId)

    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (processedTexW > 0) processedTexId else originalTexId)
    GLES20.glUniform1i(uTexProcessed, 0)

    GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (originalTexW > 0) originalTexId else processedTexId)
    GLES20.glUniform1i(uTexOriginal, 1)

    GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
    GLES20.glUniform1i(uTexLut, 2)

    val mode = compareMode
    GLES20.glUniform1i(uCompareMode, mode)
    GLES20.glUniform1f(uSplitX, splitFraction * viewWidth.toFloat())
    GLES20.glUniform1i(uShowDivider, if (mode == COMPARE_SPLIT) 1 else 0)

    val effectiveLutMode =
      if (lut.shaderMode == 1 && loadedLutAsset == null) 0 else lut.shaderMode
    GLES20.glUniform1i(uLutMode, effectiveLutMode)
    GLES20.glUniform1f(uLutIntensity, grade.lutIntensity.coerceIn(0f, 1f))
    GLES20.glUniform1f(uBrightness, grade.brightness)
    GLES20.glUniform1f(uContrast, grade.contrast)
    GLES20.glUniform1f(uSaturation, grade.saturation)
    GLES20.glUniform1f(uWarmth, grade.warmth)
    GLES20.glUniform1f(uVignette, grade.vignette.coerceIn(0f, 1f))

    vertexBuffer.position(0)
    GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)
    GLES20.glEnableVertexAttribArray(aPosition)

    texCoordBuffer.position(0)
    GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)
    GLES20.glEnableVertexAttribArray(aTexCoord)

    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

    GLES20.glDisableVertexAttribArray(aPosition)
    GLES20.glDisableVertexAttribArray(aTexCoord)
  }

  private fun uploadTexture(texId: Int, frame: RgbaFrame, isProcessed: Boolean) {
    val needed = frame.width * frame.height * 4
    if (frame.bytes.size < needed) return

    var buf = if (isProcessed) processedBuffer else originalBuffer
    if (buf == null || buf.capacity() < needed) {
      buf = ByteBuffer.allocateDirect(needed).order(ByteOrder.nativeOrder())
      if (isProcessed) processedBuffer = buf else originalBuffer = buf
    }
    buf.clear()
    buf.put(frame.bytes, 0, needed)
    buf.position(0)

    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
    val prevW = if (isProcessed) processedTexW else originalTexW
    val prevH = if (isProcessed) processedTexH else originalTexH

    if (prevW == frame.width && prevH == frame.height) {
      GLES20.glTexSubImage2D(
        GLES20.GL_TEXTURE_2D,
        0,
        0,
        0,
        frame.width,
        frame.height,
        GLES20.GL_RGBA,
        GLES20.GL_UNSIGNED_BYTE,
        buf,
      )
    } else {
      GLES20.glTexImage2D(
        GLES20.GL_TEXTURE_2D,
        0,
        GLES20.GL_RGBA,
        frame.width,
        frame.height,
        0,
        GLES20.GL_RGBA,
        GLES20.GL_UNSIGNED_BYTE,
        buf,
      )
      if (isProcessed) {
        processedTexW = frame.width
        processedTexH = frame.height
      } else {
        originalTexW = frame.width
        originalTexH = frame.height
      }
    }
  }

  private fun updateQuadVertices(frameW: Int, frameH: Int) {
    val vw = viewWidth.toFloat()
    val vh = viewHeight.toFloat()
    val fw = frameW.toFloat()
    val fh = frameH.toFloat()
    val scale =
      if (contentScaleMode == SCALE_CROP) {
        maxOf(vw / fw, vh / fh)
      } else {
        min(vw / fw, vh / fh)
      }
    val ndcW = (fw * scale) / vw
    val ndcH = (fh * scale) / vh

    val verts =
      floatArrayOf(
        -ndcW, -ndcH,
        ndcW, -ndcH,
        -ndcW, ndcH,
        ndcW, ndcH,
      )
    vertexBuffer.clear()
    vertexBuffer.put(verts)
    vertexBuffer.position(0)
  }

  private fun configureTexture(texId: Int) {
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
  }

  private fun compileShader(type: Int, source: String): Int {
    val shader = GLES20.glCreateShader(type)
    GLES20.glShaderSource(shader, source)
    GLES20.glCompileShader(shader)
    return shader
  }

  private fun linkProgram(vsSource: String, fsSource: String): Int {
    val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSource)
    val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSource)
    val program = GLES20.glCreateProgram()
    GLES20.glAttachShader(program, vs)
    GLES20.glAttachShader(program, fs)
    GLES20.glLinkProgram(program)
    GLES20.glDeleteShader(vs)
    GLES20.glDeleteShader(fs)
    return program
  }

  companion object {
    private const val SCALE_FIT = 0
    private const val SCALE_CROP = 1

    private const val COMPARE_PROCESSED = 0
    private const val COMPARE_SPLIT = 1
    private const val COMPARE_ORIGINAL = 2

    private val FULL_QUAD_VERTICES =
      floatArrayOf(
        -1f, -1f,
        1f, -1f,
        -1f, 1f,
        1f, 1f,
      )

    private val FULL_QUAD_TEXCOORDS =
      floatArrayOf(
        0f, 1f,
        1f, 1f,
        0f, 0f,
        1f, 0f,
      )

    private const val VERTEX_SHADER =
      """
      attribute vec4 aPosition;
      attribute vec2 aTexCoord;
      varying vec2 vTexCoord;
      void main() {
        gl_Position = aPosition;
        vTexCoord = aTexCoord;
      }
      """

    private const val FRAGMENT_SHADER =
      """
      precision highp float;
      varying vec2 vTexCoord;
      uniform sampler2D uTexProcessed;
      uniform sampler2D uTexOriginal;
      uniform sampler2D uTexLut;
      uniform int uCompareMode;
      uniform float uSplitX;
      uniform int uShowDivider;
      uniform int uLutMode;
      uniform float uLutIntensity;
      uniform float uBrightness;
      uniform float uContrast;
      uniform float uSaturation;
      uniform float uWarmth;
      uniform float uVignette;

      vec3 applyLut3D(vec3 baseColor) {
        float blueColor = baseColor.b * 63.0;
        vec2 quad1;
        quad1.y = floor(floor(blueColor) / 8.0);
        quad1.x = floor(blueColor) - (quad1.y * 8.0);
        vec2 quad2;
        quad2.y = floor(ceil(blueColor) / 8.0);
        quad2.x = ceil(blueColor) - (quad2.y * 8.0);

        vec2 texPos1;
        texPos1.x = (quad1.x * 0.125) + 0.5/512.0 + ((0.125 - 1.0/512.0) * baseColor.r);
        texPos1.y = (quad1.y * 0.125) + 0.5/512.0 + ((0.125 - 1.0/512.0) * baseColor.g);
        vec2 texPos2;
        texPos2.x = (quad2.x * 0.125) + 0.5/512.0 + ((0.125 - 1.0/512.0) * baseColor.r);
        texPos2.y = (quad2.y * 0.125) + 0.5/512.0 + ((0.125 - 1.0/512.0) * baseColor.g);

        vec3 newColor1 = texture2D(uTexLut, texPos1).rgb;
        vec3 newColor2 = texture2D(uTexLut, texPos2).rgb;
        return mix(newColor1, newColor2, fract(blueColor));
      }

      vec3 applyColorGrade(vec3 c, vec2 uv) {
        vec3 col = c;
        if (uLutMode == 1 && uLutIntensity > 0.001) {
          vec3 mapped = applyLut3D(clamp(col, 0.0, 1.0));
          col = mix(col, mapped, uLutIntensity);
        } else if (uLutMode == 2 && uLutIntensity > 0.001) {
          float g = dot(col, vec3(0.2126, 0.7152, 0.0722));
          float fg = clamp((g - 0.5) * 1.12 + 0.5, 0.0, 1.0);
          col = mix(col, vec3(fg), uLutIntensity);
        } else if (uLutMode == 3 && uLutIntensity > 0.001) {
          vec3 warm = clamp(vec3(col.r * 1.07 + 0.025, col.g * 1.02 + 0.01, col.b * 0.90 + 0.015), 0.0, 1.0);
          col = mix(col, warm, uLutIntensity);
        } else if (uLutMode == 4 && uLutIntensity > 0.001) {
          vec3 cool = clamp(vec3(col.r * 0.92, col.g * 1.01 + 0.01, col.b * 1.09 + 0.02), 0.0, 1.0);
          col = mix(col, cool, uLutIntensity);
        }

        col = (col + uBrightness - 0.5) * uContrast + 0.5;
        col.r += uWarmth * 0.09;
        col.b -= uWarmth * 0.09;
        float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
        col = mix(vec3(luma), col, uSaturation);

        if (uVignette > 0.001) {
          float dist = length(uv - vec2(0.5, 0.5));
          float vig = smoothstep(0.75, 0.28, dist * (0.9 + uVignette * 0.65));
          col *= mix(1.0, vig, uVignette);
        }
        return clamp(col, 0.0, 1.0);
      }

      void main() {
        vec4 originalTex = texture2D(uTexOriginal, vTexCoord);
        if (uCompareMode == 2) {
          gl_FragColor = originalTex;
        } else if (uCompareMode == 1) {
          if (gl_FragCoord.x < uSplitX) {
            gl_FragColor = originalTex;
          } else {
            vec4 processedTex = texture2D(uTexProcessed, vTexCoord);
            gl_FragColor = vec4(applyColorGrade(processedTex.rgb, vTexCoord), processedTex.a);
          }
          if (uShowDivider == 1 && abs(gl_FragCoord.x - uSplitX) < 1.5) {
            gl_FragColor = mix(gl_FragColor, vec4(1.0, 1.0, 1.0, 1.0), 0.92);
          }
        } else {
          vec4 processedTex = texture2D(uTexProcessed, vTexCoord);
          gl_FragColor = vec4(applyColorGrade(processedTex.rgb, vTexCoord), processedTex.a);
        }
      }
      """
  }
}

@Composable
fun GPUPixelGLViewport(
  processedFrame: RgbaFrame?,
  originalFrame: RgbaFrame?,
  contentScale: ContentScale,
  isCompareMode: Boolean,
  isHoldingOriginal: Boolean,
  splitFraction: Float,
  colorGrade: ColorGradeParams,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val renderer = remember { GPUPixelGLRenderer(context.applicationContext) }
  val glViewRef = remember { arrayOfNulls<GLSurfaceView>(1) }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> glViewRef[0]?.onResume()
        Lifecycle.Event.ON_PAUSE -> glViewRef[0]?.onPause()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      glViewRef[0] = null
    }
  }

  LaunchedEffect(
    processedFrame,
    originalFrame,
    contentScale,
    isCompareMode,
    isHoldingOriginal,
    splitFraction,
    colorGrade,
  ) {
    renderer.updateDisplayParams(
      isCrop = contentScale == ContentScale.Crop,
      isCompareMode = isCompareMode,
      isHoldingOriginal = isHoldingOriginal,
      splitPos = splitFraction,
      grade = colorGrade,
    )
    renderer.updateFrames(processedFrame, originalFrame)
    glViewRef[0]?.requestRender()
  }

  AndroidView(
    factory = { ctx: Context ->
      GLSurfaceView(ctx).apply {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        glViewRef[0] = this
      }
    },
    update = { view ->
      glViewRef[0] = view
      view.requestRender()
    },
    modifier = modifier,
  )
}
