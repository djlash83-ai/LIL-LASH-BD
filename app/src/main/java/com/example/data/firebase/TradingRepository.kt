package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.BrokerProfile
import com.example.data.model.BrokerType
import com.example.data.model.EntryMode
import com.example.data.model.OrderSide
import com.example.data.model.RiskSettings
import com.example.data.model.StrategyType
import com.example.data.model.TradeJournalEntry
import com.example.data.model.TradeStatus
import com.example.data.model.TradingStrategy
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TradingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUid != null && uid != expectedUid) {
            throw IllegalStateException("Signed-in user changed; refusing cross-user Firestore operation.")
        }
        return uid
    }

    fun observeBrokerProfiles(userId: String): Flow<List<BrokerProfile>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/broker_profiles"
        emitAll(
            db.collection("users").document(uid).collection("broker_profiles")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BrokerProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.active }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeStrategies(userId: String): Flow<List<TradingStrategy>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/strategies"
        emitAll(
            db.collection("users").document(uid).collection("strategies")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TradingStrategy::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.active }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRiskSettings(userId: String): Flow<RiskSettings> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/risk_settings/default"
        emitAll(
            db.collection("users").document(uid).collection("risk_settings").document("default")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        RiskSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: RiskSettings(id = "default", userId = uid)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeJournalEntries(userId: String): Flow<List<TradeJournalEntry>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/journal_entries"
        emitAll(
            db.collection("users").document(uid).collection("journal_entries")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TradeJournalEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureDefaultWorkspace(userId: String): Result<Unit> {
        val basePath = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val userDoc = db.collection("users").document(uid)

            val existingStrategies = userDoc.collection("strategies").limit(1).get().await()
            if (existingStrategies.isEmpty) {
                val default068 = TradingStrategy(
                    name = "0.68 Golden Retracement",
                    strategyType = StrategyType.GOLDEN_068.name,
                    symbol = "XAUUSD",
                    timeframe = "15m",
                    goldenLevel = 0.680,
                    goldenZoneLow = 0.618,
                    goldenZoneHigh = 0.705,
                    swingLookback = 36L,
                    emaFastPeriod = 21L,
                    emaSlowPeriod = 55L,
                    requireTrendFilter = true,
                    entryMode = EntryMode.PULLBACK_CONFIRM.name,
                    active = true
                )
                userDoc.collection("strategies").document("golden_068_default")
                    .set(default068.toCreateMap(uid)).await()
            }

            val riskDoc = userDoc.collection("risk_settings").document("default").get().await()
            if (!riskDoc.exists()) {
                val defaultRisk = RiskSettings(userId = uid)
                userDoc.collection("risk_settings").document("default")
                    .set(defaultRisk.toCreateMap(uid)).await()
            }

            val existingBrokers = userDoc.collection("broker_profiles").limit(1).get().await()
            if (existingBrokers.isEmpty) {
                val paperProfile = BrokerProfile(
                    label = "Titan Paper Sandbox",
                    brokerType = BrokerType.PAPER_SANDBOX.name,
                    endpointOrRegion = BrokerType.PAPER_SANDBOX.defaultEndpoint,
                    accountIdentifier = "PAPER-001",
                    serverName = "TitanX-Paper-Feed",
                    currency = "USD",
                    paperMode = true,
                    active = true
                )
                userDoc.collection("broker_profiles").document("paper_sandbox_default")
                    .set(paperProfile.toCreateMap(uid)).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    suspend fun saveBrokerProfile(userId: String, profile: BrokerProfile): Result<String> {
        var docPath = "users/$userId/broker_profiles"
        return try {
            val uid = requireUserId(userId)
            val label = profile.label.trim()
            require(label.isNotBlank() && label.length <= 60) { "Account label must be 1–60 characters." }
            require(profile.endpointOrRegion.isNotBlank() && profile.endpointOrRegion.length <= 160) {
                "Region or API URL is required."
            }
            require(profile.accountIdentifier.isNotBlank() && profile.accountIdentifier.length <= 80) {
                "Account ID is required."
            }

            val colRef = db.collection("users").document(uid).collection("broker_profiles")
            val targetId = profile.id.ifBlank { colRef.document().id }
            val docRef = colRef.document(targetId)
            docPath = docRef.path

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "label" to label,
                        "brokerType" to profile.parsedBrokerType.name,
                        "endpointOrRegion" to profile.endpointOrRegion.trim().take(160),
                        "accountIdentifier" to profile.accountIdentifier.trim().take(80),
                        "serverName" to profile.serverName.trim().take(80),
                        "currency" to profile.currency.trim().ifBlank { "USD" }.take(10),
                        "paperMode" to profile.paperMode,
                        "active" to profile.active,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(profile.copy(label = label).toCreateMap(uid)).await()
            }

            if (profile.active) {
                setActiveBrokerProfile(uid, targetId)
            }
            Result.success(targetId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setActiveBrokerProfile(userId: String, profileId: String): Result<Unit> {
        val basePath = "users/$userId/broker_profiles"
        return try {
            val uid = requireUserId(userId)
            val col = db.collection("users").document(uid).collection("broker_profiles")
            val docs = col.get().await()
            val batch = db.batch()
            for (doc in docs.documents) {
                val shouldActivate = doc.id == profileId
                batch.update(
                    doc.reference,
                    mapOf("active" to shouldActivate, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, basePath)
            Result.failure(e)
        }
    }

    suspend fun deleteBrokerProfile(userId: String, profileId: String): Result<Unit> {
        val docPath = "users/$userId/broker_profiles/$profileId"
        return try {
            val uid = requireUserId(userId)
            require(profileId.isNotBlank()) { "Profile ID is blank" }
            db.collection("users").document(uid).collection("broker_profiles")
                .document(profileId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveStrategy(userId: String, strategy: TradingStrategy): Result<String> {
        var docPath = "users/$userId/strategies"
        return try {
            val uid = requireUserId(userId)
            val name = strategy.name.trim()
            val symbol = strategy.symbol.trim().uppercase()
            require(name.isNotBlank() && name.length <= 60) { "Strategy name must be 1–60 characters." }
            require(symbol.length in 3..20) { "Symbol must be 3–20 characters." }
            require(strategy.goldenZoneLow in 0.382..0.786) { "Golden zone low out of bounds." }
            require(strategy.goldenZoneHigh in 0.500..0.886) { "Golden zone high out of bounds." }
            require(strategy.goldenLevel in strategy.goldenZoneLow..strategy.goldenZoneHigh) {
                "Golden trigger level must sit between zone low and zone high."
            }
            require(strategy.emaFastPeriod in 5..50 && strategy.emaSlowPeriod in 20..300) {
                "EMA periods out of allowed bounds."
            }
            require(strategy.emaFastPeriod < strategy.emaSlowPeriod) {
                "Fast EMA must be lower than Slow EMA."
            }

            val colRef = db.collection("users").document(uid).collection("strategies")
            val targetId = strategy.id.ifBlank { colRef.document().id }
            val docRef = colRef.document(targetId)
            docPath = docRef.path

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "name" to name,
                        "strategyType" to strategy.parsedStrategyType.name,
                        "symbol" to symbol,
                        "timeframe" to strategy.timeframe,
                        "goldenLevel" to strategy.goldenLevel,
                        "goldenZoneLow" to strategy.goldenZoneLow,
                        "goldenZoneHigh" to strategy.goldenZoneHigh,
                        "swingLookback" to strategy.swingLookback.coerceIn(10L, 200L),
                        "emaFastPeriod" to strategy.emaFastPeriod,
                        "emaSlowPeriod" to strategy.emaSlowPeriod,
                        "requireTrendFilter" to strategy.requireTrendFilter,
                        "entryMode" to strategy.parsedEntryMode.name,
                        "active" to strategy.active,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(strategy.copy(name = name, symbol = symbol).toCreateMap(uid)).await()
            }

            if (strategy.active) {
                setActiveStrategy(uid, targetId)
            }
            Result.success(targetId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setActiveStrategy(userId: String, strategyId: String): Result<Unit> {
        val basePath = "users/$userId/strategies"
        return try {
            val uid = requireUserId(userId)
            val col = db.collection("users").document(uid).collection("strategies")
            val docs = col.get().await()
            val batch = db.batch()
            for (doc in docs.documents) {
                batch.update(
                    doc.reference,
                    mapOf("active" to (doc.id == strategyId), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, basePath)
            Result.failure(e)
        }
    }

    suspend fun saveRiskSettings(userId: String, settings: RiskSettings): Result<Unit> {
        val docPath = "users/$userId/risk_settings/default"
        return try {
            val uid = requireUserId(userId)
            require(settings.fixedLotSize in 0.01..100.0) { "Lot size must be 0.01–100.0." }
            require(settings.riskPercentPerTrade in 0.1..10.0) { "Risk % must be 0.1–10.0." }
            require(settings.maxDailyDrawdownPercent in 0.5..25.0) { "Max drawdown must be 0.5–25.0%." }
            require(settings.maxOpenPositions in 1L..50L) { "Max open positions must be 1–50." }
            require(settings.maxSpreadPips in 0.5..200.0) { "Max spread must be 0.5–200.0 pips." }

            val docRef = db.collection("users").document(uid).collection("risk_settings").document("default")
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "sizingMode" to settings.parsedSizingMode.name,
                        "fixedLotSize" to settings.fixedLotSize,
                        "riskPercentPerTrade" to settings.riskPercentPerTrade,
                        "stopLossMode" to settings.parsedStopLossMode.name,
                        "stopLossPips" to settings.stopLossPips.coerceIn(5.0, 1000.0),
                        "atrMultiplier" to settings.atrMultiplier.coerceIn(0.5, 5.0),
                        "takeProfitRatio" to settings.takeProfitRatio.coerceIn(1.0, 10.0),
                        "trailingStopEnabled" to settings.trailingStopEnabled,
                        "breakEvenAtR" to settings.breakEvenAtR.coerceIn(0.5, 5.0),
                        "maxDailyDrawdownPercent" to settings.maxDailyDrawdownPercent,
                        "maxOpenPositions" to settings.maxOpenPositions,
                        "maxSpreadPips" to settings.maxSpreadPips,
                        "sessionFilterEnabled" to settings.sessionFilterEnabled,
                        "sessionStartHourUtc" to settings.sessionStartHourUtc.coerceIn(0L, 23L),
                        "sessionEndHourUtc" to settings.sessionEndHourUtc.coerceIn(0L, 23L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(settings.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordJournalTrade(userId: String, entry: TradeJournalEntry): Result<String> {
        var docPath = "users/$userId/journal_entries"
        return try {
            val uid = requireUserId(userId)
            val colRef = db.collection("users").document(uid).collection("journal_entries")
            val docId = entry.id.ifBlank { colRef.document().id }
            val docRef = colRef.document(docId)
            docPath = docRef.path
            docRef.set(entry.toCreateMap(uid)).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun closeJournalTrade(
        userId: String,
        entryId: String,
        closePrice: Double,
        profitUsd: Double,
        note: String
    ): Result<Unit> {
        val docPath = "users/$userId/journal_entries/$entryId"
        return try {
            val uid = requireUserId(userId)
            require(entryId.isNotBlank()) { "Entry ID blank" }
            db.collection("users").document(uid).collection("journal_entries").document(entryId)
                .update(
                    mapOf(
                        "closePrice" to closePrice.coerceAtLeast(0.0),
                        "profitUsd" to profitUsd,
                        "executionNote" to note.trim().take(240),
                        "status" to TradeStatus.CLOSED.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateJournalSlTp(
        userId: String,
        entryId: String,
        stopLoss: Double,
        takeProfit: Double
    ): Result<Unit> {
        val docPath = "users/$userId/journal_entries/$entryId"
        return try {
            val uid = requireUserId(userId)
            require(entryId.isNotBlank()) { "Entry ID blank" }
            db.collection("users").document(uid).collection("journal_entries").document(entryId)
                .update(
                    mapOf(
                        "stopLoss" to stopLoss.coerceAtLeast(0.0),
                        "takeProfit" to takeProfit.coerceAtLeast(0.0),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
