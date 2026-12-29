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

private val Context.studioDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "gpupixel_studio_prefs")

data class StoredStudioPreferences(
  val filterParams: FilterParams,
  val selectedPresetId: String?,
  val showLandmarks: Boolean,
)

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val SKIN_SMOOTHING = floatPreferencesKey("skin_smoothing")
    val WHITENESS = floatPreferencesKey("whiteness")
    val THIN_FACE = floatPreferencesKey("thin_face")
    val BIG_EYE = floatPreferencesKey("big_eye")
    val LIPSTICK = floatPreferencesKey("lipstick")
    val BLUSHER = floatPreferencesKey("blusher")
    val PRESET_ID = stringPreferencesKey("preset_id")
    val SHOW_LANDMARKS = booleanPreferencesKey("show_landmarks")
  }

  val preferencesFlow: Flow<StoredStudioPreferences> =
    context.studioDataStore.data.map { prefs ->
      val defaults = FilterParams()
      StoredStudioPreferences(
        filterParams =
          FilterParams(
            skinSmoothing = prefs[Keys.SKIN_SMOOTHING] ?: defaults.skinSmoothing,
            whiteness = prefs[Keys.WHITENESS] ?: defaults.whiteness,
            thinFace = prefs[Keys.THIN_FACE] ?: defaults.thinFace,
            bigEye = prefs[Keys.BIG_EYE] ?: defaults.bigEye,
            lipstick = prefs[Keys.LIPSTICK] ?: defaults.lipstick,
            blusher = prefs[Keys.BLUSHER] ?: defaults.blusher,
          ),
        selectedPresetId = prefs[Keys.PRESET_ID] ?: "natural",
        showLandmarks = prefs[Keys.SHOW_LANDMARKS] ?: false,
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
}
