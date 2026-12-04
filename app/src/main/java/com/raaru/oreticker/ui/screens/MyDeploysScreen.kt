package com.raaru.oreticker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.raaru.oreticker.ui.LoadState
import com.raaru.oreticker.ui.TickerViewModel
import com.raaru.oreticker.ui.components.FreshnessLine
import com.raaru.oreticker.ui.components.RaisedCard
import com.raaru.oreticker.ui.components.SectionTitle
import com.raaru.oreticker.ui.components.fmtOre
import com.raaru.oreticker.ui.components.fmtSol
import com.raaru.oreticker.ui.theme.OnOreFaint
import com.raaru.oreticker.ui.theme.OnOreMuted
import com.raaru.oreticker.ui.theme.tnum
import com.raaru.oreticker.wallet.WalletConnect
import com.raaru.oreticker.wallet.WalletState
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import kotlinx.coroutines.launch

/**
 * S3 — My deploys. Connect is the only wallet interaction: the address
 * becomes a read lookup key against the feed and nothing is signed.
 * The ticker never offers to place a deploy (scope §1) — deploying
 * stays in Ore Kingdom / the user's own miner.
 */
@Composable
fun MyDeploysScreen(
    vm: TickerViewModel,
    wallet: WalletConnect,
    sender: ActivityResultSender
) {
    val walletState by wallet.state.collectAsState()
    val feedState by vm.wallet.collectAsState()
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("My Deploys", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))

        when (val ws = walletState) {
            is WalletState.Disconnected, is WalletState.Error -> {
                RaisedCard {
                    Column {
                        SectionTitle("Your wallet, your record")
                        Text(
                            "Connect your wallet to see your own ORE deploy " +
                                "history — every round, tile, and reward the " +
                                "census holds for you. Read-only: connecting " +
                                "signs nothing and moves nothing.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnOreMuted
                        )
                        if (ws is WalletState.Error) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                ws.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            scope.launch {
                                wallet.connect(sender).onSuccess { vm.loadWallet(it) }
                            }
                        }) { Text("Connect wallet") }
                    }
                }
            }
            is WalletState.Working -> CircularProgressIndicator()
            is WalletState.Connected -> {
                RaisedCard {
                    Column {
                        SectionTitle("Connected")
                        Text(
                            ws.publicKeyBase58,
                            style = MaterialTheme.typography.bodySmall.tnum(),
                            color = OnOreMuted
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            wallet.disconnect()
                            vm.clearWallet()
                        }) { Text("Disconnect") }
                    }
                }
                Spacer(Modifier.height(16.dp))
                when (val fs = feedState) {
                    null, is LoadState.Loading -> CircularProgressIndicator()
                    is LoadState.Failed -> RaisedCard {
                        Text(fs.message, style = MaterialTheme.typography.bodyMedium, color = OnOreMuted)
                    }
                    is LoadState.Ready -> {
                        val w = fs.value
                        Row {
                            Column(Modifier.weight(1f)) {
                                Text("Lifetime deployed", style = MaterialTheme.typography.bodySmall, color = OnOreFaint)
                                Text("${fmtSol(w.lifetimeDeployedSol)} SOL", style = MaterialTheme.typography.titleLarge.tnum())
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Rounds on record", style = MaterialTheme.typography.bodySmall, color = OnOreFaint)
                                Text("${w.roundsInIndex}", style = MaterialTheme.typography.titleLarge.tnum())
                            }
                        }
                        if (!w.indexReady) {
                            Text(
                                "The census index is still warming up — older rounds may not show yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnOreFaint,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        SectionTitle("Recent rounds")
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 8.dp)
                        ) {
                            items(w.recentRounds, key = { it.round }) { r ->
                                RaisedCard {
                                    Column {
                                        Row {
                                            Text(
                                                "Round ${r.round}",
                                                style = MaterialTheme.typography.titleSmall.tnum(),
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                "${fmtSol(r.totalDeployedSol)} SOL",
                                                style = MaterialTheme.typography.titleSmall.tnum()
                                            )
                                        }
                                        Text(
                                            "${r.tilesCovered.size} tiles · rewards ${fmtOre(r.rewardsOre)} ORE" +
                                                if (r.rewardsSol > 0) " · ${fmtSol(r.rewardsSol)} SOL" else "",
                                            style = MaterialTheme.typography.bodySmall.tnum(),
                                            color = OnOreMuted
                                        )
                                    }
                                }
                            }
                        }
                        FreshnessLine(w.meta.watermarkRound, "Your census record, read-only.")
                    }
                }
            }
        }
    }
}
