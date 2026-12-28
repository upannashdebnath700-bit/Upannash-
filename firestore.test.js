const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_001";
const ADMIN_EMAIL = "upannashdebnath700@gmail.com";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast() {
  return new Date(Date.now() - 2000);
}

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedCatalogAndUser(aliceBalance = 100) {
  const ts = nowPast();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("categories").doc("cat_nid").set({
      name: "NID Services",
      iconKey: "badge",
      sortOrder: 1,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("services").doc("srv_nid_18").set({
      categoryId: "cat_nid",
      name: "NID PDF 18 Digit",
      description: "Official digital NID PDF",
      price: 50,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice",
      email: "alice@example.com",
      phone: "9876543210",
      balance: aliceBalance,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      name: "Bob",
      email: "bob@example.com",
      phone: "9123456789",
      balance: 200,
      createdAt: ts,
      updatedAt: ts,
    });
  });
}

test("Unauthenticated users cannot read or write any collection", async () => {
  await seedCatalogAndUser();
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("categories").get());
  await assertFails(unauth.collection("services").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("settings").doc("payment").get());
  await assertFails(
    unauth.collection("recharges").doc("rch_1").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      userName: "Alice",
      amount: 50,
      transactionId: "TXN12345",
      status: "Pending",
      createdAt: nowPast(),
      updatedAt: nowPast(),
    })
  );
});

test("User registration starts at zero balance and blocks self-credit & cross-user read", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ts = nowPast();

  // Cannot create profile with non-zero balance
  await assertFails(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice",
      email: "alice@example.com",
      balance: 500,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid creation at zero balance succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice",
      email: "alice@example.com",
      phone: "",
      balance: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cannot self-credit wallet
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      balance: 1000,
      updatedAt: nowPast(),
    })
  );

  // Valid profile edit succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      name: "Alice Updated",
      phone: "9999999999",
      updatedAt: nowPast(),
    })
  );

  // Cannot list all users (PII protection)
  await assertFails(alice.collection("users").get());
});

test("Email spoofing test: unverified admin email is rejected", async () => {
  await seedCatalogAndUser();
  const spoofed = testEnv.authenticatedContext("spoof_999", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(spoofed.collection("users").get());
  await assertFails(
    spoofed.collection("settings").doc("payment").set({
      method: "FAKE",
      number: "9999",
      instructions: "Spoof",
      updatedAt: nowPast(),
    })
  );
});

test("Atomic order creation debits exact catalog price and rejects forged orders", async () => {
  await seedCatalogAndUser(100);
  const alice = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ts = nowPast();

  // Valid atomic batch succeeds (debit 50 from 100 -> 50)
  const batch = alice.batch();
  batch.set(alice.collection("orders").doc("OA_1001"), {
    userId: ALICE_UID,
    userEmail: "alice@example.com",
    userName: "Alice",
    serviceId: "srv_nid_18",
    serviceName: "NID PDF 18 Digit",
    categoryId: "cat_nid",
    price: 50,
    info: "NID Number: 1234567890",
    status: "Pending",
    createdAt: ts,
    updatedAt: ts,
  });
  batch.update(alice.collection("users").doc(ALICE_UID), {
    balance: 50,
    lastOrderId: "OA_1001",
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Order without matching wallet debit fails
  await assertFails(
    alice.collection("orders").doc("OA_1002").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      userName: "Alice",
      serviceId: "srv_nid_18",
      serviceName: "NID PDF 18 Digit",
      categoryId: "cat_nid",
      price: 50,
      info: "Free order attempt",
      status: "Pending",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Forged price batch fails
  const badBatch = alice.batch();
  badBatch.set(alice.collection("orders").doc("OA_1003"), {
    userId: ALICE_UID,
    userEmail: "alice@example.com",
    userName: "Alice",
    serviceId: "srv_nid_18",
    serviceName: "NID PDF 18 Digit",
    categoryId: "cat_nid",
    price: 10,
    info: "Cheap forged price",
    status: "Pending",
    createdAt: ts,
    updatedAt: ts,
  });
  badBatch.update(alice.collection("users").doc(ALICE_UID), {
    balance: 40,
    lastOrderId: "OA_1003",
    updatedAt: ts,
  });
  await assertFails(badBatch.commit());

  // Scoped query succeeds; unfiltered query fails for normal user
  await assertSucceeds(alice.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(alice.collection("orders").get());

  // Regular user cannot update order status
  await assertFails(
    alice.collection("orders").doc("OA_1001").update({
      status: "Completed",
      updatedAt: nowPast(),
    })
  );
});

test("Verified admin can manage catalog, settings, users, orders, and approve recharges", async () => {
  await seedCatalogAndUser(100);
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const alice = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const ts = nowPast();

  // Admin can list all users
  await assertSucceeds(admin.collection("users").get());

  // Admin can set payment settings
  await assertSucceeds(
    admin.collection("settings").doc("payment").set({
      method: "UPI",
      number: "agency@upi",
      instructions: "Pay and submit Transaction ID.",
      updatedAt: ts,
    })
  );

  // Regular user can read payment settings but cannot edit
  await assertSucceeds(alice.collection("settings").doc("payment").get());
  await assertFails(
    alice.collection("settings").doc("payment").update({
      number: "hacker@upi",
      updatedAt: nowPast(),
    })
  );

  // Regular user submits recharge request
  await assertSucceeds(
    alice.collection("recharges").doc("RCH_1").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      userName: "Alice",
      amount: 150,
      transactionId: "UTR987654321",
      status: "Pending",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin approves recharge and credits user atomically
  const approveBatch = admin.batch();
  approveBatch.update(admin.collection("recharges").doc("RCH_1"), {
    status: "Approved",
    updatedAt: nowPast(),
  });
  approveBatch.update(admin.collection("users").doc(ALICE_UID), {
    balance: 250,
    updatedAt: nowPast(),
  });
  await assertSucceeds(approveBatch.commit());

  // Re-approving an already processed recharge is blocked (terminal state guard)
  await assertFails(
    admin.collection("recharges").doc("RCH_1").update({
      status: "Rejected",
      updatedAt: nowPast(),
    })
  );
});
