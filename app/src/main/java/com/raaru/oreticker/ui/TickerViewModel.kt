package com.raaru.oreticker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raaru.oreticker.data.FeedClient
import com.raaru.oreticker.data.MotherlodeFeed
import com.raaru.oreticker.data.RoundFeed
import com.raaru.oreticker.data.WalletFeed
import com.raaru.oreticker.data.WalletNotFoundException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** One screen's load state. Errors render inline on the surface
 *  (Material 3 cards/text) — the app has no toast system, hand-rolled
 *  or otherwise, per the estate UI discipline. */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Ready<T>(val value: T) : LoadState<T>
    data class Failed(val message: String) : LoadState<Nothing>
}

class TickerViewModel(private val feed: FeedClient = FeedClient()) : ViewModel() {

    private val _round = MutableStateFlow<LoadState<RoundFeed>>(LoadState.Loading)
    val round: StateFlow<LoadState<RoundFeed>> = _round.asStateFlow()

    private val _motherlodes = MutableStateFlow<LoadState<MotherlodeFeed>>(LoadState.Loading)
    val motherlodes: StateFlow<LoadState<MotherlodeFeed>> = _motherlodes.asStateFlow()

    private val _wallet = MutableStateFlow<LoadState<WalletFeed>?>(null)
    val wallet: StateFlow<LoadState<WalletFeed>?> = _wallet.asStateFlow()

    private var pollJob: Job? = null

    /** Poll the round feed while the live screen is visible. Rounds
     *  settle roughly every 65–70 s; a 15 s poll keeps the countdown
     *  honest without hammering the feed. */
    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (isActive) {
                refreshRound()
                delay(15_000)
            }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    suspend fun refreshRound() {
        try {
            _round.value = LoadState.Ready(feed.round())
        } catch (e: Exception) {
            if (_round.value !is LoadState.Ready) {
                _round.value = LoadState.Failed(e.message ?: "Feed unreachable")
            }
        }
    }

    fun refreshMotherlodes() {
        viewModelScope.launch {
            try {
                _motherlodes.value = LoadState.Ready(feed.motherlodes())
            } catch (e: Exception) {
                if (_motherlodes.value !is LoadState.Ready) {
                    _motherlodes.value = LoadState.Failed(e.message ?: "Feed unreachable")
                }
            }
        }
    }

    fun loadWallet(address: String) {
        _wallet.value = LoadState.Loading
        viewModelScope.launch {
            try {
                _wallet.value = LoadState.Ready(feed.wallet(address))
            } catch (e: WalletNotFoundException) {
                _wallet.value = LoadState.Failed(
                    "This wallet has no deploys in the ORE census yet."
                )
            } catch (e: Exception) {
                _wallet.value = LoadState.Failed(e.message ?: "Feed unreachable")
            }
        }
    }

    fun clearWallet() {
        _wallet.value = null
    }
}
