package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CustomPreset
import com.example.ui.theme.GlassScrimDeep
import com.example.ui.theme.HairlineGold
import com.example.ui.theme.HairlineIvory

@Composable
fun SavePresetDialog(
  onSave: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf("") }
  val fallback = stringResource(R.string.preset_default_name)

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = GlassScrimDeep,
    titleContentColor = MaterialTheme.colorScheme.onSurface,
    textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    shape = RoundedCornerShape(26.dp),
    title = {
      Text(
        text = stringResource(R.string.preset_dialog_save_title),
        style = MaterialTheme.typography.headlineSmall,
      )
    },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { if (it.length <= 24) name = it },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        label = { Text(stringResource(R.string.preset_name_hint)) },
        placeholder = { Text(fallback) },
        modifier = Modifier.fillMaxWidth().testTag("preset_name_input"),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = HairlineIvory,
            focusedLabelColor = MaterialTheme.colorScheme.primary,
          ),
      )
    },
    confirmButton = {
      Button(
        onClick = { onSave(name.trim().ifEmpty { fallback }) },
        modifier = Modifier.height(48.dp).testTag("confirm_save_preset_button"),
        shape = RoundedCornerShape(999.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      ) {
        Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
        Text(
          stringResource(R.string.action_cancel),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
  )
}

@Composable
fun EditCustomPresetDialog(
  preset: CustomPreset,
  onRename: (String) -> Unit,
  onDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember(preset.id) { mutableStateOf(preset.name) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = GlassScrimDeep,
    titleContentColor = MaterialTheme.colorScheme.onSurface,
    shape = RoundedCornerShape(26.dp),
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = stringResource(R.string.preset_dialog_rename_title),
          style = MaterialTheme.typography.headlineSmall,
        )
        IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_preset_button")) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = stringResource(R.string.action_delete),
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { if (it.length <= 24) name = it },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        label = { Text(stringResource(R.string.preset_name_hint)) },
        modifier = Modifier.fillMaxWidth().testTag("rename_preset_input"),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = HairlineIvory,
            focusedLabelColor = MaterialTheme.colorScheme.primary,
          ),
      )
    },
    confirmButton = {
      Button(
        onClick = { onRename(name.trim().ifEmpty { preset.name }) },
        modifier = Modifier.height(48.dp).testTag("confirm_rename_preset_button"),
        shape = RoundedCornerShape(999.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      ) {
        Text(stringResource(R.string.action_rename), style = MaterialTheme.typography.labelLarge)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
        Text(
          stringResource(R.string.action_cancel),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
  )
}

@Composable
fun SavedPhotoPreviewDialog(
  uriString: String,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val uri = remember(uriString) { Uri.parse(uriString) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
      shape = RoundedCornerShape(28.dp),
      color = GlassScrimDeep,
      border = BorderStroke(0.75.dp, HairlineIvory),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.saved_preview_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp),
          )
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_preview_dialog")) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.action_close),
              tint = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        AsyncImage(
          model = uri,
          contentDescription = stringResource(R.string.saved_preview_title),
          contentScale = ContentScale.Crop,
          modifier =
            Modifier.fillMaxWidth()
              .aspectRatio(3f / 4f)
              .clip(RoundedCornerShape(20.dp))
              .border(0.75.dp, HairlineGold.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
        )

        Spacer(modifier = Modifier.height(2.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = { openInGallery(context, uri) },
            modifier = Modifier.weight(1f).height(50.dp).testTag("open_in_gallery_button"),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(0.75.dp, HairlineIvory),
          ) {
            Icon(
              imageVector = Icons.Rounded.PhotoLibrary,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
              tint = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              stringResource(R.string.action_open_gallery),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          Button(
            onClick = { shareSavedImage(context, uri) },
            modifier = Modifier.weight(1f).height(50.dp).testTag("share_saved_button"),
            shape = RoundedCornerShape(999.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          ) {
            Icon(
              imageVector = Icons.Rounded.Share,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_share))
          }
        }
      }
    }
  }
}

fun shareSavedImage(context: Context, uri: Uri) {
  try {
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    context.startActivity(
      Intent.createChooser(intent, context.getString(R.string.share_chooser_title))
    )
  } catch (_: Exception) {}
}

private fun openInGallery(context: Context, uri: Uri) {
  try {
    val intent =
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "image/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    context.startActivity(intent)
  } catch (_: Exception) {}
}
