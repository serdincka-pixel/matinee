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

private enum class Section(@StringRes val title: Int, @StringRes val subtitle: Int, @DrawableRes val icon: Int) {
    NETWORK(R.string.settings_network, R.string.settings_network_sub, R.drawable.ic_wifi),
    DISPLAY_SOUND(R.string.settings_display_sound, R.string.settings_display_sound_sub, R.drawable.ic_device_desktop),
    APPS(R.string.settings_apps, R.string.settings_apps_sub, R.drawable.ic_layout_grid),
    INPUTS(R.string.settings_inputs, R.string.settings_inputs_sub, R.drawable.ic_hdmi),
    HOME(R.string.settings_home, R.string.settings_home_sub, R.drawable.ic_home),
    PARENTAL(R.string.settings_parental, R.string.settings_parental_sub, R.drawable.ic_lock),
    DEVICE(R.string.settings_device, R.string.settings_device_sub, R.drawable.ic_cpu),
    BLUETOOTH(R.string.settings_bluetooth, R.string.settings_bluetooth_sub, R.drawable.ic_bluetooth),
    ABOUT(R.string.settings_about, R.string.settings_about_sub, R.drawable.ic_info_circle),
    TV_SETTINGS(R.string.settings_tv, R.string.settings_tv_sub, R.drawable.ic_device_tv),
}

internal sealed interface SubPage {
    data object CitySearch : SubPage
    data object ProfileName : SubPage
    data class InputEditor(val inputId: String) : SubPage
    data class KeyEditor(val keyCode: Int) : SubPage
    data object CleanExclusions : SubPage
    data object BackgroundApps : SubPage
    data object Language : SubPage
    data object Licenses : SubPage
    data object LockedApps : SubPage
    data object Wallpaper : SubPage
    data object Setup : SubPage
    data object Rows : SubPage
    data object Backup : SubPage
    data object Teams : SubPage
}

internal val Divider = Color.White.copy(alpha = 0.06f)

/** Gives each sub-page's entry row a focus requester, so closing the page puts focus back on the row that opened it. */
private class PageFocus {
    private val requesters = mutableMapOf<SubPage, FocusRequester>()

    fun of(page: SubPage): FocusRequester = requesters.getOrPut(page) { FocusRequester() }
}

private val LocalPageFocus = compositionLocalOf { PageFocus() }

@Composable
internal fun Modifier.opensPage(page: SubPage): Modifier = focusRequester(LocalPageFocus.current.of(page))

@Composable
fun SettingsScreen(viewModel: LauncherViewModel, onClose: () -> Unit, onEditApps: () -> Unit) {
    var section by rememberSaveable { mutableStateOf(Section.HOME) }
    var subPage by remember { mutableStateOf<SubPage?>(null) }
    val navRequesters = remember { Section.entries.associateWith { FocusRequester() } }
    val panelRequester = remember { FocusRequester() }
    val pageFocus = remember { PageFocus() }
    var returningFrom by remember { mutableStateOf<SubPage?>(null) }
    fun closePage() {
        returningFrom = subPage
        subPage = null
    }
    // Once the section's rows are back, focus returns to the one that opened the page instead of being lost.
    LaunchedEffect(subPage, returningFrom) {
        val page = returningFrom
        if (subPage == null && page != null) {
            returningFrom = null
            runCatching { pageFocus.of(page).requestFocus() }.onFailure { runCatching { panelRequester.requestFocus() } }
        }
    }

    BackHandler {
        if (subPage != null) closePage() else onClose()
    }
    LaunchedEffect(Unit) { runCatching { navRequesters.getValue(section).requestFocus() } }

    CompositionLocalProvider(LocalPageFocus provides pageFocus) {
    Box(Modifier.fillMaxSize()) {
        CinematicBackground(NeutralAccent)
        TopBar(viewModel, onOpenSettings = {}, modifier = Modifier.padding(start = 48.dp, end = 48.dp, top = 30.dp))

        Header(section, Modifier.padding(start = 48.dp, top = 88.dp))

        Column(Modifier.padding(start = 48.dp, top = 140.dp).width(291.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Section.entries.forEach { item ->
                NavItem(
                    section = item,
                    selected = item == section,
                    focusRequester = navRequesters.getValue(item),
                    onFocused = {
                        section = item
                        subPage = null
                    },
                    onClick = {
                        // The TV's own settings open straight from the menu; every other section moves into its panel.
                        if (item == Section.TV_SETTINGS) {
                            viewModel.openSystemSettings(Settings.ACTION_SETTINGS)
                        } else {
                            runCatching { panelRequester.requestFocus() }
                        }
                    },
                )
            }
        }

        Column(
            Modifier
                .padding(start = 348.dp, end = 48.dp, top = 137.dp, bottom = 59.dp)
                .fillMaxSize()
                // Left out of the panel goes back to the section it belongs to, not to whichever menu row happens to
                // sit level with the focused row.
                .focusProperties { exit = { direction -> if (direction == FocusDirection.Left) navRequesters.getValue(section) else FocusRequester.Default } }
                .focusGroup()
                .glass(RoundedCornerShape(30.dp), GlassStyle.Panel)
                .padding(start = 22.dp, end = 22.dp, top = 20.dp),
        ) {
            val page = subPage
            PanelHeader(
                title = when (page) {
                    null -> stringResource(section.title)
                    SubPage.CitySearch -> stringResource(R.string.setting_city)
                    SubPage.ProfileName -> stringResource(R.string.setting_profile_name)
                    SubPage.CleanExclusions -> stringResource(R.string.setting_exclusions)
                    SubPage.BackgroundApps -> stringResource(R.string.setting_background_apps)
                    SubPage.Language -> stringResource(R.string.setting_language)
                    SubPage.Licenses -> stringResource(R.string.setting_licenses)
                    SubPage.LockedApps -> stringResource(R.string.setting_locked_apps)
                    SubPage.Wallpaper -> stringResource(R.string.setting_wallpaper)
                    SubPage.Setup -> stringResource(R.string.setting_setup)
                    SubPage.Rows -> stringResource(R.string.setting_rows)
                    SubPage.Backup -> stringResource(R.string.setting_backup)
                    SubPage.Teams -> stringResource(R.string.setting_teams)
                    is SubPage.InputEditor -> stringResource(R.string.edit_input)
                    is SubPage.KeyEditor -> keyName(page.keyCode)
                },
                subtitle = stringResource(section.subtitle),
            )
            Spacer(Modifier.height(10.dp))
            when (page) {
                null -> SectionContent(section, viewModel, panelRequester, onEditApps) { subPage = it }
                SubPage.CitySearch -> CitySearchPage(viewModel, panelRequester) { closePage() }
                is SubPage.InputEditor -> InputEditorPage(viewModel, page.inputId, panelRequester)
                is SubPage.KeyEditor -> KeyEditorPage(viewModel, page.keyCode, panelRequester) { closePage() }
                SubPage.ProfileName -> ProfileNamePage(viewModel, panelRequester)
                SubPage.CleanExclusions -> CleanExclusionsPage(viewModel, panelRequester)
                SubPage.BackgroundApps -> BackgroundAppsPage(viewModel, panelRequester)
                SubPage.Language -> LanguagePage(panelRequester)
                SubPage.Licenses -> LicensesPage(panelRequester)
                SubPage.LockedApps -> LockedAppsPage(viewModel, panelRequester)
                SubPage.Wallpaper -> WallpaperPage(viewModel, panelRequester)
                SubPage.Setup -> SetupPage(viewModel, panelRequester)
                SubPage.Rows -> RowsPage(viewModel, panelRequester)
                SubPage.Backup -> BackupPage(viewModel, panelRequester)
                SubPage.Teams -> TeamsPage(viewModel, panelRequester)
            }
        }

        Row(Modifier.padding(start = 48.dp, top = 494.dp), verticalAlignment = Alignment.CenterVertically) {
            Hint("◀", stringResource(R.string.hint_back))
            Spacer(Modifier.width(16.dp))
            Hint("▲▼", stringResource(R.string.hint_navigate))
            Spacer(Modifier.width(16.dp))
            Hint(stringResource(R.string.key_ok), stringResource(R.string.hint_select))
        }
    }
    }
}

@Composable
private fun Hint(key: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        KeyCap(key)
        Spacer(Modifier.width(7.dp))
        BasicText(label, style = interStyle(11.sp, 500, Palette.TextMuted))
    }
}

@Composable
private fun Header(section: Section, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF8A8D96), Color(0xFF4B4E57)))),
            contentAlignment = Alignment.Center,
        ) {
            TintedIcon(R.drawable.ic_settings, 18.dp, Color.White)
        }
        Spacer(Modifier.width(11.dp))
        BasicText(stringResource(R.string.settings_title), style = interStyle(31.sp, 800, letterSpacing = (-1.2).sp))
        Spacer(Modifier.width(12.dp))
        BasicText("/ " + stringResource(section.title), style = interStyle(13.sp, 500, Color.White.copy(alpha = 0.55f)))
    }
}

@Composable
private fun NavItem(
    section: Section,
    selected: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val highlighted = focused
    val label = if (highlighted) Palette.Background else Color.White.copy(alpha = if (selected) 1f else 0.88f)
    Row(
        Modifier
            .fillMaxWidth()
            .height(33.dp)
            .then(
                when {
                    highlighted -> Modifier.glass(CircleShape, GlassStyle.Bright)
                    selected -> Modifier.glass(CircleShape, GlassStyle.Selected)
                    else -> Modifier
                },
            )
            .focusRequester(focusRequester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            // Right always enters the panel at its first row, as in the TV's own settings.
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(start = 11.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .background(if (highlighted) Palette.Background else Color.White.copy(alpha = 0.06f), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            TintedIcon(section.icon, 12.dp, Color.White.copy(alpha = if (highlighted) 1f else 0.85f))
        }
        Spacer(Modifier.width(11.dp))
        BasicText(
            stringResource(section.title),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = interStyle(14.sp, if (highlighted) 600 else 500, label),
            modifier = Modifier.weight(1f),
        )
        if (highlighted) TintedIcon(R.drawable.ic_chevron_right, 12.dp, Palette.Background.copy(alpha = 0.6f))
    }
}

@Composable
private fun PanelHeader(title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText(title, style = interStyle(19.sp, 800, letterSpacing = (-0.5).sp), modifier = Modifier.weight(1f))
        BasicText(subtitle, style = interStyle(11.sp, 500, Color.White.copy(alpha = 0.55f)))
    }
}

@Composable
private fun SectionContent(
    section: Section,
    viewModel: LauncherViewModel,
    firstRow: FocusRequester,
    onEditApps: () -> Unit,
    open: (SubPage) -> Unit,
) {
    when (section) {
        Section.NETWORK -> SystemPanel(
            viewModel,
            firstRow,
            listOf(SystemLink(R.string.system_network, R.string.system_network_sub, Settings.ACTION_WIFI_SETTINGS)),
        )
        Section.DISPLAY_SOUND -> SystemPanel(
            viewModel,
            firstRow,
            listOf(
                SystemLink(R.string.system_display, R.string.system_display_sub, Settings.ACTION_DISPLAY_SETTINGS),
                SystemLink(R.string.system_sound, R.string.system_sound_sub, Settings.ACTION_SOUND_SETTINGS),
                // Every Android TV has this screen, though some vendors tuck it away; the fallback is the main settings.
                SystemLink(R.string.system_accessibility, R.string.system_accessibility_sub, Settings.ACTION_ACCESSIBILITY_SETTINGS),
            ),
        )
        Section.APPS -> SystemPanel(
            viewModel,
            firstRow,
            listOf(SystemLink(R.string.system_apps, R.string.system_apps_sub, Settings.ACTION_APPLICATION_SETTINGS)),
            extra = {
                val s by viewModel.settings.collectAsStateWithLifecycle()
                val allApps by viewModel.appsForSettings.collectAsStateWithLifecycle()
                var adding by remember { mutableStateOf(false) }
                val hidden = allApps.filter { AppCatalog.isHidden(it, s) }
                ValueRow(
                    R.string.setting_add_app,
                    R.string.setting_add_app_sub,
                    if (hidden.isEmpty()) stringResource(R.string.none) else stringResource(R.string.app_count, hidden.size),
                ) { adding = true }
                if (adding) {
                    AddAppDialog(
                        hiddenApps = hidden,
                        onAdd = { app ->
                            viewModel.toggleHidden(app.packageName)
                            adding = false
                        },
                        onDismiss = { adding = false },
                    )
                }
                ToggleRow(R.string.setting_show_add_tile, R.string.setting_show_add_tile_sub, s.showAddTile) {
                    viewModel.update { setShowAddTile(it) }
                }
                ValueRow(R.string.setting_app_order, R.string.setting_app_order_sub, null, onClick = onEditApps)
                ToggleRow(R.string.setting_show_system_apps, R.string.setting_show_system_apps_sub, s.showSystemApps) {
                    viewModel.update { setShowSystemApps(it) }
                }
            },
        )
        Section.BLUETOOTH -> SystemPanel(
            viewModel,
            firstRow,
            listOf(SystemLink(R.string.system_bluetooth, R.string.system_bluetooth_sub, Settings.ACTION_BLUETOOTH_SETTINGS)),
            extra = {
                RemoteRows(
                    viewModel,
                    keyRowModifier = { keyCode -> Modifier.opensPage(SubPage.KeyEditor(keyCode)) },
                    onEditKey = { keyCode -> open(SubPage.KeyEditor(keyCode)) },
                )
            },
        )
        Section.HOME -> HomePanel(viewModel, firstRow, onEditApps, open)
        Section.PARENTAL -> ParentalPanel(viewModel, firstRow, open)
        Section.INPUTS -> InputsPanel(viewModel, firstRow, open)
        Section.DEVICE -> DevicePanel(viewModel, firstRow, open)
        Section.ABOUT -> AboutPanel(viewModel, firstRow, open)
        Section.TV_SETTINGS -> SystemPanel(
            viewModel,
            firstRow,
            listOf(SystemLink(R.string.system_tv_settings, R.string.system_tv_settings_sub, Settings.ACTION_SETTINGS)),
        )
    }
}
