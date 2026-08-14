package com.alpha7.demo

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alpha7.demo.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Alpha7Services.init(applicationContext)
        
        // Start foreground service for background trading
        val serviceIntent = Intent(this, Alpha7ForegroundService::class.java)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        setContent { Alpha7App() }
    }
}

@Composable
fun Alpha7App(vm: Alpha7ViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    var selectedTab by remember { mutableStateOf(0) }
    val candleService = Alpha7Services.candleService()

    MaterialTheme(colorScheme = darkColorScheme(background = BgDark, surface = CardDark, primary = AccentCyan, onBackground = TextPrimary, onSurface = TextPrimary)) {
        Scaffold(containerColor = BgDark, bottomBar = { BottomBarV4(selectedTab) { selectedTab = it } }) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).background(BgDark)) {
                when (selectedTab) {
                    0 -> DashboardScreen(state) { vm.selectSymbol(it) }
                    1 -> LiveChartScreen(state)
                    2 -> PortfolioScreen(state)
                    3 -> LabScreen(state) { vm.refreshStrategies() }
                    4 -> if (candleService != null) DataScreen(candleService) else Text("Data Engine niedostepny", color = TextSecondary)
                    5 -> SettingsScreen(state) { vm.updateSettings(it) }
                    6 -> ExperimentScreen(state)
                }
            }
        }
    }
}

@Composable
fun LabScreen(state: UiState, onRefresh: () -> Unit) {
    var labTab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = labTab == 0, onClick = { labTab = 0 }, label = { Text("Strategy Lab") })
            FilterChip(selected = labTab == 1, onClick = { labTab = 1 }, label = { Text("Memory") })
        }
        when (labTab) {
            0 -> StrategyLabScreen(state)
            1 -> MemoryScreen(state)
        }
    }
}

@Composable
fun BottomBarV4(selected: Int, onSelect: (Int) -> Unit) {
    NavigationBar(containerColor = CardDark) {
        val items = listOf(
            "Scan" to Icons.Filled.Dashboard,
            "Live" to Icons.Filled.ShowChart,
            "Portfel" to Icons.Filled.AccountBalanceWallet,
            "Lab" to Icons.Filled.Biotech,
            "Data" to Icons.Filled.Storage,
            "Config" to Icons.Filled.Settings,
            "A/B LAB" to Icons.Filled.Science
        )
        items.forEachIndexed { index, (label, icon) ->
            NavigationBarItem(selected = selected == index, onClick = { onSelect(index) }, icon = { Icon(icon, contentDescription = label) }, label = { Text(label, fontSize = MaterialTheme.typography.labelSmall.fontSize) })
        }
    }
}
