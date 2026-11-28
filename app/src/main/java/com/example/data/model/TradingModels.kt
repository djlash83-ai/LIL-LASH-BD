package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

enum class BrokerType(val label: String, val requiresSecret: Boolean, val defaultEndpoint: String) {
    MT5_METAAPI("MT5 Cloud Bridge (MetaApi)", false, "new-york"),
    OANDA("OANDA v20 Forex & Gold", false, "https://api-fxpractice.oanda.com"),
    BINANCE("Binance Spot & Futures", true, "https://api.binance.com"),
    CUSTOM_REST("Custom MT5 / Broker REST Bridge", false, "https://api.your-mt5-bridge.com"),
    PAPER_SANDBOX("Paper Trading Sandbox", false, "sandbox://titan-paper-engine");

    companion object {
        fun fromRaw(raw: String?): BrokerType =
            entries.firstOrNull { it.name == raw } ?: PAPER_SANDBOX
    }
}

enum class StrategyType(val displayName: String) {
    GOLDEN_068("0.68 Golden Retracement"),
    TREND_PULLBACK("EMA Trend Continuation"),
    LIQUIDITY_SWEEP("Liquidity Sweep Reversal"),
    CUSTOM("Custom Fib Matrix");

    companion object {
        fun fromRaw(raw: String?): StrategyType =
            entries.firstOrNull { it.name == raw } ?: GOLDEN_068
    }
}

enum class EntryMode(val displayName: String, val description: String) {
    PULLBACK_CONFIRM("Pullback + Candle Confirm", "Wait for 0.68 touch & reversal close"),
    ZONE_SCALE("Golden Pocket Scale", "Enter inside 0.618–0.705 golden zone"),
    INSTANT_TOUCH("Instant 0.68 Touch", "Execute immediately at exact 0.680 hit");

    companion object {
        fun fromRaw(raw: String?): EntryMode =
            entries.firstOrNull { it.name == raw } ?: PULLBACK_CONFIRM
    }
}

enum class SizingMode(val displayName: String) {
    FIXED_LOT("Fixed Lot Size"),
    EQUITY_RISK_PERCENT("Dynamic Risk %");

    companion object {
        fun fromRaw(raw: String?): SizingMode =
            entries.firstOrNull { it.name == raw } ?: FIXED_LOT
    }
}

enum class StopLossMode(val displayName: String) {
    SWING_INVALIDATION("Beyond Swing High/Low"),
    ATR_MULTIPLE("ATR Volatility Multiple"),
    FIXED_PIPS("Fixed Pips");

    companion object {
        fun fromRaw(raw: String?): StopLossMode =
            entries.firstOrNull { it.name == raw } ?: SWING_INVALIDATION
    }
}

enum class OrderSide {
    BUY,
    SELL;

    companion object {
        fun fromRaw(raw: String?): OrderSide =
            entries.firstOrNull { it.name == raw } ?: BUY
    }
}

enum class TradeStatus {
    OPEN,
    CLOSED;

    companion object {
        fun fromRaw(raw: String?): TradeStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class SignalBias {
    BULLISH_BUY,
    BEARISH_SELL,
    STANDBY_WAIT
}

@Keep
@IgnoreExtraProperties
data class BrokerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val brokerType: String = BrokerType.PAPER_SANDBOX.name,
    val endpointOrRegion: String = "",
    val accountIdentifier: String = "",
    val serverName: String = "",
    val currency: String = "USD",
    val paperMode: Boolean = true,
    val active: Boolean = false,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedBrokerType: BrokerType get() = BrokerType.fromRaw(brokerType)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "label" to label.trim().take(60),
        "brokerType" to parsedBrokerType.name,
        "endpointOrRegion" to endpointOrRegion.trim().take(160),
        "accountIdentifier" to accountIdentifier.trim().take(80),
        "serverName" to serverName.trim().take(80),
        "currency" to currency.trim().ifBlank { "USD" }.take(10),
        "paperMode" to paperMode,
        "active" to active,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class TradingStrategy(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "0.68 Golden Retracement",
    val strategyType: String = StrategyType.GOLDEN_068.name,
    val symbol: String = "XAUUSD",
    val timeframe: String = "15m",
    val goldenLevel: Double = 0.680,
    val goldenZoneLow: Double = 0.618,
    val goldenZoneHigh: Double = 0.705,
    val swingLookback: Long = 36L,
    val emaFastPeriod: Long = 21L,
    val emaSlowPeriod: Long = 55L,
    val requireTrendFilter: Boolean = true,
    val entryMode: String = EntryMode.PULLBACK_CONFIRM.name,
    val active: Boolean = true,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStrategyType: StrategyType get() = StrategyType.fromRaw(strategyType)
    val parsedEntryMode: EntryMode get() = EntryMode.fromRaw(entryMode)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to name.trim().take(60),
        "strategyType" to parsedStrategyType.name,
        "symbol" to symbol.trim().uppercase().take(20),
        "timeframe" to timeframe,
        "goldenLevel" to goldenLevel,
        "goldenZoneLow" to goldenZoneLow,
        "goldenZoneHigh" to goldenZoneHigh,
        "swingLookback" to swingLookback,
        "emaFastPeriod" to emaFastPeriod,
        "emaSlowPeriod" to emaSlowPeriod,
        "requireTrendFilter" to requireTrendFilter,
        "entryMode" to parsedEntryMode.name,
        "active" to active,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class RiskSettings(
    @DocumentId val id: String = "default",
    val userId: String = "",
    val sizingMode: String = SizingMode.FIXED_LOT.name,
    val fixedLotSize: Double = 0.01,
    val riskPercentPerTrade: Double = 1.0,
    val stopLossMode: String = StopLossMode.SWING_INVALIDATION.name,
    val stopLossPips: Double = 35.0,
    val atrMultiplier: Double = 1.5,
    val takeProfitRatio: Double = 2.2,
    val trailingStopEnabled: Boolean = true,
    val breakEvenAtR: Double = 1.0,
    val maxDailyDrawdownPercent: Double = 4.0,
    val maxOpenPositions: Long = 5L,
    val maxSpreadPips: Double = 35.0,
    val sessionFilterEnabled: Boolean = false,
    val sessionStartHourUtc: Long = 7L,
    val sessionEndHourUtc: Long = 20L,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedSizingMode: SizingMode get() = SizingMode.fromRaw(sizingMode)
    val parsedStopLossMode: StopLossMode get() = StopLossMode.fromRaw(stopLossMode)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "sizingMode" to parsedSizingMode.name,
        "fixedLotSize" to fixedLotSize,
        "riskPercentPerTrade" to riskPercentPerTrade,
        "stopLossMode" to parsedStopLossMode.name,
        "stopLossPips" to stopLossPips,
        "atrMultiplier" to atrMultiplier,
        "takeProfitRatio" to takeProfitRatio,
        "trailingStopEnabled" to trailingStopEnabled,
        "breakEvenAtR" to breakEvenAtR,
        "maxDailyDrawdownPercent" to maxDailyDrawdownPercent,
        "maxOpenPositions" to maxOpenPositions,
        "maxSpreadPips" to maxSpreadPips,
        "sessionFilterEnabled" to sessionFilterEnabled,
        "sessionStartHourUtc" to sessionStartHourUtc,
        "sessionEndHourUtc" to sessionEndHourUtc,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class TradeJournalEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ticketId: String = "",
    val brokerLabel: String = "",
    val symbol: String = "",
    val side: String = OrderSide.BUY.name,
    val volume: Double = 0.01,
    val openPrice: Double = 0.0,
    val closePrice: Double = 0.0,
    val stopLoss: Double = 0.0,
    val takeProfit: Double = 0.0,
    val profitUsd: Double = 0.0,
    val retracementRatio: Double = 0.680,
    val strategyName: String = "",
    val executionNote: String = "",
    val status: String = TradeStatus.OPEN.name,
    val paperTrade: Boolean = true,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedSide: OrderSide get() = OrderSide.fromRaw(side)
    val parsedStatus: TradeStatus get() = TradeStatus.fromRaw(status)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "ticketId" to ticketId.trim().take(80),
        "brokerLabel" to brokerLabel.trim().take(60),
        "symbol" to symbol.trim().uppercase().take(20),
        "side" to parsedSide.name,
        "volume" to volume,
        "openPrice" to openPrice,
        "closePrice" to closePrice,
        "stopLoss" to stopLoss,
        "takeProfit" to takeProfit,
        "profitUsd" to profitUsd,
        "retracementRatio" to retracementRatio,
        "strategyName" to strategyName.trim().take(60),
        "executionNote" to executionNote.trim().take(240),
        "status" to parsedStatus.name,
        "paperTrade" to paperTrade,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

data class Candle(
    val timestampMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double = 0.0
)

data class MarketQuote(
    val symbol: String,
    val bid: Double,
    val ask: Double,
    val spreadPips: Double,
    val timestampMs: Long
)

data class AccountTelemetry(
    val balance: Double = 0.0,
    val equity: Double = 0.0,
    val margin: Double = 0.0,
    val freeMargin: Double = 0.0,
    val marginLevel: Double = 0.0,
    val currency: String = "USD",
    val serverName: String = "",
    val leverage: Int = 100,
    val paperMode: Boolean = true,
    val connected: Boolean = false
)

data class LivePosition(
    val ticketId: String,
    val journalDocId: String? = null,
    val symbol: String,
    val side: OrderSide,
    val volume: Double,
    val openPrice: Double,
    val currentPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val profitUsd: Double,
    val openedAtMs: Long,
    val strategyName: String = "0.68 Golden Retracement",
    val retracementRatio: Double = 0.680,
    val paperTrade: Boolean = true
)

data class RetracementSnapshot(
    val symbol: String = "XAUUSD",
    val timeframe: String = "15m",
    val swingHigh: Double = 0.0,
    val swingLow: Double = 0.0,
    val uptrend: Boolean = true,
    val fib382: Double = 0.0,
    val fib500: Double = 0.0,
    val fib618: Double = 0.0,
    val golden680: Double = 0.0,
    val fib705: Double = 0.0,
    val fib786: Double = 0.0,
    val currentPrice: Double = 0.0,
    val currentRetracementRatio: Double = 0.0,
    val inGoldenZone: Boolean = false,
    val emaFast: Double = 0.0,
    val emaSlow: Double = 0.0,
    val atr: Double = 0.0,
    val signalBias: SignalBias = SignalBias.STANDBY_WAIT,
    val reason: String = "Awaiting live candle feed"
)

data class EngineLogEntry(
    val id: String,
    val timestampMs: Long,
    val tag: String,
    val message: String,
    val isAlert: Boolean = false
)
