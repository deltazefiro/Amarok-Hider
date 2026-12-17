package deltazero.amarok.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material3.*
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import deltazero.amarok.R
import deltazero.amarok.core.AppKey
import deltazero.amarok.core.AppProfile
import deltazero.amarok.core.Hider
import deltazero.amarok.ui.theme.AmarokTheme
import deltazero.amarok.utils.AppInfoUtil.AppInfo
import deltazero.amarok.utils.ShellChannel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AppsScreen(onOpenEditor: () -> Unit = {}, viewModel: AppsViewModel = hiltViewModel()) {
  val apps by viewModel.managedApps.collectAsState()
  val appStates by viewModel.appStates.collectAsState()
  val profileState by viewModel.profileState.collectAsState()

  val lifecycleOwner = LocalLifecycleOwner.current
  LaunchedEffect(lifecycleOwner, viewModel) {
    lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
      viewModel.observeManagedApps()
    }
  }

  val context = LocalContext.current
  AppsScreen(
    apps = apps,
    appStates = appStates,
    profileState = profileState,
    onOpenEditor = onOpenEditor,
    onHideApp = { viewModel.hideApp(it) },
    onUnhideApp = { viewModel.unhideApp(it) },
    onSelectProfile = { viewModel.switchProfile(it) },
    onCreateProfile = { viewModel.createProfileFromCurrent(it) },
    onRenameProfile = { profile, name -> viewModel.renameProfile(profile, name) },
    onDeleteProfile = { viewModel.deleteProfile(it) },
    onCloneProfile = { viewModel.cloneProfile(it) },
    onLaunchApp = { key ->
      val parsed = AppKey.parse(key)
      if (parsed.userId == AppKey.PRIMARY_USER_ID) {
        context.packageManager
          .getLaunchIntentForPackage(parsed.packageName)
          ?.let(context::startActivity)
      } else {
        launchCloneApp(context, key)
      }
    },
  )
}

/**
 * Opens a launcher app that belongs to another user (clone profile). An app cannot start another
 * user's activity directly, so this goes through the shell's `am start --user` service; the
 * primary-user copy would be started by a plain Intent, which is why the component is pinned.
 */
internal fun launchCloneApp(context: Context, targetKey: String) {
  val key = AppKey.parse(targetKey)
  val intent =
    Intent(Intent.ACTION_MAIN)
      .addCategory(Intent.CATEGORY_LAUNCHER)
      .setPackage(key.packageName)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  val resolved = context.packageManager.resolveActivity(intent, 0)
  val component = resolved?.activityInfo?.let { ComponentName(it.packageName, it.name) }
  if (component == null) {
    Toast.makeText(context, R.string.clone_launch_failed, Toast.LENGTH_SHORT).show()
    return
  }
  val appContext = context.applicationContext
  Thread {
      // The app's own uid is not allowed to start another user's activity; the privileged shell
      // (Shizuku when granted, root otherwise) that also hides clone apps can do it.
      val ok = launchCloneViaShell(key.userId, component)
      if (!ok) {
        Handler(Looper.getMainLooper()).post {
          Toast.makeText(appContext, R.string.clone_launch_failed, Toast.LENGTH_SHORT).show()
        }
      }
    }
    .start()
}

private fun launchCloneViaShell(userId: Int, component: ComponentName): Boolean =
  runCatching {
      val result =
        ShellChannel.exec("am start --user $userId -n ${component.flattenToShortString()}")
      result.isSuccess && result.out.none { it.contains("Error") }
    }
    .getOrDefault(false)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AppsScreen(
  apps: List<AppInfo>?,
  appStates: Map<String, Hider.State>,
  profileState: ProfileUiState = ProfileUiState(),
  onOpenEditor: () -> Unit,
  onHideApp: (String) -> Unit,
  onUnhideApp: (String) -> Unit,
  onLaunchApp: (String) -> Unit,
  onSelectProfile: (AppProfile) -> Unit = {},
  onCreateProfile: (String) -> Unit = {},
  onRenameProfile: (AppProfile, String) -> Unit = { _, _ -> },
  onDeleteProfile: (AppProfile) -> Unit = {},
  onCloneProfile: (AppProfile) -> Unit = {},
) {
  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  Scaffold(
    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      TopAppBar(title = { Text(stringResource(R.string.apps)) }, scrollBehavior = scrollBehavior)
    },
  ) { padding ->
    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
      AppsProfileBar(
        state = profileState,
        onSelect = onSelectProfile,
        onCreate = onCreateProfile,
        onRename = onRenameProfile,
        onDelete = onDeleteProfile,
        onClone = onCloneProfile,
        onEditApps = onOpenEditor,
      )
      if (apps != null && apps.isEmpty()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          Text(
            text = stringResource(R.string.no_managed_apps),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Fixed(4),
          modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp),
          contentPadding =
            PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = HideRevealBarClearance),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (apps == null) {
            items(appStates.size) { AppGridSkeleton() }
            return@LazyVerticalGrid
          }
          items(apps, key = { it.key }) { app ->
            val isHidden = appStates[app.key] == Hider.State.HIDDEN

            AppGridItem(
              app = app,
              isHidden = isHidden,
              onClick = { if (isHidden) onUnhideApp(app.key) else onLaunchApp(app.key) },
              onLongClick = { if (!isHidden) onHideApp(app.key) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AppGridSkeleton() {
  val color = MaterialTheme.colorScheme.surfaceContainerHighest
  Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Spacer(Modifier.size(48.dp).background(color, CircleShape))
    Spacer(Modifier.height(8.dp))
    Spacer(Modifier.width(52.dp).height(10.dp).background(color, CircleShape))
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppGridItem(
  app: AppInfo,
  isHidden: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
) {
  Column(
    modifier =
      Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    PackageAppIcon(
      packageName = app.packageName(),
      refreshKey = app.iconRefreshKey,
      userId = app.userId,
      modifier = Modifier.size(48.dp).alpha(if (isHidden) 0.4f else 1f),
    )
    Spacer(Modifier.height(4.dp))
    Text(
      text = app.label(),
      fontSize = 11.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppGridItemPreview(label: String, isHidden: Boolean) {
  Column(modifier = Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(
      Icons.Default.Android,
      contentDescription = null,
      modifier = Modifier.size(48.dp).alpha(if (isHidden) 0.4f else 1f),
      tint =
        if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant
        else MaterialTheme.colorScheme.primary,
    )
    Spacer(Modifier.height(4.dp))
    Text(
      text = label,
      fontSize = 11.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AppsScreenEmptyPreview() {
  AmarokTheme(dynamicColor = false) {
    AppsScreen(
      apps = emptyList(),
      appStates = emptyMap(),
      onOpenEditor = {},
      onHideApp = {},
      onUnhideApp = {},
      onLaunchApp = {},
    )
  }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AppGridItemsPreview() {
  AmarokTheme(dynamicColor = false) {
    Surface {
      Row(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.width(80.dp)) {
          AppGridItemPreview(label = "Gallery", isHidden = false)
        }
        Box(modifier = Modifier.width(80.dp)) {
          AppGridItemPreview(label = "Messages", isHidden = true)
        }
      }
    }
  }
}
