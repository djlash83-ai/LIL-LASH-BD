package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.broker.BrokerGatewayRouter
import com.example.data.firebase.TradingRepository
import com.example.data.model.AccountTelemetry
import com.example.data.model.BrokerProfile
import com.example.data.model.BrokerType
import com.example.data.model.Candle
import com.example.data.model.EngineLogEntry
import com.example.data.model.LivePosition
import com.example.data.model.MarketQuote
import com.example.data.model.OrderSide
import com.example.data.model.RetracementSnapshot
import com.example.data.model.RiskSettings
import com.example.data.model.SignalBias
import com.example.data.model.TradeJournalEntry
import com.example.data.model.TradeStatus
import com.example.data.model.TradingStrategy
import com.example.data.security.BrokerCredentials
import com.example.data.security.KeystoreApiVault
import com.example.engine.GoldenRetracementAnalyzer
import com.example.engine.RiskDecision
import com.example.engine.RiskGuard
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class EngineRuntimeState(
    val running: Boolean = false,
    val testingConnection: Boolean = false,
    val telemetry: AccountTelemetry = AccountTelemetry(),
    val quote: MarketQuote? = null,
    val candles: List<Candle> = emptyList(),
    val retracement: RetracementSnapshot = RetracementSnapshot(),
    val openPositions: List<LivePosition> = emptyList(),
    val logs: List<EngineLogEntry> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val maskedTokenByProfile: Map<String, String> = emptyMap(),
)

class TradingBotViewModel(
    private val repository: TradingRepository,
    private val apiVault: KeystoreApiVault,
    private val brokerRouter: BrokerGatewayRouter,
    private val currentUserId: String
) : ViewModel() {

    private var scannerJob: Job? = null
    private var lastTradeTimestampMs: Long = 0L

    val brokerProfilesState: StateFlow<UiState<List<BrokerProfile>>> =
        repository.observeBrokerProfiles(currentUserId)
            .map<List<BrokerProfile>, UiState<List<BrokerProfile>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreErrorOrThrow(error)
                Log.w(TAG, "Error observing broker profiles", fsErr)
                emit(UiState.Error(fsErr.message ?: "Failed to load broker profiles"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val strategiesState: StateFlow<UiState<List<TradingStrategy>>> =
        repository.observeStrategies(currentUserId)
            .map<List<TradingStrategy>, UiState<List<TradingStrategy>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreErrorOrThrow(error)
                Log.w(TAG, "Error observing strategies", fsErr)
                emit(UiState.Error(fsErr.message ?: "Failed to load strategies"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val riskSettingsState: StateFlow<UiState<RiskSettings>> =
        repository.observeRiskSettings(currentUserId)
            .map<RiskSettings, UiState<RiskSettings>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreErrorOrThrow(error)
                Log.w(TAG, "Error observing risk settings", fsErr)
                emit(UiState.Error(fsErr.message ?: "Failed to load risk settings"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val journalState: StateFlow<UiState<List<TradeJournalEntry>>> =
        repository.observeJournalEntries(currentUserId)
            .map<List<TradeJournalEntry>, UiState<List<TradeJournalEntry>>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = unwrapFirestoreErrorOrThrow(error)
                Log.w(TAG, "Error observing journal entries", fsErr)
                emit(UiState.Error(fsErr.message ?: "Failed to load trade journal"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _engine = MutableStateFlow(EngineRuntimeState())
    val engineState: StateFlow<EngineRuntimeState> = _engine.asStateFlow()

    val activeBroker: BrokerProfile?
        get() = (brokerProfilesState.value as? UiState.Success)?.data?.firstOrNull { it.active }
            ?: (brokerProfilesState.value as? UiState.Success)?.data?.firstOrNull()

    val activeStrategy: TradingStrategy
        get() = (strategiesState.value as? UiState.Success)?.data?.firstOrNull { it.active }
            ?: (strategiesState.value as? UiState.Success)?.data?.firstOrNull()
            ?: TradingStrategy(userId = currentUserId)

    val currentRisk: RiskSettings
        get() = (riskSettingsState.value as? UiState.Success)?.data
            ?: RiskSettings(userId = currentUserId)

    init {
        viewModelScope.launch {
            repository.ensureDefaultWorkspace(currentUserId)
        }
        viewModelScope.launch {
            combine(brokerProfilesState, strategiesState) { brokersUi, stratsUi ->
                val profiles = (brokersUi as? UiState.Success)?.data.orEmpty()
                val strategies = (stratsUi as? UiState.Success)?.data.orEmpty()
                profiles to strategies
            }.collect { (profiles, strategies) ->
                refreshMaskedTokens(profiles)
                val profile = profiles.firstOrNull { it.active } ?: profiles.firstOrNull()
                val strategy = strategies.firstOrNull { it.active } ?: strategies.firstOrNull()
                if (profile != null && strategy != null && !_engine.value.running && _engine.value.candles.isEmpty()) {
                    refreshMarketSnapshot(profile, strategy)
                }
            }
        }
    }

    private fun unwrapFirestoreErrorOrThrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    private suspend fun refreshMaskedTokens(profiles: List<BrokerProfile>) {
        val map = mutableMapOf<String, String>()
        for (p in profiles) {
            val creds = apiVault.getCredentials(p.id)
            map[p.id] = if (p.parsedBrokerType == BrokerType.PAPER_SANDBOX) {
                "Sandbox Engine"
            } else {
                creds.maskedToken()
            }
        }
        _engine.update { it.copy(maskedTokenByProfile = map) }
    }

    fun clearBannerMessages() {
        _engine.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun toggleBotEngine(onEngineChanged: (Boolean, String, String) -> Unit) {
        if (_engine.value.running) {
            stopEngine()
            onEngineChanged(false, activeStrategy.symbol, activeStrategy.name)
        } else {
            startEngine(onEngineChanged)
        }
    }

    private fun startEngine(onEngineChanged: (Boolean, String, String) -> Unit) {
        val profile = activeBroker
        if (profile == null) {
            _engine.update { it.copy(errorMessage = "Configure a broker or sandbox profile in Account first.") }
            return
        }
        val strategy = activeStrategy
        scannerJob?.cancel()
        _engine.update { it.copy(running = true, statusMessage = "Titan X engine started (${strategy.symbol})") }
        appendLog("ENGINE", "Titan X Bot LIVE on ${profile.label} • ${strategy.symbol} (${strategy.timeframe})")
        onEngineChanged(true, strategy.symbol, strategy.name)

        scannerJob = viewModelScope.launch {
            while (isActive && _engine.value.running) {
                try {
                    val liveProfile = activeBroker ?: profile
                    val liveStrategy = activeStrategy
                    val liveRisk = currentRisk
                    runSingleCycle(liveProfile, liveStrategy, liveRisk)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    appendLog("WARN", "Feed cycle error: ${e.message ?: "Connection timeout"}", isAlert = true)
                    _engine.update { it.copy(errorMessage = e.message ?: "Broker feed error") }
                }
                delay(2500L)
            }
        }
    }

    fun stopEngine() {
        scannerJob?.cancel()
        scannerJob = null
        _engine.update { it.copy(running = false, statusMessage = "Titan X engine paused (Standby)") }
        appendLog("ENGINE", "Engine switched to STANDBY")
    }

    fun scanOnceNow() {
        val profile = activeBroker ?: return
        viewModelScope.launch {
            try {
                runSingleCycle(profile, activeStrategy, currentRisk)
                _engine.update { it.copy(statusMessage = "Market scan complete (${activeStrategy.symbol})") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _engine.update { it.copy(errorMessage = e.message ?: "Scan failed") }
            }
        }
    }

    fun selectActiveSymbol(symbol: String) {
        val current = activeStrategy
        val updated = current.copy(symbol = symbol)
        viewModelScope.launch {
            val res = repository.saveStrategy(currentUserId, updated)
            res.onFailure { err ->
                _engine.update { it.copy(errorMessage = err.message ?: "Failed to switch symbol") }
            }
            activeBroker?.let { refreshMarketSnapshot(it, updated) }
        }
    }

    private suspend fun refreshMarketSnapshot(profile: BrokerProfile, strategy: TradingStrategy) {
        try {
            val creds = apiVault.getCredentials(profile.id)
            val client = brokerRouter.clientFor(profile)
            val telemetry = client.fetchAccountTelemetry(profile, creds)
            val quote = client.fetchQuote(profile, creds, strategy.symbol)
            val candles = client.fetchCandles(profile, creds, strategy.symbol, strategy.timeframe, 60)
            val positions = client.fetchOpenPositions(profile, creds)
            val snapshot = GoldenRetracementAnalyzer.analyze(candles, strategy)
            _engine.update {
                it.copy(
                    telemetry = telemetry,
                    quote = quote,
                    candles = candles,
                    retracement = snapshot,
                    openPositions = positions
                )
            }
        } catch (_: Exception) {
            // Keep existing telemetry if broker requires explicit key verification
        }
    }

    private suspend fun runSingleCycle(
        profile: BrokerProfile,
        strategy: TradingStrategy,
        risk: RiskSettings
    ) {
        val creds = apiVault.getCredentials(profile.id)
        if (profile.parsedBrokerType != BrokerType.PAPER_SANDBOX && !creds.hasToken) {
            appendLog("AUTH", "Missing API token for ${profile.label}. Open Account > API Vault.", isAlert = true)
            stopEngine()
            _engine.update { it.copy(errorMessage = "API key missing for ${profile.label}") }
            return
        }

        val client = brokerRouter.clientFor(profile)
        val quote = client.fetchQuote(profile, creds, strategy.symbol)
        val candles = client.fetchCandles(profile, creds, strategy.symbol, strategy.timeframe, 60)
        val positions = client.fetchOpenPositions(profile, creds)
        val telemetry = client.fetchAccountTelemetry(profile, creds)
        val snapshot = GoldenRetracementAnalyzer.analyze(candles, strategy)

        _engine.update {
            it.copy(
                telemetry = telemetry,
                quote = quote,
                candles = candles,
                retracement = snapshot,
                openPositions = positions
            )
        }

        // Check SL / TP / Trailing Stop on paper or managed positions
        if (risk.trailingStopEnabled) {
            manageOpenPositions(profile, creds, positions, quote, risk)
        }

        if (snapshot.signalBias != SignalBias.STANDBY_WAIT) {
            val now = System.currentTimeMillis()
            if (now - lastTradeTimestampMs < 10_000L) {
                return
            }

            val closedTodayPnl = (journalState.value as? UiState.Success)?.data
                ?.filter { it.parsedStatus == TradeStatus.CLOSED }
                ?.sumOf { it.profitUsd } ?: 0.0

            when (val decision = RiskGuard.evaluate(snapshot, quote, telemetry, positions, risk, closedTodayPnl, now)) {
                is RiskDecision.Approved -> {
                    val result = client.placeMarketOrder(
                        profile = profile,
                        credentials = creds,
                        symbol = strategy.symbol,
                        side = decision.side,
                        volume = decision.volume,
                        stopLoss = decision.stopLoss,
                        takeProfit = decision.takeProfit,
                        comment = "TitanX ${strategy.name}"
                    )
                    lastTradeTimestampMs = now
                    val note = "${strategy.name} @ ${String.format("%.3f", snapshot.currentRetracementRatio)} Fib"
                    appendLog(
                        "EXEC",
                        "${decision.side.name} ${decision.volume} ${strategy.symbol} @ ${formatPrice(strategy.symbol, result.executedPrice)} (#${result.ticketId})"
                    )
                    val journalEntry = TradeJournalEntry(
                        userId = currentUserId,
                        ticketId = result.ticketId,
                        brokerLabel = profile.label,
                        symbol = strategy.symbol,
                        side = decision.side.name,
                        volume = decision.volume,
                        openPrice = result.executedPrice,
                        closePrice = 0.0,
                        stopLoss = result.stopLoss,
                        takeProfit = result.takeProfit,
                        profitUsd = 0.0,
                        retracementRatio = snapshot.currentRetracementRatio,
                        strategyName = strategy.name,
                        executionNote = note,
                        status = TradeStatus.OPEN.name,
                        paperTrade = profile.paperMode
                    )
                    repository.recordJournalTrade(currentUserId, journalEntry)
                    val updatedPositions = client.fetchOpenPositions(profile, creds)
                    _engine.update { it.copy(openPositions = updatedPositions) }
                }
                is RiskDecision.Blocked -> {
                    appendLog("RISK", "Blocked ${strategy.symbol}: ${decision.reason}", isAlert = true)
                }
            }
        }
    }

    private suspend fun manageOpenPositions(
        profile: BrokerProfile,
        creds: BrokerCredentials,
        positions: List<LivePosition>,
        quote: MarketQuote,
        risk: RiskSettings
    ) {
        val client = brokerRouter.clientFor(profile)
        for (pos in positions) {
            if (!pos.symbol.equals(quote.symbol, ignoreCase = true)) continue
            val price = if (pos.side == OrderSide.BUY) quote.bid else quote.ask
            val slDist = kotlin.math.abs(pos.openPrice - pos.stopLoss)
            if (slDist <= 0.0) continue
            val moveInProfit = if (pos.side == OrderSide.BUY) price - pos.openPrice else pos.openPrice - price
            val rMultiple = moveInProfit / slDist
            if (rMultiple >= risk.breakEvenAtR) {
                val breakEvenSl = pos.openPrice
                val needsBeUpdate = if (pos.side == OrderSide.BUY) pos.stopLoss < breakEvenSl else pos.stopLoss > breakEvenSl
                if (needsBeUpdate) {
                    client.modifySlTp(profile, creds, pos, breakEvenSl, pos.takeProfit)
                    appendLog("TRAIL", "Moved SL to break-even on #${pos.ticketId} (${pos.symbol})")
                }
            }
        }
    }

    fun saveAndTestBrokerProfile(
        existingId: String,
        label: String,
        brokerType: BrokerType,
        endpointOrRegion: String,
        accountIdentifier: String,
        serverName: String,
        currency: String,
        paperMode: Boolean,
        apiToken: String,
        apiSecret: String,
        activateNow: Boolean
    ) {
        viewModelScope.launch {
            _engine.update { it.copy(testingConnection = true, errorMessage = null, statusMessage = null) }
            val profile = BrokerProfile(
                id = existingId,
                userId = currentUserId,
                label = label,
                brokerType = brokerType.name,
                endpointOrRegion = endpointOrRegion,
                accountIdentifier = accountIdentifier,
                serverName = serverName,
                currency = currency,
                paperMode = paperMode || brokerType == BrokerType.PAPER_SANDBOX,
                active = activateNow
            )
            val savedIdRes = repository.saveBrokerProfile(currentUserId, profile)
            savedIdRes.fold(
                onSuccess = { profileId ->
                    val savedProfile = profile.copy(id = profileId)
                    if (apiToken.isNotBlank() || apiSecret.isNotBlank()) {
                        apiVault.saveCredentials(profileId, BrokerCredentials(apiToken, apiSecret))
                    }
                    val creds = apiVault.getCredentials(profileId)
                    try {
                        val telemetry = brokerRouter.clientFor(savedProfile).testConnection(savedProfile, creds)
                        _engine.update {
                            it.copy(
                                testingConnection = false,
                                telemetry = telemetry,
                                statusMessage = "Verified ${savedProfile.label} (${telemetry.currency} ${String.format("%.2f", telemetry.balance)})"
                            )
                        }
                        appendLog("BROKER", "Connected ${savedProfile.label} • Balance ${String.format("%.2f", telemetry.balance)} ${telemetry.currency}")
                        refreshMaskedTokens((brokerProfilesState.value as? UiState.Success)?.data.orEmpty())
                    } catch (e: Exception) {
                        _engine.update {
                            it.copy(
                                testingConnection = false,
                                errorMessage = "Profile saved, but connection check failed: ${e.message}"
                            )
                        }
                        appendLog("WARN", "Connection test failed for ${savedProfile.label}: ${e.message}", isAlert = true)
                    }
                },
                onFailure = { err ->
                    _engine.update {
                        it.copy(
                            testingConnection = false,
                            errorMessage = err.message ?: "Failed to save broker profile"
                        )
                    }
                }
            )
        }
    }

    fun activateBrokerProfile(profile: BrokerProfile) {
        viewModelScope.launch {
            repository.setActiveBrokerProfile(currentUserId, profile.id)
                .onSuccess {
                    _engine.update { it.copy(statusMessage = "Switched active broker to ${profile.label}") }
                    refreshMarketSnapshot(profile, activeStrategy)
                }
                .onFailure { err ->
                    _engine.update { it.copy(errorMessage = err.message ?: "Failed to switch broker") }
                }
        }
    }

    fun deleteBrokerProfile(profile: BrokerProfile) {
        viewModelScope.launch {
            apiVault.deleteCredentials(profile.id)
            repository.deleteBrokerProfile(currentUserId, profile.id)
                .onFailure { err ->
                    _engine.update { it.copy(errorMessage = err.message ?: "Failed to delete broker") }
                }
        }
    }

    fun saveStrategy(strategy: TradingStrategy) {
        viewModelScope.launch {
            repository.saveStrategy(currentUserId, strategy)
                .onSuccess {
                    _engine.update { it.copy(statusMessage = "Saved strategy: ${strategy.name}") }
                    activeBroker?.let { refreshMarketSnapshot(it, strategy) }
                }
                .onFailure { err ->
                    _engine.update { it.copy(errorMessage = err.message ?: "Failed to save strategy") }
                }
        }
    }

    fun activateStrategy(strategyId: String) {
        viewModelScope.launch {
            repository.setActiveStrategy(currentUserId, strategyId)
                .onFailure { err ->
                    _engine.update { it.copy(errorMessage = err.message ?: "Failed to switch strategy") }
                }
        }
    }

    fun saveRiskSettings(settings: RiskSettings) {
        viewModelScope.launch {
            repository.saveRiskSettings(currentUserId, settings)
                .onSuccess {
                    _engine.update { it.copy(statusMessage = "Risk management guardrails updated") }
                }
                .onFailure { err ->
                    _engine.update { it.copy(errorMessage = err.message ?: "Failed to save risk settings") }
                }
        }
    }

    fun closeLivePosition(position: LivePosition) {
        val profile = activeBroker ?: return
        viewModelScope.launch {
            try {
                val creds = apiVault.getCredentials(profile.id)
                val client = brokerRouter.clientFor(profile)
                val closePrice = client.closePosition(profile, creds, position)
                val updated = client.fetchOpenPositions(profile, creds)
                val telemetry = client.fetchAccountTelemetry(profile, creds)
                _engine.update {
                    it.copy(
                        openPositions = updated,
                        telemetry = telemetry,
                        statusMessage = "Closed #${position.ticketId} (${String.format("%+.2f", position.profitUsd)} USD)"
                    )
                }
                appendLog("CLOSE", "Closed ${position.symbol} #${position.ticketId} @ ${formatPrice(position.symbol, closePrice)}")

                val matchingJournal = (journalState.value as? UiState.Success)?.data
                    ?.firstOrNull { it.ticketId == position.ticketId && it.parsedStatus == TradeStatus.OPEN }
                if (matchingJournal != null) {
                    repository.closeJournalTrade(
                        userId = currentUserId,
                        entryId = matchingJournal.id,
                        closePrice = closePrice,
                        profitUsd = position.profitUsd,
                        note = "Manual close"
                    )
                }
            } catch (e: Exception) {
                _engine.update { it.copy(errorMessage = e.message ?: "Failed to close position") }
            }
        }
    }

    fun modifyLivePositionSlTp(position: LivePosition, newSl: Double, newTp: Double) {
        val profile = activeBroker ?: return
        viewModelScope.launch {
            try {
                val creds = apiVault.getCredentials(profile.id)
                val client = brokerRouter.clientFor(profile)
                client.modifySlTp(profile, creds, position, newSl, newTp)
                val updated = client.fetchOpenPositions(profile, creds)
                _engine.update {
                    it.copy(
                        openPositions = updated,
                        statusMessage = "Updated SL/TP for #${position.ticketId}"
                    )
                }
                val matchingJournal = (journalState.value as? UiState.Success)?.data
                    ?.firstOrNull { it.ticketId == position.ticketId && it.parsedStatus == TradeStatus.OPEN }
                if (matchingJournal != null) {
                    repository.updateJournalSlTp(currentUserId, matchingJournal.id, newSl, newTp)
                }
            } catch (e: Exception) {
                _engine.update { it.copy(errorMessage = e.message ?: "Failed to modify SL/TP") }
            }
        }
    }

    private fun appendLog(tag: String, message: String, isAlert: Boolean = false) {
        val entry = EngineLogEntry(
            id = "${System.nanoTime()}",
            timestampMs = System.currentTimeMillis(),
            tag = tag,
            message = message,
            isAlert = isAlert
        )
        _engine.update { state ->
            state.copy(logs = (listOf(entry) + state.logs).take(60))
        }
    }

    override fun onCleared() {
        super.onCleared()
        scannerJob?.cancel()
    }

    companion object {
        private const val TAG = "TradingBotVM"

        fun formatPrice(symbol: String, price: Double): String = when {
            symbol.contains("JPY", true) -> String.format("%.3f", price)
            symbol.contains("XAU", true) -> String.format("%.2f", price)
            symbol.contains("BTC", true) || symbol.contains("NAS", true) -> String.format("%.2f", price)
            else -> String.format("%.5f", price)
        }
    }
}
