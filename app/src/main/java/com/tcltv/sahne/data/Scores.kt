package com.tcltv.sahne.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.GZIPInputStream

enum class SportKind { FOOTBALL, BASKETBALL, VOLLEYBALL }

enum class MatchState { LIVE, UPCOMING, FINISHED }

const val BESIKTAS_FOOTBALL_ID = "1895"
const val BESIKTAS_BASKETBALL_ID = "bball:besiktas"
const val TURKEY_WOMEN_VOLLEYBALL_ID = "volley:8632"
/** Pseudo team that follows every Turkish club's UEFA competition matches. */
const val TURKISH_TEAMS_EUROPE_ID = "turks:europe"

/** Team ids the scores follow until the user picks their own: Beşiktaş football and basketball, Türkiye women's volleyball and Turkish clubs in Europe. */
val DEFAULT_FAVORITE_TEAMS: Set<String> = setOf(
    BESIKTAS_FOOTBALL_ID,
    BESIKTAS_BASKETBALL_ID,
    TURKEY_WOMEN_VOLLEYBALL_ID,
    TURKISH_TEAMS_EUROPE_ID,
)

/** The defaults before Turkish clubs' European matches were added, migrated on read like the older single-team default. */
val LEGACY_DEFAULT_FAVORITE_TEAMS: Set<String> = setOf(
    BESIKTAS_FOOTBALL_ID,
    BESIKTAS_BASKETBALL_ID,
    TURKEY_WOMEN_VOLLEYBALL_ID,
)

/** One fixture from any supported sport, with its score when there is one. */
data class SportsMatch(
    val id: String,
    val sport: SportKind = SportKind.FOOTBALL,
    val league: String,
    val home: String,
    val away: String,
    val homeId: String,
    val awayId: String,
    val homeAbbr: String,
    val awayAbbr: String,
    val homeScore: Int?,
    val awayScore: Int?,
    val state: MatchState,
    /** Minute or period for a live match, or a short status such as "FT" for a finished one. */
    val detail: String,
    val kickoffMillis: Long,
    val homeLogo: String? = null,
    val awayLogo: String? = null,
    val leagueLogo: String? = null,
    /** A UEFA club match involving a Turkish team, followed without picking that club separately. */
    val turkishEuropean: Boolean = false,
    /** TV or streaming channels carrying the match, Turkish broadcasters first when the feed knows them. */
    val broadcasters: List<String> = emptyList(),
) {
    val hasScore: Boolean get() = homeScore != null && awayScore != null

    /** Compact form for the top bar, e.g. "GS 2-1 FB" or "BJK 94-96 VAL". */
    val ticker: String
        get() = if (hasScore) "$homeAbbr $homeScore-$awayScore $awayAbbr" else "$homeAbbr - $awayAbbr"
}

/** A team the user can follow; [id] is unique across sports (bare ESPN ids for football, prefixed otherwise). */
data class ScoreTeam(val id: String, val name: String)

/** Teams of one league or sport, as offered on the team selection screen. */
data class LeagueTeams(val sport: SportKind, val league: String, val teams: List<ScoreTeam>)

/** Without any followed teams every match is shown; otherwise only matches of the followed ones. */
fun List<SportsMatch>.forFavoriteTeams(favorites: Set<String>): List<SportsMatch> =
    if (favorites.isEmpty()) this else filter {
        it.homeId in favorites ||
            it.awayId in favorites ||
            (TURKISH_TEAMS_EUROPE_ID in favorites && it.turkishEuropean)
    }

/** Normalised club key, so Flashscore's "Caykur Rizespor" and ESPN's "Caykur Rizespor" or "Erzurumspor"/"Erzurum BB" match. */
internal fun clubKey(name: String): String {
    val latin = Normalizer.normalize(name, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    val compact = latin.lowercase(Locale.ROOT).replace('ı', 'i').replace(Regex("[^a-z0-9]"), "")
    val stripped = compact
        .replace("caykur", "")
        .replace("istanbul", "")
        .replace("spor", "")
        .replace("sfk", "")
        .replace("fk", "")
        .replace("bb", "")
    return stripped.ifEmpty { compact }
}

/** Reads the scoreboard JSON the public ESPN site API returns for football. */
internal object EspnScores {

    fun parse(json: String, fallbackLeague: String, turkishTeamIds: Set<String> = emptySet()): List<SportsMatch> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val leagueJson = root.optJSONArray("leagues")?.optJSONObject(0)
        val league = leagueJson?.optString("name")?.takeIf { it.isNotBlank() } ?: fallbackLeague
        val leagueLogo = leagueJson?.optJSONArray("logos")?.let { logos ->
            val objects = (0 until logos.length()).mapNotNull { logos.optJSONObject(it) }
            val preferred = objects.firstOrNull { logo ->
                val rel = logo.optJSONArray("rel") ?: return@firstOrNull false
                (0 until rel.length()).any { rel.optString(it) == "default" }
            } ?: objects.firstOrNull()
            preferred?.optString("href")?.takeIf { it.startsWith("http") }
        }
        val events = root.optJSONArray("events") ?: return emptyList()
        return (0 until events.length()).mapNotNull { index ->
            val event = events.optJSONObject(index) ?: return@mapNotNull null
            parseEvent(event, league, turkishTeamIds, leagueLogo)
        }
    }

    /** Reads `sports[0].leagues[0].teams` from the teams endpoint. */
    fun parseTeams(json: String, fallbackLeague: String, sport: SportKind = SportKind.FOOTBALL): LeagueTeams {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return LeagueTeams(sport, fallbackLeague, emptyList())
        val leagueJson = root.optJSONArray("sports")?.optJSONObject(0)?.optJSONArray("leagues")?.optJSONObject(0)
        val leagueName = leagueJson?.optString("name")?.takeIf { it.isNotBlank() } ?: fallbackLeague
        val teams = leagueJson?.optJSONArray("teams") ?: return LeagueTeams(sport, leagueName, emptyList())
        val list = (0 until teams.length()).mapNotNull { i ->
            val team = teams.optJSONObject(i)?.optJSONObject("team") ?: return@mapNotNull null
            val id = team.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = team.optString("displayName").takeIf { it.isNotBlank() }
                ?: team.optString("name").takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            ScoreTeam(id, name)
        }.sortedBy { it.name.lowercase() }
        return LeagueTeams(sport, leagueName, list)
    }

    private fun parseEvent(event: JSONObject, league: String, turkishTeamIds: Set<String>, leagueLogo: String?): SportsMatch? {
        val id = event.optString("id").takeIf { it.isNotBlank() } ?: return null
        val competition = event.optJSONArray("competitions")?.optJSONObject(0)
        val status = event.optJSONObject("status") ?: competition?.optJSONObject("status")
        val type = status?.optJSONObject("type")
        val state = when (type?.optString("state")) {
            "in" -> MatchState.LIVE
            "post" -> MatchState.FINISHED
            else -> MatchState.UPCOMING
        }
        val competitors = competition?.optJSONArray("competitors") ?: return null
        var home: JSONObject? = null
        var away: JSONObject? = null
        for (i in 0 until competitors.length()) {
            val team = competitors.optJSONObject(i) ?: continue
            when (team.optString("homeAway")) {
                "home" -> home = team
                "away" -> away = team
            }
        }
        home ?: return null
        away ?: return null
        fun name(team: JSONObject): String? =
            team.optJSONObject("team")?.let { t -> t.optString("displayName").takeIf { it.isNotBlank() } ?: t.optString("name").takeIf { it.isNotBlank() } }
        fun abbr(team: JSONObject): String? =
            team.optJSONObject("team")?.let { t -> t.optString("abbreviation").takeIf { it.isNotBlank() } ?: t.optString("shortDisplayName").takeIf { it.isNotBlank() } }
        fun logo(team: JSONObject): String? {
            val t = team.optJSONObject("team") ?: return null
            return t.optString("logo").takeIf { it.startsWith("http") }
                ?: t.optJSONArray("logos")?.optJSONObject(0)?.optString("href")?.takeIf { it.startsWith("http") }
        }
        val homeName = name(home) ?: return null
        val awayName = name(away) ?: return null
        // Scheduled games carry a placeholder 0-0 score; only played or live matches show numbers.
        val showScore = state != MatchState.UPCOMING
        val homeScore = if (showScore) home.optString("score").toIntOrNull() else null
        val awayScore = if (showScore) away.optString("score").toIntOrNull() else null
        val detail = when (state) {
            MatchState.LIVE -> status?.optString("displayClock")?.takeIf { it.isNotBlank() && it != "0'" }
                ?: type?.optString("shortDetail").orEmpty()
            MatchState.FINISHED -> type?.optString("shortDetail")?.takeIf { it.isNotBlank() } ?: "FT"
            MatchState.UPCOMING -> ""
        }
        val homeId = home.optJSONObject("team")?.optString("id")?.takeIf { it.isNotBlank() } ?: home.optString("id")
        val awayId = away.optJSONObject("team")?.optString("id")?.takeIf { it.isNotBlank() } ?: away.optString("id")
        val turkishEuropean = league.contains("UEFA", ignoreCase = true) && (homeId in turkishTeamIds || awayId in turkishTeamIds)
        val broadcasters = buildList {
            competition?.optJSONArray("broadcasts")?.let { entries ->
                for (i in 0 until entries.length()) {
                    val names = entries.optJSONObject(i)?.optJSONArray("names") ?: continue
                    for (j in 0 until names.length()) {
                        names.optString(j).trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }
            if (isEmpty()) {
                competition?.optJSONArray("geoBroadcasts")?.let { entries ->
                    for (i in 0 until entries.length()) {
                        entries.optJSONObject(i)?.optJSONObject("media")?.optString("shortName")
                            ?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }
        }.distinct().take(3)
        return SportsMatch(
            id = id,
            sport = SportKind.FOOTBALL,
            league = league,
            home = homeName,
            away = awayName,
            homeId = homeId,
            awayId = awayId,
            homeAbbr = abbr(home) ?: homeName.take(3).uppercase(),
            awayAbbr = abbr(away) ?: awayName.take(3).uppercase(),
            homeScore = homeScore,
            awayScore = awayScore,
            state = state,
            detail = detail,
            kickoffMillis = runCatching { OffsetDateTime.parse(event.optString("date")).toInstant().toEpochMilli() }.getOrDefault(0L),
            homeLogo = logo(home),
            awayLogo = logo(away),
            leagueLogo = leagueLogo,
            turkishEuropean = turkishEuropean,
            broadcasters = broadcasters,
        )
    }
}

/**
 * Reads Flashscore's public match feed, a compact text format: blocks separated by `~`, fields by `¬`, key and value
 * by `÷`. Only the rows of the followed teams are kept: Beşiktaş in basketball and Türkiye's women's volleyball team.
 */
internal object FlashscoreScores {

    fun parse(text: String, sport: SportKind): List<SportsMatch> {
        var league = ""
        var leagueLogo: String? = null
        val matches = mutableListOf<SportsMatch>()
        for (block in text.split('~')) {
            val fields = HashMap<String, String>()
            for (item in block.split('¬')) {
                val at = item.indexOf('÷')
                if (at > 0) fields[item.substring(0, at)] = item.substring(at + 1)
            }
            fields["ZA"]?.takeIf { it.isNotBlank() }?.let {
                league = it
                leagueLogo = logoUrl(fields["OAJ"])
            }
            val id = fields["AA"] ?: continue
            val home = fields["AE"]?.trim().orEmpty()
            val away = fields["AF"]?.trim().orEmpty()
            if (home.isEmpty() || away.isEmpty()) continue
            val state = when (fields["AB"]) {
                "2" -> MatchState.LIVE
                "3" -> MatchState.FINISHED
                else -> MatchState.UPCOMING
            }
            val homeScore = if (state != MatchState.UPCOMING) fields["AG"]?.toIntOrNull() else null
            val awayScore = if (state != MatchState.UPCOMING) fields["AH"]?.toIntOrNull() else null
            val kickoff = fields["AD"]?.toLongOrNull()?.times(1000L) ?: 0L
            when (sport) {
                SportKind.BASKETBALL -> {
                    // The followed side is Beşiktaş's men's team; women's fixtures (names ending in " W") are separate.
                    if (home.endsWith(" W") || away.endsWith(" W") || league.contains("Women", ignoreCase = true)) continue
                    val homeIs = home.contains("besiktas", ignoreCase = true) || home.contains("beşiktaş", ignoreCase = true)
                    val awayIs = away.contains("besiktas", ignoreCase = true) || away.contains("beşiktaş", ignoreCase = true)
                    if (!homeIs && !awayIs) continue
                    matches += SportsMatch(
                        id = "flash:bball:$id",
                        sport = SportKind.BASKETBALL,
                        league = basketballLeague(league),
                        home = home,
                        away = away,
                        homeId = if (homeIs) BESIKTAS_BASKETBALL_ID else BALL_OPPONENT_PREFIX + slug(home),
                        awayId = if (awayIs) BESIKTAS_BASKETBALL_ID else BALL_OPPONENT_PREFIX + slug(away),
                        homeAbbr = if (homeIs) "BJK" else fields["WM"]?.takeIf { it.isNotBlank() } ?: abbrev(home),
                        awayAbbr = if (awayIs) "BJK" else fields["WN"]?.takeIf { it.isNotBlank() } ?: abbrev(away),
                        homeScore = homeScore,
                        awayScore = awayScore,
                        state = state,
                        detail = if (state == MatchState.FINISHED) "FT" else "",
                        kickoffMillis = kickoff,
                        homeLogo = logoUrl(fields["OA"]),
                        awayLogo = logoUrl(fields["OB"]),
                        leagueLogo = leagueLogo,
                        broadcasters = parseBroadcasters(fields["AL"]),
                    )
                }
                SportKind.VOLLEYBALL -> {
                    // Only the women's competitions count; the men's team plays in separate tournaments.
                    if (!league.contains("women", ignoreCase = true) && !home.endsWith(" W") && !away.endsWith(" W")) continue
                    val homeIs = isTurkey(home)
                    val awayIs = isTurkey(away)
                    if (!homeIs && !awayIs) continue
                    matches += SportsMatch(
                        id = "flash:volley:$id",
                        sport = SportKind.VOLLEYBALL,
                        league = volleyballLeague(league),
                        home = home,
                        away = away,
                        homeId = if (homeIs) TURKEY_WOMEN_VOLLEYBALL_ID else VOLLEY_OPPONENT_PREFIX + slug(home),
                        awayId = if (awayIs) TURKEY_WOMEN_VOLLEYBALL_ID else VOLLEY_OPPONENT_PREFIX + slug(away),
                        homeAbbr = if (homeIs) "TUR" else fields["WM"]?.takeIf { it.isNotBlank() } ?: abbrev(home),
                        awayAbbr = if (awayIs) "TUR" else fields["WN"]?.takeIf { it.isNotBlank() } ?: abbrev(away),
                        homeScore = homeScore,
                        awayScore = awayScore,
                        state = state,
                        detail = if (state == MatchState.FINISHED) "FT" else "",
                        kickoffMillis = kickoff,
                        homeLogo = logoUrl(fields["OA"]),
                        awayLogo = logoUrl(fields["OB"]),
                        leagueLogo = leagueLogo,
                        broadcasters = parseBroadcasters(fields["AL"]),
                    )
                }
                SportKind.FOOTBALL -> Unit
            }
        }
        return matches
    }

    /** TV and streaming channels from Flashscore's AL JSON; Turkish channels win when several countries are listed. */
    fun parseBroadcasters(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val tv = json.optJSONArray("1") ?: return emptyList()
        val names = (0 until tv.length()).mapNotNull { index ->
            tv.optJSONObject(index)?.optString("BN")?.trim()?.takeIf { it.isNotEmpty() }
        }.distinct()
        if (names.isEmpty()) return emptyList()
        val turkish = names.filter { it.contains("(Tur)", ignoreCase = true) }
        val chosen = if (turkish.isNotEmpty()) turkish else names
        return chosen.map(::cleanBroadcaster).filter { it.isNotBlank() }.distinct().take(3)
    }

    private fun cleanBroadcaster(name: String): String =
        name.replace(Regex("""\s*\([^)]*\)\s*$"""), "").trim().ifEmpty { name }

    /** Football matches and TV listings from one day feed: Turkish Cup fixtures plus broadcaster lookups for Turkish clubs. */
    data class FootballFeed(
        val cupMatches: List<SportsMatch> = emptyList(),
        /** Keyed by "clubKey|kickoffEpochSeconds" so ESPN fixtures can be matched without relying on provider names. */
        val broadcasts: Map<String, List<String>> = emptyMap(),
    )

    fun parseTurkishCup(text: String, clubKeys: Map<String, String>): List<SportsMatch> =
        parseFootball(text, clubKeys).cupMatches

    fun parseFootball(text: String, clubKeys: Map<String, String>): FootballFeed {
        val cupMatches = mutableListOf<SportsMatch>()
        val broadcasts = HashMap<String, List<String>>()
        var league = ""
        var leagueLogo: String? = null
        var pos = 0
        while (pos < text.length) {
            var end = text.indexOf('~', pos)
            if (end < 0) end = text.length
            if (text.startsWith("ZA÷", pos)) {
                val header = fieldsOf(text.substring(pos, end))
                header["ZA"]?.takeIf { it.isNotBlank() }?.let {
                    league = it
                    leagueLogo = logoUrl(header["OAJ"])
                }
            } else if (text.startsWith("AA÷", pos)) {
                val isCup = league.contains("Turkish Cup", ignoreCase = true)
                val isSuperLig = league.equals("TURKEY: Super Lig", ignoreCase = true)
                val isEurope = league.startsWith("EUROPE:", ignoreCase = true)
                if (isCup || isSuperLig || isEurope) {
                    val block = text.substring(pos, end)
                    val fields = fieldsOf(block)
                    val home = fields["AE"]?.trim().orEmpty()
                    val away = fields["AF"]?.trim().orEmpty()
                    val women = home.endsWith(" W") || away.endsWith(" W") || league.contains("Women", ignoreCase = true)
                    if (home.isNotEmpty() && away.isNotEmpty() && !women) {
                        val channels = parseBroadcasters(fields["AL"])
                        if (isCup) {
                            parseTurkishCupMatch(fields, league, leagueLogo, clubKeys, channels)?.let { cupMatches += it }
                        } else if (channels.isNotEmpty()) {
                            val kickoffSeconds = fields["AD"]?.toLongOrNull() ?: 0L
                            val homeKey = clubKey(home)
                            val awayKey = clubKey(away)
                            if (homeKey in clubKeys) broadcasts["$homeKey|$kickoffSeconds"] = channels
                            if (awayKey in clubKeys) broadcasts["$awayKey|$kickoffSeconds"] = channels
                        }
                    }
                }
            }
            pos = end + 1
        }
        return FootballFeed(cupMatches, broadcasts)
    }

    private fun fieldsOf(block: String): HashMap<String, String> {
        val fields = HashMap<String, String>()
        for (item in block.split('¬')) {
            val at = item.indexOf('÷')
            if (at > 0) fields[item.substring(0, at)] = item.substring(at + 1)
        }
        return fields
    }

    private fun parseTurkishCupMatch(
        fields: Map<String, String>,
        league: String,
        leagueLogo: String?,
        clubKeys: Map<String, String>,
        broadcasters: List<String>,
    ): SportsMatch? {
        val id = fields["AA"] ?: return null
        val home = fields["AE"]?.trim().orEmpty()
        val away = fields["AF"]?.trim().orEmpty()
        if (home.isEmpty() || away.isEmpty()) return null
        val state = when (fields["AB"]) {
            "2" -> MatchState.LIVE
            "3" -> MatchState.FINISHED
            else -> MatchState.UPCOMING
        }
        val homeScore = if (state != MatchState.UPCOMING) fields["AG"]?.toIntOrNull() else null
        val awayScore = if (state != MatchState.UPCOMING) fields["AH"]?.toIntOrNull() else null
        val homeIsBesiktas = isBesiktas(home)
        val awayIsBesiktas = isBesiktas(away)
        val homeId = if (homeIsBesiktas) BESIKTAS_FOOTBALL_ID else clubKeys[clubKey(home)] ?: "flash:fb:${slug(home)}"
        val awayId = if (awayIsBesiktas) BESIKTAS_FOOTBALL_ID else clubKeys[clubKey(away)] ?: "flash:fb:${slug(away)}"
        return SportsMatch(
            id = "flash:fb:$id",
            sport = SportKind.FOOTBALL,
            league = if (league.contains("Qualification", ignoreCase = true)) "Türkiye Kupası - Eleme" else "Türkiye Kupası",
            home = home,
            away = away,
            homeId = homeId,
            awayId = awayId,
            homeAbbr = if (homeIsBesiktas) "BJK" else fields["WM"]?.takeIf { it.isNotBlank() } ?: abbrev(home),
            awayAbbr = if (awayIsBesiktas) "BJK" else fields["WN"]?.takeIf { it.isNotBlank() } ?: abbrev(away),
            homeScore = homeScore,
            awayScore = awayScore,
            state = state,
            detail = if (state == MatchState.FINISHED) "FT" else "",
            kickoffMillis = fields["AD"]?.toLongOrNull()?.times(1000L) ?: 0L,
            homeLogo = logoUrl(fields["OA"]),
            awayLogo = logoUrl(fields["OB"]),
            leagueLogo = leagueLogo,
            broadcasters = broadcasters,
        )
    }

    private fun isBesiktas(name: String): Boolean = clubKey(name).contains("besiktas")

    private fun logoUrl(file: String?): String? =
        file?.takeIf { it.isNotBlank() && it != "-" }?.let { FLASH_LOGO_BASE + it }

    private fun isTurkey(team: String): Boolean =
        team.lowercase(Locale.ROOT).removeSuffix(" w").let { it == "turkey" || it == "turkiye" || it == "türkiye" }

    private fun basketballLeague(raw: String): String = when {
        raw.contains("Euroleague", ignoreCase = true) -> "EuroLeague"
        raw.contains("Turkey", ignoreCase = true) || raw.contains("Türkiye", ignoreCase = true) || raw.contains("Turkiye", ignoreCase = true) -> "Basketbol Süper Ligi"
        else -> raw.substringAfter(": ").ifBlank { raw }
    }

    private fun volleyballLeague(raw: String): String = when {
        raw.contains("Nations League", ignoreCase = true) -> "Voleybol Milletler Ligi"
        raw.contains("European Championship", ignoreCase = true) || raw.contains("EuroVolley", ignoreCase = true) -> "Avrupa Voleybol Şampiyonası"
        raw.contains("World Championship", ignoreCase = true) -> "Dünya Voleybol Şampiyonası"
        raw.contains("Olympic", ignoreCase = true) -> "Olimpiyat Voleybol"
        else -> raw.substringAfter(": ").ifBlank { raw }
    }

    private fun slug(name: String): String = name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-')

    private fun abbrev(name: String): String =
        name.split(' ').filter { it.isNotBlank() && it.first().isLetter() }.take(3).joinToString("") { it.first().uppercase(Locale.ROOT) }
            .ifEmpty { name.take(3).uppercase(Locale.ROOT) }

    private const val BALL_OPPONENT_PREFIX = "bball:opp:"
    private const val VOLLEY_OPPONENT_PREFIX = "volley:opp:"
    private const val FLASH_LOGO_BASE = "https://static.flashscore.com/res/image/data/"
}

/** Fetches fixtures for football (ESPN), Beşiktaş basketball and Türkiye women's volleyball (Flashscore feeds). */
class ScoresClient {

    private data class TurkishTeams(val ids: Set<String>, val clubKeys: Map<String, String>)

    private data class FlashFetch(
        val matches: List<SportsMatch> = emptyList(),
        val broadcasts: Map<String, List<String>> = emptyMap(),
    )

    @Volatile
    private var flashTodayCache: FlashFetch? = null
    private var flashTodayAt = 0L
    @Volatile
    private var flashScheduleCache: FlashFetch? = null
    private var flashScheduleAt = 0L
    @Volatile
    private var turkishTeamsCache: TurkishTeams? = null
    private var turkishTeamsAt = 0L

    suspend fun today(): List<SportsMatch> = withContext(Dispatchers.IO) {
        val turkish = runCatching { fetchTurkishTeams() }.getOrNull() ?: TurkishTeams(emptySet(), emptyMap())
        val today = LocalDate.now()
        coroutineScope {
            val football = SCORE_LEAGUES.flatMap { (slug, name) ->
                // The default scoreboard only holds one matchday day; ask for a week around today so Beşiktaş's league fixture shows up.
                val paths = if (slug == "tur.1") {
                    (-1L..7L).map { offset ->
                        "$slug/scoreboard?dates=${today.plusDays(offset).format(DateTimeFormatter.BASIC_ISO_DATE)}"
                    }
                } else {
                    listOf("$slug/scoreboard")
                }
                paths.map { path ->
                    async {
                        try {
                            val ids = if (slug.startsWith("uefa.")) turkish.ids else emptySet()
                            EspnScores.parse(readText("$ESPN_BASE$path"), name, ids)
                        } catch (e: IOException) {
                            emptyList()
                        } catch (e: JSONException) {
                            emptyList()
                        }
                    }
                }
            }
            val todayFetch = async { fetchFlashToday(turkish.clubKeys) }
            val scheduleFetch = async { fetchFlashSchedule(turkish.clubKeys) }
            val footballMatches = football.awaitAll().flatten()
            val todayFlash = todayFetch.await()
            val scheduleFlash = scheduleFetch.await()
            val broadcasts = scheduleFlash.broadcasts + todayFlash.broadcasts
            val clubKeyById = turkish.clubKeys.entries.associate { (key, id) -> id to key }
            val enrichedFootball = footballMatches.map { match ->
                // Prefer Flashscore's Turkish channels over ESPN's region-specific listings when we have them.
                val teamKey = clubKeyById[match.homeId] ?: clubKeyById[match.awayId]
                val found = teamKey?.let { broadcasts["$it|${match.kickoffMillis / 1000}"] }
                if (!found.isNullOrEmpty()) match.copy(broadcasters = found) else match
            }
            (enrichedFootball + todayFlash.matches + scheduleFlash.matches)
                .distinctBy { it.id }
                .sortedWith(MATCH_ORDER)
        }
    }

    /** Every team offered on the selection screen: football leagues from ESPN, plus the two club/national teams. */
    suspend fun teams(): List<LeagueTeams> = withContext(Dispatchers.IO) {
        coroutineScope {
            val football = LEAGUES.map { (slug, name) ->
                async {
                    try {
                        EspnScores.parseTeams(readText("$ESPN_BASE$slug/teams"), name)
                    } catch (e: IOException) {
                        LeagueTeams(SportKind.FOOTBALL, name, emptyList())
                    } catch (e: JSONException) {
                        LeagueTeams(SportKind.FOOTBALL, name, emptyList())
                    }
                }
            }.awaitAll().filter { it.teams.isNotEmpty() }
            football + listOf(
                LeagueTeams(SportKind.FOOTBALL, "Türk Takımları", listOf(ScoreTeam(TURKISH_TEAMS_EUROPE_ID, "Avrupa Kupaları"))),
                LeagueTeams(SportKind.BASKETBALL, "Basketbol", listOf(ScoreTeam(BESIKTAS_BASKETBALL_ID, "Beşiktaş Fuzul"))),
                LeagueTeams(
                    SportKind.VOLLEYBALL,
                    "Voleybol",
                    listOf(ScoreTeam(TURKEY_WOMEN_VOLLEYBALL_ID, "Türkiye Kadın Millî Takımı")),
                ),
            )
        }
    }

    /** Current Süper Lig clubs, used to spot Turkish teams' UEFA fixtures and map Turkish Cup team names. */
    private suspend fun fetchTurkishTeams(): TurkishTeams {
        val now = System.currentTimeMillis()
        turkishTeamsCache?.let { if (now - turkishTeamsAt < TURKISH_TEAMS_TTL_MS) return it }
        val teams = EspnScores.parseTeams(readText("${ESPN_BASE}tur.1/teams"), "Süper Lig").teams
        val value = TurkishTeams(
            ids = teams.mapTo(mutableSetOf()) { it.id },
            clubKeys = teams.associate { clubKey(it.name) to it.id },
        )
        if (value.ids.isNotEmpty()) {
            turkishTeamsCache = value
            turkishTeamsAt = now
        }
        return value
    }

    private suspend fun fetchFlashToday(clubKeys: Map<String, String>): FlashFetch {
        val now = System.currentTimeMillis()
        flashTodayCache?.let { if (now - flashTodayAt < FLASH_TODAY_TTL_MS) return it }
        val fetched = fetchFlash(offsets = listOf(0), clubKeys = clubKeys)
        flashTodayCache = fetched
        flashTodayAt = now
        return fetched
    }

    /** Recent results and the next few days' fixtures, so a followed team's card isn't empty between match days. */
    private suspend fun fetchFlashSchedule(clubKeys: Map<String, String>): FlashFetch {
        val now = System.currentTimeMillis()
        flashScheduleCache?.let { if (now - flashScheduleAt < FLASH_SCHEDULE_TTL_MS) return it }
        val basketball = listOf(-1, 1, 2, 3, 4, 5)
        val volleyball = listOf(-1, 1, 2, 3)
        val footballCup = listOf(-1, 1, 2, 3, 4, 5, 6, 7)
        val fetched = fetchFlash(
            basketballOffsets = basketball,
            volleyballOffsets = volleyball,
            footballCupOffsets = footballCup,
            clubKeys = clubKeys,
        )
        flashScheduleCache = fetched
        flashScheduleAt = now
        return fetched
    }

    private suspend fun fetchFlash(
        offsets: List<Int> = emptyList(),
        basketballOffsets: List<Int> = offsets,
        volleyballOffsets: List<Int> = offsets,
        footballCupOffsets: List<Int> = offsets,
        clubKeys: Map<String, String> = emptyMap(),
    ): FlashFetch = coroutineScope {
        val jobs = buildList<Triple<Int, Int, SportKind>> {
            basketballOffsets.forEach { add(Triple(3, it, SportKind.BASKETBALL)) }
            volleyballOffsets.forEach { add(Triple(12, it, SportKind.VOLLEYBALL)) }
            footballCupOffsets.forEach { add(Triple(1, it, SportKind.FOOTBALL)) }
        }
        val results = mutableListOf<FlashFetch>()
        // Two feeds at a time: the football day feeds are megabytes of text and the TV swaps if all of them load at once.
        for (chunk in jobs.chunked(2)) {
            results += chunk.map { (sportId, offset, sport) ->
                async {
                    val url = "$FLASH_BASE/f_${sportId}_${offset}_3_en_1"
                    runCatching {
                        val text = readText(url)
                        if (sport == SportKind.FOOTBALL) {
                            val feed = FlashscoreScores.parseFootball(text, clubKeys)
                            FlashFetch(feed.cupMatches, feed.broadcasts)
                        } else {
                            FlashFetch(FlashscoreScores.parse(text, sport))
                        }
                    }
                        .onFailure { Log.w(TAG, "Flashscore $sportId/$offset failed: ${it.message}") }
                        .getOrDefault(FlashFetch())
                }
            }.awaitAll()
        }
        val broadcasts = HashMap<String, List<String>>()
        results.forEach { broadcasts.putAll(it.broadcasts) }
        FlashFetch(results.flatMap { it.matches }.distinctBy { it.id }, broadcasts)
    }

    private fun readText(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept-Encoding", "gzip")
            connection.setRequestProperty("Accept-Language", "tr-TR,tr;q=0.9,en;q=0.8")
            connection.setRequestProperty("User-Agent", BROWSER_UA)
            if (url.contains("flashscore")) {
                // The public match feeds need the site's build signature and referer, like the website's own calls.
                connection.setRequestProperty("x-fsign", "SW9D1eZo")
                connection.setRequestProperty("Referer", "https://www.flashscore.com/")
                connection.setRequestProperty("Accept", "*/*")
            } else {
                connection.setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            val stream = connection.inputStream
            val reader = if (connection.contentEncoding.equals("gzip", ignoreCase = true)) {
                GZIPInputStream(stream).bufferedReader(Charsets.UTF_8)
            } else {
                stream.bufferedReader(Charsets.UTF_8)
            }
            return reader.use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TAG = "ScoresClient"
        const val ESPN_BASE = "https://site.api.espn.com/apis/site/v2/sports/soccer/"
        const val FLASH_BASE = "https://local-global.flashscore.ninja/2/x/feed"
        const val TIMEOUT_MS = 8_000
        const val FLASH_TODAY_TTL_MS = 45_000L
        const val FLASH_SCHEDULE_TTL_MS = 60 * 60_000L
        const val BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        val LEAGUES = listOf(
            "tur.1" to "Süper Lig",
            "uefa.champions" to "UEFA Champions League",
            "uefa.europa" to "UEFA Europa League",
            "eng.1" to "Premier League",
            "esp.1" to "La Liga",
            "ita.1" to "Serie A",
            "ger.1" to "Bundesliga",
            "fra.1" to "Ligue 1",
        )
        val SCORE_LEAGUES = LEAGUES + listOf(
            "uefa.europa.conf" to "UEFA Conference League",
            "uefa.champions_qual" to "UEFA Champions League Qualifying",
            "uefa.europa_qual" to "UEFA Europa League Qualifying",
            "uefa.europa.conf_qual" to "UEFA Conference League Qualifying",
        )
        const val TURKISH_TEAMS_TTL_MS = 12 * 60 * 60_000L
        val MATCH_ORDER = compareBy<SportsMatch> { order(it.state) }
            .thenBy { if (it.state == MatchState.FINISHED) -it.kickoffMillis else it.kickoffMillis }
            .thenBy { it.league }

        fun order(state: MatchState): Int = when (state) {
            MatchState.LIVE -> 0
            MatchState.UPCOMING -> 1
            MatchState.FINISHED -> 2
        }
    }
}
