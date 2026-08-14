package com.alpha7.demo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alpha7.demo.UiState
import com.alpha7.demo.data.AppSettings
import com.alpha7.demo.data.CompoundStrategy
import com.alpha7.demo.data.TradingMode
import java.util.Locale

@Composable
fun SettingsScreen(state: UiState, onUpdateSettings: (AppSettings) -> Unit) {
    val settings = state.settings
    val conn = state.connectionState

    // ===== ALPHA7 LIVE READINESS GATES (v0.1) =====
    val gates = listOf(
        Triple("DATA QUALITY >= 90", conn.dataQuality >= 90, "${conn.dataQuality}/100"),
        Triple("PAPER TRADES >= 200", state.portfolio.totalTrades >= 200, "${state.portfolio.totalTrades}/200"),
        Triple("PAPER NET P&L > 0", state.portfolio.realizedPnl > 0.0, String.format(Locale.US, "%.2f zl", state.portfolio.realizedPnl)),
        Triple("CALIBRATION ENGINE", false, "not built"),
        Triple("EXECUTION ENGINE", false, "not built")
    )
    val liveAllowed = gates.all { it.second }
    var lockMessage by remember { mutableStateOf<String?>(null) }

    // Auto-downgrade: jesli LIVE bylo wybrane bez bramek -> PAPER
    LaunchedEffect(liveAllowed) {
        if (settings.tradingMode == TradingMode.LIVE && !liveAllowed) {
            onUpdateSettings(settings.copy(tradingMode = TradingMode.PAPER))
            lockMessage = "LIVE auto-przelaczony na PAPER (bramki gotowosci)."
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Infrastructure", fontSize = MaterialTheme.typography.headlineSmall.fontSize, fontWeight = FontWeight.Bold, color = AccentCyan)
        Text("Configuration & Connection", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = TextSecondary)
        Spacer(Modifier.height(12.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(16.dp)) {
            Text("Connection Status", fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Status", color = TextSecondary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                Text(if (conn.isConnected) "CONNECTED" else "DISCONNECTED", color = if (conn.isConnected) GreenProfit else RedLoss, fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.bodySmall.fontSize)
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Latency", color = TextSecondary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                Text("${conn.latencyMs} ms", color = if (conn.latencyMs < 500) GreenProfit else AmberWarn, fontSize = MaterialTheme.typography.bodySmall.fontSize)
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Data Quality", color = TextSecondary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                Text("${conn.dataQuality}%", color = if (conn.dataQuality >= 90) GreenProfit else AmberWarn, fontSize = MaterialTheme.typography.bodySmall.fontSize)
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Source", color = TextSecondary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                Text("Binance WS + REST (direct)", color = TextPrimary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
            }
        }
        Spacer(Modifier.height(12.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(16.dp)) {
            Text("Trading Mode", fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            ModeRow("DEMO - Simulation", settings.tradingMode == TradingMode.DEMO) {
                onUpdateSettings(settings.copy(tradingMode = TradingMode.DEMO))
            }
            Spacer(Modifier.height(4.dp))
            ModeRow("Paper Trading", settings.tradingMode == TradingMode.PAPER) {
                onUpdateSettings(settings.copy(tradingMode = TradingMode.PAPER))
            }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (settings.tradingMode == TradingMode.LIVE) Color(0xFF1A237E) else Color.Transparent)
                    .clickable {
                        if (liveAllowed) onUpdateSettings(settings.copy(tradingMode = TradingMode.LIVE))
                        else lockMessage = "LIVE ZABLOKOWANE: niespelnione bramki gotowosci. System pracuje w PAPER."
                    }
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (liveAllowed) "Live Trading" else "Live Trading [LOCKED]",
                    color = if (liveAllowed) AccentCyan else TextSecondary,
                    fontWeight = if (settings.tradingMode == TradingMode.LIVE) FontWeight.Bold else FontWeight.Normal,
                    fontSize = MaterialTheme.typography.bodySmall.fontSize
                )
                Text(if (liveAllowed) "●" else "LOCK", color = if (liveAllowed) AccentCyan else RedLoss, fontSize = MaterialTheme.typography.bodySmall.fontSize)
            }
            lockMessage?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = AmberWarn, fontSize = MaterialTheme.typography.labelSmall.fontSize)
            }
        }
        Spacer(Modifier.height(12.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(16.dp)) {
            Text("Compound Strategy", fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            CompoundStrategy.values().forEach { strategy ->
                val isSelected = settings.compoundStrategy == strategy
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) Color(0xFF1A237E) else Color.Transparent)
                        .clickable { onUpdateSettings(settings.copy(compoundStrategy = strategy)) }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strategy.label, color = if (isSelected) AccentCyan else TextPrimary, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                    if (isSelected) Text("●", color = AccentCyan)
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(16.dp)) {
            Text("LIVE READINESS", fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            gates.forEach { gate ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row {
                        Text(if (gate.second) "PASS" else "FAIL", color = if (gate.second) GreenProfit else RedLoss, fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                        Spacer(Modifier.width(8.dp))
                        Text(gate.first, color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                    }
                    Text(gate.third, color = TextPrimary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ModeRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(if (selected) Color(0xFF1A237E) else Color.Transparent)
            .clickable { onClick() }
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = if (selected) AccentCyan else TextPrimary, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = MaterialTheme.typography.bodySmall.fontSize)
        if (selected) Text("●", color = AccentCyan)
    }
}
