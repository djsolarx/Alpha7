package com.alpha7.demo.ui

import androidx.compose.foundation.background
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
import java.util.Locale

@Composable
fun ExperimentScreen(state: UiState) {
    val exp = state.experimentSnapshot
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("A/B/C Paper Experiment", fontSize = MaterialTheme.typography.titleLarge.fontSize, fontWeight = FontWeight.Bold, color = AccentCyan)
        Text("Real-time comparison of trading policies", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = TextSecondary)
        Spacer(Modifier.height(12.dp))
        if (exp == null) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(20.dp)) {
                Text("Experiment not started yet", color = TextSecondary)
                Text("Waiting for market data...", color = TextSecondary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
            }
        } else {
            Text("Observations: ${exp.observations}", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
            Spacer(Modifier.height(8.dp))
            exp.arms.forEach { arm -> ArmCard(arm, exp.leadingArm == arm.armId); Spacer(Modifier.height(10.dp)) }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A237E)).padding(16.dp)) {
                Text("Policy Hypotheses", fontWeight = FontWeight.Bold, color = AccentCyan)
                Spacer(Modifier.height(8.dp))
                Text("CONTROL: Baseline (score>=700, EV>=0.5bps)", color = TextPrimary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                Text("TIMING80: Strict timing (timing>=80)", color = TextPrimary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                Text("COSTDISC: Cost disciplined (score>=750, EV>=1.5bps, cost<=8bps)", color = TextPrimary, fontSize = MaterialTheme.typography.bodySmall.fontSize)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun ArmCard(arm: com.alpha7.demo.engine.paper.ArmSnapshot, isLeading: Boolean) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(arm.name, fontWeight = FontWeight.Bold, color = TextPrimary)
            if (isLeading) Text("LEADING", color = GreenProfit, fontWeight = FontWeight.Bold)
        }
        Text(arm.armId, color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Text("Equity", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "%.2f zl", arm.equity), color = if (arm.roiPct >= 0) GreenProfit else RedLoss, fontWeight = FontWeight.Bold) }
            Column(horizontalAlignment = Alignment.End) { Text("ROI", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "%+.2f%%", arm.roiPct), color = if (arm.roiPct >= 0) GreenProfit else RedLoss, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column { Text("Trades", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text("${arm.trades}", color = TextPrimary, fontWeight = FontWeight.Bold) }
            Column { Text("WinRate", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "%.0f%%", arm.winRate * 100), color = if (arm.winRate > 0.5) GreenProfit else AmberWarn, fontWeight = FontWeight.Bold) }
            Column { Text("Expect.", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "%+.4f", arm.expectancy), color = if (arm.expectancy > 0) GreenProfit else RedLoss, fontWeight = FontWeight.Bold) }
            Column(horizontalAlignment = Alignment.End) { Text("MaxDD", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize); Text(String.format(Locale.US, "-%.2f%%", arm.maxDrawdownPct), color = if (arm.maxDrawdownPct > 5) RedLoss else TextPrimary, fontWeight = FontWeight.Bold) }
        }
    }
}
