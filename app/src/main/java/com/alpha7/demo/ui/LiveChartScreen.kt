package com.alpha7.demo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alpha7.demo.UiState
import com.alpha7.demo.data.MarketData
import com.alpha7.demo.data.PositionV2
import java.util.Locale

@Composable
fun LiveChartScreen(state: UiState) {
    val market = state.markets.find { it.symbol == state.selectedSymbol } ?: state.markets.firstOrNull() ?: return
    val position = state.openPositions.find { it.symbol == market.symbol }
    val score = state.alphaScores[market.symbol]
    val ev = state.evs[market.symbol]
    val features = state.features[market.symbol]

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(market.symbol, fontSize = MaterialTheme.typography.titleLarge.fontSize, fontWeight = FontWeight.Bold, color = AccentCyan)
            Text(String.format(Locale.US, "%.4f", market.price), fontSize = MaterialTheme.typography.titleLarge.fontSize, fontWeight = FontWeight.Bold, color = TextPrimary)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            StatBoxV2("Alpha", "${score?.totalScore ?: 0}", scoreColorV3(score?.totalScore ?: 0))
            StatBoxV2("EV", String.format(Locale.US, "%+.3f%%", ev?.netEV ?: 0.0), if ((ev?.netEV ?: 0.0) > 0) GreenProfit else RedLoss)
            StatBoxV2("P(win)", String.format(Locale.US, "%.0f%%", (ev?.probabilityWin ?: 0.0) * 100), AccentCyan)
        }
        Spacer(Modifier.height(8.dp))
        if (score != null) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardDark).padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Momentum: ${score.momentumScore}", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                    Text("Volume: ${score.volumeScore}", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                    Text("OrderFlow: ${score.orderFlowScore}", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Trend: ${score.trendScore}", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                    Text("Risk: ${score.riskScore}", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                    Text("ATR: ${String.format(Locale.US, "%.2f%%", features?.atrPercent ?: 0.0)}", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        ChartViewV2(market, position, features?.atr ?: 0.0)
        Spacer(Modifier.height(12.dp))
        if (position != null) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("LONG ${position.symbol}", color = GreenProfit, fontWeight = FontWeight.Bold)
                    Text(String.format(Locale.US, "%+.2f%%", position.unrealizedPnlPercent), color = if (position.unrealizedPnlPercent >= 0) GreenProfit else RedLoss, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Invested: ${String.format(Locale.US, "%.2f zl", position.investedAmount)}", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                    Text("Value: ${String.format(Locale.US, "%.2f zl", position.currentValue)}", color = TextPrimary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Entry EV: ${String.format(Locale.US, "%+.3f%%", position.entryEV)}", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                    Text("Current EV: ${String.format(Locale.US, "%+.3f%%", position.currentEV)}", color = if (position.currentEV > 0) GreenProfit else RedLoss, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                }
            }
        } else {
            Text("Brak pozycji - algorytm skanuje EV...", color = TextSecondary)
        }
    }
}

@Composable
fun StatBoxV2(label: String, value: String, color: Color) {
    Column(Modifier.clip(RoundedCornerShape(10.dp)).background(CardDark).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary)
        Text(value, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
fun ChartViewV2(market: MarketData, position: PositionV2?, atr: Double) {
    val history = market.history
    Canvas(Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(12.dp)).background(CardDark)) {
        if (history.size < 2) return@Canvas
        val min = history.min()
        val max = history.max()
        val range = (max - min).coerceAtLeast(0.000001)
        fun yFor(value: Double): Float = size.height * (1 - ((value - min) / range).toFloat())
        fun xFor(i: Int): Float = (i.toFloat() / (history.size - 1)) * size.width
        val path = Path()
        history.forEachIndexed { i, v ->
            val x = xFor(i); val y = yFor(v)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = AccentCyan, style = Stroke(width = 3f))
        position?.let { pos ->
            val stopLevel = pos.peakPrice - (atr * 2.0)
            val stopY = yFor(stopLevel)
            drawLine(color = RedLoss, start = Offset(0f, stopY), end = Offset(size.width, stopY), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
            val entryY = yFor(pos.entryPrice)
            drawLine(color = AmberWarn, start = Offset(0f, entryY), end = Offset(size.width, entryY), strokeWidth = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        }
    }
}

private fun scoreColorV3(score: Int): Color = when { score >= 700 -> GreenProfit; score >= 500 -> AmberWarn; else -> RedLoss }
