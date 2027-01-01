package xyz.mpv.rex.ui.player.controls

import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.launch
import xyz.mpv.rex.R
import xyz.mpv.rex.domain.media.model.Video
import xyz.mpv.rex.ui.browser.dialogs.DeleteConfirmationDialog
import xyz.mpv.rex.ui.browser.dialogs.RenameDialog
import xyz.mpv.rex.ui.player.PlayerActivity
import xyz.mpv.rex.ui.player.PlayerViewModel
import xyz.mpv.rex.ui.player.Sheets
import xyz.mpv.rex.utils.permission.PermissionUtils
import java.io.File

/** Title long-press menu: delete, media info, rename. Returns the function that opens it. */
@Composable
fun titleLongPressMenu(viewModel: PlayerViewModel, onOpenSheet: (Sheets) -> Unit): () -> Unit {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var menu by remember { mutableStateOf(false) }
  var deleting by remember { mutableStateOf<Video?>(null) }
  var renaming by remember { mutableStateOf<Video?>(null) }

  fun currentVideo(): Video? {
    val uri = viewModel.currentPlaybackUri() ?: return null
    val path = if (uri.scheme == "content") {
      runCatching {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
          ?.use { if (it.moveToFirst()) it.getString(0) else null }
      }.getOrNull()
    } else {
      uri.path
    }
    val file = path?.let { File(it) }?.takeIf { it.isFile } ?: return null
    return Video(
      id = 0L, title = file.nameWithoutExtension, displayName = file.name, path = file.absolutePath,
      uri = uri, duration = 0L, durationFormatted = "", size = file.length(), sizeFormatted = "",
      dateModified = file.lastModified() / 1000, dateAdded = 0L, mimeType = "video/*", bucketId = "",
      bucketDisplayName = "", width = 0, height = 0, fps = 0f, resolution = "",
    )
  }

  fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

  fun pick(action: (Video) -> Unit) {
    menu = false
    val video = currentVideo()
    if (video == null) toast("Only works for videos stored on this phone") else action(video)
  }

  DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
    DropdownMenuItem(text = { Text("Delete") }, onClick = { pick { deleting = it } })
    DropdownMenuItem(text = { Text("Media info") }, onClick = { menu = false; onOpenSheet(Sheets.MediaInfo) })
    DropdownMenuItem(text = { Text("Rename") }, onClick = { pick { renaming = it } })
  }

  deleting?.let { video ->
    DeleteConfirmationDialog(
      isOpen = true,
      onDismiss = { deleting = null },
      onConfirm = {
        scope.launch {
          val (done, _) = PermissionUtils.StorageOps.deleteVideos(context, listOf(video))
          deleting = null
          if (done > 0) (context as? PlayerActivity)?.finish() else toast("Could not delete")
        }
      },
      itemTypePluralRes = R.plurals.item_type_video_plural,
      itemCount = 1,
      itemNames = listOf(video.displayName),
    )
  }

  renaming?.let { video ->
    val file = File(video.path)
    RenameDialog(
      isOpen = true,
      onDismiss = { renaming = null },
      onConfirm = { newName ->
        scope.launch {
          val result = PermissionUtils.StorageOps.renameVideo(context, video, newName)
          renaming = null
          if (result.isSuccess) (context as? PlayerActivity)?.finish() else toast("Could not rename")
        }
      },
      currentName = file.nameWithoutExtension,
      itemTypeRes = R.string.item_type_file,
      extension = file.extension.takeIf { it.isNotEmpty() }?.let { ".$it" },
    )
  }

  return {
    MPVLib.setPropertyBoolean("pause", true)
    menu = true
  }
}
