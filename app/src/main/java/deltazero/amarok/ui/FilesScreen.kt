package deltazero.amarok.ui

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import deltazero.amarok.R
import deltazero.amarok.ui.theme.AmarokTheme
import deltazero.amarok.utils.SDCardUtil
import java.io.File
import java.nio.file.Paths

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(viewModel: FilesViewModel = hiltViewModel()) {
  val context = LocalContext.current
  val folders by viewModel.managedFolders.collectAsState()
  val hiddenFolders by viewModel.hiddenFolders.collectAsState()
  val processingFolders by viewModel.processingFolders.collectAsState()
  val folderProgress by viewModel.folderProgress.collectAsState()

  val dirLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      uri ?: return@rememberLauncherForActivityResult
      context.contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
      )
      val newPath = getPathFromUri(context, uri)
      if (newPath == null) {
        Toast.makeText(context, R.string.not_local_storage, Toast.LENGTH_LONG).show()
        return@rememberLauncherForActivityResult
      }
      // Check for path overlap
      val current = folders
      val p2 = Paths.get(newPath).toAbsolutePath()
      for (p in current) {
        val p1 = Paths.get(p).toAbsolutePath()
        if (p1.startsWith(p2) || p2.startsWith(p1)) {
          Toast.makeText(context, R.string.path_duplicated, Toast.LENGTH_LONG).show()
          return@rememberLauncherForActivityResult
        }
      }
      viewModel.addFolder(newPath)
    }

  FilesScreen(
    folders = folders,
    hiddenFolders = hiddenFolders,
    processingFolders = processingFolders,
    folderProgress = folderProgress,
    onAddFolder = { dirLauncher.launch(null) },
    onToggleFolder = { path ->
      val isHidden = hiddenFolders.contains(path)
      if (isHidden) viewModel.unhideFolder(path) else viewModel.hideFolder(path)
    },
    onRemoveFolder = { viewModel.removeFolder(it) },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(
  folders: List<String>,
  hiddenFolders: Set<String>,
  processingFolders: Set<String>,
  folderProgress: Map<String, Int> = emptyMap(),
  onAddFolder: () -> Unit,
  onToggleFolder: (String) -> Unit,
  onRemoveFolder: (String) -> Unit,
) {
  var pathToConfirmRemove by remember { mutableStateOf<String?>(null) }

  pathToConfirmRemove?.let { path ->
    if (path !in folders || path in hiddenFolders || path in processingFolders) {
      SideEffect { pathToConfirmRemove = null }
      return@let
    }
    AlertDialog(
      onDismissRequest = { pathToConfirmRemove = null },
      title = { Text(stringResource(R.string.remove_hide_path)) },
      text = { Text(stringResource(R.string.remove_hide_path_description, path)) },
      confirmButton = {
        TextButton(
          onClick = {
            onRemoveFolder(path)
            pathToConfirmRemove = null
          }
        ) {
          Text(stringResource(R.string.confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { pathToConfirmRemove = null }) {
          Text(stringResource(R.string.cancel))
        }
      },
    )
  }

  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  Scaffold(
    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      MediumTopAppBar(
        title = { Text(stringResource(R.string.files)) },
        actions = {
          IconButton(onClick = onAddFolder) {
            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_hide_files))
          }
        },
        scrollBehavior = scrollBehavior,
      )
    },
  ) { padding ->
    if (folders.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        Text(
          text = stringResource(R.string.no_managed_folders),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else {
      val storageRoot = remember { Environment.getExternalStorageDirectory().path }
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding =
          PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = HideRevealBarClearance),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        itemsIndexed(folders, key = { _, path -> path }) { index, path ->
          val isHidden = hiddenFolders.contains(path)
          val isProcessing = processingFolders.contains(path)
          // Only removable while fully visible: removing a hidden folder would strand its files,
          // and removing one mid-process would race the in-flight operation.
          val canRemove by rememberUpdatedState(!isHidden && !isProcessing)

          val dismissState =
            rememberSwipeToDismissBoxState(
              confirmValueChange = {
                if (it == SwipeToDismissBoxValue.StartToEnd && canRemove) {
                  pathToConfirmRemove = path
                }
                false // Don't actually dismiss; let the dialog handle removal
              }
            )

          SwipeToDismissBox(
            state = dismissState,
            modifier = Modifier.clipGroupedItem(index, folders.size),
            enableDismissFromEndToStart = false,
            enableDismissFromStartToEnd = canRemove,
            backgroundContent = {
              val color by
                animateColorAsState(
                  if (dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd)
                    MaterialTheme.colorScheme.errorContainer
                  else MaterialTheme.colorScheme.surfaceContainer,
                  label = "swipe-bg",
                )
              Box(
                modifier = Modifier.fillMaxSize().background(color).padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart,
              ) {
                Icon(
                  Icons.Default.Delete,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            },
          ) {
            FolderListItem(
              folderName = folderName(path),
              displayPath = formatFolderPath(path, storageRoot),
              isHidden = isHidden,
              isProcessing = isProcessing,
              progress = folderProgress[path],
              onToggle = { onToggleFolder(path) },
            )
          }
        }
      }
    }
  }
}

internal fun folderName(path: String): String =
  path.trimEnd('/').substringAfterLast('/').ifEmpty { path }

private fun formatFolderPath(path: String, storageRoot: String): String =
  when {
    path == storageRoot -> "/"
    path.startsWith("$storageRoot/") -> path.removePrefix(storageRoot)
    else -> path
  }

@Composable
private fun FolderListItem(
  folderName: String,
  displayPath: String,
  isHidden: Boolean,
  isProcessing: Boolean,
  progress: Int? = null,
  onToggle: () -> Unit,
) {
  val scheme = MaterialTheme.colorScheme
  val contentAlpha by animateFloatAsState(if (isHidden) 0.45f else 1f, label = "folder-alpha")
  val buttonContainer by
    animateColorAsState(
      targetValue = if (isHidden) Color.Transparent else scheme.secondaryContainer,
      label = "folder-btn-bg",
    )
  val buttonContent by
    animateColorAsState(
      targetValue = if (isHidden) scheme.onSurfaceVariant else scheme.onSecondaryContainer,
      label = "folder-btn-fg",
    )
  val borderColor by
    animateColorAsState(
      targetValue = if (isHidden) scheme.outlineVariant else Color.Transparent,
      label = "folder-btn-border",
    )

  GroupedListItem {
    Surface(
      shape = CircleShape,
      color = scheme.surfaceContainerHighest,
      modifier = Modifier.size(40.dp).alpha(contentAlpha),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = if (isHidden) Icons.Outlined.FolderOff else Icons.Outlined.Folder,
          contentDescription = null,
          tint = scheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )
      }
    }
    Spacer(Modifier.width(14.dp))
    Column(modifier = Modifier.weight(1f).alpha(contentAlpha)) {
      Text(
        text = folderName,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = displayPath,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = scheme.onSurfaceVariant,
      )
    }
    Spacer(Modifier.width(12.dp))
    if (isProcessing) {
      Row(
        modifier = Modifier.widthIn(min = 72.dp).height(36.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (progress == null) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
          CircularProgressIndicator(
            progress = { progress / 100f },
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            trackColor = scheme.outlineVariant,
          )
          Text("$progress%", style = MaterialTheme.typography.labelMedium)
        }
      }
    } else {
      Button(
        onClick = onToggle,
        modifier = Modifier.widthIn(min = 72.dp).height(36.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = buttonContainer,
            contentColor = buttonContent,
          ),
        border = BorderStroke(1.dp, borderColor),
      ) {
        Text(
          text = stringResource(if (isHidden) R.string.unhide else R.string.hide),
          style = MaterialTheme.typography.labelMedium,
          maxLines = 1,
        )
      }
    }
  }
}

private fun getPathFromUri(context: android.content.Context, uri: Uri): String? {
  val splitUri = uri.path?.split(":") ?: return null
  if (splitUri.size != 2) return null
  SDCardUtil.getSdCardPathFromUri(context, splitUri.toTypedArray())?.let {
    return it
  }
  if ("com.android.externalstorage.documents" == uri.authority) {
    return Environment.getExternalStorageDirectory().toString() + File.separator + splitUri[1]
  }
  return null
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FilesScreenEmptyPreview() {
  AmarokTheme(dynamicColor = false) {
    FilesScreen(
      folders = emptyList(),
      hiddenFolders = emptySet(),
      processingFolders = emptySet(),
      onAddFolder = {},
      onToggleFolder = {},
      onRemoveFolder = {},
    )
  }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FilesScreenPopulatedPreview() {
  AmarokTheme(dynamicColor = false) {
    FilesScreen(
      folders =
        listOf(
          "/storage/emulated/0/DCIM",
          "/storage/emulated/0/Documents/Private",
          "/storage/emulated/0/Download/Sensitive",
        ),
      hiddenFolders = setOf("/storage/emulated/0/DCIM"),
      processingFolders = setOf("/storage/emulated/0/Download/Sensitive"),
      folderProgress = mapOf("/storage/emulated/0/Download/Sensitive" to 64),
      onAddFolder = {},
      onToggleFolder = {},
      onRemoveFolder = {},
    )
  }
}

@Preview(showBackground = true)
@Composable
private fun FolderListItemPreview() {
  AmarokTheme(dynamicColor = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(16.dp)) {
      FolderListItem(
        folderName = "DCIM",
        displayPath = "/DCIM",
        isHidden = true,
        isProcessing = false,
        onToggle = {},
      )
      FolderListItem(
        folderName = "Documents",
        displayPath = "/Documents",
        isHidden = false,
        isProcessing = false,
        onToggle = {},
      )
      FolderListItem(
        folderName = "Download",
        displayPath = "/Download",
        isHidden = false,
        isProcessing = true,
        progress = 64,
        onToggle = {},
      )
    }
  }
}
