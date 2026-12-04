package com.raaru.oreticker.data

import com.raaru.oreticker.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** The feed answered 404 wallet_not_in_census for this address. */
class WalletNotFoundException(val address: String) :
    Exception("Wallet not in the ORE census yet")

/**
 * Thin read-only client for the ticker feed. Plain HttpURLConnection —
 * the payloads are a few KB of JSON per round and the app has no other
 * network job; no HTTP library is imported for a solved-by-the-platform
 * problem. All calls are GETs; the client cannot write anything.
 */
class FeedClient(private val baseUrl: String = BuildConfig.FEED_URL) {

    private suspend fun getJson(path: String): JSONObject = withContext(Dispatchers.IO) {
        val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code == 404 && path.startsWith("/v1/wallet/")) {
                throw WalletNotFoundException(path.removePrefix("/v1/wallet/"))
            }
            if (code !in 200..299) throw IllegalStateException("feed HTTP $code")
            JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    suspend fun round(): RoundFeed = FeedJson.parseRoundFeed(getJson("/v1/round"))

    suspend fun motherlodes(): MotherlodeFeed =
        FeedJson.parseMotherlodeFeed(getJson("/v1/motherlodes"))

    suspend fun wallet(address: String): WalletFeed =
        FeedJson.parseWalletFeed(getJson("/v1/wallet/$address"))
}
