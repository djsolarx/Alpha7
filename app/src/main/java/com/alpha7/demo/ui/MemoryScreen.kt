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
import com.alpha7.demo.data.Direction
import com.alpha7.demo.data.MarketSituation
import com.alpha7.demo.data.MarketRegime
import java.util.Locale

@Composable
fun MemoryScreen(state: UiState) {
    val ms = state.memoryStats
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Market Memory", fontSize = MaterialTheme.typography.titleLarge.fontSize, fontWeight = FontWeight.Bold, color = AccentCyan)
        Text("Situation Database & Learning", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = TextSecondary)
        Spacer(Modifier.height(8.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A237E)).padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Current Regime", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                Text(ms.currentRegime.label, color = regimeColor(ms.currentRegime), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column { Text("Situations", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text("${ms.totalSituations}", color = TextPrimary, fontWeight = FontWeight.Bold) }
                Column { Text("With Outcome", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text("${ms.situationsWithOutcome}", color = TextPrimary, fontWeight = FontWeight.Bold) }
                Column { Text("Avg Similarity", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text(String.format(Locale.US, "%.0f%%", ms.avgSimilarity * 100), color = AccentCyan, fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("UP: ${ms.upOutcomes}", color = GreenProfit, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Bold)
                Text("FLAT: ${ms.flatOutcomes}", color = AmberWarn, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Bold)
                Text("DOWN: ${ms.downOutcomes}", color = RedLoss, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Recent Situations", fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.marketSituations.take(20)) { situation -> SituationCard(situation) }
        }
    }
}

@Composable
fun SituationCard(situation: MarketSituation) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardDark).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(situation.symbol, fontWeight = FontWeight.Bold, color = TextPrimary)
                Spacer(Modifier.width(8.dp))
                Text(situation.marketRegime.label, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = regimeColor(situation.marketRegime))
            }
            Text(situation.id, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary)
        }
        Spacer(Modifier.height(6.dp))
        Text(situation.featureSummary, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary)
        Spacer(Modifier.height(6.dp))
        if (situation.outcome != null) {
            val outcome = situation.outcome!!
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Outcome: ${outcome.direction}", color = directionColor(outcome.direction), fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                Text(String.format(Locale.US, "%+.2f%%", outcome.magnitude), color = directionColor(outcome.direction), fontSize = MaterialTheme.typography.labelSmall.fontSize)
                Text("Hold: ${outcome.optimalHoldingTicks}t", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
            }
        } else {
            Text("Awaiting outcome...", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
        }
    }
}

private fun regimeColor(regime: MarketRegime): Color = when (regime) {
    MarketRegime.BULL_TREND -> GreenProfit
    MarketRegime.BEAR_TREND -> RedLoss
    MarketRegime.SIDEWAYS -> TextSecondary
    MarketRegime.HIGH_VOLATILITY -> AmberWarn
    MarketRegime.LOW_VOLATILITY -> AccentCyan
    MarketRegime.MOMENTUM_BURST -> Color(0xFFE040FB)
}

private fun directionColor(direction: Direction): Color = when (direction) {
    Direction.UP -> GreenProfit
    Direction.FLAT -> AmberWarn
    Direction.DOWN -> RedLoss
}
