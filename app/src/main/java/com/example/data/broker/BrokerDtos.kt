package com.example.data.broker

import com.squareup.moshi.JsonClass

// --- MetaApi (MT5 / MT4 Cloud Bridge) DTOs ---

@JsonClass(generateAdapter = true)
data class MetaApiAccountInfoDto(
    val broker: String? = null,
    val currency: String? = null,
    val server: String? = null,
    val balance: Double = 0.0,
    val equity: Double = 0.0,
    val margin: Double = 0.0,
    val freeMargin: Double = 0.0,
    val leverage: Int = 100,
    val marginLevel: Double = 0.0,
    val tradeAllowed: Boolean = true,
    val type: String? = null
)

@JsonClass(generateAdapter = true)
data class MetaApiPositionDto(
    val id: String = "",
    val type: String = "",
    val symbol: String = "",
    val openPrice: Double = 0.0,
    val currentPrice: Double = 0.0,
    val volume: Double = 0.01,
    val profit: Double = 0.0,
    val stopLoss: Double? = null,
    val takeProfit: Double? = null,
    val comment: String? = null
)

@JsonClass(generateAdapter = true)
data class MetaApiSymbolPriceDto(
    val symbol: String = "",
    val bid: Double = 0.0,
    val ask: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class MetaApiCandleDto(
    val time: String? = null,
    val open: Double = 0.0,
    val high: Double = 0.0,
    val low: Double = 0.0,
    val close: Double = 0.0,
    val tickVolume: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class MetaApiTradeRequestDto(
    val actionType: String,
    val symbol: String? = null,
    val volume: Double? = null,
    val stopLoss: Double? = null,
    val takeProfit: Double? = null,
    val positionId: String? = null,
    val comment: String? = null
)

@JsonClass(generateAdapter = true)
data class MetaApiTradeResponseDto(
    val numericCode: Int? = null,
    val stringCode: String? = null,
    val message: String? = null,
    val orderId: String? = null,
    val positionId: String? = null
)

// --- OANDA v20 DTOs ---

@JsonClass(generateAdapter = true)
data class OandaAccountSummaryResponse(
    val account: OandaAccountDto? = null
)

@JsonClass(generateAdapter = true)
data class OandaAccountDto(
    val id: String = "",
    val currency: String = "USD",
    val balance: String = "0",
    val NAV: String = "0",
    val marginUsed: String = "0",
    val marginAvailable: String = "0",
    val openTradeCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class OandaPricingResponse(
    val prices: List<OandaPriceDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OandaPriceDto(
    val instrument: String = "",
    val closeoutBid: String? = null,
    val closeoutAsk: String? = null
)

@JsonClass(generateAdapter = true)
data class OandaCandlesResponse(
    val candles: List<OandaCandleDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OandaCandleDto(
    val mid: OandaMidDto? = null,
    val volume: Int = 0,
    val complete: Boolean = true
)

@JsonClass(generateAdapter = true)
data class OandaMidDto(
    val o: String = "0",
    val h: String = "0",
    val l: String = "0",
    val c: String = "0"
)

@JsonClass(generateAdapter = true)
data class OandaOrderRequestWrapper(
    val order: OandaOrderBody
)

@JsonClass(generateAdapter = true)
data class OandaOrderBody(
    val units: String,
    val instrument: String,
    val type: String = "MARKET",
    val timeInForce: String = "FOK",
    val stopLossOnFill: OandaPriceTarget? = null,
    val takeProfitOnFill: OandaPriceTarget? = null
)

@JsonClass(generateAdapter = true)
data class OandaPriceTarget(
    val price: String
)

@JsonClass(generateAdapter = true)
data class OandaOrderResponse(
    val orderFillTransaction: OandaFillTransaction? = null
)

@JsonClass(generateAdapter = true)
data class OandaFillTransaction(
    val id: String? = null,
    val price: String? = null
)

// --- Binance Spot DTOs ---

@JsonClass(generateAdapter = true)
data class BinanceBookTickerDto(
    val symbol: String = "",
    val bidPrice: String = "0",
    val askPrice: String = "0"
)

@JsonClass(generateAdapter = true)
data class BinanceAccountDto(
    val canTrade: Boolean = false,
    val balances: List<BinanceBalanceDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class BinanceBalanceDto(
    val asset: String = "",
    val free: String = "0",
    val locked: String = "0"
)

@JsonClass(generateAdapter = true)
data class BinanceOrderResponseDto(
    val orderId: Long? = null,
    val symbol: String? = null,
    val status: String? = null
)

// --- Custom Broker REST Bridge DTOs ---

@JsonClass(generateAdapter = true)
data class CustomBridgeAccountDto(
    val balance: Double = 0.0,
    val equity: Double = 0.0,
    val margin: Double = 0.0,
    val freeMargin: Double = 0.0,
    val marginLevel: Double = 0.0,
    val currency: String = "USD",
    val serverName: String = "Custom MT5 Bridge"
)

@JsonClass(generateAdapter = true)
data class CustomBridgeQuoteDto(
    val symbol: String = "",
    val bid: Double = 0.0,
    val ask: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class CustomBridgeTradeRequestDto(
    val accountId: String,
    val symbol: String,
    val side: String,
    val volume: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val comment: String
)

@JsonClass(generateAdapter = true)
data class CustomBridgeTradeResponseDto(
    val ticketId: String = "",
    val executedPrice: Double = 0.0,
    val status: String = "OK"
)
