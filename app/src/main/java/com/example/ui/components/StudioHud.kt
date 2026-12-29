package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.EngineStatus
import com.example.data.StudioMode
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.GlassScrim
import com.example.ui.theme.HairlineGold
import com.example.ui.theme.HairlineIvory
import com.example.ui.theme.HairlineSubtle
import com.example.ui.theme.InkMuted
import com.example.ui.theme.MintActive
import kotlin.math.roundToInt

@Composable
fun StudioHud(
  mode: StudioMode,
  engineStatus: EngineStatus,
  showLandmarks: Boolean,
  detectedFacePoints: Int,
  fps: Float,
  frameTimeMs: Long,
  timerSeconds: Int,
  isFlashEnabled: Boolean,
  onSelectMode: (StudioMode) -> Unit,
  onToggleLandmarks: () -> Unit,
  onCycleTimer: () -> Unit,
  onToggleFlash: () -> Unit,
  onOpenEngineInfo: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current

  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      ModeSwitcherPill(mode = mode, onSelectMode = onSelectMode)

      // Compact frosted tool cluster
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (mode == StudioMode.CAMERA) {
          HudGlassIconButton(
            icon = if (isFlashEnabled) Icons.Rounded.FlashOn else Icons.Outlined.FlashOff,
            contentDescription = stringResource(R.string.cd_flash_toggle),
            active = isFlashEnabled,
            testTag = "toggle_flash_button",
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onToggleFlash()
            },
          )

          HudGlassIconButton(
            icon = if (timerSeconds > 0) Icons.Rounded.Timer else Icons.Outlined.Timer,
            contentDescription = stringResource(R.string.cd_timer_toggle),
            active = timerSeconds > 0,
            testTag = "toggle_timer_button",
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onCycleTimer()
            },
          )
        }

        HudGlassIconButton(
          icon =
            if (showLandmarks) Icons.Rounded.FaceRetouchingNatural
            else Icons.Outlined.FaceRetouchingNatural,
          contentDescription = stringResource(R.string.cd_landmarks),
          active = showLandmarks,
          testTag = "toggle_landmarks_button",
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onToggleLandmarks()
          },
        )

        HudGlassIconButton(
          icon = Icons.Outlined.Info,
          contentDescription = stringResource(R.string.cd_engine_info),
          active = false,
          testTag = "engine_info_button",
          onClick = onOpenEngineInfo,
        )
      }
    }

    // Minimalist optical viewfinder telemetry ribbon
    val (dotColor, statusText) =
      when (engineStatus) {
        EngineStatus.Initializing -> AmberWarning to stringResource(R.string.status_initializing)
        is EngineStatus.Ready -> MintActive to stringResource(R.string.status_ready)
        is EngineStatus.UnsupportedAbi ->
          AmberWarning to stringResource(R.string.status_unsupported_abi)
        is EngineStatus.Error -> CrimsonError to stringResource(R.string.status_unsupported_abi)
      }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = GlassScrim,
        border = BorderStroke(0.75.dp, HairlineSubtle),
        modifier = Modifier.clickable(onClick = onOpenEngineInfo).testTag("engine_status_pill"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
          Box(
            modifier =
              Modifier.size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
          )
          Text(
            text = statusText.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.85.sp),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          if (engineStatus is EngineStatus.Ready && (detectedFacePoints > 0 || frameTimeMs > 0L)) {
            Box(modifier = Modifier.size(2.5.dp).clip(CircleShape).background(InkMuted))
            if (mode == StudioMode.CAMERA && fps > 0.5f) {
              Text(
                text = "${fps.roundToInt()} FPS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
              )
            } else if (frameTimeMs > 0L) {
              Text(
                text = "${frameTimeMs} мс",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
              )
            }

            if (detectedFacePoints > 0) {
              Box(modifier = Modifier.size(2.5.dp).clip(CircleShape).background(InkMuted))
              Text(
                text = stringResource(R.string.status_face_detected, detectedFacePoints).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MintActive,
                maxLines = 1,
              )
            }
          }
        }
      }

      if (mode == StudioMode.CAMERA && timerSeconds > 0) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
          border = BorderStroke(0.75.dp, HairlineGold),
        ) {
          Text(
            text = stringResource(R.string.timer_seconds, timerSeconds).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun HudGlassIconButton(
  icon: ImageVector,
  contentDescription: String,
  active: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val bg by
    animateColorAsState(
      targetValue =
        if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
        else GlassScrim,
      animationSpec = spring(stiffness = 500f),
      label = "hud_icon_bg",
    )
  val border by
    animateColorAsState(
      targetValue = if (active) HairlineGold else HairlineIvory,
      animationSpec = spring(stiffness = 500f),
      label = "hud_icon_border",
    )

  Surface(
    shape = CircleShape,
    color = bg,
    border = BorderStroke(0.75.dp, border),
  ) {
    IconButton(
      onClick = onClick,
      modifier = Modifier.testTag(testTag),
      colors =
        IconButtonDefaults.iconButtonColors(
          contentColor =
            if (active) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
        ),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        modifier = Modifier.size(19.dp),
      )
    }
  }
}

@Composable
private fun ModeSwitcherPill(mode: StudioMode, onSelectMode: (StudioMode) -> Unit) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = GlassScrim,
    border = BorderStroke(0.75.dp, HairlineIvory),
  ) {
    Row(
      modifier = Modifier.padding(3.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      ModeSegment(
        label = stringResource(R.string.mode_photo),
        icon = Icons.Rounded.PhotoLibrary,
        selected = mode == StudioMode.PHOTO,
        onClick = { onSelectMode(StudioMode.PHOTO) },
        testTag = "mode_photo_button",
      )
      ModeSegment(
        label = stringResource(R.string.mode_camera),
        icon = Icons.Rounded.CameraAlt,
        selected = mode == StudioMode.CAMERA,
        onClick = { onSelectMode(StudioMode.CAMERA) },
        testTag = "mode_camera_button",
      )
    }
  }
}

@Composable
private fun ModeSegment(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  val contentColor by
    animateColorAsState(
      targetValue =
        if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
      animationSpec = spring(stiffness = 500f),
      label = "mode_content",
    )

  val activeBrush =
    Brush.linearGradient(colors = listOf(CoralPrimary, CoralPrimary.copy(alpha = 0.86f)))

  Row(
    modifier =
      Modifier.minimumInteractiveComponentSize()
        .height(38.dp)
        .clip(RoundedCornerShape(999.dp))
        .then(
          if (selected) Modifier.background(activeBrush)
          else Modifier.background(Color.Transparent)
        )
        .clickable(onClick = onClick)
        .semantics { this.selected = selected }
        .testTag(testTag)
        .padding(horizontal = 13.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = contentColor,
      modifier = Modifier.size(15.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.3.sp),
      color = contentColor,
      maxLines = 1,
    )
  }
}
