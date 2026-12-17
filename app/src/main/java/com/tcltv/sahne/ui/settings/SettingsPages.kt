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
import com.tcltv.sahne.TeamsUiState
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
internal fun LockedAppsPage(viewModel: LauncherViewModel, firstRow: FocusRequester) {
    val apps by viewModel.appsForSettings.collectAsStateWithLifecycle()
    val s by viewModel.settings.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { runCatching { firstRow.requestFocus() } }
    PanelList {
        item { Note(if (s.parental.hasPin) R.string.note_locked_apps else R.string.note_locked_needs_pin) }
        itemsIndexed(apps, key = { _, app -> app.packageName }) { index, app ->
            ToggleRow(
                label = app.label,
                subtitle = null,
                checked = app.isLocked,
                modifier = if (index == 0) Modifier.focusRequester(firstRow) else Modifier,
            ) { viewModel.setAppLocked(app.packageName, !app.isLocked) }
        }
    }
}

/** Apps that still run behind Matinee, each closed with one press, or all at once. */
@Composable
internal fun BackgroundAppsPage(viewModel: LauncherViewModel, firstRow: FocusRequester) {
    val state by viewModel.backgroundAppsState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshBackgroundApps() }
    // The rows come and go as the list loads and apps close; whichever row held focus is gone, so focus starts over.
    val rows = (state as? BackgroundAppsState.Ready)?.apps?.map { it.packageName } ?: state::class
    LaunchedEffect(rows) { runCatching { firstRow.requestFocus() } }
    PanelList {
        when (val current = state) {
            BackgroundAppsState.Loading -> item { InfoRow(R.string.background_apps_loading, null, "…", Modifier.focusRequester(firstRow)) }
            BackgroundAppsState.NeedsAdb -> item {
                InfoRow(
                    R.string.background_apps_needs_adb,
                    R.string.background_apps_needs_adb_sub,
                    stringResource(R.string.switch_off),
                    Modifier.focusRequester(firstRow),
                )
            }
            is BackgroundAppsState.Ready -> {
                if (current.apps.isEmpty()) {
                    item { InfoRow(R.string.background_apps_none, null, "0", Modifier.focusRequester(firstRow)) }
                } else {
                    item {
                        ValueRow(
                            R.string.background_apps_close_all,
                            null,
                            stringResource(R.string.app_count, current.apps.size),
                            Modifier.focusRequester(firstRow),
                        ) { viewModel.closeBackgroundApp(null) }
                    }
                    items(current.apps, key = { it.packageName }) { app ->
                        ValueRow(app.label, null, stringResource(R.string.background_apps_close)) { viewModel.closeBackgroundApp(app) }
                    }
                }
            }
        }
        item { Note(R.string.note_background_apps) }
    }
}

@Composable
internal fun CleanExclusionsPage(viewModel: LauncherViewModel, firstRow: FocusRequester) {
    val apps by viewModel.appsForSettings.collectAsStateWithLifecycle()
    val s by viewModel.settings.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { runCatching { firstRow.requestFocus() } }
    PanelList {
        item { Note(R.string.note_exclusions) }
        itemsIndexed(apps, key = { _, app -> app.packageName }) { index, app ->
            ToggleRow(
                label = app.label,
                subtitle = null,
                checked = app.packageName in s.memoryCleanExclusions,
                modifier = if (index == 0) Modifier.focusRequester(firstRow) else Modifier,
            ) { viewModel.toggleCleanExclusion(app.packageName) }
        }
    }
}

@Composable
internal fun CitySearchPage(viewModel: LauncherViewModel, firstRow: FocusRequester, onDone: () -> Unit) {
    val search by viewModel.citySearch.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { runCatching { firstRow.requestFocus() } }
    PanelList {
        item {
            Column {
        TextInput(value = query, placeholder = stringResource(R.string.city_placeholder), modifier = Modifier.focusRequester(firstRow)) {
            query = it
            viewModel.searchCities(it)
        }
        when (val state = search) {
            CitySearchState.Idle -> Note(R.string.note_city_search)
            CitySearchState.Searching -> Note(R.string.searching)
            CitySearchState.Failed -> Note(R.string.search_failed)
            is CitySearchState.Results -> {
                if (state.cities.isEmpty()) Note(R.string.no_results)
                state.cities.forEach { city ->
                    ValueRow(city.name, null, null) {
                        viewModel.setWeatherLocation(city)
                        onDone()
                    }
                }
            }
        }
    }
        }
    }
}

@Composable
internal fun InputEditorPage(viewModel: LauncherViewModel, inputId: String, firstRow: FocusRequester) {
    val inputs by viewModel.inputs.collectAsStateWithLifecycle()
    val input = inputs.firstOrNull { it.id == inputId } ?: return
    var name by remember(inputId) { mutableStateOf(input.name) }
    LaunchedEffect(inputId) { runCatching { firstRow.requestFocus() } }
    Column {
        BasicText(
            when (input.detection) {
                InputDetection.CEC -> stringResource(R.string.detected_as, input.portLabel, input.detectedName.orEmpty())
                InputDetection.TV_LABEL -> stringResource(R.string.tv_named_as, input.portLabel, input.detectedName.orEmpty())
                InputDetection.NONE -> stringResource(R.string.not_detected_long, input.portLabel)
            },
            style = interStyle(12.sp, 500, Palette.TextSecondary),
        )
        Spacer(Modifier.height(12.dp))
        FieldLabel(R.string.field_name)
        TextInput(value = name, placeholder = input.portLabel, modifier = Modifier.focusRequester(firstRow)) {
            name = it
            viewModel.setInputOverride(input, it, input.logo)
        }
        Spacer(Modifier.height(12.dp))
        FieldLabel(R.string.field_logo)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
            modifier = Modifier.heightIn(max = 200.dp),
        ) {
            items(DeviceLogo.entries) { logo ->
                LogoOption(logo, selected = logo == input.logo) {
                    val customName = name.isNotBlank() && name != (input.detectedName ?: input.portLabel)
                    viewModel.setInputOverride(input, if (customName) name else null, logo)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        ValueRow(R.string.reset_detected, null, null) {
            viewModel.resetInputOverride(input)
            name = input.detectedName ?: input.portLabel
        }
    }
}

@Composable
internal fun InputRow(input: HdmiInput, modifier: Modifier, onClick: () -> Unit) {
    FocusRow(onClick = onClick, modifier = modifier) {
        Box(Modifier.size(28.dp).background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            TintedIcon(input.logo.icon, 15.dp, Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            BasicText(input.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = interStyle(14.sp, 600))
            BasicText(input.portLabel, style = interStyle(10.5.sp, 500, Color.White.copy(alpha = 0.6f)))
        }
        val (label, fill, text) = when {
            input.isOverridden -> Triple(R.string.badge_manual, Color.White.copy(alpha = 0.08f), Palette.TextPrimary)
            input.detection == InputDetection.CEC -> Triple(R.string.badge_auto, Color(0x331FB954), Color(0xFF8FE3AD))
            input.detection == InputDetection.TV_LABEL -> Triple(R.string.badge_tv_name, Color.White.copy(alpha = 0.08f), Palette.TextPrimary)
            else -> Triple(R.string.badge_not_detected, Color.White.copy(alpha = 0.08f), Palette.TextSecondary)
        }
        ValuePill(stringResource(label), fill, text)
        Spacer(Modifier.width(10.dp))
        TintedIcon(R.drawable.ic_chevron_right, 11.dp, Color.White.copy(alpha = 0.6f))
    }
}

@Composable
private fun LogoOption(logo: DeviceLogo, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val label = stringResource(logo.label)
    val content = if (selected) Palette.OnAmber else Palette.TextPrimary
    Column(
        Modifier
            .height(56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    selected -> Palette.Amber
                    focused -> Color.White.copy(alpha = 0.22f)
                    else -> Color.White.copy(alpha = 0.08f)
                },
            )
            .border(2.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .semantics {
                contentDescription = label
                role = Role.RadioButton
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TintedIcon(logo.icon, 18.dp, content)
        Spacer(Modifier.height(4.dp))
        BasicText(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = interStyle(10.5.sp, 600, content))
    }
}

@Composable
internal fun ProfileNamePage(viewModel: LauncherViewModel, firstRow: FocusRequester) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf(s.profileName) }
    LaunchedEffect(Unit) { runCatching { firstRow.requestFocus() } }
    PanelList {
        item {
            Column {
        TextInput(value = name, placeholder = stringResource(R.string.profile_name_placeholder), modifier = Modifier.focusRequester(firstRow)) {
            name = it
            viewModel.update { setProfileName(it) }
        }
        Note(R.string.note_profile_name)
    }
        }
    }
}

@Composable
internal fun DefaultHomeRow(viewModel: LauncherViewModel, modifier: Modifier) {
    var isDefault by remember { mutableStateOf(viewModel.isDefaultHome()) }
    var requestFailed by remember { mutableStateOf(false) }
    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = viewModel.isDefaultHome()
    }
    // The fallback opens the TV's own settings screen; refresh on return in case Matinee was made home there.
    LifecycleResumeEffect(Unit) {
        isDefault = viewModel.isDefaultHome()
        onPauseOrDispose { }
    }
    ValueRow(
        R.string.setting_default_home,
        if (isDefault) R.string.setting_default_home_sub_set else R.string.setting_default_home_sub,
        stringResource(if (isDefault) R.string.default_home_self else R.string.default_home_other),
        modifier = modifier,
    ) {
        val intent = viewModel.defaultHomeRequestIntent()
        requestFailed = when {
            isDefault -> !viewModel.openSystemSettings(Settings.ACTION_HOME_SETTINGS)
            intent != null -> runCatching { roleRequest.launch(intent) }.isFailure
            else -> !viewModel.openSystemSettings(Settings.ACTION_HOME_SETTINGS)
        }
    }
    if (requestFailed) Note(R.string.note_home_settings_missing)
}

/** In-app disclosure and entry point for notification access, which Play installs can't get any other way. */
@Composable
internal fun NotificationAccessRow(viewModel: LauncherViewModel) {
    val granted by viewModel.notificationAccess.collectAsStateWithLifecycle()
    var setup by remember { mutableStateOf(false) }
    ValueRow(
        R.string.setting_notification_access,
        R.string.setting_notification_access_sub,
        stringResource(if (granted) R.string.switch_on else R.string.switch_off),
    ) {
        // Some TVs (TCL among them) have no notification access screen at all; Automatic ADB can grant it instead.
        if (!viewModel.requestNotificationAccess()) setup = true
    }
    if (setup) AdbSetupDialog(viewModel) { setup = false }
}

/** Lets Continue watching show what apps such as HBO Max publish to the TV's Watch Next list. */
@Composable
internal fun WatchNextAccessRow(viewModel: LauncherViewModel) {
    var granted by remember { mutableStateOf(viewModel.hasWatchNextAccess()) }
    val activity = LocalContext.current as? Activity
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        viewModel.onWatchNextAccessChanged()
        granted = ok
        // After "Don't ask again" Android shows no dialog; only the app's permission screen can change it.
        if (!ok && activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, WatchNext.PERMISSION)) {
            viewModel.openOwnAppDetails()
        }
    }
    LifecycleResumeEffect(Unit) {
        viewModel.onWatchNextAccessChanged()
        granted = viewModel.hasWatchNextAccess()
        onPauseOrDispose { }
    }
    ValueRow(
        R.string.setting_watch_next_access,
        R.string.setting_watch_next_access_sub,
        stringResource(if (granted) R.string.switch_on else R.string.switch_off),
    ) {
        if (granted) viewModel.openOwnAppDetails() else request.launch(WatchNext.PERMISSION)
    }
}

/**
 * The user's own rows on the grid home screen. Apps go into a row from their long-press menu; here a row is renamed,
 * moved up or down among the rows, or removed, which sends its apps back to the main grid.
 */
@Composable
internal fun RowsPage(viewModel: LauncherViewModel, firstRow: FocusRequester) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { firstRow.requestFocus() } }
    PanelList {
        itemsIndexed(s.rows, key = { _, row -> row.id }) { index, row ->
            ValueRow(
                row.name.ifBlank { stringResource(R.string.row_default_name) },
                pluralStringResource(R.plurals.row_app_count, row.apps.size, row.apps.size),
                null,
                if (index == 0) Modifier.focusRequester(firstRow) else Modifier,
            ) { editing = row.id }
        }
        if (s.rows.isEmpty()) {
            // Nothing to focus otherwise; the note still has to be reachable for the page to make sense.
            item { ValueRow(stringResource(R.string.rows_none), null, null, Modifier.focusRequester(firstRow)) { } }
        }
        item { Note(R.string.note_rows) }
    }
    val row = s.rows.firstOrNull { it.id == editing }
    if (row != null) {
        val index = s.rows.indexOf(row)
        SettingsDialog(row.name.ifBlank { stringResource(R.string.row_default_name) }, onDismiss = { editing = null }) {
            val first = remember { FocusRequester() }
            LaunchedEffect(row.id) { runCatching { first.requestFocus() } }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogButton(stringResource(R.string.row_rename), Modifier.focusRequester(first)) {
                    renaming = row.id
                    editing = null
                }
                if (index > 0) DialogButton(stringResource(R.string.row_move_up), Modifier) { viewModel.moveRow(row.id, -1) }
                if (index < s.rows.lastIndex) DialogButton(stringResource(R.string.row_move_down), Modifier) { viewModel.moveRow(row.id, 1) }
                DialogButton(stringResource(R.string.row_delete), Modifier) {
                    viewModel.deleteRow(row.id)
                    editing = null
                }
            }
        }
    }
    s.rows.firstOrNull { it.id == renaming }?.let { target ->
        TextPrompt(
            title = stringResource(R.string.row_rename),
            initial = target.name,
            onConfirm = {
                viewModel.renameRow(target.id, it)
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }
}


/**
 * Pick the teams to follow. With none picked every match from the covered leagues shows; with some picked only
 * their matches do. The teams come from the same public scoreboard service, grouped by league.
 */
@Composable
internal fun TeamsPage(viewModel: LauncherViewModel, firstRow: FocusRequester) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val state by viewModel.teams.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadTeams() }
    val ready = state as? TeamsUiState.Ready
    LaunchedEffect(ready != null) {
        if (ready != null) runCatching { firstRow.requestFocus() }
    }
    PanelList {
        item { Note(R.string.teams_note) }
        if (s.favoriteTeams.isNotEmpty()) {
            item {
                ValueRow(
                    label = stringResource(R.string.teams_clear),
                    subtitle = null,
                    value = s.favoriteTeams.size.toString(),
                    modifier = Modifier.focusRequester(firstRow),
                ) { viewModel.clearFavoriteTeams() }
            }
        }
        when (val current = state) {
            TeamsUiState.Loading -> item {
                InfoRow(R.string.setting_teams, R.string.teams_loading_sub, "?", Modifier)
            }
            TeamsUiState.Unavailable -> item {
                InfoRow(R.string.setting_teams, R.string.teams_load_failed, stringResource(R.string.switch_off), Modifier)
            }
            is TeamsUiState.Ready -> {
                val firstLeague = current.leagues.firstOrNull { it.teams.isNotEmpty() }
                current.leagues.forEach { league ->
                    item(key = "teams-league-${league.league}") {
                        BasicText(
                            league.league,
                            style = interStyle(12.sp, 600, Color.White.copy(alpha = 0.62f)),
                            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(league.teams, key = { team -> "team-${league.league}-${team.id}" }) { team ->
                        val first = league === firstLeague && team === firstLeague.teams.firstOrNull() && s.favoriteTeams.isEmpty()
                        ToggleRow(
                            label = team.name,
                            subtitle = null,
                            checked = team.id in s.favoriteTeams,
                            modifier = if (first) Modifier.focusRequester(firstRow) else Modifier,
                        ) { viewModel.toggleFavoriteTeam(team.id) }
                    }
                }
            }
        }
    }
}
