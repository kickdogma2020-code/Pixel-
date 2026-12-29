package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Portrait
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.BeautyPreset
import com.example.data.ControlTab
import com.example.data.CustomPreset
import com.example.data.FilterParams
import com.example.data.LutFilter
import com.example.data.MakeupPalettes
import com.example.data.StudioMode
import com.example.data.StudioPresets
import com.example.ui.theme.ChampagneSecondary
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.HairlineGold
import com.example.ui.theme.HairlineIvory
import com.example.ui.theme.HairlineSubtle
import com.example.ui.theme.IrisTertiary
import com.example.ui.theme.ObsidianDeep
import kotlin.math.roundToInt

@Composable
fun StudioControlDeck(
  mode: StudioMode,
  activeTab: ControlTab,
  filterParams: FilterParams,
  selectedPresetId: String?,
  customPresets: List<CustomPreset>,
  lastSavedUri: String?,
  isCompareMode: Boolean,
  isSaving: Boolean,
  isUsingSamplePhoto: Boolean,
  onSelectTab: (ControlTab) -> Unit,
  onUpdateParams: ((FilterParams) -> FilterParams) -> Unit,
  onApplyPreset: (BeautyPreset) -> Unit,
  onApplyCustomPreset: (CustomPreset) -> Unit,
  onSavePresetClick: () -> Unit,
  onEditCustomPreset: (CustomPreset) -> Unit,
  onOpenLastSaved: () -> Unit,
  onResetFilters: () -> Unit,
  onToggleCompare: () -> Unit,
  onHoldOriginalChange: (Boolean) -> Unit,
  onPrimaryAction: () -> Unit,
  onPickPhoto: () -> Unit,
  onLoadSample: () -> Unit,
  onSwitchCamera: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  val onHapticPrimary = {
    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    onPrimaryAction()
  }
  val onHapticSwitch = {
    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    onSwitchCamera()
  }
  val onHapticPreset: (BeautyPreset) -> Unit = { p ->
    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    onApplyPreset(p)
  }
  val onHapticCustomPreset: (CustomPreset) -> Unit = { p ->
    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    onApplyCustomPreset(p)
  }

  val deckShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  val deckBrush =
    Brush.verticalGradient(colors = listOf(Color(0xFF141419), Color(0xFF0C0C10), ObsidianDeep))

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(deckShape)
        .background(deckBrush)
        .border(0.75.dp, HairlineSubtle, deckShape)
  ) {
    // Top specular champagne-ivory sheen hairline
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(1.dp)
          .align(Alignment.TopCenter)
          .background(
            Brush.horizontalGradient(
              colors =
                listOf(
                  Color.Transparent,
                  HairlineGold.copy(alpha = 0.55f),
                  Color(0x66F6F3EC),
                  HairlineGold.copy(alpha = 0.55f),
                  Color.Transparent,
                )
            )
          )
    )

    Column(
      modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 8.dp, bottom = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      // Minimalist handle indicator
      Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier =
            Modifier.width(34.dp)
              .height(3.dp)
              .clip(CircleShape)
              .background(Color(0x2EF6F3EC))
        )
      }

      // Editorial category tabs with champagne underline indicator
      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        items(ControlTab.entries, key = { it.name }) { tab ->
          StudioTabItem(tab = tab, selected = activeTab == tab, onClick = { onSelectTab(tab) })
        }
      }

      // Subtle hairline rule below tabs
      Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(0.5.dp).background(HairlineSubtle)
      )

      // Dynamic slider / shade / LUT / preset area
      val contentHeight =
        when (activeTab) {
          ControlTab.MAKEUP -> 208.dp
          ControlTab.COLOR -> 212.dp
          else -> 124.dp
        }
      Box(
        modifier = Modifier.fillMaxWidth().height(contentHeight),
        contentAlignment = Alignment.Center,
      ) {
        AnimatedContent(
          targetState = activeTab,
          transitionSpec = {
            fadeIn(spring(stiffness = 500f)) togetherWith fadeOut(spring(stiffness = 500f))
          },
          label = "control_tab_content",
        ) { tab ->
          when (tab) {
            ControlTab.SKIN ->
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                PrecisionSliderRow(
                  label = stringResource(R.string.param_smoothing),
                  value = filterParams.skinSmoothing,
                  displayText = "${(filterParams.skinSmoothing * 100f).roundToInt()}%",
                  accent = CoralPrimary,
                  onValueChange = { v -> onUpdateParams { it.copy(skinSmoothing = v) } },
                  testTag = "slider_smoothing",
                )
                PrecisionSliderRow(
                  label = stringResource(R.string.param_whiteness),
                  value = filterParams.whiteness,
                  displayText = "${(filterParams.whiteness * 100f).roundToInt()}%",
                  accent = IrisTertiary,
                  onValueChange = { v -> onUpdateParams { it.copy(whiteness = v) } },
                  testTag = "slider_whiteness",
                )
              }

            ControlTab.FACE ->
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                PrecisionSliderRow(
                  label = stringResource(R.string.param_thin_face),
                  value = filterParams.thinFace,
                  displayText = "${(filterParams.thinFace * 100f).roundToInt()}%",
                  accent = CoralPrimary,
                  onValueChange = { v -> onUpdateParams { it.copy(thinFace = v) } },
                  testTag = "slider_thin_face",
                )
                PrecisionSliderRow(
                  label = stringResource(R.string.param_big_eye),
                  value = filterParams.bigEye,
                  displayText = "${(filterParams.bigEye * 100f).roundToInt()}%",
                  accent = ChampagneSecondary,
                  onValueChange = { v -> onUpdateParams { it.copy(bigEye = v) } },
                  testTag = "slider_big_eye",
                )
              }

            ControlTab.MAKEUP ->
              Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Box(modifier = Modifier.padding(horizontal = 22.dp)) {
                  PrecisionSliderRow(
                    label = stringResource(R.string.param_lipstick),
                    value = filterParams.lipstick,
                    displayText = "${(filterParams.lipstick * 100f).roundToInt()}%",
                    accent = Color(MakeupPalettes.findLipstick(filterParams.lipstickShadeId).colorArgb),
                    onValueChange = { v -> onUpdateParams { it.copy(lipstick = v) } },
                    testTag = "slider_lipstick",
                  )
                }
                MakeupShadeRow(
                  shades = MakeupPalettes.lipsticks,
                  selectedId = filterParams.lipstickShadeId,
                  onSelect = { id -> onUpdateParams { it.copy(lipstickShadeId = id) } },
                  tagPrefix = "lip_shade",
                )
                Spacer(modifier = Modifier.height(2.dp))
                Box(modifier = Modifier.padding(horizontal = 22.dp)) {
                  PrecisionSliderRow(
                    label = stringResource(R.string.param_blusher),
                    value = filterParams.blusher,
                    displayText = "${(filterParams.blusher * 100f).roundToInt()}%",
                    accent = Color(MakeupPalettes.findBlusher(filterParams.blusherShadeId).colorArgb),
                    onValueChange = { v -> onUpdateParams { it.copy(blusher = v) } },
                    testTag = "slider_blusher",
                  )
                }
                MakeupShadeRow(
                  shades = MakeupPalettes.blushers,
                  selectedId = filterParams.blusherShadeId,
                  onSelect = { id -> onUpdateParams { it.copy(blusherShadeId = id) } },
                  tagPrefix = "blush_shade",
                )
              }

            ControlTab.COLOR -> {
              val cg = filterParams.colorGrade
              Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 18.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  items(LutFilter.entries, key = { it.id }) { lut ->
                    LutChip(
                      lut = lut,
                      selected = cg.lutId == lut.id,
                      onClick = {
                        onUpdateParams { it.copy(colorGrade = it.colorGrade.copy(lutId = lut.id)) }
                      },
                    )
                  }
                }
                Column(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  if (cg.lutId != LutFilter.NONE.id) {
                    PrecisionSliderRow(
                      label = stringResource(R.string.param_lut_intensity),
                      value = cg.lutIntensity,
                      displayText = "${(cg.lutIntensity * 100f).roundToInt()}%",
                      accent = CoralPrimary,
                      onValueChange = { v ->
                        onUpdateParams {
                          it.copy(colorGrade = it.colorGrade.copy(lutIntensity = v))
                        }
                      },
                      testTag = "slider_lut_intensity",
                    )
                  }
                  PrecisionSliderRow(
                    label = stringResource(R.string.param_brightness),
                    value = cg.brightness,
                    valueRange = -0.35f..0.35f,
                    neutralValue = 0f,
                    displayText = formatSignedPercent(cg.brightness / 0.35f),
                    accent = CoralPrimary,
                    onValueChange = { v ->
                      onUpdateParams { it.copy(colorGrade = it.colorGrade.copy(brightness = v)) }
                    },
                    testTag = "slider_brightness",
                  )
                  PrecisionSliderRow(
                    label = stringResource(R.string.param_contrast),
                    value = cg.contrast,
                    valueRange = 0.6f..1.5f,
                    neutralValue = 1f,
                    displayText = formatSignedPercent((cg.contrast - 1f) / 0.5f),
                    accent = IrisTertiary,
                    onValueChange = { v ->
                      onUpdateParams { it.copy(colorGrade = it.colorGrade.copy(contrast = v)) }
                    },
                    testTag = "slider_contrast",
                  )
                  PrecisionSliderRow(
                    label = stringResource(R.string.param_saturation),
                    value = cg.saturation,
                    valueRange = 0f..1.8f,
                    neutralValue = 1f,
                    displayText = "${(cg.saturation * 100f).roundToInt()}%",
                    accent = ChampagneSecondary,
                    onValueChange = { v ->
                      onUpdateParams { it.copy(colorGrade = it.colorGrade.copy(saturation = v)) }
                    },
                    testTag = "slider_saturation",
                  )
                  PrecisionSliderRow(
                    label = stringResource(R.string.param_warmth),
                    value = cg.warmth,
                    valueRange = -1f..1f,
                    neutralValue = 0f,
                    displayText = formatSignedPercent(cg.warmth),
                    accent = CoralPrimary,
                    onValueChange = { v ->
                      onUpdateParams { it.copy(colorGrade = it.colorGrade.copy(warmth = v)) }
                    },
                    testTag = "slider_warmth",
                  )
                  PrecisionSliderRow(
                    label = stringResource(R.string.param_vignette),
                    value = cg.vignette,
                    displayText = "${(cg.vignette * 100f).roundToInt()}%",
                    accent = IrisTertiary,
                    onValueChange = { v ->
                      onUpdateParams { it.copy(colorGrade = it.colorGrade.copy(vignette = v)) }
                    },
                    testTag = "slider_vignette",
                  )
                }
              }
            }

            ControlTab.PRESETS ->
              LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
              ) {
                item(key = "save_new_preset") {
                  SavePresetTile(onClick = onSavePresetClick)
                }
                items(customPresets, key = { it.id }) { custom ->
                  CustomPresetCard(
                    preset = custom,
                    selected = selectedPresetId == custom.id,
                    onClick = { onHapticCustomPreset(custom) },
                    onLongClick = { onEditCustomPreset(custom) },
                  )
                }
                items(StudioPresets.all, key = { it.id }) { preset ->
                  PresetCard(
                    preset = preset,
                    selected = selectedPresetId == preset.id,
                    onClick = { onHapticPreset(preset) },
                  )
                }
              }
          }
        }
      }

      // Hairline separator before shutter deck
      Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(0.5.dp).background(HairlineSubtle)
      )

      // Bottom Studio Shutter Bar
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          if (lastSavedUri != null) {
            SavedThumbnailButton(uriString = lastSavedUri, onClick = onOpenLastSaved)
          }
          if (mode == StudioMode.CAMERA) {
            SecondaryActionButton(
              icon = Icons.Rounded.Cameraswitch,
              contentDescription = stringResource(R.string.cd_switch_camera),
              onClick = onHapticSwitch,
              testTag = "switch_camera_button",
            )
          } else {
            SecondaryActionButton(
              icon = Icons.Rounded.PhotoLibrary,
              contentDescription = stringResource(R.string.cd_pick_photo),
              onClick = onPickPhoto,
              testTag = "pick_photo_button",
            )
            if (!isUsingSamplePhoto && lastSavedUri == null) {
              SecondaryActionButton(
                icon = Icons.Rounded.Portrait,
                contentDescription = stringResource(R.string.action_sample_portrait),
                onClick = onLoadSample,
                testTag = "load_sample_button",
              )
            }
          }
        }

        MechanicalShutterButton(mode = mode, isSaving = isSaving, onClick = onHapticPrimary)

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.End,
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier =
              Modifier.size(48.dp)
                .clip(CircleShape)
                .background(
                  if (isCompareMode) MaterialTheme.colorScheme.primaryContainer
                  else Color(0xFF17171D)
                )
                .border(
                  0.75.dp,
                  if (isCompareMode) HairlineGold else HairlineIvory,
                  CircleShape,
                )
                .pointerInput(Unit) {
                  detectTapGestures(
                    onTap = { onToggleCompare() },
                    onLongPress = { onHoldOriginalChange(true) },
                    onPress = {
                      tryAwaitRelease()
                      onHoldOriginalChange(false)
                    },
                  )
                }
                .testTag("compare_button"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = if (isCompareMode) Icons.Rounded.Compare else Icons.Outlined.Compare,
              contentDescription = stringResource(R.string.cd_compare),
              tint =
                if (isCompareMode) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
              modifier = Modifier.size(20.dp),
            )
          }

          Spacer(modifier = Modifier.width(8.dp))

          SecondaryActionButton(
            icon = Icons.Outlined.Refresh,
            contentDescription = stringResource(R.string.cd_reset),
            onClick = onResetFilters,
            enabled = !filterParams.isNeutral,
            testTag = "reset_filters_button",
          )
        }
      }
    }
  }
}

@Composable
private fun SecondaryActionButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  enabled: Boolean = true,
  testTag: String,
) {
  Surface(
    shape = CircleShape,
    color = Color(0xFF17171D).copy(alpha = if (enabled) 1f else 0.45f),
    border = BorderStroke(0.75.dp, if (enabled) HairlineIvory else HairlineSubtle),
  ) {
    IconButton(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.testTag(testTag),
      colors =
        IconButtonDefaults.iconButtonColors(
          contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
          disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
        ),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@Composable
private fun MechanicalShutterButton(
  mode: StudioMode,
  isSaving: Boolean,
  onClick: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val innerScale by
    animateFloatAsState(
      targetValue = if (isPressed) 0.88f else 1f,
      animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
      label = "shutter_press",
    )

  val cdText =
    stringResource(
      if (mode == StudioMode.CAMERA) R.string.cd_capture_button else R.string.cd_save_button
    )

  Box(
    modifier =
      Modifier.size(72.dp)
        .clip(CircleShape)
        .border(
          width = 1.75.dp,
          brush =
            Brush.linearGradient(
              colors = listOf(Color(0xFFF6F3EC), HairlineGold, Color(0xFF8F7B58))
            ),
          shape = CircleShape,
        )
        .padding(5.dp)
        .scale(innerScale)
        .clip(CircleShape)
        .background(
          if (mode == StudioMode.CAMERA) {
            Brush.radialGradient(colors = listOf(Color(0xFFFFFCF5), Color(0xFFEAE1CF)))
          } else {
            Brush.linearGradient(colors = listOf(Color(0xFFF1D7A4), CoralPrimary, Color(0xFFCFA764)))
          }
        )
        .clickable(
          enabled = !isSaving,
          interactionSource = interactionSource,
          indication = null,
          onClickLabel = cdText,
          onClick = onClick,
        )
        .testTag(if (mode == StudioMode.CAMERA) "capture_button" else "save_button"),
    contentAlignment = Alignment.Center,
  ) {
    if (isSaving) {
      CircularProgressIndicator(
        color = ObsidianDeep,
        strokeWidth = 2.2.dp,
        modifier = Modifier.size(24.dp),
      )
    } else if (mode == StudioMode.CAMERA) {
      // Iconic mechanical inner ring cue (no cluttered icon inside camera shutter)
      Box(
        modifier =
          Modifier.size(50.dp)
            .clip(CircleShape)
            .border(0.75.dp, ObsidianDeep.copy(alpha = 0.14f), CircleShape)
      )
    } else {
      Icon(
        imageVector = Icons.Rounded.SaveAlt,
        contentDescription = cdText,
        tint = ObsidianDeep,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

@Composable
private fun SavedThumbnailButton(uriString: String, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.25.dp, HairlineGold),
    modifier = Modifier.size(48.dp).testTag("last_saved_thumbnail"),
  ) {
    AsyncImage(
      model = Uri.parse(uriString),
      contentDescription = stringResource(R.string.cd_last_saved),
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
  }
}
