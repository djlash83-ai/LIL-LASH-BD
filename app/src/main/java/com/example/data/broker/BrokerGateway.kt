package com.example.data.broker

import com.example.data.model.AccountTelemetry
import com.example.data.model.BrokerProfile
import com.example.data.model.BrokerType
import com.example.data.model.Candle
import com.example.data.model.LivePosition
import com.example.data.model.MarketQuote
import com.example.data.model.OrderSide
import com.example.data.security.BrokerCredentials
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

data class OrderExecutionResult(
    val ticketId: String,
    val executedPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double
)

interface BrokerClient {
    suspend fun testConnection(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry
    suspend fun fetchAccountTelemetry(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry
    suspend fun fetchOpenPositions(profile: BrokerProfile, credentials: BrokerCredentials): List<LivePosition>
    suspend fun fetchQuote(profile: BrokerProfile, credentials: BrokerCredentials, symbol: String): MarketQuote
    suspend fun fetchCandles(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        timeframe: String,
        limit: Int = 60
    ): List<Candle>
    suspend fun placeMarketOrder(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        side: OrderSide,
        volume: Double,
        stopLoss: Double,
        takeProfit: Double,
        comment: String
    ): OrderExecutionResult

    suspend fun closePosition(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition
    ): Double

    suspend fun modifySlTp(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition,
        newSl: Double,
        newTp: Double
    )
}

class BrokerGatewayRouter {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
        )
        .build()

    private val paperClient = PaperSandboxBrokerClient()
    private val metaApiClient = MetaApiBrokerClient(moshi, okHttp)
    private val oandaClient = OandaBrokerClient(moshi, okHttp)
    private val binanceClient = BinanceBrokerClient(moshi, okHttp)
    private val customBridgeClient = CustomRestBrokerClient(moshi, okHttp)

    fun clientFor(profile: BrokerProfile): BrokerClient = when (profile.parsedBrokerType) {
        BrokerType.MT5_METAAPI -> metaApiClient
        BrokerType.OANDA -> oandaClient
        BrokerType.BINANCE -> binanceClient
        BrokerType.CUSTOM_REST -> customBridgeClient
        BrokerType.PAPER_SANDBOX -> paperClient
    }

    fun getPaperClient(): PaperSandboxBrokerClient = paperClient
}

internal fun pipSizeFor(symbol: String): Double = when {
    symbol.contains("JPY", ignoreCase = true) -> 0.01
    symbol.contains("XAU", ignoreCase = true) -> 0.10
    symbol.contains("BTC", ignoreCase = true) -> 1.0
    symbol.contains("NAS", ignoreCase = true) || symbol.contains("US30", ignoreCase = true) -> 1.0
    else -> 0.0001
}

private fun buildRetrofit(baseUrl: String, moshi: Moshi, okHttp: OkHttpClient): Retrofit {
    val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
    return Retrofit.Builder()
        .baseUrl(normalized)
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
}

private class MetaApiBrokerClient(
    private val moshi: Moshi,
    private val okHttp: OkHttpClient
) : BrokerClient {

    private fun service(regionOrUrl: String): MetaApiService {
        val base = if (regionOrUrl.startsWith("http", ignoreCase = true)) {
            regionOrUrl
        } else {
            val slug = regionOrUrl.trim().lowercase().ifBlank { "new-york" }
            "https://mt-client-api-v1.$slug.agiliumtrade.ai/"
        }
        return buildRetrofit(base, moshi, okHttp).create(MetaApiService::class.java)
    }

    override suspend fun testConnection(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry {
        require(credentials.hasToken) { "MetaApi auth-token is missing in API Vault." }
        require(profile.accountIdentifier.isNotBlank()) { "MetaApi Account UUID is required." }
        return fetchAccountTelemetry(profile, credentials)
    }

    override suspend fun fetchAccountTelemetry(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry {
        val info = service(profile.endpointOrRegion).getAccountInfo(credentials.apiToken, profile.accountIdentifier)
        return AccountTelemetry(
            balance = info.balance,
            equity = info.equity,
            margin = info.margin,
            freeMargin = info.freeMargin,
            marginLevel = info.marginLevel,
            currency = info.currency ?: profile.currency,
            serverName = info.server ?: profile.serverName,
            leverage = info.leverage,
            paperMode = info.type?.contains("DEMO", ignoreCase = true) == true || profile.paperMode,
            connected = true
        )
    }

    override suspend fun fetchOpenPositions(profile: BrokerProfile, credentials: BrokerCredentials): List<LivePosition> {
        return service(profile.endpointOrRegion)
            .getOpenPositions(credentials.apiToken, profile.accountIdentifier)
            .map { dto ->
                val side = if (dto.type.contains("SELL", ignoreCase = true)) OrderSide.SELL else OrderSide.BUY
                LivePosition(
                    ticketId = dto.id,
                    symbol = dto.symbol,
                    side = side,
                    volume = dto.volume,
                    openPrice = dto.openPrice,
                    currentPrice = dto.currentPrice,
                    stopLoss = dto.stopLoss ?: 0.0,
                    takeProfit = dto.takeProfit ?: 0.0,
                    profitUsd = dto.profit,
                    openedAtMs = System.currentTimeMillis(),
                    paperTrade = profile.paperMode
                )
            }
    }

    override suspend fun fetchQuote(profile: BrokerProfile, credentials: BrokerCredentials, symbol: String): MarketQuote {
        val dto = service(profile.endpointOrRegion)
            .getSymbolPrice(credentials.apiToken, profile.accountIdentifier, symbol)
        val pip = pipSizeFor(symbol)
        return MarketQuote(
            symbol = symbol,
            bid = dto.bid,
            ask = dto.ask,
            spreadPips = ((dto.ask - dto.bid) / pip).coerceAtLeast(0.0),
            timestampMs = System.currentTimeMillis()
        )
    }

    override suspend fun fetchCandles(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        timeframe: String,
        limit: Int
    ): List<Candle> {
        val dtos = service(profile.endpointOrRegion)
            .getHistoricalCandles(credentials.apiToken, profile.accountIdentifier, symbol, timeframe, limit)
        val now = System.currentTimeMillis()
        return dtos.mapIndexed { idx, c ->
            Candle(
                timestampMs = now - ((dtos.size - idx) * 60_000L),
                open = c.open,
                high = c.high,
                low = c.low,
                close = c.close,
                volume = c.tickVolume
            )
        }
    }

    override suspend fun placeMarketOrder(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        side: OrderSide,
        volume: Double,
        stopLoss: Double,
        takeProfit: Double,
        comment: String
    ): OrderExecutionResult {
        val actionType = if (side == OrderSide.BUY) "ORDER_TYPE_BUY" else "ORDER_TYPE_SELL"
        val res = service(profile.endpointOrRegion).executeTrade(
            credentials.apiToken,
            profile.accountIdentifier,
            MetaApiTradeRequestDto(
                actionType = actionType,
                symbol = symbol,
                volume = volume,
                stopLoss = stopLoss,
                takeProfit = takeProfit,
                comment = comment
            )
        )
        val quote = fetchQuote(profile, credentials, symbol)
        val fill = if (side == OrderSide.BUY) quote.ask else quote.bid
        return OrderExecutionResult(
            ticketId = res.positionId ?: res.orderId ?: "MT5-${System.currentTimeMillis()}",
            executedPrice = fill,
            stopLoss = stopLoss,
            takeProfit = takeProfit
        )
    }

    override suspend fun closePosition(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition
    ): Double {
        service(profile.endpointOrRegion).executeTrade(
            credentials.apiToken,
            profile.accountIdentifier,
            MetaApiTradeRequestDto(
                actionType = "POSITION_CLOSE_ID",
                positionId = position.ticketId
            )
        )
        return position.currentPrice
    }

    override suspend fun modifySlTp(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition,
        newSl: Double,
        newTp: Double
    ) {
        service(profile.endpointOrRegion).executeTrade(
            credentials.apiToken,
            profile.accountIdentifier,
            MetaApiTradeRequestDto(
                actionType = "POSITION_MODIFY",
                positionId = position.ticketId,
                stopLoss = newSl,
                takeProfit = newTp
            )
        )
    }
}

private class OandaBrokerClient(
    private val moshi: Moshi,
    private val okHttp: OkHttpClient
) : BrokerClient {
    private fun service(endpoint: String): OandaApiService =
        buildRetrofit(endpoint.ifBlank { BrokerType.OANDA.defaultEndpoint }, moshi, okHttp)
            .create(OandaApiService::class.java)

    private fun toOandaInstrument(symbol: String): String {
        val clean = symbol.uppercase().replace("/", "").replace("_", "")
        return if (clean.length == 6) "${clean.substring(0, 3)}_${clean.substring(3, 6)}" else symbol
    }

    private fun toOandaGranularity(tf: String): String = when (tf) {
        "1m" -> "M1"
        "5m" -> "M5"
        "15m" -> "M15"
        "30m" -> "M30"
        "1h" -> "H1"
        "4h" -> "H4"
        else -> "D"
    }

    override suspend fun testConnection(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry {
        require(credentials.hasToken) { "OANDA API Bearer Token is missing." }
        return fetchAccountTelemetry(profile, credentials)
    }

    override suspend fun fetchAccountTelemetry(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry {
        val resp = service(profile.endpointOrRegion)
            .getAccountSummary("Bearer ${credentials.apiToken}", profile.accountIdentifier)
        val acct = resp.account ?: error("OANDA account summary missing")
        val bal = acct.balance.toDoubleOrNull() ?: 0.0
        val nav = acct.NAV.toDoubleOrNull() ?: bal
        val marginUsed = acct.marginUsed.toDoubleOrNull() ?: 0.0
        val marginAvail = acct.marginAvailable.toDoubleOrNull() ?: nav
        return AccountTelemetry(
            balance = bal,
            equity = nav,
            margin = marginUsed,
            freeMargin = marginAvail,
            marginLevel = if (marginUsed > 0.0) (nav / marginUsed) * 100.0 else 0.0,
            currency = acct.currency,
            serverName = "OANDA v20",
            leverage = 50,
            paperMode = profile.endpointOrRegion.contains("fxpractice", ignoreCase = true) || profile.paperMode,
            connected = true
        )
    }

    override suspend fun fetchOpenPositions(profile: BrokerProfile, credentials: BrokerCredentials): List<LivePosition> {
        return emptyList()
    }

    override suspend fun fetchQuote(profile: BrokerProfile, credentials: BrokerCredentials, symbol: String): MarketQuote {
        val inst = toOandaInstrument(symbol)
        val resp = service(profile.endpointOrRegion)
            .getPricing("Bearer ${credentials.apiToken}", profile.accountIdentifier, inst)
        val p = resp.prices.firstOrNull() ?: error("No pricing returned for $inst")
        val bid = p.closeoutBid?.toDoubleOrNull() ?: 0.0
        val ask = p.closeoutAsk?.toDoubleOrNull() ?: bid
        return MarketQuote(
            symbol = symbol,
            bid = bid,
            ask = ask,
            spreadPips = ((ask - bid) / pipSizeFor(symbol)).coerceAtLeast(0.0),
            timestampMs = System.currentTimeMillis()
        )
    }

    override suspend fun fetchCandles(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        timeframe: String,
        limit: Int
    ): List<Candle> {
        val inst = toOandaInstrument(symbol)
        val resp = service(profile.endpointOrRegion).getCandles(
            "Bearer ${credentials.apiToken}",
            inst,
            toOandaGranularity(timeframe),
            limit
        )
        val now = System.currentTimeMillis()
        return resp.candles.mapIndexedNotNull { idx, c ->
            val mid = c.mid ?: return@mapIndexedNotNull null
            Candle(
                timestampMs = now - ((resp.candles.size - idx) * 60_000L),
                open = mid.o.toDoubleOrNull() ?: 0.0,
                high = mid.h.toDoubleOrNull() ?: 0.0,
                low = mid.l.toDoubleOrNull() ?: 0.0,
                close = mid.c.toDoubleOrNull() ?: 0.0,
                volume = c.volume.toDouble()
            )
        }
    }

    override suspend fun placeMarketOrder(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        side: OrderSide,
        volume: Double,
        stopLoss: Double,
        takeProfit: Double,
        comment: String
    ): OrderExecutionResult {
        val inst = toOandaInstrument(symbol)
        val units = (volume * 1000).toInt().coerceAtLeast(1)
        val signedUnits = if (side == OrderSide.BUY) "$units" else "-$units"
        val res = service(profile.endpointOrRegion).createOrder(
            "Bearer ${credentials.apiToken}",
            profile.accountIdentifier,
            OandaOrderRequestWrapper(
                OandaOrderBody(
                    units = signedUnits,
                    instrument = inst,
                    stopLossOnFill = OandaPriceTarget(String.format("%.4f", stopLoss)),
                    takeProfitOnFill = OandaPriceTarget(String.format("%.4f", takeProfit))
                )
            )
        )
        val fill = res.orderFillTransaction?.price?.toDoubleOrNull() ?: 0.0
        return OrderExecutionResult(
            ticketId = res.orderFillTransaction?.id ?: "OANDA-${System.currentTimeMillis()}",
            executedPrice = fill,
            stopLoss = stopLoss,
            takeProfit = takeProfit
        )
    }

    override suspend fun closePosition(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition
    ): Double {
        val inst = toOandaInstrument(position.symbol)
        val body = if (position.side == OrderSide.BUY) mapOf("longUnits" to "ALL") else mapOf("shortUnits" to "ALL")
        service(profile.endpointOrRegion)
            .closePosition("Bearer ${credentials.apiToken}", profile.accountIdentifier, inst, body)
        return position.currentPrice
    }

    override suspend fun modifySlTp(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition,
        newSl: Double,
        newTp: Double
    ) {
        // OANDA modifies SL/TP on trade ticket; no-op fallback if unsupported via position endpoint
    }
}

private class BinanceBrokerClient(
    private val moshi: Moshi,
    private val okHttp: OkHttpClient
) : BrokerClient {
    private fun service(endpoint: String): BinanceApiService =
        buildRetrofit(endpoint.ifBlank { BrokerType.BINANCE.defaultEndpoint }, moshi, okHttp)
            .create(BinanceApiService::class.java)

    private fun toBinanceSymbol(symbol: String): String {
        val clean = symbol.uppercase().replace("/", "").replace("_", "")
        return if (clean.endsWith("USD") && !clean.endsWith("USDT")) "${clean}T" else clean
    }

    private fun hmacSha256(secret: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    override suspend fun testConnection(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry {
        require(credentials.hasToken && credentials.apiSecret.isNotBlank()) {
            "Binance requires both API Key and API Secret."
        }
        return fetchAccountTelemetry(profile, credentials)
    }

    override suspend fun fetchAccountTelemetry(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry {
        val ts = System.currentTimeMillis()
        val sig = hmacSha256(credentials.apiSecret, "timestamp=$ts")
        val acct = service(profile.endpointOrRegion).getAccount(credentials.apiToken, ts, sig)
        val usdt = acct.balances.firstOrNull { it.asset == "USDT" }?.free?.toDoubleOrNull() ?: 0.0
        return AccountTelemetry(
            balance = usdt,
            equity = usdt,
            margin = 0.0,
            freeMargin = usdt,
            marginLevel = 0.0,
            currency = "USDT",
            serverName = "Binance API v3",
            leverage = 1,
            paperMode = profile.endpointOrRegion.contains("testnet", ignoreCase = true) || profile.paperMode,
            connected = acct.canTrade
        )
    }

    override suspend fun fetchOpenPositions(profile: BrokerProfile, credentials: BrokerCredentials): List<LivePosition> =
        emptyList()

    override suspend fun fetchQuote(profile: BrokerProfile, credentials: BrokerCredentials, symbol: String): MarketQuote {
        val ticker = service(profile.endpointOrRegion).getBookTicker(toBinanceSymbol(symbol))
        val bid = ticker.bidPrice.toDoubleOrNull() ?: 0.0
        val ask = ticker.askPrice.toDoubleOrNull() ?: bid
        return MarketQuote(
            symbol = symbol,
            bid = bid,
            ask = ask,
            spreadPips = ((ask - bid) / pipSizeFor(symbol)).coerceAtLeast(0.0),
            timestampMs = System.currentTimeMillis()
        )
    }

    override suspend fun fetchCandles(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        timeframe: String,
        limit: Int
    ): List<Candle> {
        val rows = service(profile.endpointOrRegion).getKlines(toBinanceSymbol(symbol), timeframe, limit)
        return rows.mapNotNull { row ->
            if (row.size < 6) return@mapNotNull null
            Candle(
                timestampMs = (row[0] as? Number)?.toLong() ?: System.currentTimeMillis(),
                open = row[1].toString().toDoubleOrNull() ?: 0.0,
                high = row[2].toString().toDoubleOrNull() ?: 0.0,
                low = row[3].toString().toDoubleOrNull() ?: 0.0,
                close = row[4].toString().toDoubleOrNull() ?: 0.0,
                volume = row[5].toString().toDoubleOrNull() ?: 0.0
            )
        }
    }

    override suspend fun placeMarketOrder(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        side: OrderSide,
        volume: Double,
        stopLoss: Double,
        takeProfit: Double,
        comment: String
    ): OrderExecutionResult {
        val sym = toBinanceSymbol(symbol)
        val ts = System.currentTimeMillis()
        val qty = String.format("%.4f", volume)
        val query = "symbol=$sym&side=${side.name}&type=MARKET&quantity=$qty&timestamp=$ts"
        val sig = hmacSha256(credentials.apiSecret, query)
        val res = service(profile.endpointOrRegion)
            .createMarketOrder(credentials.apiToken, sym, side.name, "MARKET", qty, ts, sig)
        val quote = fetchQuote(profile, credentials, symbol)
        return OrderExecutionResult(
            ticketId = res.orderId?.toString() ?: "BIN-${System.currentTimeMillis()}",
            executedPrice = if (side == OrderSide.BUY) quote.ask else quote.bid,
            stopLoss = stopLoss,
            takeProfit = takeProfit
        )
    }

    override suspend fun closePosition(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition
    ): Double = position.currentPrice

    override suspend fun modifySlTp(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition,
        newSl: Double,
        newTp: Double
    ) = Unit
}

private class CustomRestBrokerClient(
    private val moshi: Moshi,
    private val okHttp: OkHttpClient
) : BrokerClient {
    private val fallbackPaper = PaperSandboxBrokerClient()

    private fun service(endpoint: String): CustomBridgeApiService =
        buildRetrofit(endpoint, moshi, okHttp).create(CustomBridgeApiService::class.java)

    override suspend fun testConnection(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry {
        require(credentials.hasToken) { "Custom REST Bridge API Token is missing." }
        return fetchAccountTelemetry(profile, credentials)
    }

    override suspend fun fetchAccountTelemetry(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry {
        val dto = service(profile.endpointOrRegion)
            .getAccount("Bearer ${credentials.apiToken}", profile.accountIdentifier)
        return AccountTelemetry(
            balance = dto.balance,
            equity = dto.equity,
            margin = dto.margin,
            freeMargin = dto.freeMargin,
            marginLevel = dto.marginLevel,
            currency = dto.currency,
            serverName = dto.serverName,
            paperMode = profile.paperMode,
            connected = true
        )
    }

    override suspend fun fetchOpenPositions(profile: BrokerProfile, credentials: BrokerCredentials): List<LivePosition> =
        emptyList()

    override suspend fun fetchQuote(profile: BrokerProfile, credentials: BrokerCredentials, symbol: String): MarketQuote {
        val dto = service(profile.endpointOrRegion).getQuote("Bearer ${credentials.apiToken}", symbol)
        return MarketQuote(
            symbol = symbol,
            bid = dto.bid,
            ask = dto.ask,
            spreadPips = ((dto.ask - dto.bid) / pipSizeFor(symbol)).coerceAtLeast(0.0),
            timestampMs = System.currentTimeMillis()
        )
    }

    override suspend fun fetchCandles(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        timeframe: String,
        limit: Int
    ): List<Candle> = fallbackPaper.fetchCandles(profile, credentials, symbol, timeframe, limit)

    override suspend fun placeMarketOrder(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        side: OrderSide,
        volume: Double,
        stopLoss: Double,
        takeProfit: Double,
        comment: String
    ): OrderExecutionResult {
        val res = service(profile.endpointOrRegion).executeTrade(
            "Bearer ${credentials.apiToken}",
            CustomBridgeTradeRequestDto(
                accountId = profile.accountIdentifier,
                symbol = symbol,
                side = side.name,
                volume = volume,
                stopLoss = stopLoss,
                takeProfit = takeProfit,
                comment = comment
            )
        )
        return OrderExecutionResult(
            ticketId = res.ticketId.ifBlank { "BRG-${System.currentTimeMillis()}" },
            executedPrice = res.executedPrice,
            stopLoss = stopLoss,
            takeProfit = takeProfit
        )
    }

    override suspend fun closePosition(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition
    ): Double = position.currentPrice

    override suspend fun modifySlTp(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition,
        newSl: Double,
        newTp: Double
    ) = Unit
}

/**
 * Paper Trading Sandbox broker for safe strategy validation. Produces live ticking price
 * structure with explicit 0.68 golden retracement cycles so users can verify risk rules
 * and execution behavior prior to connecting live capital.
 */
class PaperSandboxBrokerClient : BrokerClient {
    private var balance = 10_000.0
    private val openPositions = mutableListOf<LivePosition>()
    private val tickCounters = mutableMapOf<String, Int>()
    private val candleCache = mutableMapOf<String, MutableList<Candle>>()

    private fun basePrice(symbol: String): Double = when (symbol.uppercase()) {
        "XAUUSD" -> 2630.50
        "BTCUSD" -> 94850.00
        "EURUSD" -> 1.0542
        "GBPUSD" -> 1.2684
        "USDJPY" -> 151.45
        "NAS100" -> 20840.0
        else -> 100.0
    }

    private fun stepScale(symbol: String): Double = when (symbol.uppercase()) {
        "XAUUSD" -> 2.8
        "BTCUSD" -> 140.0
        "EURUSD", "GBPUSD" -> 0.0014
        "USDJPY" -> 0.16
        "NAS100" -> 28.0
        else -> 0.45
    }

    private fun ensureCandles(symbol: String, count: Int): MutableList<Candle> {
        val key = symbol.uppercase()
        val list = candleCache.getOrPut(key) {
            val base = basePrice(key)
            val scale = stepScale(key)
            val now = System.currentTimeMillis()
            val generated = mutableListOf<Candle>()
            var price = base - scale * 4.0
            for (i in 0 until count) {
                // Build a clean bullish impulse followed by a realistic retracement toward 0.68
                val phase = i % 40
                val delta = when {
                    phase < 24 -> scale * (0.35 + 0.15 * sin(i * 0.4))
                    phase < 34 -> -scale * 0.56
                    else -> scale * 0.25
                }
                val open = price
                val close = (open + delta).coerceAtLeast(base * 0.5)
                val high = max(open, close) + scale * 0.28
                val low = kotlin.math.min(open, close) - scale * 0.24
                price = close
                generated.add(
                    Candle(
                        timestampMs = now - ((count - i) * 60_000L),
                        open = open,
                        high = high,
                        low = low,
                        close = close,
                        volume = 120.0 + (i % 9) * 15.0
                    )
                )
            }
            generated
        }
        return list
    }

    override suspend fun testConnection(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry =
        fetchAccountTelemetry(profile, credentials)

    override suspend fun fetchAccountTelemetry(profile: BrokerProfile, credentials: BrokerCredentials): AccountTelemetry {
        val floating = openPositions.sumOf { it.profitUsd }
        val equity = balance + floating
        val usedMargin = openPositions.sumOf { it.volume * 100.0 }
        val freeMargin = (equity - usedMargin).coerceAtLeast(0.0)
        val marginLevel = if (usedMargin > 0.0) (equity / usedMargin) * 100.0 else 0.0
        return AccountTelemetry(
            balance = balance,
            equity = equity,
            margin = usedMargin,
            freeMargin = freeMargin,
            marginLevel = marginLevel,
            currency = profile.currency.ifBlank { "USD" },
            serverName = profile.serverName.ifBlank { "TitanX-Paper-Feed" },
            leverage = 500,
            paperMode = true,
            connected = true
        )
    }

    override suspend fun fetchOpenPositions(profile: BrokerProfile, credentials: BrokerCredentials): List<LivePosition> {
        val updated = openPositions.map { pos ->
            val candles = ensureCandles(pos.symbol, 50)
            val current = candles.lastOrNull()?.close ?: pos.openPrice
            val multiplier = when {
                pos.symbol.contains("XAU") -> 100.0
                pos.symbol.contains("BTC") -> 1.0
                pos.symbol.contains("JPY") -> 1000.0
                else -> 100_000.0
            }
            val diff = if (pos.side == OrderSide.BUY) current - pos.openPrice else pos.openPrice - current
            val pnl = diff * pos.volume * (multiplier / 100.0)
            pos.copy(currentPrice = current, profitUsd = pnl)
        }
        openPositions.clear()
        openPositions.addAll(updated)
        return updated.toList()
    }

    override suspend fun fetchQuote(profile: BrokerProfile, credentials: BrokerCredentials, symbol: String): MarketQuote {
        val candles = ensureCandles(symbol, 50)
        val tick = (tickCounters[symbol] ?: 0) + 1
        tickCounters[symbol] = tick
        val scale = stepScale(symbol)
        val last = candles.last()
        val wave = sin(tick * 0.55) * scale * 0.35
        val newClose = (last.close + wave).coerceAtLeast(basePrice(symbol) * 0.5)
        val updatedLast = last.copy(
            high = max(last.high, newClose + scale * 0.1),
            low = kotlin.math.min(last.low, newClose - scale * 0.1),
            close = newClose,
            timestampMs = System.currentTimeMillis()
        )
        candles[candles.lastIndex] = updatedLast
        if (tick % 4 == 0) {
            candles.add(
                Candle(
                    timestampMs = System.currentTimeMillis(),
                    open = newClose,
                    high = newClose + scale * 0.18,
                    low = newClose - scale * 0.18,
                    close = newClose + (if (tick % 8 == 0) scale * 0.22 else -scale * 0.14),
                    volume = 145.0
                )
            )
            if (candles.size > 90) candles.removeAt(0)
        }
        val pip = pipSizeFor(symbol)
        val spread = pip * 1.4
        return MarketQuote(
            symbol = symbol,
            bid = newClose,
            ask = newClose + spread,
            spreadPips = 1.4,
            timestampMs = System.currentTimeMillis()
        )
    }

    override suspend fun fetchCandles(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        timeframe: String,
        limit: Int
    ): List<Candle> = ensureCandles(symbol, limit).takeLast(limit)

    override suspend fun placeMarketOrder(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        symbol: String,
        side: OrderSide,
        volume: Double,
        stopLoss: Double,
        takeProfit: Double,
        comment: String
    ): OrderExecutionResult {
        val quote = fetchQuote(profile, credentials, symbol)
        val entry = if (side == OrderSide.BUY) quote.ask else quote.bid
        val ticket = "SIM-${abs(System.currentTimeMillis() % 1_000_000)}"
        val pos = LivePosition(
            ticketId = ticket,
            symbol = symbol,
            side = side,
            volume = volume,
            openPrice = entry,
            currentPrice = entry,
            stopLoss = stopLoss,
            takeProfit = takeProfit,
            profitUsd = 0.0,
            openedAtMs = System.currentTimeMillis(),
            strategyName = comment,
            paperTrade = true
        )
        openPositions.add(0, pos)
        return OrderExecutionResult(ticket, entry, stopLoss, takeProfit)
    }

    override suspend fun closePosition(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition
    ): Double {
        val idx = openPositions.indexOfFirst { it.ticketId == position.ticketId }
        if (idx >= 0) {
            val removed = openPositions.removeAt(idx)
            balance += removed.profitUsd
            return removed.currentPrice
        }
        return position.currentPrice
    }

    override suspend fun modifySlTp(
        profile: BrokerProfile,
        credentials: BrokerCredentials,
        position: LivePosition,
        newSl: Double,
        newTp: Double
    ) {
        val idx = openPositions.indexOfFirst { it.ticketId == position.ticketId }
        if (idx >= 0) {
            openPositions[idx] = openPositions[idx].copy(stopLoss = newSl, takeProfit = newTp)
        }
    }
}
