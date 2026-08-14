package com.alpha7.demo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.alpha7.demo.data.*
import java.util.Locale

@Composable
fun DashboardScreen(state: UiState, onSelect: (String) -> Unit) {
    val p = state.portfolio
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("ALPHA7 PORTFOLIO", fontSize = MaterialTheme.typography.headlineSmall.fontSize, fontWeight = FontWeight.Bold, color = AccentCyan)
        Spacer(Modifier.height(8.dp))

        // ===== DATA QUALITY CARD (FAZA A) =====
        DataQualityCard(report = state.dataQuality, isConnected = state.connectionState.isConnected)
        Spacer(Modifier.height(10.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardDark).padding(20.dp)) {
            Text(String.format(Locale.US, "%.2f zl", p.equity), fontSize = MaterialTheme.typography.headlineLarge.fontSize, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(String.format(Locale.US, "%+.2f zl  (%+.2f%%)", p.equity - p.initialCapital, p.roiPercent), fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold, color = if (p.roiPercent >= 0) GreenProfit else RedLoss)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column { Text("Wplacono", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "%.2f zl", p.initialCapital), color = TextPrimary) }
                Column(horizontalAlignment = Alignment.End) { Text("Gotowka", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "%.2f zl", p.cash), color = TextPrimary) }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column { Text("Inwestycje", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "%.2f zl", p.investedValue), color = TextPrimary) }
                Column(horizontalAlignment = Alignment.End) { Text("Drawdown", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "-%.2f%%", p.drawdown), color = if (p.drawdown > 5) RedLoss else AmberWarn) }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column { Text("Zysk niezreal.", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "%+.2f zl", p.unrealizedPnl), color = if (p.unrealizedPnl >= 0) GreenProfit else RedLoss) }
                Column(horizontalAlignment = Alignment.End) { Text("Zysk zreal.", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "%+.2f zl", p.realizedPnl), color = if (p.realizedPnl >= 0) GreenProfit else RedLoss) }
            }
        }
        Spacer(Modifier.height(10.dp))

        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF1A237E)).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Text("AI STATUS: ${state.aiStatus.phase}", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.labelMedium.fontSize); Text(state.aiStatus.detail, color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize) }
            Column(horizontalAlignment = Alignment.End) { Text("Trades: ${p.totalTrades}", color = TextPrimary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "Win Rate: %.0f%%", p.winRate * 100), color = if (p.winRate > 0.5) GreenProfit else AmberWarn, fontSize = MaterialTheme.typography.labelSmall.fontSize) }
        }
        Spacer(Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.markets.forEach { market ->
                val features = state.features[market.symbol]
                val score = state.alphaScores[market.symbol]
                val ev = state.evs[market.symbol]
                val hasPosition = state.openPositions.any { it.symbol == market.symbol }
                MarketCardV2(market, features, score, ev, hasPosition) { onSelect(market.symbol) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun MarketCardV2(market: MarketData, features: FeatureVector?, score: AlphaScoreBreakdown?, ev: EVCaculation?, hasPosition: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).clickable(onClick = onClick).padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(market.symbol, fontWeight = FontWeight.Bold, color = TextPrimary)
                if (hasPosition) { Spacer(Modifier.width(8.dp)); Text("LONG", color = GreenProfit, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Bold) }
            }
            Text(String.format(Locale.US, "%.4f", market.price), color = TextPrimary, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Text("Alpha", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text("${score?.totalScore ?: 0}", color = scoreColorV2(score?.totalScore ?: 0), fontWeight = FontWeight.Bold) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("EV", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text(String.format(Locale.US, "%+.3f%%", ev?.netEV ?: 0.0), color = if ((ev?.netEV ?: 0.0) > 0) GreenProfit else RedLoss, fontWeight = FontWeight.Bold) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("P(win)", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text(String.format(Locale.US, "%.0f%%", (ev?.probabilityWin ?: 0.0) * 100), color = AccentCyan, fontWeight = FontWeight.Bold) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("OBI L5", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text(String.format(Locale.US, "%+.2f", features?.obImbalance ?: 0.0), color = if ((features?.obImbalance ?: 0.0) > 0) GreenProfit else RedLoss, fontWeight = FontWeight.Bold) }
            Column(horizontalAlignment = Alignment.End) { Text("Spread", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary); Text(String.format(Locale.US, "%.4f%%", if (market.price > 0) (market.ask - market.bid) / market.price * 100 else 0.0), color = TextPrimary, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF1E2740))) {
            Box(Modifier.fillMaxWidth((score?.totalScore ?: 0) / 1000f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(scoreColorV2(score?.totalScore ?: 0)))
        }
    }
}

private fun scoreColorV2(score: Int): Color = when { score >= 700 -> GreenProfit; score >= 500 -> AmberWarn; else -> RedLoss }
