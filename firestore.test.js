const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_123";
const BOB_UID = "bob_trader_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function validStrategyPayload(uid) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    name: "0.68 Golden Pocket",
    strategyType: "GOLDEN_068",
    symbol: "XAUUSD",
    timeframe: "15m",
    goldenLevel: 0.68,
    goldenZoneLow: 0.618,
    goldenZoneHigh: 0.705,
    swingLookback: 36,
    emaFastPeriod: 21,
    emaSlowPeriod: 55,
    requireTrendFilter: true,
    entryMode: "PULLBACK_CONFIRM",
    active: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validRiskPayload(uid) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    sizingMode: "FIXED_LOT",
    fixedLotSize: 0.01,
    riskPercentPerTrade: 1.0,
    stopLossMode: "SWING_INVALIDATION",
    stopLossPips: 35.0,
    atrMultiplier: 1.5,
    takeProfitRatio: 2.2,
    trailingStopEnabled: true,
    breakEvenAtR: 1.0,
    maxDailyDrawdownPercent: 4.0,
    maxOpenPositions: 5,
    maxSpreadPips: 30.0,
    sessionFilterEnabled: false,
    sessionStartHourUtc: 7,
    sessionEndHourUtc: 20,
    createdAt: now,
    updatedAt: now,
  };
}

function validJournalPayload(uid) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    ticketId: "MT5-890123",
    brokerLabel: "IC Markets MT5",
    symbol: "XAUUSD",
    side: "BUY",
    volume: 0.01,
    openPrice: 2630.50,
    closePrice: 0.0,
    stopLoss: 2624.00,
    takeProfit: 2645.00,
    profitUsd: 1.25,
    retracementRatio: 0.68,
    strategyName: "0.68 Golden Pocket",
    executionNote: "Golden retracement pullback confirmed",
    status: "OPEN",
    paperTrade: false,
    createdAt: now,
    updatedAt: now,
  };
}

function validBrokerProfilePayload(uid) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    label: "IC Markets MT5 Live",
    brokerType: "MT5_METAAPI",
    endpointOrRegion: "new-york",
    accountIdentifier: "865d3a4d-3803-486d-bdf3-a85679d9fad2",
    serverName: "ICMarketsSC-Live02",
    currency: "USD",
    paperMode: false,
    active: true,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/strategies`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/strategies/strat_1`).set(validStrategyPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/broker_profiles/prof_1`).set(validBrokerProfilePayload(ALICE_UID))
  );
});

test("Cross-user isolation blocks Bob from reading or writing Alice's data", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/strategies/strat_1`).set(validStrategyPayload(ALICE_UID))
  );

  await assertFails(bobDb.collection(`users/${ALICE_UID}/strategies`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/strategies/strat_1`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/strategies/strat_1`).update({
      goldenLevel: 0.75,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/strategies/strat_1`).delete());
});

test("Strategy and RiskSettings reject ghost fields, out-of-range 0.68 bounds, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Valid create + partial update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/strategies/strat_068`).set(validStrategyPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/strategies/strat_068`).update({
      goldenLevel: 0.682,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/risk_settings/default`).set(validRiskPayload(ALICE_UID))
  );

  // Reject @DocumentId 'id' ghost field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/strategies/strat_bad_id`).set({
      ...validStrategyPayload(ALICE_UID),
      id: "strat_bad_id",
    })
  );

  // Reject out-of-bounds goldenLevel (< goldenZoneLow)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/strategies/strat_bad_fib`).set({
      ...validStrategyPayload(ALICE_UID),
      goldenLevel: 0.55,
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/risk_settings/future_risk`).set({
      ...validRiskPayload(ALICE_UID),
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("BrokerProfile and JournalEntry enforce schema and terminal CLOSED lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/broker_profiles/mt5_live`).set(validBrokerProfilePayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/broker_profiles`).get()
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/journal_entries/entry_1`).set(validJournalPayload(ALICE_UID))
  );

  // Close open trade
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/journal_entries/entry_1`).update({
      closePrice: 2645.0,
      profitUsd: 14.5,
      status: "CLOSED",
      executionNote: "Take profit reached",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Subsequent update on CLOSED entry must fail
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/journal_entries/entry_1`).update({
      profitUsd: 9999.0,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
