package com.example.engine

import com.example.data.broker.pipSizeFor
import com.example.data.model.AccountTelemetry
import com.example.data.model.LivePosition
import com.example.data.model.MarketQuote
import com.example.data.model.OrderSide
import com.example.data.model.RetracementSnapshot
import com.example.data.model.RiskSettings
import com.example.data.model.SignalBias
import com.example.data.model.SizingMode
import com.example.data.model.StopLossMode
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

sealed interface RiskDecision {
    data class Approved(
        val side: OrderSide,
        val volume: Double,
        val stopLoss: Double,
        val takeProfit: Double
    ) : RiskDecision

    data class Blocked(val reason: String) : RiskDecision
}

/**
 * Pre-trade risk guardrail that validates spread, drawdown limits, concurrent positions,
 * UTC session windows, and computes lot sizes plus SL/TP targets.
 */
object RiskGuard {

    fun evaluate(
        snapshot: RetracementSnapshot,
        quote: MarketQuote,
        telemetry: AccountTelemetry,
        openPositions: List<LivePosition>,
        risk: RiskSettings,
        realizedDailyPnlUsd: Double,
        nowUtcMs: Long = System.currentTimeMillis()
    ): RiskDecision {
        val side = when (snapshot.signalBias) {
            SignalBias.BULLISH_BUY -> OrderSide.BUY
            SignalBias.BEARISH_SELL -> OrderSide.SELL
            SignalBias.STANDBY_WAIT -> return RiskDecision.Blocked("No active 0.68 Golden signal")
        }

        if (openPositions.size >= risk.maxOpenPositions) {
            return RiskDecision.Blocked("Max open positions reached (${openPositions.size}/${risk.maxOpenPositions})")
        }

        if (quote.spreadPips > risk.maxSpreadPips) {
            return RiskDecision.Blocked(
                "Spread ${String.format("%.1f", quote.spreadPips)}p exceeds max ${String.format("%.1f", risk.maxSpreadPips)}p"
            )
        }

        val balance = telemetry.balance.coerceAtLeast(1.0)
        val floatingPnl = openPositions.sumOf { it.profitUsd }
        val totalDailyLoss = -(realizedDailyPnlUsd + floatingPnl)
        val drawdownPct = (totalDailyLoss / balance) * 100.0
        if (drawdownPct >= risk.maxDailyDrawdownPercent) {
            return RiskDecision.Blocked(
                "Daily drawdown limit hit (${String.format("%.2f", drawdownPct)}% >= ${risk.maxDailyDrawdownPercent}%)"
            )
        }

        if (risk.sessionFilterEnabled && !isWithinUtcSession(nowUtcMs, risk.sessionStartHourUtc.toInt(), risk.sessionEndHourUtc.toInt())) {
            return RiskDecision.Blocked("Outside active UTC session (${risk.sessionStartHourUtc}:00–${risk.sessionEndHourUtc}:00)")
        }

        val entryPrice = if (side == OrderSide.BUY) quote.ask else quote.bid
        val pip = pipSizeFor(snapshot.symbol)
        val minSlDist = pip * 10.0

        val slDistance = when (risk.parsedStopLossMode) {
            StopLossMode.SWING_INVALIDATION -> {
                val invalidation = if (side == OrderSide.BUY) snapshot.swingLow - pip * 4.0 else snapshot.swingHigh + pip * 4.0
                max(abs(entryPrice - invalidation), minSlDist)
            }
            StopLossMode.ATR_MULTIPLE -> {
                max(snapshot.atr * risk.atrMultiplier, minSlDist)
            }
            StopLossMode.FIXED_PIPS -> {
                max(risk.stopLossPips * pip, minSlDist)
            }
        }

        val stopLoss = if (side == OrderSide.BUY) entryPrice - slDistance else entryPrice + slDistance
        val takeProfit = if (side == OrderSide.BUY) {
            entryPrice + slDistance * risk.takeProfitRatio
        } else {
            (entryPrice - slDistance * risk.takeProfitRatio).coerceAtLeast(pip)
        }

        val volume = when (risk.parsedSizingMode) {
            SizingMode.FIXED_LOT -> risk.fixedLotSize
            SizingMode.EQUITY_RISK_PERCENT -> {
                val riskDollars = telemetry.equity.coerceAtLeast(100.0) * (risk.riskPercentPerTrade / 100.0)
                val slPips = (slDistance / pip).coerceAtLeast(5.0)
                val dollarPerPipPerLot = if (snapshot.symbol.contains("BTC", true)) 1.0 else 10.0
                val rawLot = riskDollars / (slPips * dollarPerPipPerLot)
                (round(rawLot * 100.0) / 100.0).coerceIn(0.01, 50.0)
            }
        }

        return RiskDecision.Approved(
            side = side,
            volume = volume.coerceIn(0.01, 100.0),
            stopLoss = stopLoss,
            takeProfit = takeProfit
        )
    }

    private fun isWithinUtcSession(nowMs: Long, startHour: Int, endHour: Int): Boolean {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return if (startHour <= endHour) {
            hour in startHour..endHour
        } else {
            hour >= startHour || hour <= endHour
        }
    }
}
