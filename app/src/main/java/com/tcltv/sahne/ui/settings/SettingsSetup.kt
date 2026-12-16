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

/** Leads to the setup page and says how many of the things Matinee needs are still missing. */
@Composable
internal fun SetupRow(viewModel: LauncherViewModel, modifier: Modifier, onOpen: () -> Unit) {
    var missing by remember { mutableIntStateOf(viewModel.missingSetupCount()) }
    val access by viewModel.notificationAccess.collectAsStateWithLifecycle()
    LifecycleResumeEffect(access) {
        missing = viewModel.missingSetupCount()
        onPauseOrDispose { }
    }
    ValueRow(
        stringResource(R.string.setting_setup),
        stringResource(R.string.setting_setup_sub),
        if (missing == 0) stringResource(R.string.setup_complete) else pluralStringResource(R.plurals.setup_missing, missing, missing),
        modifier,
        onOpen,
    )
}

/**
 * Everything Matinee needs from the TV in one place, each row showing whether it is on. When the TV lacks one of its
 * settings screens, Automatic ADB lets Matinee turn these on itself.
 */
@Composable
internal fun SetupPage(viewModel: LauncherViewModel, firstRow: FocusRequester) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    var canGuard by remember { mutableStateOf(viewModel.canGuardScreensaver()) }
    LifecycleResumeEffect(Unit) {
        canGuard = viewModel.canGuardScreensaver()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) { runCatching { firstRow.requestFocus() } }
    PanelList {
        item {
            Column {
        DefaultHomeRow(viewModel, Modifier.focusRequester(firstRow))
        HomeKeyRow(viewModel)
        NotificationAccessRow(viewModel)
        WatchNextAccessRow(viewModel)
        AutoAdbRow(viewModel)
        ScreensaverRow(viewModel)
        ToggleRow(R.string.setting_screensaver_weather, R.string.setting_screensaver_weather_sub, s.screensaverWeather) {
            viewModel.update { setScreensaverWeather(it) }
        }
        ToggleRow(
            R.string.setting_screensaver_guard,
            if (canGuard) R.string.setting_screensaver_guard_sub else R.string.setting_screensaver_guard_sub_needs_adb,
            s.screensaverMusicGuard,
        ) { viewModel.update { setScreensaverMusicGuard(it) } }
        Note(R.string.note_setup)
    }
        }
    }
}

@Composable
private fun ScreensaverRow(viewModel: LauncherViewModel) {
    var isMatinee by remember { mutableStateOf(viewModel.isMatineeScreensaver()) }
    LifecycleResumeEffect(Unit) {
        isMatinee = viewModel.isMatineeScreensaver()
        onPauseOrDispose { }
    }
    ValueRow(
        R.string.setting_screensaver,
        if (isMatinee == true) R.string.setting_screensaver_sub_matinee else R.string.setting_screensaver_sub,
        stringResource(
            when (isMatinee) {
                true -> R.string.screensaver_matinee
                false -> R.string.screensaver_other
                null -> R.string.screensaver_choose
            },
        ),
    ) {
        // Selecting it again goes back: Google TV's own settings can't, once another screensaver is set.
        if (isMatinee == true) viewModel.restoreTvScreensaver() else viewModel.chooseMatineeScreensaver()
        isMatinee = viewModel.isMatineeScreensaver()
    }
}

@Composable
internal fun HomeKeyRow(viewModel: LauncherViewModel, modifier: Modifier = Modifier) {
    var enabled by remember { mutableStateOf(viewModel.isHomeKeyServiceEnabled()) }
    var running by remember { mutableStateOf(viewModel.isHomeKeyServiceRunning()) }
    var showDisclosure by remember { mutableStateOf(false) }
    var showRestricted by remember { mutableStateOf(false) }
    var showStopped by remember { mutableStateOf(false) }
    var showSwitchOff by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(refresh) {
        enabled = viewModel.isHomeKeyServiceEnabled()
        running = viewModel.isHomeKeyServiceRunning()
        onPauseOrDispose { }
    }
    // With Automatic ADB set up Matinee switches the service itself; otherwise only the TV's settings can.
    val selfSwitching = viewModel.canSwitchHomeKey()
    fun switchOn() {
        if (selfSwitching) {
            scope.launch {
                viewModel.switchHomeKeyOn()
                // Android binds the service a moment after the setting changes.
                delay(SERVICE_BIND_MS)
                refresh++
            }
        } else {
            viewModel.openSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }
    }
    val stopped = enabled && !running
    ValueRow(
        R.string.setting_home_key,
        R.string.setting_home_key_sub,
        stringResource(
            when {
                stopped -> R.string.home_key_stopped
                enabled -> R.string.switch_on
                else -> R.string.switch_off
            },
        ),
        modifier = modifier,
    ) {
        // Turning it on needs explicit consent first (Play's accessibility policy); turning it off doesn't.
        when {
            stopped && selfSwitching -> switchOn()
            stopped -> showStopped = true
            enabled && selfSwitching -> showSwitchOff = true
            enabled -> viewModel.openSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            viewModel.isAccessibilityRestricted() && !selfSwitching -> showRestricted = true
            else -> showDisclosure = true
        }
    }
    if (showStopped) {
        HomeKeyStoppedDialog(
            onOpen = {
                showStopped = false
                viewModel.openSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            },
            onDismiss = { showStopped = false },
        )
    }
    if (showSwitchOff) {
        ConsentDialog(
            title = R.string.home_key_switch_off_title,
            body = R.string.home_key_switch_off_body,
            accept = R.string.home_key_switch_off,
            onAccept = {
                showSwitchOff = false
                viewModel.switchHomeKeyOff()
                refresh++
            },
            onDismiss = { showSwitchOff = false },
        )
    }
    if (showRestricted) {
        // Shown before the consent so the user knows why the switch may not stay on; they can still try.
        ConsentDialog(
            title = R.string.home_key_restricted_title,
            body = R.string.home_key_restricted_body,
            accept = R.string.home_key_restricted_try,
            onAccept = {
                showRestricted = false
                showDisclosure = true
            },
            onDismiss = { showRestricted = false },
        )
    }
    if (showDisclosure) {
        ConsentDialog(
            title = R.string.home_key_disclosure_title,
            body = R.string.home_key_disclosure_body,
            accept = R.string.home_key_disclosure_accept,
            onAccept = {
                showDisclosure = false
                switchOn()
            },
            onDismiss = { showDisclosure = false },
            // What happens after agreeing depends on who switches the service on.
            closing = if (selfSwitching) R.string.home_key_disclosure_direct else R.string.home_key_disclosure_steps,
        )
    }
}

/**
 * Offers the Home button service once, on the home screen the first time Matinee opens, with the same disclosure and
 * consent as in Settings. Play's accessibility policy wants the disclosure in normal use, not only behind a menu.
 */
@Composable
internal fun HomeKeyIntro(viewModel: LauncherViewModel) {
    var show by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { show = viewModel.shouldOfferHomeKey() }
    if (!show) return
    val selfSwitching = viewModel.canSwitchHomeKey()
    ConsentDialog(
        title = R.string.home_key_disclosure_title,
        body = R.string.home_key_disclosure_body,
        accept = R.string.home_key_disclosure_accept,
        onAccept = {
            show = false
            viewModel.markHomeKeyIntroSeen()
            if (selfSwitching) {
                scope.launch { viewModel.switchHomeKeyOn() }
            } else {
                viewModel.openSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        },
        onDismiss = {
            show = false
            viewModel.markHomeKeyIntroSeen()
        },
        closing = if (selfSwitching) R.string.home_key_intro_direct else R.string.home_key_intro_steps,
    )
}

/**
 * Tells the user, when they come back to Matinee, that the Home button they turned on no longer works, so they don't
 * find out only when the remote's Home button opens the stock launcher.
 */
@Composable
internal fun HomeKeyStoppedPrompt(viewModel: LauncherViewModel, resumeTick: Int) {
    var problem by remember { mutableStateOf<HomeKeyProblem?>(null) }
    LaunchedEffect(resumeTick) {
        // Android binds accessibility services again at every start, and may still be doing so right after boot.
        val settled = SystemClock.elapsedRealtime() > BOOT_SETTLE_MS
        problem = viewModel.homeKeyProblem()
            ?.takeIf { settled }
            ?.takeUnless { it == HomeKeyProblem.STOPPED && viewModel.homeKeyStoppedPromptDismissed }
        // With Automatic ADB set up there is nothing to ask: Matinee turns the service back on itself.
        if (viewModel.canSwitchHomeKey()) problem = null
    }
    when (problem) {
        HomeKeyProblem.STOPPED -> {
            val close = {
                problem = null
                viewModel.homeKeyStoppedPromptDismissed = true
            }
            HomeKeyStoppedDialog(
                onOpen = {
                    close()
                    viewModel.openSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                },
                onDismiss = close,
            )
        }
        HomeKeyProblem.SWITCHED_OFF -> ConsentDialog(
            title = R.string.home_key_off_title,
            body = R.string.home_key_off_body,
            accept = R.string.home_key_stopped_open,
            onAccept = {
                problem = null
                viewModel.openSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            },
            onDismiss = {
                problem = null
                viewModel.forgetHomeKey()
            },
        )
        null -> Unit
    }
}

private const val BOOT_SETTLE_MS = HomeKeyGuard.BOOT_SETTLE_MS
private const val SERVICE_BIND_MS = 1_500L

@Composable
private fun HomeKeyStoppedDialog(onOpen: () -> Unit, onDismiss: () -> Unit) {
    ConsentDialog(
        title = R.string.home_key_stopped_title,
        body = R.string.home_key_stopped_body,
        accept = R.string.home_key_stopped_open,
        onAccept = onOpen,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun ConsentDialog(
    @StringRes title: Int,
    @StringRes body: Int,
    @StringRes accept: Int,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    @StringRes closing: Int? = null,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val cancelFocus = remember { FocusRequester() }
        // Focus starts on Cancel so a stray OK press never grants the permission.
        LaunchedEffect(Unit) { runCatching { cancelFocus.requestFocus() } }
        Column(
            Modifier
                .width(440.dp)
                .glass(RoundedCornerShape(28.dp), GlassStyle.Dense)
                .ignoreHeldOk()
                .padding(22.dp),
        ) {
            BasicText(stringResource(title), style = interStyle(17.sp, 700))
            Spacer(Modifier.height(10.dp))
            val text = stringResource(body) + (closing?.let { "\n\n" + stringResource(it) } ?: "")
            BasicText(text, style = interStyle(12.5.sp, 500, Palette.TextSecondary).copy(lineHeight = 18.sp))
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogButton(stringResource(R.string.cancel), Modifier.focusRequester(cancelFocus), onDismiss)
                DialogButton(stringResource(accept), Modifier, onAccept)
            }
        }
    }
}

@Composable
internal fun DialogButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.08f))
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        BasicText(label, style = interStyle(13.sp, 600, if (focused) Palette.Background else Palette.TextPrimary))
    }
}

/** Asks for location only when the user turns this on: Android gives the Wi-Fi name to nothing else. */
@Composable
internal fun WifiNameRow(viewModel: LauncherViewModel) {
    var granted by remember { mutableStateOf(viewModel.hasLocationPermission()) }
    val activity = LocalContext.current as? Activity
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        viewModel.onLocationPermissionChanged()
        granted = viewModel.hasLocationPermission()
        // Android won't show the dialog again after "Don't ask again", and approximate location can't read the
        // network name; in both cases only the app's permission screen can change it.
        val coarseOnly = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true && !granted
        val blocked = activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
        if (!granted && (coarseOnly || blocked)) viewModel.openOwnAppDetails()
    }
    LifecycleResumeEffect(Unit) {
        viewModel.onLocationPermissionChanged()
        granted = viewModel.hasLocationPermission()
        onPauseOrDispose { }
    }
    ValueRow(
        R.string.setting_wifi_name,
        R.string.setting_wifi_name_sub,
        stringResource(if (granted) R.string.switch_on else R.string.switch_off),
    ) {
        if (granted) {
            viewModel.openOwnAppDetails()
        } else {
            request.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
}
