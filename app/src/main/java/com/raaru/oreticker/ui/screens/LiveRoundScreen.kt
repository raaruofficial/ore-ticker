package com.raaru.oreticker.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.raaru.oreticker.BuildConfig
import com.raaru.oreticker.ui.LoadState
import com.raaru.oreticker.ui.TickerViewModel
import com.raaru.oreticker.ui.components.FreshnessLine
import com.raaru.oreticker.ui.components.RaisedCard
import com.raaru.oreticker.ui.components.SectionTitle
import com.raaru.oreticker.ui.components.TileGrid
import com.raaru.oreticker.ui.components.fmtOre
import com.raaru.oreticker.ui.components.fmtSol
import com.raaru.oreticker.ui.theme.OreGem
import com.raaru.oreticker.ui.theme.OnOreFaint
import com.raaru.oreticker.ui.theme.OnOreMuted
import com.raaru.oreticker.ui.theme.tnum
import kotlinx.coroutines.delay

/**
 * S1 — Live round (home). The in-progress round from the on-chain
 * Board/Round read, with the just-settled round below it. If the live
 * read is unavailable the screen says so and shows settled data only —
 * it never renders a live round it doesn't actually have (scope §1).
 */
@Composable
fun LiveRoundScreen(vm: TickerViewModel) {
    DisposableEffect(Unit) {
        vm.startPolling()
        onDispose { vm.stopPolling() }
    }
    val state by vm.round.collectAsState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("ORE Round", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        when (val s = state) {
            is LoadState.Loading -> CircularProgressIndicator()
            is LoadState.Failed -> RaisedCard {
                Column {
                    SectionTitle("Feed unreachable")
                    Text(
                        s.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnOreMuted
                    )
                }
            }
            is LoadState.Ready -> {
                val feed = s.value
                val live = feed.live
                if (live != null) {
                    SectionTitle("Live · Round ${live.round}")
                    RaisedCard {
                        Column {
                            CountdownRow(live.countdownSecondsEst)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "${fmtSol(live.totalDeployedSol)} SOL deployed this round",
                                style = MaterialTheme.typography.titleMedium.tnum()
                            )
                            Spacer(Modifier.height(12.dp))
                            TileGrid(live.deployedLamports, live.minersPerTile, winnerTile = null)
                        }
                    }
                } else {
                    RaisedCard {
                        Column {
                            SectionTitle("Live round unavailable")
                            Text(
                                "Showing the latest settled round. " +
                                    (feed.liveUnavailableReason ?: ""),
                                style = MaterialTheme.typography.bodyMedium,
                                color = OnOreMuted
                            )
                        }
                    }
                }

                val settled = feed.settled
                if (settled != null) {
                    Spacer(Modifier.height(20.dp))
                    SectionTitle("Settled · Round ${settled.round}")
                    RaisedCard {
                        Column {
                            Row {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Winning tile",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnOreFaint
                                    )
                                    Text(
                                        if (settled.noEntropy) "—" else "${settled.winnerTile + 1}",
                                        style = MaterialTheme.typography.titleLarge.tnum(),
                                        color = OreGem
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Total deployed",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnOreFaint
                                    )
                                    Text(
                                        "${fmtSol(settled.totalDeployedSol)} SOL",
                                        style = MaterialTheme.typography.titleLarge.tnum()
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "${settled.totalMiners} miners · ${fmtSol(settled.totalReturnedSol)} SOL returned" +
                                    if (settled.motherlodeOre > 0)
                                        " · MOTHERLODE ${fmtOre(settled.motherlodeOre)} ORE"
                                    else "",
                                style = MaterialTheme.typography.bodyMedium.tnum(),
                                color = OnOreMuted
                            )
                            settled.topMiner?.let {
                                Text(
                                    "Top miner $it",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnOreFaint
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            TileGrid(
                                settled.deployedLamports, settled.minersPerTile,
                                winnerTile = if (settled.noEntropy) null else settled.winnerTile
                            )
                        }
                    }
                }

                FreshnessLine(
                    feed.meta.watermarkRound,
                    "Settled rounds from the ORE poller; live round read on-chain."
                )

                // S4 — Ore Kingdom funnel. Rendered ONLY when a real
                // listing URL is baked in (scope §1: absent until the
                // listing exists — no dead links, no fake surfaces).
                if (BuildConfig.OK_LISTING_URL.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    OreKingdomFunnelCard(BuildConfig.OK_LISTING_URL)
                }
            }
        }
    }
}

/** Ticks down locally from the feed's slot-based estimate between polls. */
@Composable
private fun CountdownRow(estimateSeconds: Double) {
    var remaining by remember(estimateSeconds) { mutableStateOf(estimateSeconds) }
    LaunchedEffect(estimateSeconds) {
        remaining = estimateSeconds
        while (remaining > 0) {
            delay(1_000)
            remaining -= 1.0
        }
    }
    val total = remaining.coerceAtLeast(0.0).toInt()
    Text(
        text = "Closes in %d:%02d".format(total / 60, total % 60),
        style = MaterialTheme.typography.displaySmall.tnum(),
        color = MaterialTheme.colorScheme.primary
    )
    Text(
        "Estimated from slots remaining on-chain.",
        style = MaterialTheme.typography.bodySmall,
        color = OnOreFaint
    )
}

@Composable
private fun OreKingdomFunnelCard(listingUrl: String) {
    val context = LocalContext.current
    RaisedCard {
        Column {
            SectionTitle("Ore Kingdom", color = OreGem)
            Text(
                "This data, live and playable.",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Deploy, compete, and follow every round inside Ore Kingdom.",
                style = MaterialTheme.typography.bodyMedium,
                color = OnOreMuted
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(listingUrl))
                )
            }) {
                Text("Open in the dApp Store")
            }
        }
    }
}
