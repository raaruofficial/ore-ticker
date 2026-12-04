package com.raaru.oreticker

import com.raaru.oreticker.data.FeedJson
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Decoder tests against payload shapes captured from the real feed
 * (feed.py, round 496554 era) — trimmed copies of live output, so the
 * parsers are proven against what the feed actually sends.
 */
class FeedJsonTest {

    private val roundJson = """
        {"meta":{"generated_at":"2026-12-04T02:59:09+00:00",
                 "freshness":{"watermark_round":496552,"watermark_updated_at":"2026-12-04T02:57:53+00:00"}},
         "live":{"round":496554,"total_deployed_sol":4.130280437,
                 "deployed_lamports":[156181152,170447237],
                 "miners_per_tile":[130,127],
                 "countdown_seconds_est":56.4,"slots_remaining":141,
                 "current_slot":477214431,"end_slot":477214572},
         "live_unavailable_reason":null,
         "settled":{"round":496553,"winner_tile":2,"no_entropy":false,
                    "total_deployed_sol":8.9,"total_miners":168,
                    "motherlode_ore":0.0,"top_miner":"CEJkxfAMDdCZu3Ei6fgFXRjzfGSBV6YQ5FK2ev7TywFw",
                    "total_returned_sol":8.02,
                    "deployed_lamports":[360064166],"miners_per_tile":[156],
                    "collected_at":"2026-12-04T02:58:00+00:00"}}
    """.trimIndent()

    @Test
    fun parsesRoundFeed() {
        val feed = FeedJson.parseRoundFeed(JSONObject(roundJson))
        assertEquals(496552L, feed.meta.watermarkRound)
        assertNotNull(feed.live)
        assertEquals(496554L, feed.live!!.round)
        assertEquals(141L, feed.live!!.slotsRemaining)
        assertNotNull(feed.settled)
        assertEquals(2, feed.settled!!.winnerTile)
        assertNull(feed.liveUnavailableReason)
    }

    @Test
    fun parsesLiveUnavailable() {
        val o = JSONObject(roundJson)
        o.put("live", JSONObject.NULL)
        o.put("live_unavailable_reason", "URLError: boom")
        val feed = FeedJson.parseRoundFeed(o)
        assertNull(feed.live)
        assertEquals("URLError: boom", feed.liveUnavailableReason)
    }

    @Test
    fun parsesMotherlodes() {
        val o = JSONObject(
            """{"meta":{},
               "latest_alert":{"round":496499,"motherlode_ore":24.2,"winner_tile":23,
                               "total_miners":169,"total_deployed_sol":9.062886161,
                               "collected_at":"2026-12-04T01:46:50+00:00",
                               "detected_at":"2026-12-04T01:47:37+00:00"},
               "history":[{"round":496499,"motherlode_ore":24.2,"winner_tile":23,
                           "total_miners":169,"total_deployed_sol":9.06,
                           "collected_at":"2026-12-04T01:46:50+00:00"}],
               "history_count":99}"""
        )
        val feed = FeedJson.parseMotherlodeFeed(o)
        assertEquals(24.2, feed.latest!!.ore, 0.001)
        assertEquals(99, feed.historyCount)
        assertTrue(feed.history.isNotEmpty())
    }

    @Test
    fun parsesWallet() {
        val o = JSONObject(
            """{"address":"CEJkxfAMDdCZu3Ei6fgFXRjzfGSBV6YQ5FK2ev7TywFw",
               "lifetime_deployed_sol":339.56,"rounds_in_index":868,
               "recent_rounds":[{"round":496519,"total_deployed_sol":0.01,
                                 "tiles_covered":[0,1,2],"rewards_ore":0.5,
                                 "rewards_sol":0.0,"collected_at":"2026-12-04T02:14:00+00:00"}],
               "deploy_events":[{"round":496519,"amount_sol":0.01,"squares":[0,1,2],
                                 "block_time":"2026-12-04T02:14:24+00:00","signature":"abc"}],
               "index_ready":true,"meta":{}}"""
        )
        val w = FeedJson.parseWalletFeed(o)
        assertEquals(339.56, w.lifetimeDeployedSol, 0.001)
        assertEquals(1, w.recentRounds.size)
        assertEquals(listOf(0, 1, 2), w.recentRounds[0].tilesCovered)
        assertEquals(1, w.deployEvents.size)
    }
}
