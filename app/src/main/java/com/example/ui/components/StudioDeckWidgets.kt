package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BeautyPreset
import com.example.data.ControlTab
import com.example.data.CustomPreset
import com.example.data.LutFilter
import com.example.data.MakeupPalettes
import com.example.data.MakeupShade
import com.example.ui.theme.ChampagneSecondary
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.HairlineGold
import com.example.ui.theme.HairlineIvory
import com.example.ui.theme.HairlineSubtle
import com.example.ui.theme.IrisTertiary
import com.example.ui.theme.MintActive
import com.example.ui.theme.ObsidianDeep
import kotlin.math.roundToInt

@Composable
fun StudioTabItem(tab: ControlTab, selected: Boolean, onClick: () -> Unit) {
  val textColor by
    animateColorAsState(
      targetValue =
        if (selected) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
      animationSpec = spring(stiffness = 500f),
      label = "tab_fg",
    )
  val indicatorWidth by
    animateDpAsState(
      targetValue = if (selected) 22.dp else 0.dp,
      animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
      label = "tab_indicator",
    )

  Column(
    modifier =
      Modifier.minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .semantics { this.selected = selected }
        .testTag("tab_${tab.name.lowercase()}")
        .padding(horizontal = 12.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Text(
      text = stringResource(tab.labelRes).uppercase(),
      style =
        MaterialTheme.typography.labelMedium.copy(
          letterSpacing = 1.05.sp,
          fontSize = 10.5.sp,
        ),
      color = textColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(5.dp))
    Box(
      modifier =
        Modifier.width(indicatorWidth)
          .height(2.dp)
          .clip(CircleShape)
          .background(
            Brush.horizontalGradient(
              colors = listOf(CoralPrimary.copy(alpha = 0.7f), CoralPrimary, CoralPrimary.copy(alpha = 0.7f))
            )
          )
    )
  }
}

@Composable
fun PrecisionSliderRow(
  label: String,
  value: Float,
  displayText: String,
  accent: Color,
  onValueChange: (Float) -> Unit,
  valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
  neutralValue: Float = valueRange.start,
  testTag: String,
) {
  val currentRange = rememberUpdatedState(valueRange)
  val currentOnChange = rememberUpdatedState(onValueChange)
  var widthPx by remember { mutableFloatStateOf(1f) }
  var isDragging by remember { mutableStateOf(false) }

  val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
  val normalized = ((value - valueRange.start) / span).coerceIn(0f, 1f)
  val neutralNormalized = ((neutralValue - valueRange.start) / span).coerceIn(0f, 1f)

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
      )
      Text(
        text = displayText,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
        color = accent,
      )
    }

    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(34.dp)
          .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
          .semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
            setProgress { target ->
              val clamped = target.coerceIn(valueRange.start, valueRange.endInclusive)
              onValueChange(clamped)
              true
            }
          }
          .pointerInput(Unit) {
            detectTapGestures { offset ->
              val pad = 10.dp.toPx()
              val trackW = (widthPx - pad * 2f).coerceAtLeast(1f)
              val frac = ((offset.x - pad) / trackW).coerceIn(0f, 1f)
              val range = currentRange.value
              currentOnChange.value(range.start + frac * (range.endInclusive - range.start))
            }
          }
          .pointerInput(Unit) {
            detectHorizontalDragGestures(
              onDragStart = { isDragging = true },
              onDragEnd = { isDragging = false },
              onDragCancel = { isDragging = false },
              onHorizontalDrag = { change, _ ->
                change.consume()
                val pad = 10.dp.toPx()
                val trackW = (widthPx - pad * 2f).coerceAtLeast(1f)
                val frac = ((change.position.x - pad) / trackW).coerceIn(0f, 1f)
                val range = currentRange.value
                currentOnChange.value(range.start + frac * (range.endInclusive - range.start))
              },
            )
          }
          .testTag(testTag),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
        val pad = 10.dp.toPx()
        val startX = pad
        val endX = size.width - pad
        val trackW = (endX - startX).coerceAtLeast(1f)
        val cy = size.height / 2f

        val thumbX = startX + normalized * trackW
        val originX = startX + neutralNormalized * trackW

        // Hairline background track
        drawLine(
          color = Color(0x28F6F3EC),
          start = Offset(startX, cy),
          end = Offset(endX, cy),
          strokeWidth = 1.6.dp.toPx(),
          cap = StrokeCap.Round,
        )

        // Micro calibration ticks along the track
        val tickCount = 8
        for (i in 0..tickCount) {
          val tx = startX + (i.toFloat() / tickCount) * trackW
          val isCenter = i == tickCount / 2 && neutralNormalized in 0.45f..0.55f
          val tickH = if (isCenter) 7.dp.toPx() else 3.dp.toPx()
          drawLine(
            color = if (isCenter) Color(0x66F6F3EC) else Color(0x24F6F3EC),
            start = Offset(tx, cy - tickH / 2f),
            end = Offset(tx, cy + tickH / 2f),
            strokeWidth = if (isCenter) 1.2.dp.toPx() else 0.8.dp.toPx(),
            cap = StrokeCap.Round,
          )
        }

        // Active glowing bar radiating from originX
        drawLine(
          color = accent.copy(alpha = 0.28f),
          start = Offset(originX, cy),
          end = Offset(thumbX, cy),
          strokeWidth = 5.dp.toPx(),
          cap = StrokeCap.Round,
        )
        drawLine(
          color = accent,
          start = Offset(originX, cy),
          end = Offset(thumbX, cy),
          strokeWidth = 2.dp.toPx(),
          cap = StrokeCap.Round,
        )

        // Precision hollow thumb with halo
        val outerR = if (isDragging) 11.dp.toPx() else 8.dp.toPx()
        drawCircle(
          color = accent.copy(alpha = if (isDragging) 0.26f else 0.14f),
          radius = outerR + 3.dp.toPx(),
          center = Offset(thumbX, cy),
        )
        drawCircle(
          color = ObsidianDeep,
          radius = 7.dp.toPx(),
          center = Offset(thumbX, cy),
        )
        drawCircle(
          color = accent,
          radius = 7.dp.toPx(),
          center = Offset(thumbX, cy),
          style = Stroke(width = 1.8.dp.toPx()),
        )
        drawCircle(
          color = Color(0xFFF6F3EC),
          radius = 2.dp.toPx(),
          center = Offset(thumbX, cy),
        )
      }
    }
  }
}

@Composable
fun MakeupShadeRow(
  shades: List<MakeupShade>,
  selectedId: String,
  onSelect: (String) -> Unit,
  tagPrefix: String,
) {
  LazyRow(
    contentPadding = PaddingValues(horizontal = 20.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items(shades, key = { it.id }) { shade ->
      val isSelected = selectedId == shade.id
      val swatchColor = Color(shade.colorArgb)
      Column(
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onSelect(shade.id) }
            .semantics { this.selected = isSelected }
            .testTag("${tagPrefix}_${shade.id}")
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Box(
          modifier =
            Modifier.size(32.dp)
              .clip(CircleShape)
              .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) swatchColor else HairlineIvory,
                shape = CircleShape,
              )
              .padding(3.dp),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              Modifier.size(26.dp)
                .clip(CircleShape)
                .background(
                  Brush.radialGradient(
                    colors =
                      listOf(
                        swatchColor.copy(alpha = 0.96f),
                        swatchColor,
                        Color.Black.copy(alpha = 0.35f),
                      ),
                    center = Offset(12f, 10f),
                    radius = 48f,
                  )
                ),
            contentAlignment = Alignment.Center,
          ) {
            if (isSelected) {
              Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp),
              )
            }
          }
        }
        Text(
          text = stringResource(shade.labelRes),
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.3.sp),
          color =
            if (isSelected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
fun LutChip(lut: LutFilter, selected: Boolean, onClick: () -> Unit) {
  val swatchGradient =
    when (lut) {
      LutFilter.NONE -> listOf(Color(0xFF2D2D34), Color(0xFF1A1A20))
      LutFilter.LIGHT -> listOf(Color(0xFFF3E7CE), Color(0xFFCBB690))
      LutFilter.CINEMA -> listOf(Color(0xFF2C5A68), Color(0xFF9F5B4F))
      LutFilter.MONO -> listOf(Color(0xFFDCDCDC), Color(0xFF2B2B2E))
      LutFilter.WARM_FILM -> listOf(Color(0xFFE7A967), Color(0xFF7A3E2A))
      LutFilter.COOL_FROST -> listOf(Color(0xFF8FB0D0), Color(0xFF27344A))
    }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color =
      if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
      else Color(0xFF15151B),
    border =
      BorderStroke(
        width = if (selected) 1.25.dp else 0.75.dp,
        color = if (selected) HairlineGold else HairlineSubtle,
      ),
    modifier =
      Modifier.width(72.dp)
        .height(64.dp)
        .semantics { this.selected = selected }
        .testTag("lut_${lut.id}"),
  ) {
    Column(
      modifier = Modifier.padding(5.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Brush.linearGradient(swatchGradient))
            .border(0.5.dp, Color.White.copy(alpha = if (selected) 0.35f else 0.1f), RoundedCornerShape(9.dp))
      )
      Text(
        text = stringResource(lut.labelRes),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.35.sp),
        color =
          if (selected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun PresetCard(preset: BeautyPreset, selected: Boolean, onClick: () -> Unit) {
  val gradient =
    when (preset.id) {
      "original" -> listOf(Color(0xFF565660), Color(0xFF23232A))
      "natural" -> listOf(MintActive.copy(alpha = 0.85f), Color(0xFF1E3A30))
      "studio" -> listOf(CoralPrimary, Color(0xFF5C4422))
      "glamour" -> listOf(ChampagneSecondary, Color(0xFF592B2C))
      "portrait" -> listOf(IrisTertiary, Color(0xFF2C3140))
      else -> listOf(Color(0xFFE6B4AC), Color(0xFF473134))
    }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(18.dp),
    color =
      if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
      else Color(0xFF141419),
    border =
      BorderStroke(
        width = if (selected) 1.25.dp else 0.75.dp,
        color = if (selected) CoralPrimary else HairlineSubtle,
      ),
    modifier =
      Modifier.width(84.dp)
        .height(98.dp)
        .semantics { this.selected = selected }
        .testTag("preset_${preset.id}"),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(gradient))
            .border(
              1.dp,
              Color.White.copy(alpha = if (selected) 0.65f else 0.16f),
              CircleShape,
            ),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text =
            if (preset.id == "original") "0"
            else "${(preset.params.skinSmoothing * 100f).roundToInt()}",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
          color = Color.White,
        )
      }
      Text(
        text = stringResource(preset.nameRes),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
        color =
          if (selected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun SavePresetTile(onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(18.dp),
    color = Color(0xFF181510),
    border = BorderStroke(0.9.dp, HairlineGold),
    modifier = Modifier.width(84.dp).height(98.dp).testTag("save_custom_preset_button"),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(CircleShape)
            .background(CoralPrimary.copy(alpha = 0.12f))
            .border(0.75.dp, HairlineGold, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Add,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(21.dp),
        )
      }
      Text(
        text = stringResource(R.string.preset_save_new),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CustomPresetCard(
  preset: CustomPreset,
  selected: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
) {
  val accent = Color(MakeupPalettes.findLipstick(preset.params.lipstickShadeId).colorArgb)
  Surface(
    shape = RoundedCornerShape(18.dp),
    color =
      if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
      else Color(0xFF141419),
    border =
      BorderStroke(
        width = if (selected) 1.25.dp else 0.75.dp,
        color = if (selected) CoralPrimary else HairlineGold.copy(alpha = 0.45f),
      ),
    modifier =
      Modifier.width(84.dp)
        .height(98.dp)
        .clip(RoundedCornerShape(18.dp))
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .semantics { this.selected = selected }
        .testTag("custom_preset_${preset.id}"),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                colors = listOf(accent.copy(alpha = 0.85f), CoralPrimary.copy(alpha = 0.45f))
              )
            )
            .border(
              1.dp,
              Color.White.copy(alpha = if (selected) 0.65f else 0.2f),
              CircleShape,
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Bookmark,
          contentDescription = stringResource(R.string.cd_preset_options),
          tint = Color.White,
          modifier = Modifier.size(17.dp),
        )
      }
      Text(
        text = preset.name,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
        color =
          if (selected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

fun formatSignedPercent(normalized: Float): String {
  val pct = (normalized * 100f).roundToInt()
  return if (pct > 0) "+$pct%" else "$pct%"
}
