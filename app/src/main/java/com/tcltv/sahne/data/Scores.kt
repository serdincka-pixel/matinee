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
import java.time.Instant
import java.util.Locale

enum class SportKind { FOOTBALL, BASKETBALL, VOLLEYBALL }

enum class MatchState { LIVE, UPCOMING, FINISHED }

const val BESIKTAS_FOOTBALL_ID = "1895"
const val BESIKTAS_BASKETBALL_ID = "bball:besiktas"
const val TURKEY_WOMEN_VOLLEYBALL_ID = "volley:8632"

/** Team ids the scores follow until the user picks their own. Beşiktaş football and basketball, Türkiye women's volleyball. */
val DEFAULT_FAVORITE_TEAMS: Set<String> = setOf(BESIKTAS_FOOTBALL_ID, BESIKTAS_BASKETBALL_ID, TURKEY_WOMEN_VOLLEYBALL_ID)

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
    if (favorites.isEmpty()) this else filter { it.homeId in favorites || it.awayId in favorites }

/** Reads the scoreboard JSON the public ESPN site API returns for football. */
internal object EspnScores {

    fun parse(json: String, fallbackLeague: String): List<SportsMatch> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val league = root.optJSONArray("leagues")?.optJSONObject(0)?.optString("name")?.takeIf { it.isNotBlank() } ?: fallbackLeague
        val events = root.optJSONArray("events") ?: return emptyList()
        return (0 until events.length()).mapNotNull { index ->
            val event = events.optJSONObject(index) ?: return@mapNotNull null
            parseEvent(event, league)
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

    private fun parseEvent(event: JSONObject, league: String): SportsMatch? {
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
        return SportsMatch(
            id = id,
            sport = SportKind.FOOTBALL,
            league = league,
            home = homeName,
            away = awayName,
            homeId = home.optJSONObject("team")?.optString("id")?.takeIf { it.isNotBlank() } ?: home.optString("id"),
            awayId = away.optJSONObject("team")?.optString("id")?.takeIf { it.isNotBlank() } ?: away.optString("id"),
            homeAbbr = abbr(home) ?: homeName.take(3).uppercase(),
            awayAbbr = abbr(away) ?: awayName.take(3).uppercase(),
            homeScore = homeScore,
            awayScore = awayScore,
            state = state,
            detail = detail,
            kickoffMillis = runCatching { Instant.parse(event.optString("date")).toEpochMilli() }.getOrDefault(0L),
            homeLogo = logo(home),
            awayLogo = logo(away),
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
        val matches = mutableListOf<SportsMatch>()
        for (block in text.split('~')) {
            val fields = HashMap<String, String>()
            for (item in block.split('¬')) {
                val at = item.indexOf('÷')
                if (at > 0) fields[item.substring(0, at)] = item.substring(at + 1)
            }
            fields["ZA"]?.takeIf { it.isNotBlank() }?.let { league = it }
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
                    )
                }
                SportKind.FOOTBALL -> Unit
            }
        }
        return matches
    }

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

    @Volatile
    private var flashTodayCache: List<SportsMatch>? = null
    private var flashTodayAt = 0L
    @Volatile
    private var flashScheduleCache: List<SportsMatch>? = null
    private var flashScheduleAt = 0L

    suspend fun today(): List<SportsMatch> = withContext(Dispatchers.IO) {
        coroutineScope {
            val football = LEAGUES.map { (slug, name) ->
                async {
                    try {
                        EspnScores.parse(readText("$ESPN_BASE$slug/scoreboard"), name)
                    } catch (e: IOException) {
                        emptyList()
                    } catch (e: JSONException) {
                        emptyList()
                    }
                }
            }
            val today = async { fetchFlashToday() }
            val schedule = async { fetchFlashSchedule() }
            (football.awaitAll().flatten() + today.await() + schedule.await())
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
                LeagueTeams(SportKind.BASKETBALL, "Basketbol", listOf(ScoreTeam(BESIKTAS_BASKETBALL_ID, "Beşiktaş Fuzul"))),
                LeagueTeams(
                    SportKind.VOLLEYBALL,
                    "Voleybol",
                    listOf(ScoreTeam(TURKEY_WOMEN_VOLLEYBALL_ID, "Türkiye Kadın Millî Takımı")),
                ),
            )
        }
    }

    private suspend fun fetchFlashToday(): List<SportsMatch> {
        val now = System.currentTimeMillis()
        flashTodayCache?.let { if (now - flashTodayAt < FLASH_TODAY_TTL_MS) return it }
        val matches = fetchFlash(offsets = listOf(0))
        flashTodayCache = matches
        flashTodayAt = now
        return matches
    }

    /** Recent results and the next few days' fixtures, so a followed team's card isn't empty between match days. */
    private suspend fun fetchFlashSchedule(): List<SportsMatch> {
        val now = System.currentTimeMillis()
        flashScheduleCache?.let { if (now - flashScheduleAt < FLASH_SCHEDULE_TTL_MS) return it }
        val basketball = listOf(-1, 1, 2, 3, 4, 5)
        val volleyball = listOf(-1, 1, 2, 3)
        val matches = fetchFlash(basketballOffsets = basketball, volleyballOffsets = volleyball)
        flashScheduleCache = matches
        flashScheduleAt = now
        return matches
    }

    private suspend fun fetchFlash(
        offsets: List<Int> = emptyList(),
        basketballOffsets: List<Int> = offsets,
        volleyballOffsets: List<Int> = offsets,
    ): List<SportsMatch> = coroutineScope {
        val jobs = buildList<Triple<Int, Int, SportKind>> {
            basketballOffsets.forEach { add(Triple(3, it, SportKind.BASKETBALL)) }
            volleyballOffsets.forEach { add(Triple(12, it, SportKind.VOLLEYBALL)) }
        }
        jobs.map { (sportId, offset, sport) ->
            async {
                val url = "$FLASH_BASE/f_${sportId}_${offset}_3_en_1"
                runCatching {
                    FlashscoreScores.parse(readText(url), sport)
                }
                    .onFailure { Log.w(TAG, "Flashscore $sportId/$offset failed: ${it.message}") }
                    .getOrDefault(emptyList())
            }
        }.awaitAll().flatten().distinctBy { it.id }
    }

    private fun readText(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept-Encoding", "identity")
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
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TAG = "ScoresClient"
        const val ESPN_BASE = "https://site.api.espn.com/apis/site/v2/sports/soccer/"
        const val FLASH_BASE = "https://local-global.flashscore.ninja/2/x/feed"
        const val TIMEOUT_MS = 8_000
        const val FLASH_TODAY_TTL_MS = 120_000L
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
