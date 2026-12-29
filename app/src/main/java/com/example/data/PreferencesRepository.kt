package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.studioDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "gpupixel_studio_prefs")

data class StoredStudioPreferences(
  val filterParams: FilterParams,
  val selectedPresetId: String?,
  val showLandmarks: Boolean,
  val customPresets: List<CustomPreset>,
  val lastSavedUri: String?,
)

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val SKIN_SMOOTHING = floatPreferencesKey("skin_smoothing")
    val WHITENESS = floatPreferencesKey("whiteness")
    val THIN_FACE = floatPreferencesKey("thin_face")
    val BIG_EYE = floatPreferencesKey("big_eye")
    val LIPSTICK = floatPreferencesKey("lipstick")
    val BLUSHER = floatPreferencesKey("blusher")
    val LIPSTICK_SHADE = stringPreferencesKey("lipstick_shade")
    val BLUSHER_SHADE = stringPreferencesKey("blusher_shade")
    val LUT_ID = stringPreferencesKey("lut_id")
    val LUT_INTENSITY = floatPreferencesKey("lut_intensity")
    val BRIGHTNESS = floatPreferencesKey("brightness")
    val CONTRAST = floatPreferencesKey("contrast")
    val SATURATION = floatPreferencesKey("saturation")
    val WARMTH = floatPreferencesKey("warmth")
    val VIGNETTE = floatPreferencesKey("vignette")
    val PRESET_ID = stringPreferencesKey("preset_id")
    val SHOW_LANDMARKS = booleanPreferencesKey("show_landmarks")
    val CUSTOM_PRESETS_JSON = stringPreferencesKey("custom_presets_json")
    val LAST_SAVED_URI = stringPreferencesKey("last_saved_uri")
  }

  val preferencesFlow: Flow<StoredStudioPreferences> =
    context.studioDataStore.data.map { prefs ->
      val defaults = FilterParams()
      val cgDefaults = ColorGradeParams.NEUTRAL
      StoredStudioPreferences(
        filterParams =
          FilterParams(
            skinSmoothing = prefs[Keys.SKIN_SMOOTHING] ?: defaults.skinSmoothing,
            whiteness = prefs[Keys.WHITENESS] ?: defaults.whiteness,
            thinFace = prefs[Keys.THIN_FACE] ?: defaults.thinFace,
            bigEye = prefs[Keys.BIG_EYE] ?: defaults.bigEye,
            lipstick = prefs[Keys.LIPSTICK] ?: defaults.lipstick,
            blusher = prefs[Keys.BLUSHER] ?: defaults.blusher,
            lipstickShadeId = prefs[Keys.LIPSTICK_SHADE] ?: defaults.lipstickShadeId,
            blusherShadeId = prefs[Keys.BLUSHER_SHADE] ?: defaults.blusherShadeId,
            colorGrade =
              ColorGradeParams(
                lutId = prefs[Keys.LUT_ID] ?: cgDefaults.lutId,
                lutIntensity = prefs[Keys.LUT_INTENSITY] ?: cgDefaults.lutIntensity,
                brightness = prefs[Keys.BRIGHTNESS] ?: cgDefaults.brightness,
                contrast = prefs[Keys.CONTRAST] ?: cgDefaults.contrast,
                saturation = prefs[Keys.SATURATION] ?: cgDefaults.saturation,
                warmth = prefs[Keys.WARMTH] ?: cgDefaults.warmth,
                vignette = prefs[Keys.VIGNETTE] ?: cgDefaults.vignette,
              ),
          ),
        selectedPresetId = prefs[Keys.PRESET_ID] ?: "natural",
        showLandmarks = prefs[Keys.SHOW_LANDMARKS] ?: false,
        customPresets = decodeCustomPresets(prefs[Keys.CUSTOM_PRESETS_JSON]),
        lastSavedUri = prefs[Keys.LAST_SAVED_URI],
      )
    }

  suspend fun saveFilterParams(params: FilterParams, presetId: String?) {
    context.studioDataStore.edit { prefs ->
      prefs[Keys.SKIN_SMOOTHING] = params.skinSmoothing
      prefs[Keys.WHITENESS] = params.whiteness
      prefs[Keys.THIN_FACE] = params.thinFace
      prefs[Keys.BIG_EYE] = params.bigEye
      prefs[Keys.LIPSTICK] = params.lipstick
      prefs[Keys.BLUSHER] = params.blusher
      prefs[Keys.LIPSTICK_SHADE] = params.lipstickShadeId
      prefs[Keys.BLUSHER_SHADE] = params.blusherShadeId
      prefs[Keys.LUT_ID] = params.colorGrade.lutId
      prefs[Keys.LUT_INTENSITY] = params.colorGrade.lutIntensity
      prefs[Keys.BRIGHTNESS] = params.colorGrade.brightness
      prefs[Keys.CONTRAST] = params.colorGrade.contrast
      prefs[Keys.SATURATION] = params.colorGrade.saturation
      prefs[Keys.WARMTH] = params.colorGrade.warmth
      prefs[Keys.VIGNETTE] = params.colorGrade.vignette
      if (presetId != null) {
        prefs[Keys.PRESET_ID] = presetId
      } else {
        prefs.remove(Keys.PRESET_ID)
      }
    }
  }

  suspend fun saveShowLandmarks(show: Boolean) {
    context.studioDataStore.edit { prefs -> prefs[Keys.SHOW_LANDMARKS] = show }
  }

  suspend fun saveCustomPresets(presets: List<CustomPreset>) {
    val json = encodeCustomPresets(presets)
    context.studioDataStore.edit { prefs -> prefs[Keys.CUSTOM_PRESETS_JSON] = json }
  }

  suspend fun saveLastSavedUri(uriString: String?) {
    context.studioDataStore.edit { prefs ->
      if (uriString != null) {
        prefs[Keys.LAST_SAVED_URI] = uriString
      } else {
        prefs.remove(Keys.LAST_SAVED_URI)
      }
    }
  }

  private fun encodeCustomPresets(presets: List<CustomPreset>): String {
    val arr = JSONArray()
    presets.forEach { preset ->
      val p = preset.params
      val cg = p.colorGrade
      val obj =
        JSONObject()
          .put("id", preset.id)
          .put("name", preset.name)
          .put("skinSmoothing", p.skinSmoothing.toDouble())
          .put("whiteness", p.whiteness.toDouble())
          .put("thinFace", p.thinFace.toDouble())
          .put("bigEye", p.bigEye.toDouble())
          .put("lipstick", p.lipstick.toDouble())
          .put("blusher", p.blusher.toDouble())
          .put("lipstickShadeId", p.lipstickShadeId)
          .put("blusherShadeId", p.blusherShadeId)
          .put("lutId", cg.lutId)
          .put("lutIntensity", cg.lutIntensity.toDouble())
          .put("brightness", cg.brightness.toDouble())
          .put("contrast", cg.contrast.toDouble())
          .put("saturation", cg.saturation.toDouble())
          .put("warmth", cg.warmth.toDouble())
          .put("vignette", cg.vignette.toDouble())
      arr.put(obj)
    }
    return arr.toString()
  }

  private fun decodeCustomPresets(raw: String?): List<CustomPreset> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          val id = obj.optString("id")
          val name = obj.optString("name")
          if (id.isBlank() || name.isBlank()) continue
          val params =
            FilterParams(
              skinSmoothing = obj.optDouble("skinSmoothing", 0.0).toFloat(),
              whiteness = obj.optDouble("whiteness", 0.0).toFloat(),
              thinFace = obj.optDouble("thinFace", 0.0).toFloat(),
              bigEye = obj.optDouble("bigEye", 0.0).toFloat(),
              lipstick = obj.optDouble("lipstick", 0.0).toFloat(),
              blusher = obj.optDouble("blusher", 0.0).toFloat(),
              lipstickShadeId = obj.optString("lipstickShadeId", "default"),
              blusherShadeId = obj.optString("blusherShadeId", "default"),
              colorGrade =
                ColorGradeParams(
                  lutId = obj.optString("lutId", LutFilter.NONE.id),
                  lutIntensity = obj.optDouble("lutIntensity", 0.75).toFloat(),
                  brightness = obj.optDouble("brightness", 0.0).toFloat(),
                  contrast = obj.optDouble("contrast", 1.0).toFloat(),
                  saturation = obj.optDouble("saturation", 1.0).toFloat(),
                  warmth = obj.optDouble("warmth", 0.0).toFloat(),
                  vignette = obj.optDouble("vignette", 0.0).toFloat(),
                ),
            )
          add(CustomPreset(id = id, name = name, params = params))
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }
}
