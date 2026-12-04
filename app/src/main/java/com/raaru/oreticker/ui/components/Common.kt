package com.raaru.oreticker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.raaru.oreticker.ui.theme.LabelCaps
import com.raaru.oreticker.ui.theme.OreAmber
import com.raaru.oreticker.ui.theme.OreEdge
import com.raaru.oreticker.ui.theme.OreGem
import com.raaru.oreticker.ui.theme.OreSurfaceRaised
import com.raaru.oreticker.ui.theme.OreSurfaceVariant
import com.raaru.oreticker.ui.theme.OnOreFaint
import com.raaru.oreticker.ui.theme.OnOreMuted
import com.raaru.oreticker.ui.theme.tnum
import java.util.Locale

fun fmtSol(v: Double): String = String.format(Locale.US, "%.4f", v)
fun fmtOre(v: Double): String =
    if (v >= 100) String.format(Locale.US, "%.1f", v)
    else String.format(Locale.US, "%.2f", v)
fun fmtLamportsSol(lamports: Long): String = fmtSol(lamports / 1_000_000_000.0)

/**
 * The 5×5 ORE tile grid. Tile intensity scales with deployed lamports;
 * the winning tile (settled rounds) takes the gem accent — the board's
 * one colour event. Miners-per-tile rides under the amount.
 */
@Composable
fun TileGrid(
    deployedLamports: List<Long>,
    minersPerTile: List<Long>,
    winnerTile: Int?,
    modifier: Modifier = Modifier
) {
    if (deployedLamports.size != 25) return
    val maxDep = deployedLamports.maxOrNull()?.coerceAtLeast(1) ?: 1
    LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        userScrollEnabled = false
    ) {
        itemsIndexed(deployedLamports) { i, dep ->
            val isWinner = winnerTile == i
            val frac = dep.toFloat() / maxDep.toFloat()
            val bg = when {
                isWinner -> OreGem.copy(alpha = 0.22f)
                else -> OreSurfaceVariant.copy(alpha = 0.35f + 0.65f * frac)
            }
            Box(
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg)
                    .border(
                        1.dp,
                        if (isWinner) OreGem else OreEdge,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(4.dp)
            ) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${i + 1}",
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = if (isWinner) OreGem else OnOreFaint,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = fmtLamportsSol(dep),
                        style = MaterialTheme.typography.labelSmall.tnum(),
                        color = if (isWinner) OreGem else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    if (minersPerTile.size == 25) {
                        Text(
                            text = "${minersPerTile[i]} miners",
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = OnOreFaint,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

/** "Data as of round N" — the honesty stamp every data screen carries. */
@Composable
fun FreshnessLine(watermarkRound: Long?, sourceNote: String) {
    Text(
        text = buildString {
            if (watermarkRound != null) append("Data as of round $watermarkRound · ")
            append(sourceNote)
        },
        style = LabelCaps,
        color = OnOreMuted,
        modifier = Modifier.padding(top = 12.dp)
    )
}

@Composable
fun SectionTitle(text: String, color: Color = OreAmber) {
    Text(
        text = text.uppercase(Locale.US),
        style = LabelCaps,
        color = color,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
fun RaisedCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(OreSurfaceRaised)
            .border(1.dp, OreEdge, MaterialTheme.shapes.medium)
            .padding(16.dp)
    ) { content() }
}
