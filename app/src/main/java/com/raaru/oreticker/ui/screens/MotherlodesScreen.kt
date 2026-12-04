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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.raaru.oreticker.data.Motherlode
import com.raaru.oreticker.ui.LoadState
import com.raaru.oreticker.ui.TickerViewModel
import com.raaru.oreticker.ui.components.FreshnessLine
import com.raaru.oreticker.ui.components.RaisedCard
import com.raaru.oreticker.ui.components.SectionTitle
import com.raaru.oreticker.ui.components.fmtOre
import com.raaru.oreticker.ui.components.fmtSol
import com.raaru.oreticker.ui.theme.OreGem
import com.raaru.oreticker.ui.theme.OnOreFaint
import com.raaru.oreticker.ui.theme.OnOreMuted
import com.raaru.oreticker.ui.theme.tnum

/**
 * S2 — Motherlodes. The latest hit is the app's one standout moment
 * (gem accent, display type); the history below it stays quiet.
 * Push delivery is an owner call for v1 (scope T2) — this screen is
 * the in-app surface either way, fed by the poller's own detection
 * (under a minute from settlement).
 */
@Composable
fun MotherlodesScreen(vm: TickerViewModel) {
    LaunchedEffect(Unit) { vm.refreshMotherlodes() }
    val state by vm.motherlodes.collectAsState()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Motherlodes", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        when (val s = state) {
            is LoadState.Loading -> CircularProgressIndicator()
            is LoadState.Failed -> RaisedCard {
                Column {
                    SectionTitle("Feed unreachable")
                    Text(s.message, style = MaterialTheme.typography.bodyMedium, color = OnOreMuted)
                }
            }
            is LoadState.Ready -> {
                val feed = s.value
                val latest = feed.latest
                if (latest != null) {
                    SectionTitle("Latest motherlode", color = OreGem)
                    RaisedCard {
                        Column {
                            Text(
                                "${fmtOre(latest.ore)} ORE",
                                style = MaterialTheme.typography.displaySmall.tnum(),
                                color = OreGem
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Round ${latest.round} · winning tile ${latest.winnerTile + 1} · " +
                                    "${latest.totalMiners} miners · ${fmtSol(latest.totalDeployedSol)} SOL deployed",
                                style = MaterialTheme.typography.bodyMedium.tnum(),
                                color = OnOreMuted
                            )
                            feed.latestDetectedAt?.let {
                                Text(
                                    "Detected $it",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnOreFaint
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
                SectionTitle("History · ${feed.historyCount} on record")
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(feed.history, key = { it.round }) { m ->
                        MotherlodeRow(m)
                    }
                }
                FreshnessLine(feed.meta.watermarkRound, "Motherlode record from settled rounds.")
            }
        }
    }
}

@Composable
private fun MotherlodeRow(m: Motherlode) {
    RaisedCard {
        Row {
            Column(Modifier.weight(1f)) {
                Text(
                    "Round ${m.round}",
                    style = MaterialTheme.typography.titleSmall.tnum()
                )
                Text(
                    "Tile ${m.winnerTile + 1} · ${m.totalMiners} miners · ${fmtSol(m.totalDeployedSol)} SOL",
                    style = MaterialTheme.typography.bodySmall.tnum(),
                    color = OnOreMuted
                )
            }
            Text(
                "${fmtOre(m.ore)} ORE",
                style = MaterialTheme.typography.titleMedium.tnum(),
                color = OreGem
            )
        }
    }
}
