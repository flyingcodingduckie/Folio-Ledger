const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/transactions`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/debts`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/budgets`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/holdings`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/settings`).doc("preferences").set({
    userId: ALICE_UID,
    currency: "USD",
    monthlyIncome: 5000,
    fixedMonthlyBills: 1800,
    savingsGoal: 1000,
    darkTheme: true,
    createdAt: now,
    updatedAt: now,
  }));
});

test("Cross-user isolation blocks Bob from accessing Alice's records", async () => {
  const now = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection(`users/${ALICE_UID}/transactions`).doc("tx_1").set({
      userId: ALICE_UID,
      merchant: "Whole Foods",
      amount: 84.5,
      entryType: "EXPENSE",
      category: "GROCERIES",
      dateEpochMs: Date.now() - 10000,
      source: "RECEIPT_OCR",
      createdAt: now,
      updatedAt: now,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_1").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/transactions`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_1").update({
    merchant: "Hijacked",
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertFails(bobDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_1").delete());
});

test("Transactions: valid create, OCR optional fields, partial update, shadow field & id rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_ocr").set({
      userId: ALICE_UID,
      merchant: "Blue Bottle Coffee",
      amount: 14.25,
      entryType: "EXPENSE",
      category: "DINING",
      dateEpochMs: Date.now() - 60000,
      source: "RECEIPT_OCR",
      note: "Morning coffee",
      taxAmount: 1.25,
      lineItems: ["Latte - $6.50", "Croissant - $6.50"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query matching Kotlin repository
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/transactions`).get());

  // Partial update preserving createdAt
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_ocr").update({
      merchant: "Blue Bottle Roasters",
      amount: 15.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_ghost").set({
      userId: ALICE_UID,
      merchant: "Store",
      amount: 10,
      entryType: "EXPENSE",
      category: "OTHER",
      dateEpochMs: Date.now(),
      source: "MANUAL",
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject @DocumentId "id" key inside document body
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_with_id").set({
      id: "tx_with_id",
      userId: ALICE_UID,
      merchant: "Store",
      amount: 10,
      entryType: "EXPENSE",
      category: "OTHER",
      dateEpochMs: Date.now(),
      source: "MANUAL",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_future").set({
      userId: ALICE_UID,
      merchant: "Store",
      amount: 10,
      entryType: "EXPENSE",
      category: "OTHER",
      dateEpochMs: Date.now(),
      source: "MANUAL",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Debts: create, partial payment, terminal SETTLED locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/debts`).doc("debt_1").set({
      userId: ALICE_UID,
      personName: "Alex Rivera",
      direction: "OWED_TO_ME",
      totalAmount: 120.0,
      paidAmount: 0.0,
      status: "OPEN",
      note: "Concert tickets",
      dueDateEpochMs: Date.now() + 86400000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Overpayment rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/debts`).doc("debt_1").update({
      paidAmount: 200.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial payment succeeds
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/debts`).doc("debt_1").update({
      paidAmount: 50.0,
      status: "OPEN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Mark settled succeeds
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/debts`).doc("debt_1").update({
      paidAmount: 120.0,
      status: "SETTLED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state locking blocks further mutations once SETTLED
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/debts`).doc("debt_1").update({
      paidAmount: 10.0,
      status: "OPEN",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Owner can still delete settled record
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/debts`).doc("debt_1").delete());
});

test("Budgets, Holdings, and Settings: valid owner CRUD and quote-only update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/settings`).doc("preferences").set({
      userId: ALICE_UID,
      currency: "USD",
      monthlyIncome: 6500,
      fixedMonthlyBills: 2100,
      savingsGoal: 1500,
      darkTheme: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/budgets`).doc("GROCERIES").set({
      userId: ALICE_UID,
      category: "GROCERIES",
      monthlyLimit: 600,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/holdings`).doc("hold_btc").set({
      userId: ALICE_UID,
      symbol: "BTC",
      name: "Bitcoin",
      assetType: "CRYPTO",
      quantity: 0.25,
      avgCost: 62000,
      coinGeckoId: "bitcoin",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Quote-only partial update
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/holdings`).doc("hold_btc").update({
      lastPrice: 91200.5,
      lastChangePct: 2.84,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/budgets`).doc("GROCERIES").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid empty budget list on unauthenticated
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/holdings`).get());
});
