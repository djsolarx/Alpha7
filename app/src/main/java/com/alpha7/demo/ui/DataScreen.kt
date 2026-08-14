package com.alpha7.demo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alpha7.demo.engine.market.CandleEngineService
import java.util.Locale

@Composable
fun DataScreen(service: CandleEngineService) {
    val status by service.status.collectAsState()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Data Engine", fontSize = MaterialTheme.typography.headlineSmall.fontSize, fontWeight = FontWeight.Bold, color = AccentCyan)
        Text("PHASE 1B - candles / history / reconciliation", fontSize = MaterialTheme.typography.bodySmall.fontSize, color = TextSecondary)
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(status.symbols) { s ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(s.symbol, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text(
                            s.reconciliation,
                            color = when {
                                s.reconciliation == "MATCH" -> GreenProfit
                                s.reconciliation == "WAITING" || s.reconciliation == "PENDING" -> AmberWarn
                                else -> RedLoss
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("M1: ${s.m1Bars}", color = TextSecondary)
                        Text("M5: ${s.m5Bars}", color = TextSecondary)
                        Text(String.format(Locale.US, "compl: %.1f%%", s.completeness), color = TextSecondary)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("gaps: ${s.gaps}", color = if (s.gaps == 0) GreenProfit else RedLoss)
                        Text("dup: ${s.duplicates}", color = if (s.duplicates == 0) GreenProfit else RedLoss)
                        Text("trades: ${s.tradesApplied}", color = TextSecondary)
                        Text("closed: ${s.candlesClosed}", color = TextSecondary)
                    }
                }
            }
        }
    }
}

// FAZA 3 - karta statusu modelu (dodawana na dole DataScreen)
@Composable
fun ModelStatusCard(status: com.alpha7.demo.engine.prediction.ModelStatus) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CardDark).padding(14.dp)) {
        Text("PREDICTION MODEL (FAZA 3)", fontWeight = FontWeight.Bold, color = AccentCyan, fontSize = MaterialTheme.typography.labelMedium.fontSize)
        Spacer(Modifier.height(6.dp))
        Text(if (status.trained) "READY" else status.message, color = if (status.trained) GreenProfit else AmberWarn, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text("Samples: ${status.samples}", color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
        Text(String.format(java.util.Locale.US, "Brier %.3f | BaseRate %.3f | ECE %.3f", status.brier, status.baseRate, status.calibrationError),
            color = TextSecondary, fontSize = MaterialTheme.typography.labelSmall.fontSize)
    }
}
