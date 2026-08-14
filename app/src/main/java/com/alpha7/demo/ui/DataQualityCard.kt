package com.alpha7.demo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alpha7.demo.engine.DataQualityReport
import com.alpha7.demo.engine.TradingQualityMode
import com.alpha7.demo.data.exchange.ConnectionStatus
import java.util.Locale

@Composable
fun DataQualityCard(report: DataQualityReport?, isConnected: Boolean) {
    if (report == null) return

    val statusColor = when {
        report.connectionStatus == ConnectionStatus.CONNECTED && report.dqs >= 90 -> GreenProfit
        report.connectionStatus == ConnectionStatus.CONNECTED && report.dqs >= 70 -> AmberWarn
        report.connectionStatus == ConnectionStatus.CONNECTED -> Color(0xFFFF9800)
        else -> RedLoss
    }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("DATA QUALITY", fontWeight = FontWeight.Bold, color = AccentCyan, fontSize = MaterialTheme.typography.labelMedium.fontSize)
            Text(
                if (report.connectionStatus == ConnectionStatus.CONNECTED) "🟢 LIVE" else "🔴 OFFLINE",
                fontWeight = FontWeight.Bold,
                color = statusColor,
                fontSize = MaterialTheme.typography.labelMedium.fontSize
            )
        }
        Spacer(Modifier.height(8.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("DQS", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary)
                Text("${report.dqs}/100", fontWeight = FontWeight.Bold, color = statusColor, fontSize = MaterialTheme.typography.titleMedium.fontSize)
            }
            Column {
                Text("Latency", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary)
                Text("${report.averageLatencyMs.toInt()}ms", fontWeight = FontWeight.Bold, color = TextPrimary)
            }
            Column {
                Text("P95", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary)
                Text("${report.p95LatencyMs.toInt()}ms", fontWeight = FontWeight.Bold, color = TextPrimary)
            }
            Column {
                Text("Symbols", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = TextSecondary)
                Text("${report.symbolsWithData}/${report.totalSymbols}", fontWeight = FontWeight.Bold, color = TextPrimary)
            }
        }
        Spacer(Modifier.height(6.dp))

        // DQS bar
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF1E2740))) {
            Box(Modifier.fillMaxWidth(report.dqs / 100f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(statusColor))
        }
        Spacer(Modifier.height(6.dp))

        // Trading mode
        val modeText = when (report.tradingMode) {
            TradingQualityMode.FULL_TRADING -> "✅ FULL TRADING"
            TradingQualityMode.REDUCED_SIZING -> "⚠️ REDUCED SIZING"
            TradingQualityMode.WATCH_ONLY -> "👁️ WATCH ONLY"
            TradingQualityMode.NO_TRADE -> "🚫 NO TRADE"
        }
        Text(modeText, color = statusColor, fontSize = MaterialTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Bold)

        // Issues
        if (report.issues.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            report.issues.take(2).forEach { issue ->
                Text("⚠ $issue", color = AmberWarn, fontSize = MaterialTheme.typography.labelSmall.fontSize)
            }
        }
    }
}
