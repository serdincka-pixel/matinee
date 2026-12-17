package com.tcltv.sahne.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ScoresTest {

    private val json = """
        {
          "leagues": [{"name": "Turkish Super Lig"}],
          "events": [
            {
              "id": "100",
              "date": "2026-12-16T18:00Z",
              "status": {"displayClock": "63'", "type": {"state": "in", "shortDetail": "63'"}},
              "competitions": [{
                "competitors": [
                  {"homeAway": "home", "score": "2", "team": {"id": "432", "displayName": "Galatasaray", "abbreviation": "GAL", "logo": "https://a.espncdn.com/i/teamlogos/soccer/500/432.png"}},
                  {"homeAway": "away", "score": "1", "team": {"id": "436", "displayName": "Fenerbahçe", "abbreviation": "FEN"}}
                ]
              }]
            },
            {
              "id": "101",
              "date": "2026-12-20T17:00Z",
              "status": {"displayClock": "0'", "type": {"state": "pre", "shortDetail": "Scheduled"}},
              "competitions": [{
                "competitors": [
                  {"homeAway": "home", "score": "0", "team": {"id": "780", "displayName": "Amed SFK", "abbreviation": "AME"}},
                  {"homeAway": "away", "score": "0", "team": {"id": "789", "displayName": "Göztepe", "abbreviation": "GOZ"}}
                ]
              }]
            },
            {
              "id": "102",
              "date": "2026-12-15T17:00Z",
              "status": {"displayClock": "90'", "type": {"state": "post", "shortDetail": "FT"}},
              "competitions": [{
                "competitors": [
                  {"homeAway": "home", "score": "0", "team": {"id": "100", "displayName": "Beşiktaş", "abbreviation": "BJK"}},
                  {"homeAway": "away", "score": "0", "team": {"id": "101", "displayName": "Trabzonspor", "abbreviation": "TRA"}}
                ]
              }]
            }
          ]
        }
    """.trimIndent()

    @Test
    fun liveUpcomingAndFinishedMatchesAreParsed() {
        val matches = EspnScores.parse(json, "Fallback")
        assertEquals(3, matches.size)

        val live = matches[0]
        assertEquals("Turkish Super Lig", live.league)
        assertEquals(MatchState.LIVE, live.state)
        assertEquals("Galatasaray", live.home)
        assertEquals(2, live.homeScore)
        assertEquals(1, live.awayScore)
        assertEquals("63'", live.detail)
        assertEquals("GAL 2-1 FEN", live.ticker)
        assertEquals(Instant.parse("2026-12-16T18:00:00Z").toEpochMilli(), live.kickoffMillis)
        assertEquals("432", live.homeId)
        assertEquals("436", live.awayId)
        assertEquals(SportKind.FOOTBALL, live.sport)
        assertEquals("https://a.espncdn.com/i/teamlogos/soccer/500/432.png", live.homeLogo)
        assertNull(live.awayLogo)

        val upcoming = matches[1]
        assertEquals(MatchState.UPCOMING, upcoming.state)
        assertFalse(upcoming.hasScore)
        assertNull(upcoming.homeScore)
        assertEquals("AME - GOZ", upcoming.ticker)

        val finished = matches[2]
        assertEquals(MatchState.FINISHED, finished.state)
        assertTrue(finished.hasScore)
        assertEquals("FT", finished.detail)
    }

    @Test
    fun brokenOrEmptyPayloadsGiveNoMatches() {
        assertEquals(emptyList<SportsMatch>(), EspnScores.parse("not json", "L"))
        assertEquals(emptyList<SportsMatch>(), EspnScores.parse("{}", "L"))
        assertEquals(emptyList<SportsMatch>(), EspnScores.parse("""{"events":[]}""", "L"))
    }

    @Test
    fun followedTeamsNarrowTheMatchesAndAnEmptySelectionShowsAll() {
        val matches = EspnScores.parse(json, "Fallback")
        assertEquals(3, matches.size)
        assertEquals(matches, matches.forFavoriteTeams(emptySet()))
        assertEquals(listOf(matches[0]), matches.forFavoriteTeams(setOf("432")))
        assertEquals(listOf(matches[1]), matches.forFavoriteTeams(setOf("789")))
        assertTrue(matches.forFavoriteTeams(setOf("unknown")).isEmpty())
        assertEquals(listOf(matches[2]), matches.forFavoriteTeams(setOf("100", "bball:besiktas")))
    }

    @Test
    fun teamListsAreParsedSortedAndKeepTheirLeague() {
        val teamsJson = """
            {"sports":[{"leagues":[{"name":"Turkish Super Lig","teams":[
              {"team":{"id":"432","displayName":"Galatasaray"}},
              {"team":{"id":"436","displayName":"Fenerbahçe"}},
              {"team":{"id":"","displayName":"Broken"}}
            ]}]}]}
        """.trimIndent()
        val league = EspnScores.parseTeams(teamsJson, "Fallback")
        assertEquals(SportKind.FOOTBALL, league.sport)
        assertEquals("Turkish Super Lig", league.league)
        assertEquals(listOf(ScoreTeam("436", "Fenerbahçe"), ScoreTeam("432", "Galatasaray")).sortedBy { it.name.lowercase() }, league.teams)
        assertEquals(2, league.teams.size)
        assertEquals("Fallback", EspnScores.parseTeams("not json", "Fallback").league)
    }

    @Test
    fun missingLeagueNameFallsBackToTheRequestedLeague() {
        val one = """{"events":[{"id":"1","competitions":[{"competitors":[{"homeAway":"home","team":{"displayName":"A"}},{"homeAway":"away","team":{"displayName":"B"}}]}]}]}"""
        val matches = EspnScores.parse(one, "Premier League")
        assertEquals(1, matches.size)
        assertEquals("Premier League", matches[0].league)
        assertEquals("A - B", matches[0].ticker)
    }

    @Test
    fun flashscoreBasketballKeepsOnlyBesiktasMatches() {
        // Blocks are separated by ~, fields by ¬ and key/value by ÷, exactly as the public feed delivers them.
        val feed = listOf(
            "SA\u00f73\u00ac",
            "ZA\u00f7EUROPE: Euroleague\u00acZEE\u00f7abc\u00ac",
            "AA\u00f7match1\u00acAD\u00f71797440400\u00acAB\u00f73\u00acAE\u00f7Besiktas\u00acAF\u00f7Olimpia Milano\u00acAG\u00f777\u00acAH\u00f784\u00acWM\u00f7BES\u00acWN\u00f7OLI\u00acOA\u00f7home.png\u00acOB\u00f7away.png\u00acAL\u00f7{\"1\":[{\"BN\":\"Arena Premium 1 (Bih)\"},{\"BN\":\"S Sport (Tur)\"},{\"BN\":\"S Sport Plus (Tur)\"}]}\u00ac",
            "AA\u00f7match2\u00acAD\u00f71797440400\u00acAB\u00f73\u00acAE\u00f7Real Madrid\u00acAF\u00f7Barcelona\u00acAG\u00f790\u00acAH\u00f788\u00ac",
            "ZA\u00f7TURKEY: Basketbol S\u00fcper Ligi\u00ac",
            "AA\u00f7match3\u00acAD\u00f71797520000\u00acAB\u00f71\u00acAE\u00f7Esenler Erokspor\u00acAF\u00f7Besiktas\u00acAG\u00f70\u00acAH\u00f70\u00acWM\u00f7ERO\u00acWN\u00f7BES\u00ac",
            "AA\u00f7match4\u00acAD\u00f71797520000\u00acAB\u00f71\u00acAE\u00f7Melikgazi Kayseri W\u00acAF\u00f7Besiktas W\u00acAG\u00f70\u00acAH\u00f70\u00acWM\u00f7KAY\u00acWN\u00f7BES\u00ac",
        ).joinToString("~")
        val matches = FlashscoreScores.parse(feed, SportKind.BASKETBALL)

        assertEquals(2, matches.size)
        val played = matches[0]
        assertEquals(SportKind.BASKETBALL, played.sport)
        assertEquals("EuroLeague", played.league)
        assertEquals(BESIKTAS_BASKETBALL_ID, played.homeId)
        assertEquals(77, played.homeScore)
        assertEquals(84, played.awayScore)
        assertEquals(MatchState.FINISHED, played.state)
        assertEquals("BJK 77-84 OLI", played.ticker)
        assertEquals("https://static.flashscore.com/res/image/data/home.png", played.homeLogo)
        assertEquals("https://static.flashscore.com/res/image/data/away.png", played.awayLogo)
        assertEquals(listOf("S Sport", "S Sport Plus"), played.broadcasters)

        val upcoming = matches[1]
        assertEquals("Basketbol Süper Ligi", upcoming.league)
        assertEquals(BESIKTAS_BASKETBALL_ID, upcoming.awayId)
        assertEquals(MatchState.UPCOMING, upcoming.state)
        assertFalse(upcoming.hasScore)
        assertTrue(BESIKTAS_BASKETBALL_ID in DEFAULT_FAVORITE_TEAMS)
    }

    @Test
    fun flashscoreLiveBasketballMatchShowsRunningScore() {
        val feed = listOf(
            "SA\u00f73\u00ac",
            "ZA\u00f7EUROPE: Euroleague\u00acZEE\u00f7abc\u00ac",
            "AA\u00f7live1\u00acAD\u00f71797622200\u00acAB\u00f72\u00acAE\u00f7Crvena Zvezda Meridianbet\u00acAF\u00f7Besiktas\u00acAG\u00f778\u00acAH\u00f780\u00acWM\u00f7CRV\u00acWN\u00f7BES\u00acOA\u00f7home.png\u00acOB\u00f7away.png\u00ac",
        ).joinToString("~")
        val live = FlashscoreScores.parse(feed, SportKind.BASKETBALL).single()

        assertEquals(MatchState.LIVE, live.state)
        assertEquals(BESIKTAS_BASKETBALL_ID, live.awayId)
        assertEquals(78, live.homeScore)
        assertEquals(80, live.awayScore)
        assertTrue(live.hasScore)
        assertEquals("CRV 78-80 BJK", live.ticker)
    }

    @Test
    fun flashscoreVolleyballKeepsOnlyTurkiyeWomensMatches() {
        val feed = listOf(
            "SA\u00f712\u00ac",
            "ZA\u00f7WORLD: Nations League Women\u00acZEE\u00f7v1\u00ac",
            "AA\u00f7volley1\u00acAD\u00f71797440400\u00acAB\u00f73\u00acAE\u00f7Turkey\u00acAF\u00f7Brazil\u00acAG\u00f73\u00acAH\u00f71\u00acWM\u00f7TUR\u00acWN\u00f7BRA\u00ac",
            "AA\u00f7volley2\u00acAD\u00f71797440400\u00acAB\u00f73\u00acAE\u00f7Italy\u00acAF\u00f7Poland\u00acAG\u00f73\u00acAH\u00f72\u00ac",
            "AA\u00f7volley3\u00acAD\u00f71797600000\u00acAB\u00f71\u00acAE\u00f7Italy\u00acAF\u00f7Turkey\u00acAG\u00f70\u00acAH\u00f70\u00acWM\u00f7ITA\u00acWN\u00f7TUR\u00ac",
            "ZA\u00f7WORLD: Nations League\u00ac",
            "AA\u00f7men1\u00acAD\u00f71797440400\u00acAB\u00f73\u00acAE\u00f7Turkey\u00acAF\u00f7Japan\u00acAG\u00f73\u00acAH\u00f72\u00ac",
        ).joinToString("~")
        val matches = FlashscoreScores.parse(feed, SportKind.VOLLEYBALL)

        assertEquals(2, matches.size)
        val played = matches[0]
        assertEquals(SportKind.VOLLEYBALL, played.sport)
        assertEquals("Voleybol Milletler Ligi", played.league)
        assertEquals("Turkey", played.home)
        assertEquals(TURKEY_WOMEN_VOLLEYBALL_ID, played.homeId)
        assertEquals(MatchState.FINISHED, played.state)
        assertEquals("TUR 3-1 BRA", played.ticker)

        val upcoming = matches[1]
        assertEquals(TURKEY_WOMEN_VOLLEYBALL_ID, upcoming.awayId)
        assertEquals(MatchState.UPCOMING, upcoming.state)
        assertFalse(upcoming.hasScore)
        assertTrue(TURKEY_WOMEN_VOLLEYBALL_ID in DEFAULT_FAVORITE_TEAMS)
    }

    @Test
    fun turkishClubsInEuropeAreFollowedWithTheEuropeOption() {
        val europeJson = """
            {"leagues":[{"name":"UEFA Conference League"}],
             "events":[{"id":"900","date":"2026-12-17T20:00Z",
               "status":{"displayClock":"45'","type":{"state":"in","shortDetail":"45'"}},
               "competitions":[{"competitors":[
                 {"homeAway":"home","score":"1","team":{"id":"2290","displayName":"Red Star Belgrade","abbreviation":"RSB"}},
                 {"homeAway":"away","score":"1","team":{"id":"997","displayName":"Trabzonspor","abbreviation":"TRAB"}}
               ]}]}]}
        """.trimIndent()
        val match = EspnScores.parse(europeJson, "UEFA Conference League", setOf("997")).single()
        assertTrue(match.turkishEuropean)
        val europeFavorites = setOf(TURKISH_TEAMS_EUROPE_ID)
        assertEquals(listOf(match), listOf(match).forFavoriteTeams(europeFavorites))
        assertTrue(listOf(match).forFavoriteTeams(setOf(BESIKTAS_FOOTBALL_ID)).isEmpty())
        assertTrue(TURKISH_TEAMS_EUROPE_ID in DEFAULT_FAVORITE_TEAMS)

        val leagueJson = europeJson.replace("UEFA Conference League", "Turkish Super Lig")
        val leagueMatch = EspnScores.parse(leagueJson, "Süper Lig", setOf("997")).single()
        assertFalse(leagueMatch.turkishEuropean)
        assertTrue(listOf(leagueMatch).forFavoriteTeams(europeFavorites).isEmpty())
    }

    @Test
    fun turkishCupMatchesIncludeBesiktasAndMapClubIds() {
        val feed = listOf(
            "SA\u00f71\u00ac",
            "ZA\u00f7TURKEY: Super Lig\u00acZEE\u00f7sl\u00ac",
            "AA\u00f7league1\u00acAD\u00f71797613200\u00acAB\u00f71\u00acAE\u00f7Kasimpasa\u00acAF\u00f7Fenerbahce\u00ac",
            "ZA\u00f7TURKEY: Turkish Cup - Qualification\u00acZEE\u00f7cup1\u00ac",
            "AA\u00f7cup1\u00acAD\u00f71797939000\u00acAB\u00f71\u00acAE\u00f7Konyaspor\u00acAF\u00f7Umraniyespor\u00acWM\u00f7KON\u00acWN\u00f7UMR\u00ac",
            "AA\u00f7cup2\u00acAD\u00f71797943900\u00acAB\u00f72\u00acAE\u00f7Besiktas\u00acAF\u00f7Galatasaray\u00acAG\u00f72\u00acAH\u00f71\u00acWM\u00f7BES\u00acWN\u00f7GAL\u00acOA\u00f7h.png\u00acOB\u00f7a.png\u00acAL\u00f7{\"1\":[{\"BN\":\"ATV (Tur)\"}]}\u00ac",
        ).joinToString("~")
        val keys = mapOf(clubKey("Konyaspor") to "7648", clubKey("Galatasaray") to "432")
        val matches = FlashscoreScores.parseTurkishCup(feed, keys)
        assertEquals(2, matches.size)

        val cup = matches.first { it.home == "Besiktas" }
        assertEquals(SportKind.FOOTBALL, cup.sport)
        assertEquals("Türkiye Kupası - Eleme", cup.league)
        assertEquals(BESIKTAS_FOOTBALL_ID, cup.homeId)
        assertEquals("432", cup.awayId)
        assertEquals(2, cup.homeScore)
        assertEquals(1, cup.awayScore)
        assertEquals(MatchState.LIVE, cup.state)
        assertEquals("BJK 2-1 GAL", cup.ticker)
        assertEquals("https://static.flashscore.com/res/image/data/h.png", cup.homeLogo)
        assertEquals(listOf("ATV"), cup.broadcasters)
        assertEquals(listOf(cup), listOf(cup).forFavoriteTeams(setOf(BESIKTAS_FOOTBALL_ID)))

        val other = matches.first { it.home == "Konyaspor" }
        assertEquals("7648", other.homeId)
        assertTrue(listOf(other).forFavoriteTeams(setOf(BESIKTAS_FOOTBALL_ID)).isEmpty())
        assertFalse(other.homeId == BESIKTAS_FOOTBALL_ID)
    }

    @Test
    fun footballFeedsCarryTurkishBroadcastersForEspnFixtures() {
        val feedText = listOf(
            "ZA\u00f7TURKEY: Super Lig\u00acZEE\u00f7sl\u00ac",
            "AA\u00f7s1\u00acAD\u00f71797782400\u00acAB\u00f71\u00acAE\u00f7Besiktas\u00acAF\u00f7Rizespor\u00acAL\u00f7{\"1\":[{\"BN\":\"beIN Connect (Tur)\"},{\"BN\":\"beIN Sports 1 (Tur)\"},{\"BN\":\"Digiturk (Tur)\"}]}\u00ac",
            "ZA\u00f7EUROPE: Conference League - League phase\u00acZEE\u00f7cl\u00ac",
            "AA\u00f7e1\u00acAD\u00f71797537600\u00acAB\u00f71\u00acAE\u00f7Crvena zvezda\u00acAF\u00f7Trabzonspor\u00acAL\u00f7{\"1\":[{\"BN\":\"Paramount+ (USA)\"},{\"BN\":\"TRT 1 (Tur)\"},{\"BN\":\"Tabii (Tur)\"}]}\u00ac",
        ).joinToString("~")
        val keys = mapOf(clubKey("Besiktas") to "1895", clubKey("Rizespor") to "7656", clubKey("Trabzonspor") to "997")
        val feed = FlashscoreScores.parseFootball(feedText, keys)

        assertTrue(feed.cupMatches.isEmpty())
        assertEquals(listOf("beIN Connect", "beIN Sports 1", "Digiturk"), feed.broadcasts["besiktas|1797782400"])
        assertEquals(listOf("TRT 1", "Tabii"), feed.broadcasts["trabzon|1797537600"])
    }

    @Test
    fun espnFallbackBroadcastsAreParsed() {
        val one = """
            {"leagues":[{"name":"UEFA Conference League"}],
             "events":[{"id":"901","date":"2026-12-17T20:00Z",
               "status":{"displayClock":"0'","type":{"state":"pre","shortDetail":"Scheduled"}},
               "competitions":[{"broadcasts":[{"names":["Paramount+","Paramount+"]}],
                 "competitors":[
                   {"homeAway":"home","team":{"id":"2290","displayName":"Red Star Belgrade","abbreviation":"RSB"}},
                   {"homeAway":"away","team":{"id":"997","displayName":"Trabzonspor","abbreviation":"TRAB"}}
                 ]}]}]}
        """.trimIndent()
        val match = EspnScores.parse(one, "UEFA Conference League", setOf("997")).single()
        assertEquals(listOf("Paramount+"), match.broadcasters)
    }

    @Test
    fun clubKeysMatchSponsorAndSuffixVariants() {
        assertEquals("besiktas", clubKey("Beşiktaş"))
        assertEquals("rize", clubKey("Caykur Rizespor"))
        assertEquals("rize", clubKey("Rizespor"))
        assertEquals("erzurum", clubKey("Erzurum BB"))
        assertEquals("erzurum", clubKey("Erzurumspor"))
        assertEquals("basaksehir", clubKey("Istanbul Basaksehir"))
        assertEquals("basaksehir", clubKey("Basaksehir"))
        assertEquals("corum", clubKey("Çorum FK"))
        assertEquals("corum", clubKey("Corum"))
    }
}
