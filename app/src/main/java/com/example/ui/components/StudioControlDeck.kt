package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Portrait
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BeautyPreset
import com.example.data.ControlTab
import com.example.data.FilterParams
import com.example.data.StudioMode
import com.example.data.StudioPresets
import com.example.ui.theme.ChampagneSecondary
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.IrisTertiary
import com.example.ui.theme.MintActive
import kotlin.math.roundToInt

@Composable
fun StudioControlDeck(
  mode: StudioMode,
  activeTab: ControlTab,
  filterParams: FilterParams,
  selectedPresetId: String?,
  isCompareMode: Boolean,
  isSaving: Boolean,
  isUsingSamplePhoto: Boolean,
  onSelectTab: (ControlTab) -> Unit,
  onUpdateParams: ((FilterParams) -> FilterParams) -> Unit,
  onApplyPreset: (BeautyPreset) -> Unit,
  onResetFilters: () -> Unit,
  onToggleCompare: () -> Unit,
  onHoldOriginalChange: (Boolean) -> Unit,
  onPrimaryAction: () -> Unit,
  onPickPhoto: () -> Unit,
  onLoadSample: () -> Unit,
  onSwitchCamera: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    tonalElevation = 4.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 12.dp, bottom = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Category Tabs
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ControlTab.entries.forEach { tab ->
          TabPill(
            tab = tab,
            selected = activeTab == tab,
            onClick = { onSelectTab(tab) },
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Dynamic slider / preset content area
      Box(modifier = Modifier.fillMaxWidth().height(126.dp), contentAlignment = Alignment.Center) {
        AnimatedContent(
          targetState = activeTab,
          transitionSpec = { fadeIn(spring(stiffness = 500f)) togetherWith fadeOut(spring(stiffness = 500f)) },
          label = "control_tab_content",
        ) { tab ->
          when (tab) {
            ControlTab.SKIN ->
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                PrecisionSliderRow(
                  label = stringResource(R.string.param_smoothing),
                  value = filterParams.skinSmoothing,
                  accent = CoralPrimary,
                  onValueChange = { v -> onUpdateParams { it.copy(skinSmoothing = v) } },
                  testTag = "slider_smoothing",
                )
                PrecisionSliderRow(
                  label = stringResource(R.string.param_whiteness),
                  value = filterParams.whiteness,
                  accent = ChampagneSecondary,
                  onValueChange = { v -> onUpdateParams { it.copy(whiteness = v) } },
                  testTag = "slider_whiteness",
                )
              }

            ControlTab.FACE ->
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                PrecisionSliderRow(
                  label = stringResource(R.string.param_thin_face),
                  value = filterParams.thinFace,
                  accent = IrisTertiary,
                  onValueChange = { v -> onUpdateParams { it.copy(thinFace = v) } },
                  testTag = "slider_thin_face",
                )
                PrecisionSliderRow(
                  label = stringResource(R.string.param_big_eye),
                  value = filterParams.bigEye,
                  accent = MintActive,
                  onValueChange = { v -> onUpdateParams { it.copy(bigEye = v) } },
                  testTag = "slider_big_eye",
                )
              }

            ControlTab.MAKEUP ->
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                PrecisionSliderRow(
                  label = stringResource(R.string.param_lipstick),
                  value = filterParams.lipstick,
                  accent = CoralPrimary,
                  onValueChange = { v -> onUpdateParams { it.copy(lipstick = v) } },
                  testTag = "slider_lipstick",
                )
                PrecisionSliderRow(
                  label = stringResource(R.string.param_blusher),
                  value = filterParams.blusher,
                  accent = ChampagneSecondary,
                  onValueChange = { v -> onUpdateParams { it.copy(blusher = v) } },
                  testTag = "slider_blusher",
                )
              }

            ControlTab.PRESETS ->
              LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
              ) {
                items(StudioPresets.all, key = { it.id }) { preset ->
                  PresetCard(
                    preset = preset,
                    selected = selectedPresetId == preset.id,
                    onClick = { onApplyPreset(preset) },
                  )
                }
              }
          }
        }
      }

      // Bottom Studio Action Bar
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        // Left secondary controls
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.weight(1f),
        ) {
          if (mode == StudioMode.CAMERA) {
            SecondaryActionButton(
              icon = Icons.Rounded.Cameraswitch,
              contentDescription = stringResource(R.string.cd_switch_camera),
              onClick = onSwitchCamera,
              testTag = "switch_camera_button",
            )
          } else {
            SecondaryActionButton(
              icon = Icons.Rounded.PhotoLibrary,
              contentDescription = stringResource(R.string.cd_pick_photo),
              onClick = onPickPhoto,
              testTag = "pick_photo_button",
            )
            if (!isUsingSamplePhoto) {
              SecondaryActionButton(
                icon = Icons.Rounded.Portrait,
                contentDescription = stringResource(R.string.action_sample_portrait),
                onClick = onLoadSample,
                testTag = "load_sample_button",
              )
            }
          }
        }

        // Primary shutter / save button
        PrimaryShutterButton(
          mode = mode,
          isSaving = isSaving,
          onClick = onPrimaryAction,
        )

        // Right compare + reset controls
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
                  else MaterialTheme.colorScheme.surfaceVariant
                )
                .border(
                  1.dp,
                  if (isCompareMode) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.outlineVariant,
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
                else MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(21.dp),
            )
          }

          Spacer(modifier = Modifier.width(6.dp))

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
private fun TabPill(
  tab: ControlTab,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val bg by
    animateColorAsState(
      targetValue =
        if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
      animationSpec = spring(stiffness = 500f),
      label = "tab_bg",
    )
  val fg by
    animateColorAsState(
      targetValue =
        if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
      animationSpec = spring(stiffness = 500f),
      label = "tab_fg",
    )

  Surface(
    modifier = modifier.height(44.dp).semantics { this.selected = selected }.testTag("tab_${tab.name.lowercase()}"),
    shape = RoundedCornerShape(14.dp),
    color = bg,
    border =
      if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
      else null,
    onClick = onClick,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector =
          when (tab) {
            ControlTab.SKIN -> Icons.Rounded.AutoFixHigh
            ControlTab.FACE -> Icons.Rounded.Face
            ControlTab.MAKEUP -> Icons.Rounded.Palette
            ControlTab.PRESETS -> Icons.Outlined.AutoAwesome
          },
        contentDescription = null,
        tint = fg,
        modifier = Modifier.size(15.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = stringResource(tab.labelRes),
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun PrecisionSliderRow(
  label: String,
  value: Float,
  accent: Color,
  onValueChange: (Float) -> Unit,
  testTag: String,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "${(value * 100f).roundToInt()}%",
        style = MaterialTheme.typography.labelSmall,
        color = accent,
      )
    }
    Slider(
      value = value,
      onValueChange = onValueChange,
      valueRange = 0f..1f,
      modifier = Modifier.fillMaxWidth().height(34.dp).testTag(testTag),
      colors =
        SliderDefaults.colors(
          thumbColor = accent,
          activeTrackColor = accent,
          inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ),
    )
  }
}

@Composable
private fun PresetCard(preset: BeautyPreset, selected: Boolean, onClick: () -> Unit) {
  val accentColor =
    when (preset.id) {
      "original" -> MaterialTheme.colorScheme.outline
      "natural" -> MintActive
      "studio" -> ChampagneSecondary
      "glamour" -> CoralPrimary
      "portrait" -> IrisTertiary
      else -> Color(0xFFF9A8D4)
    }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(18.dp),
    color =
      if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
      else MaterialTheme.colorScheme.surfaceVariant,
    border =
      BorderStroke(
        width = if (selected) 1.5.dp else 1.dp,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
      ),
    modifier = Modifier.width(88.dp).height(94.dp).semantics { this.selected = selected }.testTag("preset_${preset.id}"),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Box(
        modifier =
          Modifier.size(40.dp)
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                colors = listOf(accentColor.copy(alpha = 0.85f), accentColor.copy(alpha = 0.25f))
              )
            )
            .border(1.5.dp, Color.White.copy(alpha = if (selected) 0.8f else 0.2f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text =
            if (preset.id == "original") "0%"
            else "${(preset.params.skinSmoothing * 100f).roundToInt()}",
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
        )
      }
      Text(
        text = stringResource(preset.nameRes),
        style = MaterialTheme.typography.labelMedium,
        color =
          if (selected) MaterialTheme.colorScheme.onPrimaryContainer
          else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SecondaryActionButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  enabled: Boolean = true,
  testTag: String,
) {
  Surface(
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 1f else 0.45f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    IconButton(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.testTag(testTag),
      colors =
        IconButtonDefaults.iconButtonColors(
          contentColor = MaterialTheme.colorScheme.onSurface,
          disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
        ),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        modifier = Modifier.size(21.dp),
      )
    }
  }
}

@Composable
private fun PrimaryShutterButton(
  mode: StudioMode,
  isSaving: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    enabled = !isSaving,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.primary,
    border = BorderStroke(3.dp, Color.White.copy(alpha = 0.25f)),
    modifier =
      Modifier.size(66.dp)
        .testTag(if (mode == StudioMode.CAMERA) "capture_button" else "save_button"),
  ) {
    Box(contentAlignment = Alignment.Center) {
      if (isSaving) {
        CircularProgressIndicator(
          color = MaterialTheme.colorScheme.onPrimary,
          strokeWidth = 2.5.dp,
          modifier = Modifier.size(26.dp),
        )
      } else {
        Icon(
          imageVector =
            if (mode == StudioMode.CAMERA) Icons.Rounded.AutoFixHigh else Icons.Rounded.SaveAlt,
          contentDescription =
            stringResource(
              if (mode == StudioMode.CAMERA) R.string.cd_capture_button else R.string.cd_save_button
            ),
          tint = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.size(28.dp),
        )
      }
    }
  }
}
