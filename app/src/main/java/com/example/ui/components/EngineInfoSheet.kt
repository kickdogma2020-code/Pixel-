package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EngineStatus
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.HairlineGold
import com.example.ui.theme.HairlineIvory
import com.example.ui.theme.HairlineSubtle
import com.example.ui.theme.MintActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineInfoSheet(
  engineStatus: EngineStatus,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = Color(0xFF0E0E13),
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 24.dp)
          .navigationBarsPadding()
          .padding(bottom = 26.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier =
            Modifier.size(46.dp)
              .background(
                Brush.radialGradient(
                  colors = listOf(CoralPrimary.copy(alpha = 0.22f), Color.Transparent)
                ),
                shape = CircleShape,
              ),
          contentAlignment = Alignment.Center,
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(0.75.dp, HairlineGold),
            modifier = Modifier.size(40.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.Memory,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
        Text(
          text = stringResource(R.string.engine_dialog_title),
          style = MaterialTheme.typography.headlineSmall,
        )
      }

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF15151B),
        border = BorderStroke(0.75.dp, HairlineIvory),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          InfoRow(
            label = stringResource(R.string.engine_version_label),
            value = "v1.3.1 (gpupixel-release.aar)",
          )
          Box(modifier = Modifier.fillMaxWidth().height(0.5.dp).background(HairlineSubtle))
          InfoRow(
            label = stringResource(R.string.engine_arch_label),
            value = Build.SUPPORTED_ABIS.joinToString(", "),
          )
          Box(modifier = Modifier.fillMaxWidth().height(0.5.dp).background(HairlineSubtle))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = stringResource(R.string.engine_status_label),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val isReady = engineStatus is EngineStatus.Ready
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (isReady) MintActive else AmberWarning,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text =
                  stringResource(
                    if (isReady) R.string.engine_status_active else R.string.engine_status_inactive
                  ),
                style = MaterialTheme.typography.labelMedium,
                color = if (isReady) MintActive else AmberWarning,
              )
            }
          }
        }
      }

      InfoBlock(
        title = stringResource(R.string.engine_pipeline_title),
        body = stringResource(R.string.engine_pipeline_desc),
        mono = true,
      )
      InfoBlock(
        title = stringResource(R.string.engine_detector_title),
        body = stringResource(R.string.engine_detector_desc),
        mono = false,
      )
      InfoBlock(
        title = stringResource(R.string.engine_features_title),
        body = stringResource(R.string.engine_features_desc),
        mono = false,
      )

      Spacer(modifier = Modifier.height(2.dp))
      Button(
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("close_engine_info_button"),
        shape = RoundedCornerShape(999.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      ) {
        Text(
          text = stringResource(R.string.action_close),
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

@Composable
private fun InfoRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun InfoBlock(title: String, body: String, mono: Boolean) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.primary,
    )
    Text(
      text = body,
      style =
        if (mono) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
