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

/**
 * The scrolling body of a settings panel. Its content is a lazy list, so pages with one row per app compose only
 * the rows on screen instead of every installed app at once.
 */
@Composable
internal fun PanelList(content: LazyListScope.() -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 20.dp), content = content)
}

/** One block of related rows as a single lazy item; for short groups that don't need row-by-row recycling. */
internal fun LazyListScope.rows(content: @Composable ColumnScope.() -> Unit) {
    item { Column(content = content) }
}

@Composable
internal fun FocusRow(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column {
        Row(
            modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .then(if (focused) Modifier.glass(RoundedCornerShape(16.dp), GlassStyle.Lit) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
        Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(1.dp).background(Divider))
    }
}

@Composable
internal fun RowLabel(label: String, subtitle: String?, modifier: Modifier) {
    Column(modifier) {
        BasicText(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = interStyle(14.sp, 600))
        if (subtitle != null) {
            BasicText(subtitle, maxLines = 2, style = interStyle(10.5.sp, 500, Color.White.copy(alpha = 0.6f)))
        }
    }
}

@Composable
internal fun ToggleRow(
    @StringRes label: Int,
    @StringRes subtitle: Int?,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onToggle: (Boolean) -> Unit,
) = ToggleRow(stringResource(label), subtitle?.let { stringResource(it) }, checked, modifier, onToggle)

@Composable
internal fun ToggleRow(label: String, subtitle: String?, checked: Boolean, modifier: Modifier = Modifier, onToggle: (Boolean) -> Unit) {
    val on = stringResource(R.string.switch_on)
    val off = stringResource(R.string.switch_off)
    FocusRow(
        onClick = { onToggle(!checked) },
        modifier = modifier.semantics {
            role = Role.Switch
            stateDescription = if (checked) on else off
        },
    ) {
        RowLabel(label, subtitle, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .width(40.dp)
                .height(22.dp)
                .background(if (checked) Palette.ToggleOn else Color.White.copy(alpha = 0.2f), RoundedCornerShape(11.dp))
                .padding(2.dp),
        ) {
            Box(Modifier.size(18.dp).align(if (checked) Alignment.CenterEnd else Alignment.CenterStart).background(Color.White, CircleShape))
        }
    }
}

@Composable
internal fun ValueRow(
    @StringRes label: Int,
    @StringRes subtitle: Int?,
    value: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) = ValueRow(stringResource(label), subtitle?.let { stringResource(it) }, value, modifier, onClick)

@Composable
internal fun ValueRow(label: String, subtitle: String?, value: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FocusRow(onClick = onClick, modifier = modifier) {
        RowLabel(label, subtitle, Modifier.weight(1f))
        if (value != null) {
            Spacer(Modifier.width(12.dp))
            ValuePill(value)
        }
        Spacer(Modifier.width(10.dp))
        TintedIcon(R.drawable.ic_chevron_right, 11.dp, Color.White.copy(alpha = 0.6f))
    }
}

/** One option of a single-choice list, marked with a filled ring when selected. */
@Composable
internal fun ChoiceRow(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FocusRow(
        onClick = onClick,
        modifier = modifier.semantics {
            role = Role.RadioButton
            this.selected = selected
        },
    ) {
        RowLabel(label, null, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(20.dp).border(2.dp, if (selected) Palette.ToggleOn else Color.White.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(10.dp).background(Palette.ToggleOn, CircleShape))
        }
    }
}

/** Read-only row: focusable so it can be scrolled to and read, but without a chevron since it leads nowhere. */
@Composable
internal fun InfoRow(@StringRes label: Int, @StringRes subtitle: Int?, value: String, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Column {
        Row(
            modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .then(if (focused) Modifier.glass(RoundedCornerShape(16.dp), GlassStyle.Lit) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .focusable()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RowLabel(stringResource(label), subtitle?.let { stringResource(it) }, Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            ValuePill(value)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(1.dp).background(Divider))
    }
}

@Composable
internal fun ValuePill(text: String, fill: Color = Color.White.copy(alpha = 0.08f), color: Color = Palette.TextPrimary) {
    Box(Modifier.background(fill, RoundedCornerShape(7.dp)).padding(horizontal = 9.dp, vertical = 3.dp)) {
        BasicText(text, maxLines = 1, style = interStyle(12.sp, 600, color))
    }
}

@Composable
internal fun FieldLabel(@StringRes res: Int) {
    BasicText(stringResource(res), style = interStyle(11.sp, 600, Palette.TextMuted), modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
internal fun Note(@StringRes res: Int) {
    BasicText(
        stringResource(res),
        style = interStyle(11.sp, 400, Palette.TextMuted).copy(lineHeight = 16.sp),
        modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp, end = 12.dp),
    )
}
