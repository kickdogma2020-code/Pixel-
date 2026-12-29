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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.PhotoLibrary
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EngineStatus
import com.example.data.StudioMode
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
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
  onSelectMode: (StudioMode) -> Unit,
  onToggleLandmarks: () -> Unit,
  onOpenEngineInfo: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      ModeSwitcherPill(mode = mode, onSelectMode = onSelectMode)

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
          border =
            BorderStroke(
              1.dp,
              if (showLandmarks) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
              else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
            ),
        ) {
          IconButton(
            onClick = onToggleLandmarks,
            modifier = Modifier.testTag("toggle_landmarks_button"),
            colors =
              IconButtonDefaults.iconButtonColors(
                contentColor =
                  if (showLandmarks) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurface
              ),
          ) {
            Icon(
              imageVector =
                if (showLandmarks) Icons.Rounded.FaceRetouchingNatural
                else Icons.Outlined.FaceRetouchingNatural,
              contentDescription = stringResource(R.string.cd_landmarks),
              modifier = Modifier.size(21.dp),
            )
          }
        }

        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        ) {
          IconButton(
            onClick = onOpenEngineInfo,
            modifier = Modifier.testTag("engine_info_button"),
            colors =
              IconButtonDefaults.iconButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurface
              ),
          ) {
            Icon(
              imageVector = Icons.Outlined.Info,
              contentDescription = stringResource(R.string.cd_engine_info),
              modifier = Modifier.size(21.dp),
            )
          }
        }
      }
    }

    // Telemetry strip: Engine status + FPS/latency + MarsFace landmarks count
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      val (dotColor, statusText) =
        when (engineStatus) {
          EngineStatus.Initializing -> AmberWarning to stringResource(R.string.status_initializing)
          is EngineStatus.Ready -> MintActive to stringResource(R.string.status_ready)
          is EngineStatus.UnsupportedAbi ->
            AmberWarning to stringResource(R.string.status_unsupported_abi)
          is EngineStatus.Error -> CrimsonError to stringResource(R.string.status_unsupported_abi)
        }

      Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.76f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.clickable(onClick = onOpenEngineInfo).testTag("engine_status_pill"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
          Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (engineStatus is EngineStatus.Ready && (detectedFacePoints > 0 || frameTimeMs > 0L)) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.76f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (mode == StudioMode.CAMERA && fps > 0.5f) {
              Text(
                text = "${fps.roundToInt()} FPS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
              )
            } else if (frameTimeMs > 0L) {
              Text(
                text = "${frameTimeMs} мс",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
              )
            }
            if (detectedFacePoints > 0) {
              Text(
                text = stringResource(R.string.status_face_detected, detectedFacePoints),
                style = MaterialTheme.typography.labelSmall,
                color = MintActive,
              )
            } else {
              Text(
                text = stringResource(R.string.status_no_face),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ModeSwitcherPill(mode: StudioMode, onSelectMode: (StudioMode) -> Unit) {
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
  ) {
    Row(
      modifier = Modifier.padding(4.dp),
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
  val bgColor by
    animateColorAsState(
      targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
      animationSpec = spring(stiffness = 500f),
      label = "mode_bg",
    )
  val contentColor by
    animateColorAsState(
      targetValue =
        if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
      animationSpec = spring(stiffness = 500f),
      label = "mode_content",
    )

  Row(
    modifier =
      Modifier.minimumInteractiveComponentSize()
        .height(40.dp)
        .clip(RoundedCornerShape(999.dp))
        .background(bgColor)
        .clickable(onClick = onClick)
        .semantics { this.selected = selected }
        .testTag(testTag)
        .padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = contentColor,
      modifier = Modifier.size(16.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = contentColor,
      maxLines = 1,
    )
  }
}
