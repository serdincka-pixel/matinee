package com.tcltv.sahne.ui.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tcltv.sahne.LauncherViewModel
import com.tcltv.sahne.Notice
import com.tcltv.sahne.ScoresUiState
import com.tcltv.sahne.SpeedState
import com.tcltv.sahne.R
import com.tcltv.sahne.WeatherUiState
import com.tcltv.sahne.data.MatchState
import com.tcltv.sahne.data.SportKind
import com.tcltv.sahne.data.SportsMatch
import com.tcltv.sahne.data.forFavoriteTeams
import com.tcltv.sahne.system.NowPlayingState
import java.time.Instant
import java.time.ZoneId
import android.provider.Settings
import com.tcltv.sahne.system.Connection
import com.tcltv.sahne.system.ReceiverState
import com.tcltv.sahne.data.TemperatureUnit
import com.tcltv.sahne.ui.GlassStyle
import com.tcltv.sahne.ui.LocalReduceMotion
import com.tcltv.sahne.ui.Palette
import com.tcltv.sahne.ui.TintedIcon
import com.tcltv.sahne.ui.glass
import com.tcltv.sahne.ui.interStyle
import com.tcltv.sahne.update.SelfUpdate
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun TopBar(
    viewModel: LauncherViewModel,
    onOpenSettings: () -> Unit,
    modifier: Modifier,
    /** Lets the screen below hand focus to the bar directly, landing on its first control. */
    entry: FocusRequester? = null,
    /** On the home screens the user may keep the bar out of sight until they move up to it. */
    canHide: Boolean = false,
    /** Home screens show the media controls; settings keeps the bar to the clock, bell and profile. */
    showNowPlaying: Boolean = false,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val nowPlaying by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val scores by viewModel.scores.collectAsStateWithLifecycle()
    var notificationsOpen by remember { mutableStateOf(false) }
    var profileOpen by remember { mutableStateOf(false) }
    var scoresOpen by remember { mutableStateOf(false) }
    var hasFocus by remember { mutableStateOf(false) }
    val shown = !(canHide && settings.hideTopBar) || hasFocus || notificationsOpen || profileOpen || scoresOpen
    val barAlpha by animateFloatAsState(if (shown) 1f else 0f, if (LocalReduceMotion.current) snap() else tween(220), label = "topBar")
    // Hidden, the bar stays focusable: moving up to it brings it back, so Settings is always within reach.
    val matches = (scores as? ScoresUiState.Ready)?.matches.orEmpty().forFavoriteTeams(settings.favoriteTeams)
    Box(modifier.fillMaxWidth().zIndex(1f).graphicsLayer { alpha = barAlpha }.onFocusChanged { hasFocus = it.hasFocus }) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (entry != null) Modifier.focusRequester(entry).focusGroup() else Modifier),
        ) {
            Row(
                Modifier.fillMaxWidth().height(32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (settings.showClock || settings.showWeather) {
                    ClockWeatherPill(viewModel, onOpenSettings)
                }
                if (showNowPlaying && settings.showNowPlaying && nowPlaying != null) {
                    Spacer(Modifier.width(8.dp))
                    NowPlayingPill(nowPlaying!!, viewModel)
                }
                Spacer(Modifier.weight(1f))
                if (settings.showNotifications) {
                    // Each popup lives in its button's box so it opens right under that circle.
                    Box {
                        BellButton(viewModel, open = notificationsOpen) {
                            notificationsOpen = true
                            viewModel.markNoticesSeen()
                        }
                        if (notificationsOpen) {
                            MenuPopup(onDismiss = { notificationsOpen = false }) {
                                NotificationPanel(viewModel, onClose = { notificationsOpen = false })
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                }
                WifiButton(viewModel)
                Spacer(Modifier.width(8.dp))
                Box {
                    ProfileButton(viewModel, open = profileOpen) { profileOpen = true }
                    if (profileOpen) {
                        MenuPopup(onDismiss = { profileOpen = false }) {
                            ProfileMenu(
                                viewModel = viewModel,
                                onOpenSettings = {
                                    profileOpen = false
                                    onOpenSettings()
                                },
                            )
                        }
                    }
                }
            }
            // Scores live on their own row under the bar so the sport badge and live score have room.
            if (settings.showScores && matches.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        ScoresPill(matches, viewModel, open = scoresOpen) { scoresOpen = true }
                        if (scoresOpen) {
                            MenuPopup(onDismiss = { scoresOpen = false }, alignment = Alignment.TopStart, offsetY = 66.dp) {
                                ScoresPanel(matches, viewModel)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Media controls for whatever is playing: previous, play/pause and next work without leaving the home screen. */
@Composable
private fun NowPlayingPill(state: NowPlayingState, viewModel: LauncherViewModel) {
    Row(
        Modifier.height(32.dp).glass(CircleShape, GlassStyle.Pill).padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val art = state.art
        if (art != null) {
            Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(24.dp).clip(CircleShape))
        } else {
            Box(Modifier.size(24.dp).background(Color.White.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) {
                TintedIcon(R.drawable.ic_device_speaker, 12.dp, Palette.TextPrimary)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.widthIn(max = 128.dp)) {
            BasicText(state.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = interStyle(11.sp, 600))
            BasicText(
                state.subtitle ?: state.appLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = interStyle(9.sp, 500, Palette.TextSecondary),
            )
        }
        Spacer(Modifier.width(4.dp))
        MediaButton(R.drawable.ic_skip_previous, stringResource(R.string.a11y_previous)) { viewModel.nowPlayingSkipPrevious() }
        MediaButton(
            if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_player_play_filled,
            stringResource(if (state.isPlaying) R.string.a11y_pause else R.string.a11y_play),
        ) { viewModel.nowPlayingTogglePlayPause() }
        MediaButton(R.drawable.ic_skip_next, stringResource(R.string.a11y_next)) { viewModel.nowPlayingSkipNext() }
    }
}

@Composable
private fun MediaButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(if (focused) Color.White else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = label }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        TintedIcon(icon, 12.dp, if (focused) Palette.Background else Palette.TextPrimary)
    }
}

/** The most relevant fixture of the day: a live one first, then the next kickoff, then a finished match. */
@Composable
private fun ScoresPill(matches: List<SportsMatch>, viewModel: LauncherViewModel, open: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val live = matches.any { it.state == MatchState.LIVE }
    val shown = matches.firstOrNull { it.state == MatchState.LIVE }
        ?: matches.firstOrNull { it.state == MatchState.UPCOMING }
        ?: matches.first()
    val label = stringResource(R.string.setting_scores)
    val shape = RoundedCornerShape(26.dp)
    val lit = focused || open
    val fill = if (lit) {
        Brush.linearGradient(listOf(Color(0xF51D2433), Color(0xF5111621)))
    } else {
        Brush.linearGradient(listOf(Color(0xEE161B26), Color(0xEE0B0F17)))
    }
    val rim = if (lit) Color.White.copy(alpha = 0.66f) else Color.White.copy(alpha = 0.30f)
    Row(
        Modifier
            .height(52.dp)
            .shadow(if (lit) 12.dp else 8.dp, shape)
            .clip(shape)
            .background(fill)
            .border(1.dp, Brush.linearGradient(listOf(rim, Color.White.copy(alpha = 0.10f))), shape)
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = label }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SportBadge(shown.sport, 34.dp)
        Spacer(Modifier.width(8.dp))
        LeagueBadge(shown.leagueLogo, viewModel, 28.dp)
        Spacer(Modifier.width(9.dp))
        val homeLogo = shown.homeLogo
        val awayLogo = shown.awayLogo
        if (homeLogo != null) {
            TeamCrest(homeLogo, shown.homeAbbr, 24.dp, viewModel, badgeSize = 7.sp)
            Spacer(Modifier.width(8.dp))
        }
        if (live) {
            Box(Modifier.size(6.dp).background(LiveGreen, CircleShape))
            Spacer(Modifier.width(6.dp))
        }
        BasicText(shown.ticker, maxLines = 1, style = interStyle(14.sp, 750))
        if (awayLogo != null) {
            Spacer(Modifier.width(8.dp))
            TeamCrest(awayLogo, shown.awayAbbr, 24.dp, viewModel, badgeSize = 7.sp)
        }
        when (shown.state) {
            MatchState.LIVE -> {
                Spacer(Modifier.width(9.dp))
                PillDivider()
                Spacer(Modifier.width(9.dp))
                val liveText = shown.detail.ifBlank { stringResource(R.string.scores_live) }
                BasicText(liveText, maxLines = 1, style = interStyle(12.sp, 750, LiveGreen))
            }
            MatchState.UPCOMING -> {
                val time = kickoffLabel(shown.kickoffMillis)
                if (time.isNotBlank()) {
                    Spacer(Modifier.width(9.dp))
                    PillDivider()
                    Spacer(Modifier.width(9.dp))
                    BasicText(time, maxLines = 1, style = interStyle(11.5.sp, 650, Color.White.copy(alpha = 0.84f)))
                }
            }
            MatchState.FINISHED -> Unit
        }
        if (shown.broadcasters.isNotEmpty()) {
            Spacer(Modifier.width(9.dp))
            PillDivider()
            Spacer(Modifier.width(9.dp))
            TintedIcon(R.drawable.ic_device_tv, 14.dp, Color.White.copy(alpha = 0.78f))
            Spacer(Modifier.width(5.dp))
            BasicText(
                shown.broadcasters.joinToString(" · "),
                maxLines = 1,
                style = interStyle(11.5.sp, 650, Color.White.copy(alpha = 0.84f)),
            )
        }
    }
}

@Composable
private fun PillDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(20.dp)
            .background(Color.White.copy(alpha = 0.16f)),
    )
}

/** Today's fixtures in a frosted panel: each match is a card with both teams' crests, names and scores. */
@Composable
private fun ScoresPanel(matches: List<SportsMatch>, viewModel: LauncherViewModel) {
    val listState = rememberLazyListState()
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    val locale = Locale.getDefault()
    val dateText = remember(locale) {
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
        DateTimeFormatter.ofPattern(pattern, locale).format(LocalDate.now())
    }
    Column(
        Modifier
            .width(PANEL_WIDTH.dp)
            .glass(RoundedCornerShape(26.dp), GlassStyle.Dense)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(stringResource(R.string.scores_title), style = interStyle(17.sp, 800))
                BasicText(dateText, style = interStyle(10.5.sp, 500, Palette.TextMuted))
            }
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painterResource(sportIcon(SportKind.FOOTBALL)),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        LazyColumn(
            Modifier.heightIn(max = PANEL_MAX_HEIGHT.dp),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(matches.take(MAX_SCORES_SHOWN), key = { _, match -> match.id }) { index, match ->
                ScoreCard(match, viewModel, if (index == 0) Modifier.focusRequester(first) else Modifier)
            }
        }
    }
}

@Composable
private fun ScoreCard(match: SportsMatch, viewModel: LauncherViewModel, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val live = match.state == MatchState.LIVE
    Column(
        modifier
            .fillMaxWidth()
            .shadow(if (focused) 14.dp else 0.dp, shape)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (focused) 0.19f else 0.10f),
                        Color.White.copy(alpha = if (focused) 0.10f else 0.045f),
                    ),
                ),
            )
            .border(1.dp, if (focused) Color.White.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.10f), shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SportBadge(match.sport, 26.dp)
            Spacer(Modifier.width(7.dp))
            LeagueBadge(match.leagueLogo, viewModel, 22.dp)
            Spacer(Modifier.width(8.dp))
            BasicText(
                match.league,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = interStyle(10.sp, 600, Color.White.copy(alpha = 0.64f)),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            MatchStatusPill(match)
        }
        if (match.broadcasters.isNotEmpty()) {
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 2.dp)) {
                TintedIcon(R.drawable.ic_device_tv, 11.dp, Color.White.copy(alpha = 0.66f))
                Spacer(Modifier.width(5.dp))
                BasicText(
                    match.broadcasters.joinToString(" · "),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = interStyle(10.sp, 600, Color.White.copy(alpha = 0.74f)),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        val decided = match.state != MatchState.UPCOMING && match.homeScore != null && match.awayScore != null && match.homeScore != match.awayScore
        TeamScoreLine(
            name = match.home,
            abbr = match.homeAbbr,
            logo = match.homeLogo,
            score = match.homeScore,
            viewModel = viewModel,
            emphasized = !decided || (match.homeScore ?: 0) > (match.awayScore ?: 0),
            dimmed = decided && (match.homeScore ?: 0) < (match.awayScore ?: 0),
        )
        Spacer(Modifier.height(7.dp))
        TeamScoreLine(
            name = match.away,
            abbr = match.awayAbbr,
            logo = match.awayLogo,
            score = match.awayScore,
            viewModel = viewModel,
            emphasized = !decided || (match.awayScore ?: 0) > (match.homeScore ?: 0),
            dimmed = decided && (match.awayScore ?: 0) < (match.homeScore ?: 0),
        )
        if (live) {
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun TeamScoreLine(
    name: String,
    abbr: String,
    logo: String?,
    score: Int?,
    viewModel: LauncherViewModel,
    emphasized: Boolean,
    dimmed: Boolean,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TeamCrest(logo, abbr, 30.dp, viewModel)
        Spacer(Modifier.width(10.dp))
        BasicText(
            name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = interStyle(14.sp, if (emphasized) 700 else 550, if (dimmed) Color.White.copy(alpha = 0.55f) else Palette.TextPrimary),
            modifier = Modifier.weight(1f),
        )
        if (score != null) {
            Spacer(Modifier.width(10.dp))
            BasicText(
                score.toString(),
                style = interStyle(23.sp, 800, if (dimmed) Color.White.copy(alpha = 0.55f) else Palette.TextPrimary),
            )
        }
    }
}

/** A club crest on a clean light disc; shows the team's short code while it loads or if no picture is available. */
@Composable
private fun TeamCrest(url: String?, abbr: String, size: Dp, viewModel: LauncherViewModel, badgeSize: TextUnit = 10.sp) {
    var image by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        image = if (url != null) viewModel.loadTeamLogo(url) else null
    }
    val shape = CircleShape
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.35f), shape),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = image
        if (loaded != null) {
            Image(
                loaded,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(size * 0.13f),
            )
        } else {
            BasicText(abbr.take(3), maxLines = 1, style = interStyle(badgeSize, 800, Color(0xFF12141C)))
        }
    }
}

@Composable
private fun MatchStatusPill(match: SportsMatch) {
    when (match.state) {
        MatchState.LIVE -> {
            val text = listOf(stringResource(R.string.scores_live), match.detail).filter { it.isNotBlank() }.joinToString(" · ")
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(LiveGreen.copy(alpha = 0.16f))
                    .border(1.dp, LiveGreen.copy(alpha = 0.35f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(5.dp).background(LiveGreen, CircleShape))
                Spacer(Modifier.width(5.dp))
                BasicText(text, maxLines = 1, style = interStyle(9.5.sp, 700, LiveGreen))
            }
        }
        MatchState.FINISHED -> Box(
            Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            BasicText(stringResource(R.string.scores_full_time), maxLines = 1, style = interStyle(9.5.sp, 600, Palette.TextSecondary))
        }
        MatchState.UPCOMING -> Box(
            Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            BasicText(kickoffLabel(match.kickoffMillis), maxLines = 1, style = interStyle(9.5.sp, 600, Palette.TextPrimary))
        }
    }
}

@Composable
private fun kickoffLabel(kickoffMillis: Long): String {
    if (kickoffMillis <= 0L) return ""
    val locale = Locale.getDefault()
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("d MMM, HH:mm", locale) }
    return remember(kickoffMillis, formatter) {
        formatter.format(Instant.ofEpochMilli(kickoffMillis).atZone(ZoneId.systemDefault()))
    }
}

@Composable
private fun SportBadge(sport: SportKind, size: Dp) {
    Box(
        Modifier
            .size(size)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .background(sportGradient(sport))
            .border(1.dp, Color.White.copy(alpha = 0.82f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(sportIcon(sport)),
            contentDescription = null,
            modifier = Modifier.size(size * 0.72f),
        )
    }
}

/** The league or cup emblem on a clean light disc; falls back to the trophy vector when no logo is available. */
@Composable
private fun LeagueBadge(url: String?, viewModel: LauncherViewModel, size: Dp) {
    var image by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        image = if (url != null) viewModel.loadTeamLogo(url) else null
    }
    Box(
        Modifier
            .size(size)
            .shadow(2.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = image
        if (loaded != null) {
            Image(
                loaded,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(size * 0.08f),
            )
        } else {
            TintedIcon(R.drawable.ic_league_cup, size * 0.62f, Color(0xFF111827))
        }
    }
}

private fun sportIcon(sport: SportKind): Int = when (sport) {
    SportKind.FOOTBALL -> R.drawable.ic_ball_soccer
    SportKind.BASKETBALL -> R.drawable.ic_ball_basketball
    SportKind.VOLLEYBALL -> R.drawable.ic_ball_volleyball
}

private fun sportColors(sport: SportKind): List<Color> = when (sport) {
    SportKind.FOOTBALL -> listOf(Color(0xFF3B82F6), Color(0xFF1E3A8A))
    SportKind.BASKETBALL -> listOf(Color(0xFFFB923C), Color(0xFFC2410C))
    SportKind.VOLLEYBALL -> listOf(Color(0xFFA855F7), Color(0xFF6D28D9))
}

private fun sportGradient(sport: SportKind): Brush = Brush.linearGradient(sportColors(sport))

private val LiveGreen = Color(0xFF8FE3AD)
private const val MAX_SCORES_SHOWN = 12
private const val PANEL_WIDTH = 448
private const val PANEL_MAX_HEIGHT = 340

@Composable
private fun MenuPopup(
    onDismiss: () -> Unit,
    alignment: Alignment = Alignment.TopEnd,
    offsetY: Dp = 42.dp,
    content: @Composable () -> Unit,
) {
    val offsetYpx = with(LocalDensity.current) { offsetY.roundToPx() }
    Popup(
        alignment = alignment,
        offset = IntOffset(0, offsetYpx),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) { content() }
}

@Composable
private fun ClockWeatherPill(viewModel: LauncherViewModel, onOpenSettings: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val now = rememberNow(settings.showSeconds)
    var focused by remember { mutableStateOf(false) }
    val locale = Locale.getDefault()
    // The locale's own order for weekday, day and month ("Mi. 21. Okt.", "10月21日(水)") instead of a fixed English order.
    val datePattern = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale) }
    val timePattern = when {
        settings.use24Hour && settings.showSeconds -> "HH:mm:ss"
        settings.use24Hour -> "HH:mm"
        settings.showSeconds -> "h:mm:ss a"
        else -> "h:mm a"
    }
    val timeFormatter = remember(timePattern, locale) { DateTimeFormatter.ofPattern(timePattern, locale) }
    val openSettings = stringResource(R.string.a11y_open_launcher_settings)

    Row(
        Modifier
            .height(32.dp)
            .glass(CircleShape, if (focused) GlassStyle.Lit else GlassStyle.Pill)
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = openSettings }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOpenSettings)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (settings.showClock) {
            BasicText(now.format(timeFormatter), style = interStyle(19.sp, 600, letterSpacing = (-0.3).sp))
            Spacer(Modifier.width(9.dp))
            BasicText(now.format(datePattern), style = interStyle(11.5.sp, 500, Palette.TextSecondary))
        }
        if (settings.showClock && settings.showWeather) {
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(1.dp).height(15.dp).background(Color.White.copy(alpha = 0.16f)))
            Spacer(Modifier.width(10.dp))
        }
        if (settings.showWeather) {
            when (val state = weather) {
                is WeatherUiState.Ready -> {
                    val w = state.weather
                    TintedIcon(if (w.isDay) w.condition.dayIcon else w.condition.nightIcon, 14.dp, Palette.TextPrimary)
                    Spacer(Modifier.width(6.dp))
                    val unit = if (w.unit == TemperatureUnit.CELSIUS) "°" else "°F"
                    BasicText("${w.temperature}$unit", style = interStyle(11.5.sp, 600))
                }
                WeatherUiState.Loading -> BasicText("…", style = interStyle(11.5.sp, 600, Palette.TextSecondary))
                WeatherUiState.Unavailable -> BasicText(stringResource(R.string.weather_unavailable), style = interStyle(11.5.sp, 500, Palette.TextSecondary))
            }
            BasicText(" · ${settings.weatherLocation.name.substringBefore(',')}", style = interStyle(11.5.sp, 500, Palette.TextSecondary))
        }
    }
}

/**
 * The current time, kept fresh by the system's own minute tick and by the screen turning on. A plain delay isn't
 * enough: its clock stops while the TV sleeps in standby, so after waking the time it showed was the time it slept.
 */
@Composable
internal fun rememberNow(withSeconds: Boolean): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    val context = LocalContext.current
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                now = LocalDateTime.now()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LifecycleResumeEffect(Unit) {
        now = LocalDateTime.now()
        onPauseOrDispose { }
    }
    if (withSeconds) {
        LaunchedEffect(Unit) {
            while (true) {
                now = LocalDateTime.now()
                delay(1_000 - System.currentTimeMillis() % 1_000)
            }
        }
    }
    return now
}

private val ProfileColors = listOf(
    Color(0xFFE8A21A),
    Color(0xFFE5674A),
    Color(0xFF1D9E75),
    Color(0xFF2F6FE0),
    Color(0xFF7F5AD8),
    Color(0xFFD4537E),
)

internal val profileColorCount: Int get() = ProfileColors.size

private fun initialsOf(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase(Locale.getDefault())

@Composable
internal fun ProfileAvatar(viewModel: LauncherViewModel, size: Dp) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val photo by viewModel.avatar.collectAsStateWithLifecycle()
    val fill = ProfileColors[settings.profileColor.mod(ProfileColors.size)]
    val content = if (fill.luminance() > 0.45f) Color(0xFF2A1A02) else Color.White
    val image = photo
    Box(Modifier.size(size).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
        val initials = initialsOf(settings.profileName)
        when {
            image != null -> Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
            initials.isNotEmpty() -> BasicText(initials, style = interStyle((size.value * 0.4f).sp, 700, content))
            else -> TintedIcon(R.drawable.ic_user, size * 0.5f, content)
        }
    }
}

@Composable
private fun ProfileButton(viewModel: LauncherViewModel, open: Boolean, onClick: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var focused by remember { mutableStateOf(false) }
    val highlighted = focused || open
    val hour = rememberNow(withSeconds = false).hour
    val name = settings.profileName.trim()
    val greeting = if (name.isEmpty()) stringResource(greetingRes(hour)) else stringResource(greetingWithNameRes(hour), name)
    val description = stringResource(R.string.a11y_profile_menu)
    Row(
        Modifier
            .height(32.dp)
            .then(if (highlighted || settings.showGreeting) Modifier.glass(CircleShape, if (highlighted) GlassStyle.Lit else GlassStyle.Pill) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = description }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(start = if (settings.showGreeting) 13.dp else 3.dp, end = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (settings.showGreeting) {
            BasicText(greeting, maxLines = 1, overflow = TextOverflow.Ellipsis, style = interStyle(12.sp, 500))
            Spacer(Modifier.width(9.dp))
        }
        ProfileAvatar(viewModel, 26.dp)
    }
}

private fun greetingRes(hour: Int): Int = when (hour) {
    in 5..11 -> R.string.greeting_morning
    in 12..17 -> R.string.greeting_day
    in 18..21 -> R.string.greeting_evening
    else -> R.string.greeting_night
}

private fun greetingWithNameRes(hour: Int): Int = when (hour) {
    in 5..11 -> R.string.greeting_morning_name
    in 12..17 -> R.string.greeting_day_name
    in 18..21 -> R.string.greeting_evening_name
    else -> R.string.greeting_night_name
}

@Composable
private fun ProfileMenu(viewModel: LauncherViewModel, onOpenSettings: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val airPlay by viewModel.airPlay.collectAsStateWithLifecycle()
    val cast by viewModel.googleCast.collectAsStateWithLifecycle()
    val memory by viewModel.memory.collectAsStateWithLifecycle()
    val cleaning by viewModel.cleaning.collectAsStateWithLifecycle()
    val lastClean by viewModel.lastClean.collectAsStateWithLifecycle()
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    // Receiver rows only report status, so focus starts on the first row that does something.
    val rows = buildList {
        if (settings.showMemory) add("memory")
        add("settings")
    }
    fun focusFor(key: String) = if (key == rows.first()) Modifier.focusRequester(firstFocus) else Modifier

    Column(
        Modifier
            .width(280.dp)
            .glass(RoundedCornerShape(22.dp), GlassStyle.Dense)
            .padding(12.dp),
    ) {
        Row(Modifier.padding(start = 6.dp, top = 2.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(viewModel, 36.dp)
            Spacer(Modifier.width(10.dp))
            BasicText(
                settings.profileName.ifBlank { stringResource(R.string.profile_default_name) },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = interStyle(14.sp, 700),
            )
        }
        MenuDivider()
        if (settings.showAirPlay) {
            ReceiverRow(R.drawable.ic_device_tv, stringResource(R.string.airplay), airPlay.state, airPlayLabels())
        }
        if (settings.showChromecast) {
            ReceiverRow(R.drawable.ic_cast, stringResource(R.string.chromecast), cast.state, castLabels())
        }
        if (settings.showMemory) {
            val result = lastClean
            MenuRow(
                icon = R.drawable.ic_cpu,
                title = stringResource(R.string.memory_title, memory.usedPercent),
                modifier = focusFor("memory"),
                onClick = viewModel::cleanMemory,
                below = {
                    val over = memory.usedPercent >= settings.memoryThresholdPercent
                    Box(Modifier.padding(top = 5.dp).width(96.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.18f))) {
                        Box(Modifier.fillMaxWidth(memory.usedPercent / 100f).height(3.dp).background(if (over) Palette.Warning else Palette.Amber))
                    }
                    if (result != null && !cleaning) {
                        BasicText(
                            stringResource(R.string.memory_freed_mb, (result.freedBytes / (1024 * 1024)).toInt()),
                            style = interStyle(10.5.sp, 500, Palette.TextSecondary),
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                },
                trailing = {
                    Box(Modifier.background(Palette.Amber, RoundedCornerShape(11.dp)).padding(horizontal = 10.dp, vertical = 3.dp)) {
                        BasicText(
                            stringResource(if (cleaning) R.string.memory_cleaning else R.string.memory_clean),
                            style = interStyle(10.5.sp, 600, Palette.OnAmber),
                        )
                    }
                },
            )
        }
        MenuDivider()
        MenuRow(
            icon = R.drawable.ic_settings,
            title = stringResource(R.string.settings_title),
            modifier = focusFor("settings"),
            onClick = onOpenSettings,
            trailing = { TintedIcon(R.drawable.ic_chevron_right, 12.dp, Palette.TextSecondary) },
        )
    }
}

private data class ReceiverLabels(val notSupported: String, val off: String, val ready: String, val playing: String)

@Composable
private fun airPlayLabels() = ReceiverLabels(
    stringResource(R.string.receiver_not_supported),
    stringResource(R.string.receiver_off),
    stringResource(R.string.airplay_ready_long),
    stringResource(R.string.airplay_playing_long),
)

@Composable
private fun castLabels() = ReceiverLabels(
    stringResource(R.string.receiver_not_supported),
    stringResource(R.string.receiver_off),
    stringResource(R.string.cast_ready),
    stringResource(R.string.cast_playing),
)

@Composable
private fun ReceiverRow(icon: Int, title: String, state: ReceiverState, labels: ReceiverLabels) {
    val (label, dot) = when (state) {
        ReceiverState.PLAYING -> labels.playing to Palette.Amber
        ReceiverState.READY -> labels.ready to Palette.Online
        ReceiverState.UNAVAILABLE -> labels.off to Palette.TextMuted
        ReceiverState.NOT_SUPPORTED -> labels.notSupported to Palette.TextMuted
    }
    MenuRow(
        icon = icon,
        title = title,
        subtitle = label,
        modifier = Modifier,
        onClick = null,
        trailing = { Box(Modifier.size(7.dp).background(dot, CircleShape)) },
    )
}

@Composable
private fun MenuRow(
    icon: Int,
    title: String,
    modifier: Modifier,
    onClick: (() -> Unit)?,
    subtitle: String? = null,
    below: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (focused) Color.White.copy(alpha = 0.1f) else Color.Transparent)
            .border(1.dp, if (focused) Color.White.copy(alpha = 0.4f) else Color.Transparent, RoundedCornerShape(9.dp))
            .then(
                if (onClick != null) {
                    Modifier
                        .onFocusChanged { focused = it.isFocused }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp).background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            TintedIcon(icon, 15.dp, Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            BasicText(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = interStyle(12.5.sp, 600))
            if (subtitle != null) BasicText(subtitle, maxLines = 1, style = interStyle(11.sp, 500, Palette.TextSecondary))
            below()
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

@Composable
private fun MenuDivider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 5.dp).height(1.dp).background(Color.White.copy(alpha = 0.08f)))
}

@Composable
private fun BellButton(viewModel: LauncherViewModel, open: Boolean, onClick: () -> Unit) {
    val unread by viewModel.unreadNotices.collectAsStateWithLifecycle()
    var focused by remember { mutableStateOf(false) }
    val highlighted = focused || open
    val description = pluralStringResource(R.plurals.a11y_notifications, unread, unread)
    Box {
        Box(
            Modifier
                .size(32.dp)
                .glass(CircleShape, if (highlighted) GlassStyle.Bright else GlassStyle.Pill)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = description }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            TintedIcon(R.drawable.ic_bell, 15.dp, if (highlighted) Palette.Background else Palette.TextPrimary)
        }
        if (unread > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .heightIn(min = 15.dp)
                    .widthIn(min = 15.dp)
                    .background(Palette.Amber, CircleShape)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(if (unread > 9) "9+" else unread.toString(), style = interStyle(10.5.sp, 700, Palette.OnAmber))
            }
        }
    }
}

@Composable
private fun NotificationPanel(viewModel: LauncherViewModel, onClose: () -> Unit) {
    val notices by viewModel.notices.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val firstFocus = remember { FocusRequester() }
    val hasAccess = remember { viewModel.hasNotificationAccess() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    Column(
        Modifier
            .width(300.dp)
            .glass(RoundedCornerShape(22.dp), GlassStyle.Dense)
            .padding(14.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(stringResource(R.string.notifications_title), style = interStyle(14.sp, 700), modifier = Modifier.weight(1f))
            if (notices.isNotEmpty()) {
                SmallTextButton(stringResource(R.string.notifications_clear_all)) { viewModel.clearNotices() }
            }
        }
        if (notices.isEmpty()) {
            NoticeEmpty(firstFocus, onClose)
        }
        notices.take(MAX_VISIBLE).forEachIndexed { index, notice ->
            NoticeRow(
                notice = notice,
                modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
            ) {
                viewModel.openNotice(notice)
                // The update's row shows its download and any failure, so the panel stays open for it.
                if (notice !is Notice.AppUpdate) onClose()
            }
        }
        if (settings.showPlayUpdates) {
            // Play announces pending updates only when it chooses to (rarely with auto-update on), so the way to
            // them is always here.
            PanelRow(
                icon = R.drawable.ic_refresh,
                tile = PLAY_TILE,
                title = stringResource(R.string.notice_play_updates),
                subtitle = stringResource(R.string.notice_play_updates_sub),
                action = stringResource(R.string.notice_action_play),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                viewModel.openPlayUpdates()
                onClose()
            }
        }
        if (settings.showPlayUpdates && !hasAccess) {
            BasicText(
                stringResource(R.string.notifications_access_needed),
                style = interStyle(10.5.sp, 400, Palette.TextMuted).copy(lineHeight = 15.sp),
                modifier = Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp),
            )
        }
    }
}

private const val MAX_VISIBLE = 5
private val PLAY_TILE = Color(0xFF1A73E8)

@Composable
private fun NoticeEmpty(focus: FocusRequester, onClose: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (focused) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        BasicText(stringResource(R.string.notifications_empty), style = interStyle(12.sp, 500, Palette.TextSecondary))
    }
}

@Composable
private fun NoticeRow(notice: Notice, modifier: Modifier, onClick: () -> Unit) {
    val (icon, tile) = when (notice) {
        is Notice.PlayUpdate -> R.drawable.ic_refresh to PLAY_TILE
        is Notice.NewDevice -> notice.logo.icon to Color(0xFF5B2A8C)
        is Notice.MemoryHigh -> R.drawable.ic_cpu to Color(0xFF8A2A20)
        is Notice.AppUpdate -> R.drawable.ic_brand_github to Color(0xFF24292F)
    }
    val (title, subtitle) = when (notice) {
        is Notice.PlayUpdate -> notice.update.title to (notice.update.text ?: stringResource(R.string.notice_play_source))
        is Notice.NewDevice -> stringResource(R.string.notice_new_device, notice.deviceName) to
            stringResource(R.string.notice_new_device_sub, notice.portLabel)
        is Notice.MemoryHigh -> stringResource(R.string.notice_memory_high, notice.percent) to
            stringResource(R.string.notice_memory_high_sub, notice.threshold)
        is Notice.AppUpdate -> stringResource(R.string.notice_self_update, notice.update.version) to when (notice.update.stage) {
            SelfUpdate.Stage.AVAILABLE -> stringResource(R.string.notice_self_update_sub)
            SelfUpdate.Stage.DOWNLOADING -> stringResource(R.string.notice_self_update_downloading, notice.update.percent)
            SelfUpdate.Stage.CONFIRMING -> stringResource(R.string.notice_self_update_confirming)
            SelfUpdate.Stage.NEEDS_PERMISSION -> stringResource(R.string.notice_self_update_permission)
            SelfUpdate.Stage.FAILED -> stringResource(R.string.notice_self_update_failed)
        }
    }
    val action = when (notice) {
        is Notice.PlayUpdate -> stringResource(R.string.notice_action_play)
        is Notice.NewDevice -> stringResource(R.string.notice_action_device)
        is Notice.MemoryHigh -> stringResource(R.string.notice_action_memory)
        is Notice.AppUpdate -> stringResource(
            when (notice.update.stage) {
                SelfUpdate.Stage.FAILED -> R.string.notice_action_retry
                SelfUpdate.Stage.NEEDS_PERMISSION -> R.string.notice_action_allow
                SelfUpdate.Stage.CONFIRMING -> R.string.notice_action_reopen
                else -> R.string.notice_action_install
            },
        )
    }
    PanelRow(icon, tile, title, subtitle, action, modifier, onClick)
}

@Composable
private fun PanelRow(
    icon: Int,
    tile: Color,
    title: String,
    subtitle: String,
    action: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (focused) Color.White.copy(alpha = 0.1f) else Color.Transparent)
            .border(1.dp, if (focused) Color.White.copy(alpha = 0.4f) else Color.Transparent, RoundedCornerShape(9.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Box(Modifier.size(28.dp).background(tile, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            TintedIcon(icon, 15.dp, Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            BasicText(title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = interStyle(12.5.sp, 600))
            BasicText(subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis, style = interStyle(11.sp, 500, Palette.TextSecondary))
            if (focused) {
                Spacer(Modifier.height(5.dp))
                Box(Modifier.background(Palette.Amber, RoundedCornerShape(10.dp)).padding(horizontal = 9.dp, vertical = 3.dp)) {
                    BasicText(action, style = interStyle(10.5.sp, 600, Palette.OnAmber))
                }
            }
        }
    }
}

@Composable
private fun SmallTextButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) Color.White else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        BasicText(label, style = interStyle(11.sp, 500, if (focused) Palette.Background else Palette.TextSecondary))
    }
}

@Composable
private fun WifiButton(viewModel: LauncherViewModel) {
    val state by viewModel.connection.collectAsStateWithLifecycle()
    val speed by viewModel.speed.collectAsStateWithLifecycle()
    val connection = state
    var focused by remember { mutableStateOf(false) }
    val icon = when (connection) {
        Connection.Offline, Connection.NoInternet -> R.drawable.ic_wifi_off
        Connection.Ethernet -> R.drawable.ic_network
        is Connection.Wifi -> when (connection.bars) {
            0 -> R.drawable.ic_wifi_0
            1 -> R.drawable.ic_wifi_1
            2 -> R.drawable.ic_wifi_2
            else -> R.drawable.ic_wifi
        }
    }
    val description = stringResource(
        when (connection) {
            Connection.Offline -> R.string.network_offline
            Connection.NoInternet -> R.string.network_no_internet
            Connection.Ethernet -> R.string.network_ethernet
            is Connection.Wifi -> R.string.network_wifi
        },
    )
    // Offline is the one state worth a warning color; otherwise the icon shape carries the state.
    val problem = connection == Connection.Offline || connection == Connection.NoInternet
    Box {
        Box(
            Modifier
                .size(32.dp)
                .glass(CircleShape, if (focused) GlassStyle.Bright else GlassStyle.Pill)
                .onFocusChanged {
                    focused = it.isFocused
                    viewModel.onNetworkFocusChanged(it.isFocused)
                }
                .semantics { contentDescription = description }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    viewModel.openSystemSettings(Settings.ACTION_WIFI_SETTINGS)
                },
            contentAlignment = Alignment.Center,
        ) {
            TintedIcon(
                icon,
                15.dp,
                when {
                    focused -> Palette.Background
                    problem -> Palette.Warning
                    else -> Palette.TextPrimary
                },
            )
        }
        if (focused) {
            val offsetY = with(LocalDensity.current) { 42.dp.roundToPx() }
            // Not focusable: the details follow focus and must never steal it from the remote.
            Popup(alignment = Alignment.TopEnd, offset = IntOffset(0, offsetY), properties = PopupProperties(focusable = false)) {
                NetworkDetails(connection, speed)
            }
        }
    }
}

@Composable
private fun NetworkDetails(connection: Connection, speed: SpeedState) {
    val name = when (connection) {
        Connection.Offline -> stringResource(R.string.network_details_offline)
        Connection.NoInternet -> stringResource(R.string.network_details_no_internet)
        Connection.Ethernet -> stringResource(R.string.network_details_ethernet)
        is Connection.Wifi -> connection.ssid ?: stringResource(R.string.network_details_wifi)
    }
    val online = connection is Connection.Wifi || connection == Connection.Ethernet
    val speedText = when {
        !online -> null
        speed is SpeedState.Done -> stringResource(R.string.network_speed_value, speed.mbps.roundToInt())
        speed == SpeedState.Failed -> stringResource(R.string.network_speed_failed)
        else -> stringResource(R.string.network_speed_measuring)
    }
    Column(
        Modifier
            .widthIn(min = 180.dp, max = 260.dp)
            .glass(RoundedCornerShape(18.dp), GlassStyle.Dense)
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        BasicText(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = interStyle(12.5.sp, 700))
        if (speedText != null) {
            BasicText(speedText, style = interStyle(11.sp, 500, Palette.TextSecondary))
        }
        if (connection is Connection.Wifi && connection.linkMbps != null) {
            BasicText(stringResource(R.string.network_link_value, connection.linkMbps), style = interStyle(11.sp, 500, Palette.TextMuted))
        }
    }
}
