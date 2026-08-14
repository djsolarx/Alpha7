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
import com.alpha7.demo.data.ClosedTradeV2
import com.alpha7.demo.data.ExitReason
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(state: UiState) {
    val p = state.portfolio
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Historia transakcji", fontSize = MaterialTheme.typography.headlineSmall.fontSize, fontWeight = FontWeight.Bold, color = AccentCyan)
        Text("Trades: ${p.totalTrades} | Win Rate: ${String.format(Locale.US, "%.0f%%", p.winRate * 100)} | Realized P&L: ${String.format(Locale.US, "%+.2f zl", p.realizedPnl)}", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
        Spacer(Modifier.height(12.dp))
        if (state.closedTrades.isEmpty()) {
            Text("Brak zamknietych transakcji. Poczekaj az algorytm otworzy i zamknie pozycje.", color = TextSecondary)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.closedTrades) { trade -> TradeRowV2(trade) }
            }
        }
    }
}

@Composable
fun TradeRowV2(trade: ClosedTradeV2) {
    val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardDark).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text(trade.symbol, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(sdf.format(Date(trade.timestamp)), fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary)
            Text("Score: ${trade.entryAlphaScore} | EV: ${String.format(Locale.US, "%+.2f%%", trade.entryEV)}", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(String.format(Locale.US, "%+.2f zl", trade.pnlAmount), color = if (trade.pnlAmount >= 0) GreenProfit else RedLoss, fontWeight = FontWeight.Bold)
            Text(String.format(Locale.US, "%+.2f%%", trade.pnlPercent), fontSize = MaterialTheme.typography.labelSmall.fontSize, color = if (trade.pnlPercent >= 0) GreenProfit else RedLoss)
            Text(trade.exitReason.label, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = exitReasonColor(trade.exitReason))
        }
    }
}

private fun exitReasonColor(reason: ExitReason): Color = when (reason) {
    ExitReason.TAKE_PROFIT -> GreenProfit
    ExitReason.EV_COLLAPSE -> AmberWarn
    ExitReason.PROBABILITY_COLLAPSE -> AmberWarn
    ExitReason.TIME_STOP -> Color(0xFF9E9E9E)
    ExitReason.TRAILING_STOP -> RedLoss
    ExitReason.OPPORTUNITY_ROTATION -> AccentCyan
    ExitReason.DRAWDOWN_LIMIT -> RedLoss
}
