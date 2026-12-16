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

internal data class SystemLink(@StringRes val title: Int, @StringRes val subtitle: Int, val action: String)

@Composable
internal fun SystemPanel(
    viewModel: LauncherViewModel,
    firstRow: FocusRequester,
    links: List<SystemLink>,
    extra: @Composable () -> Unit = {},
) {
    var failed by remember { mutableStateOf(false) }
    PanelList {
        item {
            Column {
        links.forEachIndexed { index, link ->
            ValueRow(
                link.title,
                link.subtitle,
                stringResource(R.string.open_in_tv_settings),
                modifier = if (index == 0) Modifier.focusRequester(firstRow) else Modifier,
            ) {
                failed = !viewModel.openSystemSettings(link.action)
            }
        }
        extra()
        if (failed) Note(R.string.note_system_settings_missing)
        Note(R.string.note_system_settings)
    }
        }
    }
}

@Composable
internal fun HomePanel(viewModel: LauncherViewModel, firstRow: FocusRequester, onEditApps: () -> Unit, open: (SubPage) -> Unit) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val airPlay by viewModel.airPlay.collectAsStateWithLifecycle()
    val avatar by viewModel.avatar.collectAsStateWithLifecycle()
    PanelList {
        item {
            Column {
        SetupRow(viewModel, Modifier.focusRequester(firstRow).opensPage(SubPage.Setup)) { open(SubPage.Setup) }
        DefaultHomeRow(viewModel, Modifier)
        HomeKeyRow(viewModel)
        WifiNameRow(viewModel)
        ValueRow(
            R.string.setting_wallpaper,
            null,
            wallpaperName(s.wallpaper),
            Modifier.opensPage(SubPage.Wallpaper),
        ) { open(SubPage.Wallpaper) }
        ToggleRow(R.string.setting_adaptive_background, R.string.setting_adaptive_background_sub, s.adaptiveBackground) {
            viewModel.update { setAdaptiveBackground(it) }
        }
        ToggleRow(R.string.setting_glass_effects, R.string.setting_glass_effects_sub, s.glassEffects) {
            viewModel.update { setGlassEffects(it) }
        }
        // Drawn per pixel by an Android 13 shader; older TVs keep the plain bent edge and have nothing to switch.
        if (android.os.Build.VERSION.SDK_INT >= 33 && s.glassEffects) {
            ToggleRow(R.string.setting_liquid_glass, R.string.setting_liquid_glass_sub, s.liquidGlass) {
                viewModel.update { setLiquidGlass(it) }
            }
        }
        ToggleRow(R.string.setting_focus_outline, R.string.setting_focus_outline_sub, s.focusOutline) {
            viewModel.update { setFocusOutline(it) }
        }
        ToggleRow(R.string.setting_launch_animation, R.string.setting_launch_animation_sub, s.launchAnimation) {
            viewModel.update { setLaunchAnimation(it) }
        }
        ToggleRow(R.string.setting_airplay_receiver, R.string.setting_airplay_receiver_sub, s.airplayReceiver) {
            viewModel.update { setAirplayReceiver(it) }
        }
        ValueRow(
            R.string.setting_home_layout,
            R.string.setting_home_layout_sub,
            stringResource(if (s.homeLayout == HomeLayout.GRID) R.string.home_layout_grid else R.string.home_layout_row),
        ) {
            viewModel.update { setHomeLayout(if (s.homeLayout == HomeLayout.GRID) HomeLayout.ROW else HomeLayout.GRID) }
        }
        if (s.homeLayout == HomeLayout.GRID) {
            ToggleRow(R.string.setting_favorites_shelf, R.string.setting_favorites_shelf_sub, s.favoritesShelf) {
                viewModel.update { setFavoritesShelf(it) }
            }
            ValueRow(
                stringResource(R.string.setting_rows),
                stringResource(R.string.setting_rows_sub),
                if (s.rows.isEmpty()) stringResource(R.string.rows_none) else s.rows.size.toString(),
                Modifier.opensPage(SubPage.Rows),
            ) { open(SubPage.Rows) }
        }
        ValueRow(
            R.string.setting_card_theme,
            null,
            stringResource(if (s.cardTheme == CardTheme.LIGHT) R.string.card_theme_light else R.string.card_theme_dark),
        ) {
            viewModel.update { setCardTheme(if (s.cardTheme == CardTheme.LIGHT) CardTheme.DARK else CardTheme.LIGHT) }
        }
        ToggleRow(R.string.setting_hide_top_bar, R.string.setting_hide_top_bar_sub, s.hideTopBar) {
            viewModel.update { setHideTopBar(it) }
        }
        if (s.homeLayout == HomeLayout.GRID) {
            ToggleRow(R.string.setting_hero_logo, R.string.setting_hero_logo_sub, s.heroLogo) {
                viewModel.update { setHeroLogo(it) }
            }
        }
        ValueRow(
            R.string.setting_snowfall,
            R.string.setting_snowfall_sub,
            stringResource(
                when (s.snowfall) {
                    Snowfall.AUTO -> R.string.snowfall_auto
                    Snowfall.ON -> R.string.switch_on
                    Snowfall.OFF -> R.string.switch_off
                },
            ),
        ) {
            val next = Snowfall.entries[(s.snowfall.ordinal + 1) % Snowfall.entries.size]
            viewModel.update { setSnowfall(next) }
        }
        ValueRow(R.string.setting_clock_format, null, stringResource(if (s.use24Hour) R.string.clock_24 else R.string.clock_12)) {
            viewModel.update { setUse24Hour(!s.use24Hour) }
        }
        ValueRow(R.string.setting_city, null, s.weatherLocation.name.substringBefore(','), Modifier.opensPage(SubPage.CitySearch)) { open(SubPage.CitySearch) }
        ValueRow(R.string.setting_app_order, R.string.setting_app_order_sub, null, onClick = onEditApps)
        ToggleRow(R.string.setting_widget_inputs, R.string.setting_widget_inputs_sub, s.showInputs) { viewModel.update { setShowInputs(it) } }
        ValueRow(R.string.setting_memory_warning, R.string.setting_memory_warning_sub, stringResource(R.string.percent_value, s.memoryThresholdPercent)) {
            val next = when (s.memoryThresholdPercent) { 70 -> 80; 80 -> 90; else -> 70 }
            viewModel.update { setMemoryThreshold(next) }
        }
        ToggleRow(R.string.setting_notifications, R.string.setting_notifications_sub, s.showNotifications) {
            viewModel.update { setShowNotifications(it) }
        }
        NotificationAccessRow(viewModel)
        ToggleRow(
            R.string.setting_play_updates,
            if (viewModel.hasNotificationAccess()) R.string.setting_play_updates_sub_ok else R.string.setting_play_updates_sub_missing,
            s.showPlayUpdates,
        ) { viewModel.update { setShowPlayUpdates(it) } }
        ToggleRow(R.string.setting_last_played, R.string.setting_last_played_sub, s.showLastPlayed) {
            viewModel.update { setShowLastPlayed(it) }
        }
        if (s.showLastPlayed) WatchNextAccessRow(viewModel)
        ToggleRow(R.string.setting_tmdb_artwork, R.string.setting_tmdb_artwork_sub, s.tmdbArtwork) {
            viewModel.update { setTmdbArtwork(it) }
        }
        var historyCleared by remember { mutableStateOf(false) }
        ValueRow(R.string.setting_clear_history, null, if (historyCleared) stringResource(R.string.history_cleared) else null) {
            viewModel.clearMediaHistory()
            historyCleared = true
        }
        ToggleRow(R.string.setting_now_playing, R.string.setting_now_playing_sub, s.showNowPlaying) {
            viewModel.update { setShowNowPlaying(it) }
        }
        ToggleRow(R.string.setting_scores, R.string.setting_scores_sub, s.showScores) {
            viewModel.update { setShowScores(it) }
        }
        if (s.showScores) {
            ValueRow(
                R.string.setting_teams,
                R.string.setting_teams_sub,
                if (s.favoriteTeams.isEmpty()) stringResource(R.string.teams_all) else s.favoriteTeams.size.toString(),
                Modifier.opensPage(SubPage.Teams),
            ) { open(SubPage.Teams) }
        }
        ToggleRow(R.string.setting_show_seconds, null, s.showSeconds) { viewModel.update { setShowSeconds(it) } }
        ToggleRow(R.string.setting_greeting, null, s.showGreeting) { viewModel.update { setShowGreeting(it) } }
        ToggleRow(R.string.setting_widget_clock, null, s.showClock) { viewModel.update { setShowClock(it) } }
        ToggleRow(R.string.setting_widget_weather, null, s.showWeather) { viewModel.update { setShowWeather(it) } }
        ValueRow(
            R.string.setting_unit,
            null,
            stringResource(if (s.temperatureUnit == TemperatureUnit.CELSIUS) R.string.unit_celsius else R.string.unit_fahrenheit),
        ) { viewModel.cycleTemperatureUnit() }
        ValueRow(R.string.setting_refresh, null, stringResource(R.string.every_minutes, s.weatherRefreshMinutes)) {
            val next = when (s.weatherRefreshMinutes) { 15 -> 30; 30 -> 60; else -> 15 }
            viewModel.update { setWeatherRefreshMinutes(next) }
        }
        ToggleRow(
            R.string.setting_widget_airplay,
            if (airPlay.canDetectPlayback) R.string.setting_widget_airplay_sub_full else R.string.setting_widget_airplay_sub_limited,
            s.showAirPlay,
        ) { viewModel.update { setShowAirPlay(it) } }
        ToggleRow(R.string.setting_widget_memory, null, s.showMemory) { viewModel.update { setShowMemory(it) } }
        ToggleRow(R.string.setting_chromecast, R.string.setting_chromecast_sub, s.showChromecast) { viewModel.update { setShowChromecast(it) } }
        ValueRow(R.string.setting_profile_name, null, s.profileName.ifBlank { stringResource(R.string.not_set) }, Modifier.opensPage(SubPage.ProfileName)) { open(SubPage.ProfileName) }
        ValueRow(R.string.setting_profile_color, null, stringResource(R.string.color_number, s.profileColor.mod(profileColorCount) + 1)) {
            viewModel.update { setProfileColor((s.profileColor + 1).mod(profileColorCount)) }
        }
        InfoRow(
            R.string.setting_profile_photo,
            R.string.setting_profile_photo_sub,
            stringResource(if (avatar != null) R.string.photo_present else R.string.photo_missing),
        )
        ToggleRow(R.string.setting_reduce_motion, null, s.reduceMotion) { viewModel.update { setReduceMotion(it) } }
        InfoRow(R.string.setting_phone_bridge, R.string.setting_phone_bridge_sub, stringResource(R.string.coming_soon))
    }
        }
    }
}

@Composable
internal fun InputsPanel(viewModel: LauncherViewModel, firstRow: FocusRequester, open: (SubPage) -> Unit) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val inputs by viewModel.inputs.collectAsStateWithLifecycle()
    PanelList {
        itemsIndexed(inputs, key = { _, input -> input.id }) { index, input ->
            InputRow(input, (if (index == 0) Modifier.focusRequester(firstRow) else Modifier).opensPage(SubPage.InputEditor(input.id))) { open(SubPage.InputEditor(input.id)) }
        }
        item {
            ToggleRow(
                R.string.setting_auto_detect,
                R.string.setting_auto_detect_sub,
                s.autoDetectInputs,
                if (inputs.isEmpty()) Modifier.focusRequester(firstRow) else Modifier,
            ) { viewModel.update { setAutoDetectInputs(it) } }
        }
        item {
            ToggleRow(R.string.setting_hide_disconnected, null, s.hideDisconnectedInputs) { viewModel.update { setHideDisconnectedInputs(it) } }
        }
        if (inputs.isEmpty()) item { Note(R.string.note_no_inputs) }
        item { Note(R.string.note_inputs) }
    }
}

@Composable
internal fun DevicePanel(viewModel: LauncherViewModel, firstRow: FocusRequester, open: (SubPage) -> Unit) {
    val context = LocalContext.current
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val memory by viewModel.memory.collectAsStateWithLifecycle()
    val cleaning by viewModel.cleaning.collectAsStateWithLifecycle()
    val lastClean by viewModel.lastClean.collectAsStateWithLifecycle()
    val storage = remember {
        runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
    }
    val result = lastClean
    PanelList {
        item {
            Column {
        InfoRow(
            R.string.setting_ram_usage,
            null,
            stringResource(R.string.memory_usage, memory.usedPercent, Formatter.formatShortFileSize(context, memory.availableBytes)),
            modifier = Modifier.focusRequester(firstRow),
        )
        val profile = remember { DeviceProfile.of(context) }
        InfoRow(
            R.string.setting_chip,
            null,
            listOf(
                profile.chip.ifBlank { null },
                pluralStringResource(R.plurals.cpu_cores, profile.cores, profile.cores),
                Formatter.formatShortFileSize(context, profile.memoryBytes),
            ).filterNotNull().joinToString(" · "),
        )
        InfoRow(R.string.setting_performance, R.string.setting_performance_sub, stringResource(profile.tier.label))
        ValueRow(
            R.string.setting_clean_now,
            R.string.setting_clean_now_sub,
            when {
                cleaning -> stringResource(R.string.memory_cleaning)
                result != null -> stringResource(R.string.memory_freed_mb, (result.freedBytes / (1024 * 1024)).toInt())
                else -> null
            },
        ) { viewModel.cleanMemory() }
        ToggleRow(R.string.setting_auto_clean, R.string.setting_auto_clean_sub, s.autoCleanMemory) { viewModel.update { setAutoCleanMemory(it) } }
        ValueRow(
            R.string.setting_background_apps,
            R.string.setting_background_apps_sub,
            null,
            Modifier.opensPage(SubPage.BackgroundApps),
        ) { open(SubPage.BackgroundApps) }
        ValueRow(
            R.string.setting_exclusions,
            null,
            if (s.memoryCleanExclusions.isEmpty()) stringResource(R.string.none) else stringResource(R.string.app_count, s.memoryCleanExclusions.size),
            Modifier.opensPage(SubPage.CleanExclusions),
        ) { open(SubPage.CleanExclusions) }
        if (storage != null) {
            ValueRow(
                R.string.setting_storage,
                null,
                stringResource(
                    R.string.storage_value,
                    Formatter.formatShortFileSize(context, storage.availableBytes),
                    Formatter.formatShortFileSize(context, storage.totalBytes),
                ),
            ) { viewModel.openSystemSettings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) }
        }
        Note(R.string.note_memory)
    }
        }
    }
}

@Composable
internal fun AboutPanel(viewModel: LauncherViewModel, firstRow: FocusRequester, open: (SubPage) -> Unit) {
    var confirmReset by remember { mutableStateOf(false) }
    PanelList {
        item {
            Column {
        InfoRow(R.string.setting_version, null, viewModel.versionName, modifier = Modifier.focusRequester(firstRow))
        if (viewModel.canSelfUpdate) UpdatesRow(viewModel)
        LanguageRow(Modifier.opensPage(SubPage.Language)) { open(SubPage.Language) }
        DefaultHomeRow(viewModel, Modifier)
        ValueRow(R.string.setting_backup, R.string.setting_backup_sub, null, Modifier.opensPage(SubPage.Backup)) { open(SubPage.Backup) }
        ValueRow(R.string.setting_reset, null, stringResource(if (confirmReset) R.string.reset_confirm else R.string.reset_action)) {
            if (confirmReset) {
                viewModel.update { reset() }
                confirmReset = false
            } else {
                confirmReset = true
            }
        }
        ValueRow(R.string.setting_licenses, null, null, Modifier.opensPage(SubPage.Licenses)) { open(SubPage.Licenses) }
        Credits()
    }
        }
    }
}

/** The GitHub build's own updates: what the last check found, and checking or installing on select. */
@Composable
private fun UpdatesRow(viewModel: LauncherViewModel) {
    val update by viewModel.selfUpdate.collectAsStateWithLifecycle()
    val check by viewModel.updateCheck.collectAsStateWithLifecycle()
    val current = update
    val value = if (current != null) {
        when (current.stage) {
            SelfUpdate.Stage.AVAILABLE -> stringResource(R.string.updates_available, current.version)
            SelfUpdate.Stage.DOWNLOADING -> stringResource(R.string.notice_self_update_downloading, current.percent)
            SelfUpdate.Stage.CONFIRMING -> stringResource(R.string.notice_action_reopen)
            SelfUpdate.Stage.NEEDS_PERMISSION -> stringResource(R.string.notice_action_allow)
            SelfUpdate.Stage.FAILED -> stringResource(R.string.notice_action_retry)
        }
    } else {
        when (check) {
            UpdateCheck.IDLE -> stringResource(R.string.updates_check)
            UpdateCheck.CHECKING -> stringResource(R.string.updates_checking)
            UpdateCheck.UP_TO_DATE -> stringResource(R.string.updates_up_to_date)
            UpdateCheck.FAILED -> stringResource(R.string.updates_failed)
        }
    }
    ValueRow(R.string.setting_updates, R.string.setting_updates_sub, value) { viewModel.onUpdatesRow() }
}

@Composable
private fun LanguageRow(modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val current = remember { AppLanguage.current(context) }
    ValueRow(R.string.setting_language, null, stringResource(current.label), modifier, onClick)
}

@Composable
internal fun LanguagePage(firstRow: FocusRequester) {
    val context = LocalContext.current
    val current = remember { AppLanguage.current(context) }
    LaunchedEffect(Unit) { runCatching { firstRow.requestFocus() } }
    PanelList {
        item {
            Column {
        AppLanguage.entries.forEach { language ->
            ChoiceRow(
                label = stringResource(language.label),
                selected = language == current,
                modifier = if (language == current) Modifier.focusRequester(firstRow) else Modifier,
            ) {
                if (language != current) {
                    AppLanguage.save(context, language)
                    // Resources are resolved when the activity is created, so the new language needs a fresh one.
                    (context as? Activity)?.recreate()
                }
            }
        }
    }
        }
    }
}

/** Who made Matinee and where to find them: a TV has no browser to open links in, so they are shown, not linked. */
@Composable
private fun Credits() {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .glass(shape, if (focused) GlassStyle.Lit else GlassStyle.Selected)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painterResource(R.drawable.ic_launcher),
                contentDescription = null,
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.width(14.dp))
            Column {
                BasicText(stringResource(R.string.app_name), style = interStyle(16.sp, 800))
                BasicText(stringResource(R.string.credits_made_by, DEVELOPER_NAME), style = interStyle(12.sp, 500, Palette.TextSecondary))
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CreditChip(R.drawable.ic_world, DEVELOPER_SITE)
            CreditChip(R.drawable.ic_brand_x, DEVELOPER_X)
            CreditChip(R.drawable.ic_brand_github, DEVELOPER_GITHUB)
        }
    }
}

@Composable
private fun CreditChip(@DrawableRes icon: Int, label: String) {
    Row(
        Modifier
            .background(Color.White.copy(alpha = 0.1f), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(icon), contentDescription = null, colorFilter = ColorFilter.tint(Palette.TextPrimary), modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(7.dp))
        BasicText(label, maxLines = 1, style = interStyle(12.5.sp, 650))
    }
}

private const val DEVELOPER_NAME = "Yiğit Can Polat"
private const val DEVELOPER_SITE = "yigitech.dev"
private const val DEVELOPER_X = "@yigitech"
private const val DEVELOPER_GITHUB = "github.com/Jarvis322/matinee"

@Composable
internal fun LicensesPage(firstRow: FocusRequester) {
    LaunchedEffect(Unit) { runCatching { firstRow.requestFocus() } }
    PanelList {
        item {
            Column {
        InfoTextBlock(R.string.license_text, Modifier.focusRequester(firstRow))
    }
        }
    }
}

/** A focusable block of plain text, so long read-only content can still be reached and scrolled with the remote. */
@Composable
private fun InfoTextBlock(@StringRes res: Int, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    BasicText(
        stringResource(res),
        style = interStyle(12.sp, 500, Palette.TextSecondary).copy(lineHeight = 18.sp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, if (focused) Color.White.copy(alpha = 0.45f) else Color.Transparent, RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(12.dp),
    )
}

@Composable
internal fun ParentalPanel(viewModel: LauncherViewModel, firstRow: FocusRequester, open: (SubPage) -> Unit) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val parental = s.parental
    var showSetup by remember { mutableStateOf(false) }
    var setupClosed by remember { mutableStateOf(false) }
    // The row that opened the PIN screen may be gone by the time it closes (Set a PIN becomes Change PIN, a moment
    // after the PIN is saved), so focus returns to the first row of the panel, and again once that row is replaced.
    LaunchedEffect(setupClosed, parental.hasPin) {
        if (setupClosed) runCatching { firstRow.requestFocus() }
    }
    PanelList {
        item {
            Column {
        if (!parental.hasPin) {
            ValueRow(R.string.setting_pin_set, R.string.setting_pin_set_sub, null, Modifier.focusRequester(firstRow)) {
                setupClosed = false
                showSetup = true
            }
        } else {
            // Changing or removing the PIN always asks for the current one, whatever the "protect settings" choice.
            ValueRow(R.string.setting_pin_change, null, null, Modifier.focusRequester(firstRow)) {
                viewModel.gate.requireForApp(R.string.pin_reason_admin, locked = true) {
                    setupClosed = false
                    showSetup = true
                }
            }
            ValueRow(R.string.setting_pin_remove, null, null) {
                viewModel.gate.requireForApp(R.string.pin_reason_admin, locked = true) { viewModel.removePin() }
            }
            ToggleRow(R.string.setting_protect_settings, R.string.setting_protect_settings_sub, parental.protectSettings) {
                viewModel.update { setProtectSettings(it) }
            }
        }
        ValueRow(
            R.string.setting_locked_apps,
            null,
            s.appOverrides.values.count { it.locked }.let { if (it == 0) stringResource(R.string.none) else stringResource(R.string.app_count, it) },
            Modifier.opensPage(SubPage.LockedApps),
        ) { open(SubPage.LockedApps) }
        Note(R.string.note_pin_forgot)
    }
        }
    }
    if (showSetup) {
        PinSetup(
            title = stringResource(R.string.pin_new_title),
            onSet = { pin, kind ->
                viewModel.setPin(pin, kind)
                showSetup = false
                setupClosed = true
            },
            onCancel = {
                showSetup = false
                setupClosed = true
            },
        )
    }
}
