@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.tcltv.sahne.ui.settings

import android.Manifest
import android.app.Activity
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tcltv.sahne.BackgroundAppsState
import com.tcltv.sahne.CitySearchState
import com.tcltv.sahne.HomeKeyProblem
import com.tcltv.sahne.LauncherViewModel
import com.tcltv.sahne.R
import com.tcltv.sahne.UpdateCheck
import com.tcltv.sahne.data.WatchNext
import com.tcltv.sahne.data.AppLanguage
import com.tcltv.sahne.data.BackupInfo
import com.tcltv.sahne.data.BuiltinWallpaper
import com.tcltv.sahne.data.AppCatalog
import com.tcltv.sahne.system.HomeKeyGuard
import com.tcltv.sahne.ui.home.AddAppDialog
import com.tcltv.sahne.data.DeviceProfile
import com.tcltv.sahne.data.PhotoWallpaper
import com.tcltv.sahne.data.CardTheme
import com.tcltv.sahne.data.DeviceLogo
import com.tcltv.sahne.data.HdmiInput
import com.tcltv.sahne.data.HomeLayout
import com.tcltv.sahne.data.Snowfall
import com.tcltv.sahne.data.InputDetection
import com.tcltv.sahne.data.TemperatureUnit
import com.tcltv.sahne.data.WallpaperKey
import com.tcltv.sahne.ui.GlassStyle
import com.tcltv.sahne.ui.ImagePicker
import com.tcltv.sahne.ui.KeyCap
import com.tcltv.sahne.ui.Palette
import com.tcltv.sahne.ui.PinSetup
import com.tcltv.sahne.ui.TextInput
import com.tcltv.sahne.ui.TintedIcon
import com.tcltv.sahne.ui.glass
import com.tcltv.sahne.ui.ignoreHeldOk
import com.tcltv.sahne.ui.home.CinematicBackground
import com.tcltv.sahne.ui.home.NeutralAccent
import com.tcltv.sahne.ui.home.TextPrompt
import com.tcltv.sahne.ui.home.TopBar
import com.tcltv.sahne.ui.home.profileColorCount
import com.tcltv.sahne.ui.interStyle
import com.tcltv.sahne.ui.longPressClickable
import com.tcltv.sahne.update.SelfUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun wallpaperName(key: String): String = when {
    key.startsWith(WallpaperKey.BUILTIN_PREFIX) ->
        BuiltinWallpaper.byId(key.removePrefix(WallpaperKey.BUILTIN_PREFIX))?.let { stringResource(it.label) } ?: stringResource(R.string.wallpaper_adaptive)
    key.startsWith(WallpaperKey.PHOTO_PREFIX) ->
        PhotoWallpaper.byId(key.removePrefix(WallpaperKey.PHOTO_PREFIX))?.let { stringResource(it.label) } ?: stringResource(R.string.wallpaper_adaptive)
    key.startsWith(WallpaperKey.USER_PREFIX) -> stringResource(R.string.wallpaper_yours)
    else -> stringResource(R.string.wallpaper_adaptive)
}

@Composable
internal fun WallpaperPage(viewModel: LauncherViewModel, firstRow: FocusRequester) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { firstRow.requestFocus() } }
    // Previews are drawn and decoded off the main thread, so opening this page doesn't stall on a dozen pictures.
    val builtinPreviews by produceState<Map<BuiltinWallpaper, ImageBitmap>>(initialValue = emptyMap()) {
        value = withContext(Dispatchers.Default) {
            BuiltinWallpaper.entries.associateWith { viewModel.wallpaperPreview(it, PREVIEW_WIDTH) }
        }
    }
    val photoPreviews by produceState<Map<PhotoWallpaper, ImageBitmap?>>(initialValue = emptyMap()) {
        value = withContext(Dispatchers.Default) {
            viewModel.photoWallpapers.associateWith { viewModel.photoWallpaperPreview(it, PREVIEW_WIDTH) }
        }
    }
    val userPreviews by produceState<Map<String, ImageBitmap?>>(emptyMap(), s.userWallpapers) {
        value = withContext(Dispatchers.Default) {
            s.userWallpapers.associateWith { viewModel.userWallpaperPreview(it, PREVIEW_WIDTH) }
        }
    }
    val tiles = buildList {
        add(WallpaperTile(stringResource(R.string.wallpaper_adaptive), null, "", false))
        BuiltinWallpaper.entries.forEach { add(WallpaperTile(stringResource(it.label), builtinPreviews[it], WallpaperKey.builtin(it), false)) }
        viewModel.photoWallpapers.forEach { photo -> add(WallpaperTile(stringResource(photo.label), photoPreviews[photo], WallpaperKey.photo(photo), false)) }
        s.userWallpapers.forEach { file ->
            add(WallpaperTile(stringResource(R.string.wallpaper_yours), userPreviews[file], WallpaperKey.user(file), true, file))
        }
    }
    val tileRows = tiles.chunked(3)
    val animatedShown = s.wallpaper.startsWith(WallpaperKey.BUILTIN_PREFIX)
    PanelList {
        if (animatedShown) {
            item {
                ToggleRow(R.string.setting_wallpaper_animated, R.string.setting_wallpaper_animated_sub, s.wallpaperAnimated, Modifier.focusRequester(firstRow)) {
                    viewModel.update { setWallpaperAnimated(it) }
                }
            }
        }
        itemsIndexed(tileRows, key = { index, row -> "wallpaper-row-$index-${row.firstOrNull()?.key.orEmpty()}" }) { rowIndex, row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEachIndexed { col, tile ->
                    Box(Modifier.weight(1f)) {
                        WallpaperChoice(
                            tile = tile,
                            selected = tile.key == s.wallpaper,
                            modifier = if (rowIndex == 0 && col == 0 && !animatedShown) Modifier.focusRequester(firstRow) else Modifier,
                            onChoose = { viewModel.setWallpaper(tile.key) },
                            onRemove = { tile.file?.let(viewModel::removeWallpaper) },
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        item {
            Box(Modifier.padding(top = 4.dp)) {
                ValueRow(R.string.wallpaper_add, null, null) { adding = true }
            }
        }
        item { Note(R.string.wallpaper_hint) }
    }
    if (adding) {
        ImagePicker(
            onPicked = {
                viewModel.importWallpaper(it)
                adding = false
            },
            onDismiss = { adding = false },
        )
    }
}

private class WallpaperTile(val label: String, val preview: ImageBitmap?, val key: String, val removable: Boolean, val file: String? = null)

@Composable
private fun WallpaperChoice(tile: WallpaperTile, selected: Boolean, modifier: Modifier, onChoose: () -> Unit, onRemove: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.06f))
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = tile.label }
                .then(if (tile.removable) Modifier.longPressClickable(onClick = onChoose, onLongPress = onRemove) else Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onChoose)),
            contentAlignment = Alignment.Center,
        ) {
            tile.preview?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            if (tile.preview == null) BasicText(tile.label, style = interStyle(12.sp, 600, Palette.TextSecondary))
            // Focus and the current choice both read from across the room: a bright ring, and a check on the choice.
            // A zero-width border would still draw a hairline, so an unmarked tile gets none at all.
            if (focused || selected) {
                Box(Modifier.fillMaxSize().border(if (focused) 3.dp else 2.dp, if (focused) Color.White else Palette.ToggleOn, shape))
            }
            if (selected) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).background(Palette.ToggleOn, CircleShape), contentAlignment = Alignment.Center) {
                    TintedIcon(R.drawable.ic_check, 12.dp, Color.White)
                }
            }
        }
        BasicText(tile.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = interStyle(11.sp, if (focused) 700 else 500, if (focused) Palette.TextPrimary else Palette.TextSecondary), modifier = Modifier.padding(top = 5.dp))
    }
}

private const val PREVIEW_WIDTH = 300

/**
 * Backups of the whole setup: one button writes a zip of settings and pictures, and each earlier backup can be
 * restored. Files stay in Matinee's external files folder, reachable with a file manager or adb without permissions.
 */
@Composable
internal fun BackupPage(viewModel: LauncherViewModel, firstRow: FocusRequester) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by viewModel.settings.collectAsStateWithLifecycle()
    var backups by remember { mutableStateOf(viewModel.backups()) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Int?>(null) }
    var actionTarget by remember { mutableStateOf<BackupInfo?>(null) }
    var pendingRestore by remember { mutableStateOf<BackupInfo?>(null) }
    var pendingDelete by remember { mutableStateOf<BackupInfo?>(null) }
    LaunchedEffect(Unit) { runCatching { firstRow.requestFocus() } }
    PanelList {
        item {
            ValueRow(
                label = stringResource(R.string.backup_create),
                subtitle = stringResource(R.string.backup_create_sub, viewModel.backupsFolder),
                value = when {
                    busy -> stringResource(R.string.backup_working)
                    status != null -> stringResource(status!!)
                    else -> null
                },
                modifier = Modifier.focusRequester(firstRow),
            ) {
                if (busy) return@ValueRow
                busy = true
                status = null
                scope.launch {
                    val created = viewModel.createBackup()
                    backups = viewModel.backups()
                    busy = false
                    status = if (created != null) R.string.backup_created else R.string.backup_failed
                }
            }
        }
        item {
            ToggleRow(R.string.setting_auto_backup, R.string.setting_auto_backup_sub, s.autoBackup) { enabled ->
                viewModel.update { setAutoBackup(enabled) }
                if (enabled) {
                    scope.launch {
                        delay(AUTO_BACKUP_SETTLE_MS)
                        backups = viewModel.backups()
                    }
                }
            }
        }
        if (backups.isEmpty()) {
            item { Note(R.string.backup_none) }
        } else {
            item { Note(R.string.backup_manage_note) }
            itemsIndexed(backups, key = { _, info -> info.name }) { _, info ->
                val size = Formatter.formatShortFileSize(context, info.sizeBytes)
                val subtitle = if (info.automatic) size + " · " + stringResource(R.string.backup_automatic_tag) else size
                ValueRow(
                    label = backupLabel(info.savedAt),
                    subtitle = subtitle,
                    value = null,
                ) { actionTarget = info }
            }
        }
    }
    actionTarget?.let { target ->
        SettingsDialog(title = backupLabel(target.savedAt), onDismiss = { actionTarget = null }) {
            val first = remember(target.name) { FocusRequester() }
            LaunchedEffect(target.name) { runCatching { first.requestFocus() } }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogButton(stringResource(R.string.backup_restore), Modifier.focusRequester(first)) {
                    actionTarget = null
                    pendingRestore = target
                }
                if (viewModel.canExportBackup()) {
                    DialogButton(stringResource(R.string.backup_export), Modifier) {
                        actionTarget = null
                        if (!busy) {
                            busy = true
                            status = null
                            scope.launch {
                                val exported = viewModel.exportBackup(target)
                                busy = false
                                status = if (exported) R.string.backup_exported else R.string.backup_export_failed
                            }
                        }
                    }
                }
                DialogButton(stringResource(R.string.backup_delete), Modifier) {
                    actionTarget = null
                    pendingDelete = target
                }
            }
        }
    }
    pendingDelete?.let { target ->
        ConsentDialog(
            title = R.string.backup_delete_title,
            body = R.string.backup_delete_body,
            accept = R.string.backup_delete_accept,
            onAccept = {
                pendingDelete = null
                val deleted = viewModel.deleteBackup(target)
                backups = viewModel.backups()
                status = if (deleted) R.string.backup_deleted else R.string.backup_delete_failed
            },
            onDismiss = { pendingDelete = null },
        )
    }
    pendingRestore?.let { target ->
        ConsentDialog(
            title = R.string.backup_restore_title,
            body = R.string.backup_restore_body,
            accept = R.string.backup_restore_accept,
            onAccept = {
                pendingRestore = null
                if (!busy) {
                    busy = true
                    status = null
                    scope.launch {
                        val language = AppLanguage.current(context)
                        val restored = viewModel.restoreBackup(target)
                        busy = false
                        if (restored) {
                            backups = viewModel.backups()
                            // A different language only takes effect once the activity is rebuilt.
                            if (AppLanguage.current(context) != language) {
                                (context as? Activity)?.recreate()
                            } else {
                                status = R.string.backup_restored
                            }
                        } else {
                            status = R.string.backup_restore_failed
                        }
                    }
                }
            },
            onDismiss = { pendingRestore = null },
        )
    }
}

private const val AUTO_BACKUP_SETTLE_MS = 1_200L

@Composable
private fun backupLabel(savedAt: Long): String {
    val locale = Locale.getDefault()
    val pattern = remember(locale) { DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", locale) }
    return remember(savedAt, pattern) { pattern.format(Instant.ofEpochMilli(savedAt).atZone(ZoneId.systemDefault())) }
}
