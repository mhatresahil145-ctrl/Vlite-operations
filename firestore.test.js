const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_supervisor_123";
const BOB_UID = "bob_operator_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validReportPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    reportDate: "2026-11-23",
    shift: "MORNING",
    lineOrMachine: "Line A - CNC 01",
    productName: "Steel Flange 40mm",
    batchNumber: "B-2611-04",
    operatorName: "R. Sharma",
    targetQty: 500,
    producedQty: 485,
    rejectedQty: 12,
    unit: "pcs",
    runtimeMinutes: 460,
    downtimeMinutes: 20,
    downtimeReason: "Tool Change",
    remarks: "Smooth shift after insert replacement.",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: cannot read, list, or write production_reports", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ref = unauthDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("production_reports");

  await assertFails(ref.get());
  await assertFails(ref.doc("rep_1").get());
  await assertFails(ref.doc("rep_1").set(validReportPayload(ALICE_UID)));
});

test("Authenticated owner: Kotlin create, query, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const reportsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("production_reports");

  // 1. Create with optional fields included (mirrors ProductionRepository.createReport)
  await assertSucceeds(
    reportsCol.doc("rep_001").set(validReportPayload(ALICE_UID))
  );

  // 2. Create with optional fields omitted (mirrors blank optional fields omitted by Kotlin)
  const minimalPayload = validReportPayload(ALICE_UID);
  delete minimalPayload.batchNumber;
  delete minimalPayload.downtimeReason;
  delete minimalPayload.remarks;
  await assertSucceeds(reportsCol.doc("rep_002").set(minimalPayload));

  // 3. List query matching ProductionRepository.observeReports (orderBy reportDate desc)
  await assertSucceeds(reportsCol.orderBy("reportDate", "desc").get());

  // 4. Single document get
  await assertSucceeds(reportsCol.doc("rep_001").get());

  // 5. Partial update matching ProductionRepository.updateReport (preserves userId & createdAt)
  await assertSucceeds(
    reportsCol.doc("rep_001").update({
      reportDate: "2026-11-23",
      shift: "AFTERNOON",
      lineOrMachine: "Line A - CNC 01",
      productName: "Steel Flange 40mm",
      batchNumber: "B-2611-05",
      operatorName: "R. Sharma",
      targetQty: 500,
      producedQty: 510,
      rejectedQty: 5,
      unit: "pcs",
      runtimeMinutes: 475,
      downtimeMinutes: 5,
      downtimeReason: "",
      remarks: "Exceeded shift target.",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // 6. Owner can delete own report
  await assertSucceeds(reportsCol.doc("rep_002").delete());
});

test("Cross-user isolation: Bob cannot read, list, create, update, or delete Alice's reports", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("production_reports")
      .doc("alice_rep_1")
      .set(validReportPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceColAsBob = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("production_reports");

  await assertFails(aliceColAsBob.get());
  await assertFails(aliceColAsBob.doc("alice_rep_1").get());
  await assertFails(
    aliceColAsBob.doc("bob_inject").set(validReportPayload(BOB_UID))
  );
  await assertFails(
    aliceColAsBob.doc("alice_rep_1").update({
      producedQty: 999,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceColAsBob.doc("alice_rep_1").delete());
});

test("Red Team security bounds: rejects ghost fields, @DocumentId 'id', immutable mutations, invalid enums/bounds/timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const reportsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("production_reports");

  // Seed valid report for update tests
  await assertSucceeds(
    reportsCol.doc("rep_base").set(validReportPayload(ALICE_UID))
  );

  // Shadow field injection on create
  await assertFails(
    reportsCol
      .doc("rep_ghost")
      .set(validReportPayload(ALICE_UID, { isVerified: true }))
  );

  // @DocumentId 'id' key forbidden in body
  await assertFails(
    reportsCol
      .doc("rep_with_id")
      .set(validReportPayload(ALICE_UID, { id: "rep_with_id" }))
  );

  // Identity spoofing (userId != auth.uid)
  await assertFails(
    reportsCol.doc("rep_spoof").set(validReportPayload(BOB_UID))
  );

  // Invalid shift enum casing
  await assertFails(
    reportsCol
      .doc("rep_bad_shift")
      .set(validReportPayload(ALICE_UID, { shift: "morning" }))
  );

  // Invalid date format
  await assertFails(
    reportsCol
      .doc("rep_bad_date")
      .set(validReportPayload(ALICE_UID, { reportDate: "23/11/2026" }))
  );

  // Future timestamp tampering (> request.time)
  await assertFails(
    reportsCol.doc("rep_future").set(
      validReportPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Negative or oversized quantities
  await assertFails(
    reportsCol
      .doc("rep_neg")
      .set(validReportPayload(ALICE_UID, { producedQty: -10 }))
  );
  await assertFails(
    reportsCol
      .doc("rep_huge")
      .set(validReportPayload(ALICE_UID, { downtimeMinutes: 2000 }))
  );

  // Oversized string field
  await assertFails(
    reportsCol
      .doc("rep_big_remarks")
      .set(validReportPayload(ALICE_UID, { remarks: "x".repeat(501) }))
  );

  // Immutable createdAt mutation on update
  await assertFails(
    reportsCol.doc("rep_base").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow update with ghost field
  await assertFails(
    reportsCol.doc("rep_base").update({
      producedQty: 490,
      isAdminApproved: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Value poisoning on update (wrong type for producedQty)
  await assertFails(
    reportsCol.doc("rep_base").update({
      producedQty: "490",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
