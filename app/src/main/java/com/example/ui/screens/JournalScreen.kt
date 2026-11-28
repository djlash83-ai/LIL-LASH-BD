package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.EngineLogEntry
import com.example.data.model.LivePosition
import com.example.data.model.OrderSide
import com.example.data.model.TradeJournalEntry
import com.example.data.model.TradeStatus
import com.example.ui.theme.MonoStyles
import com.example.ui.theme.TitanTheme
import com.example.ui.viewmodel.EngineRuntimeState
import com.example.ui.viewmodel.TradingBotViewModel
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun JournalScreen(
    engine: EngineRuntimeState,
    journalUiState: UiState<List<TradeJournalEntry>>,
    onClosePosition: (LivePosition) -> Unit,
    onModifySlTp: (LivePosition, Double, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TitanTheme.colors
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingPosition by remember { mutableStateOf<LivePosition?>(null) }

    val floatingPnl = engine.openPositions.sumOf { it.profitUsd }
    val pnlColor = if (floatingPnl >= 0.0) colors.profit else colors.loss

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // MT5-inspired Live Trade Telemetry Header
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Trade • ${engine.telemetry.serverName.ifBlank { "MT5 Bridge" }}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = String.format("%+.2f %s", floatingPnl, engine.telemetry.currency),
                            style = MonoStyles.Price,
                            color = pnlColor
                        )
                    }
                    HorizontalDivider(color = colors.cardBorder)
                    TelemetryRow("Balance:", String.format("%.2f", engine.telemetry.balance))
                    TelemetryRow("Equity:", String.format("%.2f", engine.telemetry.equity))
                    TelemetryRow("Margin:", String.format("%.2f", engine.telemetry.margin))
                    TelemetryRow("Free margin:", String.format("%.2f", engine.telemetry.freeMargin))
                    TelemetryRow(
                        "Margin Level (%):",
                        if (engine.telemetry.marginLevel > 0.0) String.format("%.2f%%", engine.telemetry.marginLevel) else "—"
                    )
                }
            }

            // Tab Switcher
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf(
                    "Open (${engine.openPositions.size})",
                    "History",
                    "Bot Logs"
                ).forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                        modifier = Modifier.testTag("journal_tab_$index")
                    ) {
                        Text(text = label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    if (engine.openPositions.isEmpty()) {
                        EmptyJournalState(
                            title = "No Open Positions",
                            subtitle = "Start Titan X Bot on Home to scan 0.68 Golden Retracement entries automatically."
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(engine.openPositions, key = { it.ticketId }) { pos ->
                                LivePositionRow(
                                    position = pos,
                                    onClick = { editingPosition = pos }
                                )
                            }
                        }
                    }
                }
                1 -> {
                    when (journalUiState) {
                        UiState.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = colors.gold)
                        }
                        is UiState.Error -> Text(
                            text = journalUiState.message,
                            color = colors.loss,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        is UiState.Success -> {
                            val closed = journalUiState.data.filter { it.parsedStatus == TradeStatus.CLOSED }
                            if (closed.isEmpty()) {
                                EmptyJournalState(
                                    title = "No Closed History Yet",
                                    subtitle = "Closed MT5 and paper sandbox executions are recorded to your cloud journal."
                                )
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(closed, key = { it.id }) { entry ->
                                        JournalHistoryRow(entry)
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (engine.logs.isEmpty()) {
                        EmptyJournalState(
                            title = "Engine Log Ready",
                            subtitle = "Signal evaluations, spread checks, and 0.68 triggers appear here in real time."
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(engine.logs, key = { it.id }) { log ->
                                EngineLogRow(log)
                            }
                        }
                    }
                }
            }
        }
    }

    editingPosition?.let { pos ->
        PositionActionDialog(
            position = pos,
            onDismiss = { editingPosition = null },
            onCloseTrade = {
                onClosePosition(pos)
                editingPosition = null
            },
            onModifySlTp = { sl, tp ->
                onModifySlTp(pos, sl, tp)
                editingPosition = null
            }
        )
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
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
            text = value,
            style = MonoStyles.TicketValue,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun LivePositionRow(
    position: LivePosition,
    onClick: () -> Unit
) {
    val colors = TitanTheme.colors
    val isBuy = position.side == OrderSide.BUY
    val pnlColor = if (position.profitUsd >= 0.0) colors.profit else colors.loss

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag("open_position_${position.ticketId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = position.symbol,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${position.side.name.lowercase()} ${String.format("%.2f", position.volume)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isBuy) colors.feedCyan else colors.loss
                    )
                }
                Text(
                    text = "${TradingBotViewModel.formatPrice(position.symbol, position.openPrice)} → ${
                        TradingBotViewModel.formatPrice(position.symbol, position.currentPrice)
                    }",
                    style = MonoStyles.TicketValue,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "SL ${TradingBotViewModel.formatPrice(position.symbol, position.stopLoss)} • TP ${
                        TradingBotViewModel.formatPrice(position.symbol, position.takeProfit)
                    }",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
            Text(
                text = String.format("%+.2f", position.profitUsd),
                style = MonoStyles.Price,
                color = pnlColor
            )
        }
    }
}

@Composable
private fun JournalHistoryRow(entry: TradeJournalEntry) {
    val colors = TitanTheme.colors
    val pnlColor = if (entry.profitUsd >= 0.0) colors.profit else colors.loss

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${entry.symbol} • ${entry.side} ${String.format("%.2f", entry.volume)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = entry.executionNote.ifBlank { entry.strategyName },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = String.format("%+.2f USD", entry.profitUsd),
                style = MonoStyles.Price,
                color = pnlColor
            )
        }
    }
}

@Composable
private fun EngineLogRow(log: EngineLogEntry) {
    val colors = TitanTheme.colors
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.cardBorder, RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = timeFmt.format(Date(log.timestampMs)),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
            Text(
                text = "[${log.tag}]",
                style = MaterialTheme.typography.labelMedium,
                color = if (log.isAlert) colors.loss else colors.gold
            )
            Text(
                text = log.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun EmptyJournalState(title: String, subtitle: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, TitanTheme.colors.cardBorder, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = TitanTheme.colors.goldSoft)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PositionActionDialog(
    position: LivePosition,
    onDismiss: () -> Unit,
    onCloseTrade: () -> Unit,
    onModifySlTp: (Double, Double) -> Unit
) {
    var slInput by remember { mutableStateOf(TradingBotViewModel.formatPrice(position.symbol, position.stopLoss)) }
    var tpInput by remember { mutableStateOf(TradingBotViewModel.formatPrice(position.symbol, position.takeProfit)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text("${position.symbol} #${position.ticketId}", color = TitanTheme.colors.gold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${position.side.name} ${position.volume} lots • Floating ${String.format("%+.2f", position.profitUsd)} USD",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = slInput,
                    onValueChange = { slInput = it },
                    label = { Text("Stop Loss") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tpInput,
                    onValueChange = { tpInput = it },
                    label = { Text("Take Profit") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onCloseTrade,
                    colors = ButtonDefaults.buttonColors(containerColor = TitanTheme.colors.loss),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close Position at Market")
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = {
                    val sl = slInput.toDoubleOrNull() ?: position.stopLoss
                    val tp = tpInput.toDoubleOrNull() ?: position.takeProfit
                    onModifySlTp(sl, tp)
                }
            ) {
                Text("Update SL/TP")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
