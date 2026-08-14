package com.alpha7.demo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import java.util.Locale

@Composable
fun PortfolioScreen(state: UiState) {
    val p = state.portfolio
    val m = state.portfolioMetrics
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Portfolio Analytics", fontSize = MaterialTheme.typography.titleLarge.fontSize, fontWeight = FontWeight.Bold, color = AccentCyan)
        Spacer(Modifier.height(12.dp))
        EquityCurveChart(p.equityCurve, p.initialCapital)
        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("Sharpe", String.format(Locale.US, "%.2f", m.sharpeRatio), if (m.sharpeRatio > 1) GreenProfit else AmberWarn)
            MetricCard("Sortino", String.format(Locale.US, "%.2f", m.sortinoRatio), if (m.sortinoRatio > 1) GreenProfit else AmberWarn)
            MetricCard("Max DD", String.format(Locale.US, "-%.1f%%", m.maxDrawdown), if (m.maxDrawdown > 10) RedLoss else TextPrimary)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("Profit Factor", String.format(Locale.US, "%.2f", m.profitFactor), if (m.profitFactor > 1.5) GreenProfit else if (m.profitFactor >= 1) AmberWarn else RedLoss)
            MetricCard("Expectancy", String.format(Locale.US, "%+.2f", m.expectancy), if (m.expectancy > 0) GreenProfit else RedLoss)
            MetricCard("Win Rate", String.format(Locale.US, "%.0f%%", m.winRate * 100), if (m.winRate > 0.5) GreenProfit else AmberWarn)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("Best Trade", String.format(Locale.US, "%+.2f", m.bestTrade), GreenProfit)
            MetricCard("Worst Trade", String.format(Locale.US, "%+.2f", m.worstTrade), RedLoss)
            MetricCard("Avg Hold", String.format(Locale.US, "%.0f t", m.avgHoldingTicks), TextPrimary)
        }
        Spacer(Modifier.height(12.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(16.dp)) {
            Text("Capital Breakdown", fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            BreakdownRow("Initial Capital", String.format(Locale.US, "%.2f zl", p.initialCapital), TextPrimary)
            BreakdownRow("Cash", String.format(Locale.US, "%.2f zl", p.cash), TextPrimary)
            BreakdownRow("Invested", String.format(Locale.US, "%.2f zl", p.investedValue), AccentCyan)
            BreakdownRow("Unrealized P&L", String.format(Locale.US, "%+.2f zl", p.unrealizedPnl), if (p.unrealizedPnl >= 0) GreenProfit else RedLoss)
            BreakdownRow("Realized P&L", String.format(Locale.US, "%+.2f zl", p.realizedPnl), if (p.realizedPnl >= 0) GreenProfit else RedLoss)
            BreakdownRow("Total Fees", String.format(Locale.US, "%.2f zl", p.totalFees), AmberWarn)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Current Equity", fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(String.format(Locale.US, "%.2f zl", p.equity), fontWeight = FontWeight.Bold, color = AccentCyan)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun RowScope.MetricCard(label: String, value: String, color: Color) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(CardDark).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary)
        Text(value, fontWeight = FontWeight.Bold, color = color, fontSize = MaterialTheme.typography.bodyMedium.fontSize)
    }
}

@Composable
fun BreakdownRow(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = TextSecondary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
        Text(value, color = color, fontSize = MaterialTheme.typography.bodySmall.fontSize)
    }
}

@Composable
fun EquityCurveChart(equityCurve: List<com.alpha7.demo.data.EquityPoint>, initialCapital: Double) {
    Canvas(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)).background(CardDark)) {
        if (equityCurve.size < 2) return@Canvas
        val equities = equityCurve.map { it.equity }
        val min = equities.min()
        val max = equities.max()
        val range = (max - min).coerceAtLeast(0.01)
        val padding = range * 0.15
        val yMin = min - padding
        val yMax = max + padding
        val yRange = yMax - yMin
        fun yFor(value: Double): Float = size.height * (1 - ((value - yMin) / yRange).toFloat())
        fun xFor(i: Int): Float = (i.toFloat() / (equityCurve.size - 1)) * size.width
        val initialY = yFor(initialCapital)
        drawLine(color = Color(0xFF455A64), start = Offset(0f, initialY), end = Offset(size.width, initialY), strokeWidth = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        val path = Path()
        equityCurve.forEachIndexed { i, point ->
            val x = xFor(i); val y = yFor(point.equity)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = AccentCyan, style = Stroke(width = 3f))
    }
}
