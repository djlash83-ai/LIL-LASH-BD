package com.example.data.broker

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface MetaApiService {
    @GET("users/current/accounts/{accountId}/account-information")
    suspend fun getAccountInfo(
        @Header("auth-token") authToken: String,
        @Path("accountId") accountId: String
    ): MetaApiAccountInfoDto

    @GET("users/current/accounts/{accountId}/positions")
    suspend fun getOpenPositions(
        @Header("auth-token") authToken: String,
        @Path("accountId") accountId: String
    ): List<MetaApiPositionDto>

    @GET("users/current/accounts/{accountId}/symbols/{symbol}/price")
    suspend fun getSymbolPrice(
        @Header("auth-token") authToken: String,
        @Path("accountId") accountId: String,
        @Path("symbol") symbol: String
    ): MetaApiSymbolPriceDto

    @GET("users/current/accounts/{accountId}/symbols/{symbol}/historical-candles/{timeframe}")
    suspend fun getHistoricalCandles(
        @Header("auth-token") authToken: String,
        @Path("accountId") accountId: String,
        @Path("symbol") symbol: String,
        @Path("timeframe") timeframe: String,
        @Query("limit") limit: Int = 60
    ): List<MetaApiCandleDto>

    @POST("users/current/accounts/{accountId}/trade")
    suspend fun executeTrade(
        @Header("auth-token") authToken: String,
        @Path("accountId") accountId: String,
        @Body body: MetaApiTradeRequestDto
    ): MetaApiTradeResponseDto
}

interface OandaApiService {
    @GET("v3/accounts/{accountId}/summary")
    suspend fun getAccountSummary(
        @Header("Authorization") bearer: String,
        @Path("accountId") accountId: String
    ): OandaAccountSummaryResponse

    @GET("v3/accounts/{accountId}/pricing")
    suspend fun getPricing(
        @Header("Authorization") bearer: String,
        @Path("accountId") accountId: String,
        @Query("instruments") instruments: String
    ): OandaPricingResponse

    @GET("v3/instruments/{instrument}/candles")
    suspend fun getCandles(
        @Header("Authorization") bearer: String,
        @Path("instrument") instrument: String,
        @Query("granularity") granularity: String,
        @Query("count") count: Int = 60
    ): OandaCandlesResponse

    @POST("v3/accounts/{accountId}/orders")
    suspend fun createOrder(
        @Header("Authorization") bearer: String,
        @Path("accountId") accountId: String,
        @Body request: OandaOrderRequestWrapper
    ): OandaOrderResponse

    @PUT("v3/accounts/{accountId}/positions/{instrument}/close")
    suspend fun closePosition(
        @Header("Authorization") bearer: String,
        @Path("accountId") accountId: String,
        @Path("instrument") instrument: String,
        @Body unitsMap: Map<String, String>
    )
}

interface BinanceApiService {
    @GET("api/v3/ticker/bookTicker")
    suspend fun getBookTicker(
        @Query("symbol") symbol: String
    ): BinanceBookTickerDto

    @GET("api/v3/klines")
    suspend fun getKlines(
        @Query("symbol") symbol: String,
        @Query("interval") interval: String,
        @Query("limit") limit: Int = 60
    ): List<List<Any>>

    @GET("api/v3/account")
    suspend fun getAccount(
        @Header("X-MBX-APIKEY") apiKey: String,
        @Query("timestamp") timestamp: Long,
        @Query("signature") signature: String
    ): BinanceAccountDto

    @POST("api/v3/order")
    suspend fun createMarketOrder(
        @Header("X-MBX-APIKEY") apiKey: String,
        @Query("symbol") symbol: String,
        @Query("side") side: String,
        @Query("type") type: String = "MARKET",
        @Query("quantity") quantity: String,
        @Query("timestamp") timestamp: Long,
        @Query("signature") signature: String
    ): BinanceOrderResponseDto
}

interface CustomBridgeApiService {
    @GET("account")
    suspend fun getAccount(
        @Header("Authorization") bearer: String,
        @Query("accountId") accountId: String
    ): CustomBridgeAccountDto

    @GET("quote")
    suspend fun getQuote(
        @Header("Authorization") bearer: String,
        @Query("symbol") symbol: String
    ): CustomBridgeQuoteDto

    @POST("trade")
    suspend fun executeTrade(
        @Header("Authorization") bearer: String,
        @Body body: CustomBridgeTradeRequestDto
    ): CustomBridgeTradeResponseDto
}
