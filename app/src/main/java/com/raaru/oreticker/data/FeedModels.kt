package com.raaru.oreticker.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Decoders for the ticker feed's JSON (feed/feed.py is the producer of
 * record). Every field the app renders traces to a poller file or the
 * on-chain Board/Round read — there is no other data source, and no
 * defaults are invented for missing values: a field the feed does not
 * send stays null here and the surface renders absent.
 */

data class FeedMeta(
    val generatedAt: String?,
    val watermarkRound: Long?
)

data class LiveRound(
    val round: Long,
    val totalDeployedSol: Double,
    val deployedLamports: List<Long>,
    val minersPerTile: List<Long>,
    val countdownSecondsEst: Double,
    val slotsRemaining: Long,
    val currentSlot: Long,
    val endSlot: Long
)

data class SettledRound(
    val round: Long,
    val winnerTile: Int,
    val noEntropy: Boolean,
    val totalDeployedSol: Double,
    val totalMiners: Long,
    val motherlodeOre: Double,
    val topMiner: String?,
    val totalReturnedSol: Double,
    val deployedLamports: List<Long>,
    val minersPerTile: List<Long>,
    val collectedAt: String?
)

data class RoundFeed(
    val meta: FeedMeta,
    val live: LiveRound?,
    val liveUnavailableReason: String?,
    val settled: SettledRound?
)

data class Motherlode(
    val round: Long,
    val ore: Double,
    val winnerTile: Int,
    val totalMiners: Long,
    val totalDeployedSol: Double,
    val collectedAt: String?
)

data class MotherlodeFeed(
    val meta: FeedMeta,
    val latest: Motherlode?,
    val latestDetectedAt: String?,
    val history: List<Motherlode>,
    val historyCount: Int
)

data class WalletRound(
    val round: Long,
    val totalDeployedSol: Double,
    val tilesCovered: List<Int>,
    val rewardsOre: Double,
    val rewardsSol: Double,
    val collectedAt: String?
)

data class DeployEvent(
    val round: Long,
    val amountSol: Double,
    val squares: List<Int>,
    val blockTime: String?,
    val signature: String?
)

data class WalletFeed(
    val meta: FeedMeta,
    val address: String,
    val lifetimeDeployedSol: Double,
    val roundsInIndex: Long,
    val recentRounds: List<WalletRound>,
    val deployEvents: List<DeployEvent>,
    val indexReady: Boolean
)

object FeedJson {
    private fun meta(o: JSONObject): FeedMeta {
        val m = o.optJSONObject("meta") ?: return FeedMeta(null, null)
        val fresh = m.optJSONObject("freshness")
        return FeedMeta(
            generatedAt = m.optString("generated_at").ifEmpty { null },
            watermarkRound = fresh?.let { if (it.has("watermark_round") && !it.isNull("watermark_round")) it.getLong("watermark_round") else null }
        )
    }

    private fun longList(a: JSONArray?): List<Long> {
        if (a == null) return emptyList()
        return List(a.length()) { a.getLong(it) }
    }

    private fun intList(a: JSONArray?): List<Int> {
        if (a == null) return emptyList()
        return List(a.length()) { a.getInt(it) }
    }

    fun parseRoundFeed(o: JSONObject): RoundFeed {
        val liveObj = if (o.isNull("live")) null else o.optJSONObject("live")
        val live = liveObj?.let {
            LiveRound(
                round = it.getLong("round"),
                totalDeployedSol = it.getDouble("total_deployed_sol"),
                deployedLamports = longList(it.optJSONArray("deployed_lamports")),
                minersPerTile = longList(it.optJSONArray("miners_per_tile")),
                countdownSecondsEst = it.optDouble("countdown_seconds_est", 0.0),
                slotsRemaining = it.optLong("slots_remaining", 0),
                currentSlot = it.optLong("current_slot", 0),
                endSlot = it.optLong("end_slot", 0)
            )
        }
        val s = if (o.isNull("settled")) null else o.optJSONObject("settled")
        val settled = s?.let {
            SettledRound(
                round = it.getLong("round"),
                winnerTile = it.getInt("winner_tile"),
                noEntropy = it.optBoolean("no_entropy", false),
                totalDeployedSol = it.getDouble("total_deployed_sol"),
                totalMiners = it.getLong("total_miners"),
                motherlodeOre = it.optDouble("motherlode_ore", 0.0),
                topMiner = it.optString("top_miner").ifEmpty { null },
                totalReturnedSol = it.optDouble("total_returned_sol", 0.0),
                deployedLamports = longList(it.optJSONArray("deployed_lamports")),
                minersPerTile = longList(it.optJSONArray("miners_per_tile")),
                collectedAt = it.optString("collected_at").ifEmpty { null }
            )
        }
        return RoundFeed(
            meta = meta(o),
            live = live,
            liveUnavailableReason = if (o.isNull("live_unavailable_reason")) null
                else o.optString("live_unavailable_reason").ifEmpty { null },
            settled = settled
        )
    }

    private fun motherlode(o: JSONObject): Motherlode = Motherlode(
        round = o.getLong("round"),
        ore = o.optDouble("motherlode_ore", 0.0),
        winnerTile = o.optInt("winner_tile", -1),
        totalMiners = o.optLong("total_miners", 0),
        totalDeployedSol = o.optDouble("total_deployed_sol", 0.0),
        collectedAt = o.optString("collected_at").ifEmpty { null }
    )

    fun parseMotherlodeFeed(o: JSONObject): MotherlodeFeed {
        val alert = if (o.isNull("latest_alert")) null else o.optJSONObject("latest_alert")
        val histArr = o.optJSONArray("history")
        val history = if (histArr == null) emptyList()
            else List(histArr.length()) { motherlode(histArr.getJSONObject(it)) }
        return MotherlodeFeed(
            meta = meta(o),
            latest = alert?.let { motherlode(it) },
            latestDetectedAt = alert?.optString("detected_at")?.ifEmpty { null },
            history = history,
            historyCount = o.optInt("history_count", history.size)
        )
    }

    fun parseWalletFeed(o: JSONObject): WalletFeed {
        val roundsArr = o.optJSONArray("recent_rounds")
        val rounds = if (roundsArr == null) emptyList() else List(roundsArr.length()) {
            val r = roundsArr.getJSONObject(it)
            WalletRound(
                round = r.getLong("round"),
                totalDeployedSol = r.optDouble("total_deployed_sol", 0.0),
                tilesCovered = intList(r.optJSONArray("tiles_covered")),
                rewardsOre = r.optDouble("rewards_ore", 0.0),
                rewardsSol = r.optDouble("rewards_sol", 0.0),
                collectedAt = r.optString("collected_at").ifEmpty { null }
            )
        }
        val evArr = o.optJSONArray("deploy_events")
        val events = if (evArr == null) emptyList() else List(evArr.length()) {
            val e = evArr.getJSONObject(it)
            DeployEvent(
                round = e.getLong("round"),
                amountSol = e.optDouble("amount_sol", 0.0),
                squares = intList(e.optJSONArray("squares")),
                blockTime = e.optString("block_time").ifEmpty { null },
                signature = e.optString("signature").ifEmpty { null }
            )
        }
        return WalletFeed(
            meta = meta(o),
            address = o.getString("address"),
            lifetimeDeployedSol = o.optDouble("lifetime_deployed_sol", 0.0),
            roundsInIndex = o.optLong("rounds_in_index", 0),
            recentRounds = rounds,
            deployEvents = events,
            indexReady = o.optBoolean("index_ready", false)
        )
    }
}
