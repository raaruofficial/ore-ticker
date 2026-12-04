package com.raaru.oreticker.wallet

import android.net.Uri
import com.raaru.oreticker.util.Base58
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import com.solana.mobilewalletadapter.clientlib.ConnectionIdentity
import com.solana.mobilewalletadapter.clientlib.MobileWalletAdapter
import com.solana.mobilewalletadapter.clientlib.TransactionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Connect-only Mobile Wallet Adapter session.
 *
 * The ticker's whole wallet surface is the connect (authorize) itself:
 * the returned public key is used as a read lookup key against the feed,
 * and nothing is ever signed — the ticker places no deploys and moves
 * no funds (scope S3). The shape follows the estate's Ore Kingdom
 * wallet layer (same pinned clientlib 2.0.8): the single
 * [ActivityResultSender] is constructed in MainActivity and injected,
 * and the identity icon URI is RELATIVE ("favicon.ico"), resolved
 * against the identity URI — an absolute icon URI throws on transact
 * with a wallet present (estate note KFC-005, carried over).
 *
 * The connected address is kept in memory only. Nothing about the
 * wallet is persisted or sent anywhere except as the feed lookup key.
 */
sealed interface WalletState {
    data object Disconnected : WalletState
    data object Working : WalletState
    data class Connected(val publicKeyBase58: String) : WalletState
    data class Error(val message: String) : WalletState
}

class WalletConnect {
    private val adapter = MobileWalletAdapter(
        connectionIdentity = ConnectionIdentity(
            identityUri = Uri.parse("https://github.com/raaruofficial/ore-ticker"),
            iconUri = Uri.parse("favicon.ico"), // relative — resolves against identityUri
            identityName = "ORE Ticker"
        )
    )

    private val _state = MutableStateFlow<WalletState>(WalletState.Disconnected)
    val state: StateFlow<WalletState> = _state.asStateFlow()

    suspend fun connect(sender: ActivityResultSender): Result<String> =
        withContext(Dispatchers.IO) {
            _state.value = WalletState.Working
            try {
                when (val result = adapter.connect(sender)) {
                    is TransactionResult.Success -> {
                        val pubkey = result.authResult.accounts.firstOrNull()?.publicKey
                        if (pubkey == null) {
                            fail("Wallet returned no accounts")
                        } else {
                            val base58 = Base58.encode(pubkey)
                            _state.value = WalletState.Connected(base58)
                            Result.success(base58)
                        }
                    }
                    is TransactionResult.NoWalletFound ->
                        fail("No wallet app found on this device")
                    is TransactionResult.Failure ->
                        fail(result.e.message ?: "Wallet connection failed")
                }
            } catch (e: Exception) {
                fail(e.message ?: "Wallet connection failed")
            }
        }

    fun disconnect() {
        adapter.authToken = null
        _state.value = WalletState.Disconnected
    }

    private fun fail(message: String): Result<String> {
        _state.value = WalletState.Error(message)
        return Result.failure(IllegalStateException(message))
    }
}
