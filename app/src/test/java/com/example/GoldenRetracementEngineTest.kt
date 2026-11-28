package com.example

import com.example.data.model.AccountTelemetry
import com.example.data.model.Candle
import com.example.data.model.EntryMode
import com.example.data.model.MarketQuote
import com.example.data.model.OrderSide
import com.example.data.model.RiskSettings
import com.example.data.model.SignalBias
import com.example.data.model.TradingStrategy
import com.example.engine.GoldenRetracementAnalyzer
import com.example.engine.RiskDecision
import com.example.engine.RiskGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldenRetracementEngineTest {

    @Test
    fun golden068PullbackTriggersBullishBuySignal() {
        // Build clean bullish impulse from 2600 -> 2700 followed by pullback to ~2632 (0.68 retracement) and bounce
        val candles = mutableListOf<Candle>()
        var ts = 1_000_000L
        // Slow EMA rising backdrop + impulse leg from 2600 to 2700
        for (i in 0 until 26) {
            val open = 2600.0 + i * 3.8
            val close = open + 3.8
            candles.add(Candle(ts, open, close + 1.0, open - 0.5, close))
            ts += 60_000L
        }
        // Pullback down into 0.68 golden zone (~2632)
        candles.add(Candle(ts, 2698.0, 2699.0, 2665.0, 2666.0)); ts += 60_000L
        candles.add(Candle(ts, 2666.0, 2668.0, 2642.0, 2644.0)); ts += 60_000L
        // Rejection candle touching 0.68 level (~2632) and closing bullish at 2637.5
        candles.add(Candle(ts, 2633.0, 2639.0, 2631.5, 2637.5))

        val strategy = TradingStrategy(
            symbol = "XAUUSD",
            timeframe = "15m",
            goldenLevel = 0.680,
            goldenZoneLow = 0.618,
            goldenZoneHigh = 0.705,
            swingLookback = 30,
            emaFastPeriod = 5,
            emaSlowPeriod = 20,
            requireTrendFilter = false,
            entryMode = EntryMode.PULLBACK_CONFIRM.name
        )

        val snapshot = GoldenRetracementAnalyzer.analyze(candles, strategy)
        assertTrue(snapshot.uptrend)
        assertTrue(snapshot.inGoldenZone)
        assertEquals(SignalBias.BULLISH_BUY, snapshot.signalBias)
    }

    @Test
    fun riskGuardBlocksExcessSpreadAndApprovesValidTrade() {
        val candles = (0 until 20).map { i ->
            Candle(1000L + i * 60_000L, 2600.0 + i, 2605.0 + i, 2599.0 + i, 2604.0 + i)
        }
        val snapshot = GoldenRetracementAnalyzer.analyze(
            candles,
            TradingStrategy(symbol = "XAUUSD", requireTrendFilter = false)
        ).copy(signalBias = SignalBias.BULLISH_BUY, swingLow = 2600.0, atr = 4.0)

        val telemetry = AccountTelemetry(balance = 10_000.0, equity = 10_000.0, connected = true)
        val risk = RiskSettings(maxSpreadPips = 5.0, fixedLotSize = 0.05, takeProfitRatio = 2.0)

        val blocked = RiskGuard.evaluate(
            snapshot = snapshot,
            quote = MarketQuote("XAUUSD", 2632.0, 2634.0, spreadPips = 20.0, timestampMs = 1L),
            telemetry = telemetry,
            openPositions = emptyList(),
            risk = risk,
            realizedDailyPnlUsd = 0.0
        )
        assertTrue(blocked is RiskDecision.Blocked)

        val approved = RiskGuard.evaluate(
            snapshot = snapshot,
            quote = MarketQuote("XAUUSD", 2632.0, 2632.2, spreadPips = 2.0, timestampMs = 1L),
            telemetry = telemetry,
            openPositions = emptyList(),
            risk = risk,
            realizedDailyPnlUsd = 0.0
        )
        assertTrue(approved is RiskDecision.Approved)
        val order = approved as RiskDecision.Approved
        assertEquals(OrderSide.BUY, order.side)
        assertEquals(0.05, order.volume, 0.001)
        assertTrue(order.stopLoss < 2632.2)
        assertTrue(order.takeProfit > 2632.2)
    }
}
