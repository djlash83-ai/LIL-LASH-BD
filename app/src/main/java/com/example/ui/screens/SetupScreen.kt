package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.EntryMode
import com.example.data.model.RiskSettings
import com.example.data.model.SizingMode
import com.example.data.model.StopLossMode
import com.example.data.model.StrategyType
import com.example.data.model.TradingStrategy
import com.example.ui.theme.MonoStyles
import com.example.ui.theme.TitanTheme
import com.example.ui.viewmodel.UiState
import kotlin.math.roundToInt

private val TIMEFRAMES = listOf("1m", "5m", "15m", "30m", "1h", "4h")

@Composable
fun SetupScreen(
    strategiesUiState: UiState<List<TradingStrategy>>,
    activeStrategy: TradingStrategy,
    riskSettings: RiskSettings,
    onActivateStrategy: (String) -> Unit,
    onSaveStrategy: (TradingStrategy) -> Unit,
    onSaveRiskSettings: (RiskSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TitanTheme.colors

    // Strategy form state synced to activeStrategy
    var strategyId by remember(activeStrategy.id) { mutableStateOf(activeStrategy.id) }
    var strategyName by remember(activeStrategy.id) { mutableStateOf(activeStrategy.name) }
    var strategyType by remember(activeStrategy.id) { mutableStateOf(activeStrategy.parsedStrategyType) }
    var symbol by remember(activeStrategy.id) { mutableStateOf(activeStrategy.symbol) }
    var timeframe by remember(activeStrategy.id) { mutableStateOf(activeStrategy.timeframe) }
    var goldenLevel by remember(activeStrategy.id) { mutableDoubleStateOf(activeStrategy.goldenLevel) }
    var goldenZoneLow by remember(activeStrategy.id) { mutableDoubleStateOf(activeStrategy.goldenZoneLow) }
    var goldenZoneHigh by remember(activeStrategy.id) { mutableDoubleStateOf(activeStrategy.goldenZoneHigh) }
    var swingLookback by remember(activeStrategy.id) { mutableLongStateOf(activeStrategy.swingLookback) }
    var requireTrendFilter by remember(activeStrategy.id) { mutableStateOf(activeStrategy.requireTrendFilter) }
    var entryMode by remember(activeStrategy.id) { mutableStateOf(activeStrategy.parsedEntryMode) }

    // Risk settings state synced to Firestore
    var sizingMode by remember { mutableStateOf(riskSettings.parsedSizingMode) }
    var fixedLot by remember { mutableDoubleStateOf(riskSettings.fixedLotSize) }
    var riskPct by remember { mutableDoubleStateOf(riskSettings.riskPercentPerTrade) }
    var slMode by remember { mutableStateOf(riskSettings.parsedStopLossMode) }
    var tpRatio by remember { mutableDoubleStateOf(riskSettings.takeProfitRatio) }
    var trailingEnabled by remember { mutableStateOf(riskSettings.trailingStopEnabled) }
    var maxDailyDrawdown by remember { mutableDoubleStateOf(riskSettings.maxDailyDrawdownPercent) }
    var maxOpenPos by remember { mutableLongStateOf(riskSettings.maxOpenPositions) }
    var maxSpreadPips by remember { mutableDoubleStateOf(riskSettings.maxSpreadPips) }
    var sessionFilter by remember { mutableStateOf(riskSettings.sessionFilterEnabled) }

    LaunchedEffect(riskSettings) {
        sizingMode = riskSettings.parsedSizingMode
        fixedLot = riskSettings.fixedLotSize
        riskPct = riskSettings.riskPercentPerTrade
        slMode = riskSettings.parsedStopLossMode
        tpRatio = riskSettings.takeProfitRatio
        trailingEnabled = riskSettings.trailingStopEnabled
        maxDailyDrawdown = riskSettings.maxDailyDrawdownPercent
        maxOpenPos = riskSettings.maxOpenPositions
        maxSpreadPips = riskSettings.maxSpreadPips
        sessionFilter = riskSettings.sessionFilterEnabled
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Saved Presets Selector
            val presets = (strategiesUiState as? UiState.Success)?.data.orEmpty()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "STRATEGY PRESETS",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
                OutlinedButton(
                    onClick = {
                        strategyId = ""
                        strategyName = "Custom 0.68 Preset"
                        strategyType = StrategyType.GOLDEN_068
                        goldenLevel = 0.680
                        goldenZoneLow = 0.618
                        goldenZoneHigh = 0.705
                    },
                    modifier = Modifier.testTag("new_strategy_preset_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("New Preset")
                }
            }

            if (presets.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = preset.id == activeStrategy.id && strategyId == preset.id,
                            onClick = { onActivateStrategy(preset.id) },
                            label = { Text("${preset.name} (${preset.symbol})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.goldContainer,
                                selectedLabelColor = colors.gold
                            )
                        )
                    }
                }
            }

            // 0.68 Golden Retracement Strategy Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.gold.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, tint = colors.gold)
                        Text(
                            text = "0.68 Golden Retracement Engine",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.gold
                        )
                    }

                    OutlinedTextField(
                        value = strategyName,
                        onValueChange = { strategyName = it },
                        label = { Text("Strategy Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = symbol,
                        onValueChange = { symbol = it.uppercase() },
                        label = { Text("Instrument / Pair (e.g. XAUUSD, BTCUSD, EURUSD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Strategy Mode", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StrategyType.entries.forEach { type ->
                            FilterChip(
                                selected = strategyType == type,
                                onClick = { strategyType = type },
                                label = { Text(type.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.goldContainer,
                                    selectedLabelColor = colors.gold
                                )
                            )
                        }
                    }

                    Text("Timeframe", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TIMEFRAMES.forEach { tf ->
                            FilterChip(
                                selected = timeframe == tf,
                                onClick = { timeframe = tf },
                                label = { Text(tf) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.goldContainer,
                                    selectedLabelColor = colors.gold
                                )
                            )
                        }
                    }

                    // 0.680 Golden Trigger Slider
                    SliderRow(
                        label = "Golden Trigger Level",
                        valueText = String.format("%.3f", goldenLevel),
                        value = goldenLevel.toFloat(),
                        range = 0.55f..0.80f,
                        onValueChange = { raw ->
                            val rounded = (raw * 1000).roundToInt() / 1000.0
                            goldenLevel = rounded.coerceIn(goldenZoneLow, goldenZoneHigh)
                        }
                    )

                    SliderRow(
                        label = "Golden Zone Floor",
                        valueText = String.format("%.3f", goldenZoneLow),
                        value = goldenZoneLow.toFloat(),
                        range = 0.382f..0.679f,
                        onValueChange = { raw ->
                            val rounded = ((raw * 1000).roundToInt() / 1000.0).coerceAtMost(goldenLevel)
                            goldenZoneLow = rounded
                        }
                    )

                    SliderRow(
                        label = "Golden Zone Ceiling",
                        valueText = String.format("%.3f", goldenZoneHigh),
                        value = goldenZoneHigh.toFloat(),
                        range = 0.680f..0.886f,
                        onValueChange = { raw ->
                            val rounded = ((raw * 1000).roundToInt() / 1000.0).coerceAtLeast(goldenLevel)
                            goldenZoneHigh = rounded
                        }
                    )

                    SliderRow(
                        label = "Swing Lookback Candles",
                        valueText = "$swingLookback bars",
                        value = swingLookback.toFloat(),
                        range = 12f..120f,
                        onValueChange = { swingLookback = it.roundToInt().toLong() }
                    )

                    Text("Trigger Confirmation", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        EntryMode.entries.forEach { mode ->
                            FilterChip(
                                selected = entryMode == mode,
                                onClick = { entryMode = mode },
                                label = { Text("${mode.displayName} — ${mode.description}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.goldContainer,
                                    selectedLabelColor = colors.gold
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("EMA Trend Alignment Filter", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Require EMA ${activeStrategy.emaFastPeriod}/${activeStrategy.emaSlowPeriod} alignment before 0.68 entry",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = requireTrendFilter, onCheckedChange = { requireTrendFilter = it })
                    }

                    Button(
                        onClick = {
                            onSaveStrategy(
                                activeStrategy.copy(
                                    id = strategyId,
                                    name = strategyName.ifBlank { "0.68 Golden Retracement" },
                                    strategyType = strategyType.name,
                                    symbol = symbol.ifBlank { "XAUUSD" },
                                    timeframe = timeframe,
                                    goldenLevel = goldenLevel,
                                    goldenZoneLow = goldenZoneLow,
                                    goldenZoneHigh = goldenZoneHigh,
                                    swingLookback = swingLookback,
                                    requireTrendFilter = requireTrendFilter,
                                    entryMode = entryMode.name,
                                    active = true
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.gold,
                            contentColor = colors.surfaceDeep
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_strategy_button")
                    ) {
                        Text("Save Strategy Preset", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }

            // Advanced Risk Management Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = colors.profit)
                        Text(
                            text = "Advanced Risk Management",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.profit
                        )
                    }

                    Text("Position Sizing", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SizingMode.entries.forEach { mode ->
                            FilterChip(
                                selected = sizingMode == mode,
                                onClick = { sizingMode = mode },
                                label = { Text(mode.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.profitContainer,
                                    selectedLabelColor = colors.profit
                                )
                            )
                        }
                    }

                    if (sizingMode == SizingMode.FIXED_LOT) {
                        SliderRow(
                            label = "Fixed Lot Size",
                            valueText = String.format("%.2f lots", fixedLot),
                            value = fixedLot.toFloat(),
                            range = 0.01f..2.00f,
                            onValueChange = { fixedLot = ((it * 100).roundToInt() / 100.0).coerceAtLeast(0.01) }
                        )
                    } else {
                        SliderRow(
                            label = "Equity Risk Per Trade",
                            valueText = String.format("%.1f%%", riskPct),
                            value = riskPct.toFloat(),
                            range = 0.2f..5.0f,
                            onValueChange = { riskPct = ((it * 10).roundToInt() / 10.0).coerceAtLeast(0.1) }
                        )
                    }

                    Text("Stop-Loss Method", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StopLossMode.entries.forEach { mode ->
                            FilterChip(
                                selected = slMode == mode,
                                onClick = { slMode = mode },
                                label = { Text(mode.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.profitContainer,
                                    selectedLabelColor = colors.profit
                                )
                            )
                        }
                    }

                    SliderRow(
                        label = "Take Profit Reward Ratio",
                        valueText = "1 : ${String.format("%.1f", tpRatio)}",
                        value = tpRatio.toFloat(),
                        range = 1.0f..5.0f,
                        onValueChange = { tpRatio = (it * 10).roundToInt() / 10.0 }
                    )

                    SliderRow(
                        label = "Max Daily Drawdown Kill-Switch",
                        valueText = "${String.format("%.1f", maxDailyDrawdown)}%",
                        value = maxDailyDrawdown.toFloat(),
                        range = 0.5f..15.0f,
                        onValueChange = { maxDailyDrawdown = (it * 10).roundToInt() / 10.0 }
                    )

                    SliderRow(
                        label = "Max Open Positions",
                        valueText = "$maxOpenPos trades",
                        value = maxOpenPos.toFloat(),
                        range = 1f..20f,
                        onValueChange = { maxOpenPos = it.roundToInt().toLong() }
                    )

                    SliderRow(
                        label = "Max Spread Filter",
                        valueText = "${String.format("%.0f", maxSpreadPips)} pips",
                        value = maxSpreadPips.toFloat(),
                        range = 2f..100f,
                        onValueChange = { maxSpreadPips = it.roundToInt().toDouble() }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto Break-Even & Trailing Stop", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Moves SL to entry at ${riskSettings.breakEvenAtR}R",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = trailingEnabled, onCheckedChange = { trailingEnabled = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Session Time Window (UTC)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Restrict entries to ${riskSettings.sessionStartHourUtc}:00–${riskSettings.sessionEndHourUtc}:00 UTC",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = sessionFilter, onCheckedChange = { sessionFilter = it })
                    }

                    Button(
                        onClick = {
                            onSaveRiskSettings(
                                riskSettings.copy(
                                    sizingMode = sizingMode.name,
                                    fixedLotSize = fixedLot,
                                    riskPercentPerTrade = riskPct,
                                    stopLossMode = slMode.name,
                                    takeProfitRatio = tpRatio,
                                    trailingStopEnabled = trailingEnabled,
                                    maxDailyDrawdownPercent = maxDailyDrawdown,
                                    maxOpenPositions = maxOpenPos,
                                    maxSpreadPips = maxSpreadPips,
                                    sessionFilterEnabled = sessionFilter
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.profit,
                            contentColor = colors.surfaceDeep
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_risk_button")
                    ) {
                        Text("Save Risk Guardrails", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MonoStyles.TicketValue,
                color = TitanTheme.colors.goldSoft
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = TitanTheme.colors.gold,
                activeTrackColor = TitanTheme.colors.gold,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}
