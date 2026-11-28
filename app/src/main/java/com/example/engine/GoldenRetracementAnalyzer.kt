package com.example.engine

import com.example.data.model.Candle
import com.example.data.model.EntryMode
import com.example.data.model.RetracementSnapshot
import com.example.data.model.SignalBias
import com.example.data.model.StrategyType
import com.example.data.model.TradingStrategy
import kotlin.math.abs
import kotlin.math.max

/**
 * Pure Kotlin market structure & Fibonacci 0.68 Golden Retracement engine.
 * Detects the active impulse leg over [TradingStrategy.swingLookback], computes exact
 * retracement bands (0.382, 0.500, 0.618, 0.680, 0.705, 0.786), evaluates EMA trend bias,
 * and signals entries according to [TradingStrategy.parsedEntryMode].
 */
object GoldenRetracementAnalyzer {

    fun analyze(
        candles: List<Candle>,
        strategy: TradingStrategy
    ): RetracementSnapshot {
        if (candles.size < 12) {
            val latest = candles.lastOrNull()?.close ?: 0.0
            return RetracementSnapshot(
                symbol = strategy.symbol,
                timeframe = strategy.timeframe,
                currentPrice = latest,
                reason = "Buffering candle history (${candles.size}/12)"
            )
        }

        val lookback = strategy.swingLookback.toInt().coerceIn(10, candles.size)
        val window = candles.takeLast(lookback)
        var highIdx = 0
        var lowIdx = 0
        for (i in window.indices) {
            if (window[i].high >= window[highIdx].high) highIdx = i
            if (window[i].low <= window[lowIdx].low) lowIdx = i
        }

        val swingHigh = window[highIdx].high
        val swingLow = window[lowIdx].low
        val range = (swingHigh - swingLow).coerceAtLeast(1e-9)

        // Bullish impulse if swing low occurred before swing high
        val uptrendImpulse = lowIdx <= highIdx

        fun retracementPrice(ratio: Double): Double = if (uptrendImpulse) {
            swingHigh - range * ratio
        } else {
            swingLow + range * ratio
        }

        val fib382 = retracementPrice(0.382)
        val fib500 = retracementPrice(0.500)
        val fib618 = retracementPrice(strategy.goldenZoneLow)
        val golden680 = retracementPrice(strategy.goldenLevel)
        val fib705 = retracementPrice(strategy.goldenZoneHigh)
        val fib786 = retracementPrice(0.786)

        val closes = candles.map { it.close }
        val emaFast = calculateEma(closes, strategy.emaFastPeriod.toInt())
        val emaSlow = calculateEma(closes, strategy.emaSlowPeriod.toInt())
        val atr = calculateAtr(candles, period = 14)

        val latest = candles.last()
        val prev = candles[candles.lastIndex - 1]
        val currentPrice = latest.close

        val rawRatio = if (uptrendImpulse) {
            (swingHigh - currentPrice) / range
        } else {
            (currentPrice - swingLow) / range
        }
        val clampedRatio = rawRatio.coerceIn(0.0, 1.5)

        val inGoldenZone = rawRatio in strategy.goldenZoneLow..strategy.goldenZoneHigh
        val trendBullish = emaFast >= emaSlow
        val trendAligned = if (!strategy.requireTrendFilter) {
            true
        } else {
            (uptrendImpulse && trendBullish) || (!uptrendImpulse && !trendBullish)
        }

        val touchedGolden = abs(rawRatio - strategy.goldenLevel) <= 0.025 ||
            (uptrendImpulse && latest.low <= golden680 && latest.high >= fib705) ||
            (!uptrendImpulse && latest.high >= golden680 && latest.low <= fib705)

        val candleRejection = if (uptrendImpulse) {
            latest.close > latest.open && (latest.low <= fib618 || prev.low <= fib618)
        } else {
            latest.close < latest.open && (latest.high >= fib618 || prev.high >= fib618)
        }

        val triggered = when (strategy.parsedStrategyType) {
            StrategyType.GOLDEN_068, StrategyType.CUSTOM -> when (strategy.parsedEntryMode) {
                EntryMode.PULLBACK_CONFIRM -> (inGoldenZone || touchedGolden) && candleRejection && trendAligned
                EntryMode.ZONE_SCALE -> inGoldenZone && trendAligned
                EntryMode.INSTANT_TOUCH -> touchedGolden && trendAligned
            }
            StrategyType.TREND_PULLBACK -> (rawRatio in 0.50..strategy.goldenZoneHigh) && trendAligned && candleRejection
            StrategyType.LIQUIDITY_SWEEP -> (rawRatio in strategy.goldenLevel..0.85) && candleRejection
        }

        val bias = if (triggered) {
            if (uptrendImpulse) SignalBias.BULLISH_BUY else SignalBias.BEARISH_SELL
        } else {
            SignalBias.STANDBY_WAIT
        }

        val reason = when {
            triggered && uptrendImpulse ->
                "0.68 Golden Buy Signal (${String.format("%.3f", rawRatio)} retracement, trend aligned)"
            triggered && !uptrendImpulse ->
                "0.68 Golden Sell Signal (${String.format("%.3f", rawRatio)} retracement, trend aligned)"
            !trendAligned ->
                "Retracement ${String.format("%.3f", rawRatio)} awaiting EMA ${strategy.emaFastPeriod}/${strategy.emaSlowPeriod} alignment"
            inGoldenZone ->
                "Inside 0.68 Golden Zone (${String.format("%.3f", rawRatio)}) — watching candle confirmation"
            else ->
                "Scanning ${strategy.symbol} ${strategy.timeframe} • Retracement ${String.format("%.3f", rawRatio)} (target ${String.format("%.3f", strategy.goldenLevel)})"
        }

        return RetracementSnapshot(
            symbol = strategy.symbol,
            timeframe = strategy.timeframe,
            swingHigh = swingHigh,
            swingLow = swingLow,
            uptrend = uptrendImpulse,
            fib382 = fib382,
            fib500 = fib500,
            fib618 = fib618,
            golden680 = golden680,
            fib705 = fib705,
            fib786 = fib786,
            currentPrice = currentPrice,
            currentRetracementRatio = clampedRatio,
            inGoldenZone = inGoldenZone,
            emaFast = emaFast,
            emaSlow = emaSlow,
            atr = atr,
            signalBias = bias,
            reason = reason
        )
    }

    fun calculateEma(values: List<Double>, period: Int): Double {
        if (values.isEmpty()) return 0.0
        val p = period.coerceAtLeast(1)
        val k = 2.0 / (p + 1.0)
        var ema = values.first()
        for (i in 1 until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
        }
        return ema
    }

    fun calculateAtr(candles: List<Candle>, period: Int = 14): Double {
        if (candles.size < 2) return 0.0
        val trs = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prevClose = candles[i - 1].close
            val tr = max(
                cur.high - cur.low,
                max(abs(cur.high - prevClose), abs(cur.low - prevClose))
            )
            trs.add(tr)
        }
        return trs.takeLast(period).average()
    }
}
