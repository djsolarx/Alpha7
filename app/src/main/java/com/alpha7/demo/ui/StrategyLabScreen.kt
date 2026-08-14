package com.alpha7.demo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alpha7.demo.UiState
import com.alpha7.demo.data.StrategyArchetype
import com.alpha7.demo.data.StrategyGenome
import java.util.Locale

@Composable
fun StrategyLabScreen(state: UiState) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Strategy Lab", fontSize = MaterialTheme.typography.titleLarge.fontSize, fontWeight = FontWeight.Bold, color = AccentCyan)
        Text("Trader DNA & Strategy Genomes", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = TextSecondary)
        Spacer(Modifier.height(8.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A237E)).padding(14.dp)) {
            Text("Ensemble Status", fontWeight = FontWeight.Bold, color = AccentCyan, fontSize = MaterialTheme.typography.labelMedium.fontSize)
            Spacer(Modifier.height(4.dp))
            Text(state.ensembleStats, color = TextPrimary, fontSize = MaterialTheme.typography.bodyMedium.fontSize)
            Spacer(Modifier.height(4.dp))
            Text("${state.strategyGenomes.count { it.activeInEnsemble }} active / ${state.strategyGenomes.size} total strategies", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
        }
        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.strategyGenomes) { genome -> StrategyGenomeCard(genome) }
        }
    }
}

@Composable
fun StrategyGenomeCard(genome: StrategyGenome) {
    val archetypeColor = archetypeColor(genome.archetype)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(archetypeColor))
                Spacer(Modifier.width(8.dp))
                Text(genome.archetype.label, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
            if (genome.activeInEnsemble) {
                Text("ACTIVE", color = GreenProfit, fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.labelSmall.fontSize)
            } else {
                Text("STANDBY", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Text("Historical EV", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text(String.format(Locale.US, "%+.3f%%", genome.historicalEV * 100), color = if (genome.historicalEV > 0) GreenProfit else RedLoss, fontWeight = FontWeight.Bold) }
            Column { Text("Win Rate", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text(String.format(Locale.US, "%.0f%%", genome.historicalWinRate * 100), color = AccentCyan, fontWeight = FontWeight.Bold) }
            Column { Text("Confidence", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text(String.format(Locale.US, "%.0f%%", genome.confidence * 100), color = TextPrimary, fontWeight = FontWeight.Bold) }
            Column { Text("Avg Hold", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text("${genome.avgHoldingTicks} t", color = TextPrimary, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(10.dp))
        DnaBar(genome)
    }
}

@Composable
fun DnaBar(genome: StrategyGenome) {
    Column(Modifier.fillMaxWidth()) {
        genome.dna.entries.sortedByDescending { it.value }.take(3).forEach { entry ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(entry.key.label, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary, modifier = Modifier.width(110.dp))
                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF1E2740))) {
                    Box(Modifier.fillMaxWidth(entry.value.toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(archetypeColor(entry.key)))
                }
                Text(String.format(Locale.US, "%.0f%%", entry.value * 100), fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextPrimary, modifier = Modifier.width(36.dp))
            }
        }
    }
}

private fun archetypeColor(archetype: StrategyArchetype): Color = when (archetype) {
    StrategyArchetype.MOMENTUM_SCALPER -> AccentCyan
    StrategyArchetype.BREAKOUT_HUNTER -> GreenProfit
    StrategyArchetype.MEAN_REVERSION -> AmberWarn
    StrategyArchetype.ORDER_FLOW_READER -> Color(0xFFE040FB)
    StrategyArchetype.VOLATILITY_TRADER -> RedLoss
    StrategyArchetype.TREND_FOLLOWER -> Color(0xFF448AFF)
}
