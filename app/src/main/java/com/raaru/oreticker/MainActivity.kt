package com.raaru.oreticker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.raaru.oreticker.ui.TickerApp
import com.raaru.oreticker.ui.TickerViewModel
import com.raaru.oreticker.ui.theme.OreTickerTheme
import com.raaru.oreticker.wallet.WalletConnect
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender

/**
 * Single-activity Compose host. The one [ActivityResultSender] is
 * constructed here in onCreate and injected into the wallet layer —
 * the estate pattern (Ore Kingdom KFC-001): the wallet class never
 * constructs its own.
 */
class MainActivity : ComponentActivity() {

    private lateinit var walletSender: ActivityResultSender
    private val walletConnect = WalletConnect()
    private val viewModel: TickerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        walletSender = ActivityResultSender(this)
        setContent {
            OreTickerTheme {
                TickerApp(viewModel, walletConnect, walletSender)
            }
        }
    }
}
