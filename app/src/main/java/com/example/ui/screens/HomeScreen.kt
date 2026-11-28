package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BrokerProfile
import com.example.data.model.SignalBias
import com.example.data.model.TradingStrategy
import com.example.ui.components.GoldenRetracementChart
import com.example.ui.theme.MonoStyles
import com.example.ui.theme.TitanTheme
import com.example.ui.viewmodel.EngineRuntimeState
import com.example.ui.viewmodel.TradingBotViewModel

private val QUICK_PAIRS = listOf("XAUUSD", "BTCUSD", "EURUSD", "GBPUSD", "USDJPY", "NAS100")

@Composable
fun HomeScreen(
    engine: EngineRuntimeState,
    activeBroker: BrokerProfile?,
    activeStrategy: TradingStrategy,
    onToggleEngine: () -> Unit,
    onScanOnce: () -> Unit,
    onSelectSymbol: (String) -> Unit,
    onOpenJournal: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TitanTheme.colors
    val infiniteTransition = rememberInfiniteTransition(label = "titan_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (engine.running) 1.06f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(950),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val statusColor by animateColorAsState(
        targetValue = if (engine.running) colors.profit else colors.gold,
        label = "status_color"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Status Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (engine.running) colors.profit else colors.feedCyan)
                    )
                    Text(
                        text = if (engine.running) "MARKET FEED LIVE" else "MARKET FEED READY",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (engine.running) colors.profit else colors.feedCyan
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (engine.running) colors.profitContainer else colors.goldContainer,
                    modifier = Modifier
                        .border(
                            1.dp,
                            statusColor.copy(alpha = 0.65f),
                            RoundedCornerShape(50)
                        )
                        .clickable { onOpenAccount() }
                        .testTag("broker_status_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (engine.running) "ENGINE LIVE" else "STANDBY",
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor
                        )
                    }
                }
            }

            // Active Broker Banner
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(14.dp))
                    .clickable { onOpenAccount() }
                    .testTag("active_broker_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeBroker?.label ?: "Configure Broker & MT5 API Keys",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (activeBroker != null) {
                                "${activeBroker.parsedBrokerType.label} • ${if (activeBroker.paperMode) "PAPER" else "LIVE"}"
                            } else {
                                "Tap to add MT5 MetaApi, OANDA, or Binance key"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${engine.telemetry.currency} ${String.format("%.2f", engine.telemetry.equity)}",
                            style = MonoStyles.Price,
                            color = colors.gold
                        )
                        Text(
                            text = "Equity",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }

            // Hero TITAN CORE Card (matching video layout)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                colors.gold.copy(alpha = 0.6f),
                                colors.cardBorder,
                                statusColor.copy(alpha = 0.5f)
                            )
                        ),
                        RoundedCornerShape(22.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TITAN CORE",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.goldSoft
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (engine.running) colors.profitContainer else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (engine.running) "● ONLINE" else "● STANDBY",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (engine.running) colors.profit else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(116.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .border(
                                    1.dp,
                                    statusColor.copy(alpha = 0.5f),
                                    RoundedCornerShape(18.dp)
                                )
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_titan_core),
                                contentDescription = "Titan X Core Robot",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = activeStrategy.symbol,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val livePrice = engine.quote?.bid ?: engine.retracement.currentPrice
                            Text(
                                text = if (livePrice > 0.0) {
                                    TradingBotViewModel.formatPrice(activeStrategy.symbol, livePrice)
                                } else {
                                    "—"
                                },
                                style = MonoStyles.HeroMetric,
                                color = colors.gold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val bias = engine.retracement.signalBias
                                val biasColor = when (bias) {
                                    SignalBias.BULLISH_BUY -> colors.profit
                                    SignalBias.BEARISH_SELL -> colors.loss
                                    SignalBias.STANDBY_WAIT -> colors.feedCyan
                                }
                                Icon(
                                    imageVector = if (engine.retracement.uptrend) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown,
                                    contentDescription = "Trend bias",
                                    tint = biasColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = when (bias) {
                                        SignalBias.BULLISH_BUY -> "BUY • 0.68 TRIGGER"
                                        SignalBias.BEARISH_SELL -> "SELL • 0.68 TRIGGER"
                                        SignalBias.STANDBY_WAIT -> "FIB ${String.format("%.3f", engine.retracement.currentRetracementRatio)}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = biasColor
                                )
                            }
                        }
                    }

                    // Instrument Quick Switcher
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QUICK_PAIRS.forEach { sym ->
                            val selected = activeStrategy.symbol.equals(sym, ignoreCase = true)
                            AssistChip(
                                onClick = { onSelectSymbol(sym) },
                                label = {
                                    Text(
                                        text = sym,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (selected) colors.goldContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = if (selected) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                border = AssistChipDefaults.assistChipBorder(
                                    enabled = true,
                                    borderColor = if (selected) colors.gold else colors.cardBorder
                                ),
                                modifier = Modifier.testTag("pair_chip_$sym")
                            )
                        }
                    }
                }
            }

            // Live 0.68 Golden Retracement Chart Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${activeStrategy.name} (${activeStrategy.timeframe})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = engine.retracement.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (engine.retracement.inGoldenZone) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onScanOnce,
                            modifier = Modifier.testTag("scan_once_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Scan market now",
                                tint = colors.gold
                            )
                        }
                    }

                    GoldenRetracementChart(
                        candles = engine.candles,
                        snapshot = engine.retracement,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(165.dp)
                    )

                    // 0.68 Golden Pocket Proximity Bar
                    val ratio = engine.retracement.currentRetracementRatio.toFloat().coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "0.68 Trigger: ${
                                    if (engine.retracement.golden680 > 0.0) {
                                        TradingBotViewModel.formatPrice(activeStrategy.symbol, engine.retracement.golden680)
                                    } else "—"
                                }",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.goldSoft
                            )
                            Text(
                                text = "Spread: ${String.format("%.1f", engine.quote?.spreadPips ?: 0.0)} pips",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (engine.retracement.inGoldenZone) colors.profit else colors.gold,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }

            // Central TITAN X BOT Engine Controls (matching video's iconic bottom command cluster)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "YOUR TRADING ROBOT",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
                Text(
                    text = "TITAN X BOT",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Journal Quick Action
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenJournal() }
                            .padding(12.dp)
                            .testTag("home_journal_shortcut")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .size(48.dp)
                                .border(1.dp, colors.cardBorder, CircleShape)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Assessment,
                                    contentDescription = "Open Journal",
                                    tint = colors.goldSoft
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "JOURNAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Giant Central Play / Stop Engine Button
                    Surface(
                        shape = CircleShape,
                        color = if (engine.running) colors.gold else colors.gold,
                        shadowElevation = 12.dp,
                        modifier = Modifier
                            .size(84.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .clickable { onToggleEngine() }
                            .testTag("engine_toggle_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.background(
                                Brush.radialGradient(
                                    listOf(colors.goldSoft, colors.gold)
                                )
                            )
                        ) {
                            Icon(
                                imageVector = if (engine.running) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = if (engine.running) "Stop Titan X Engine" else "Start Titan X Engine",
                                tint = colors.surfaceDeep,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }

                    // Setup Quick Action
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenSetup() }
                            .padding(12.dp)
                            .testTag("home_setup_shortcut")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .size(48.dp)
                                .border(1.dp, colors.cardBorder, CircleShape)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "Open Strategy Setup",
                                    tint = colors.goldSoft
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "SETUP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
