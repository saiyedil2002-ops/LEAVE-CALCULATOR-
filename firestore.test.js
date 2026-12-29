const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_owner_1";
const ADMIN_EMAIL = "ussaiyedil1812@gmail.com";
const USER_UID = "public_user_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validSettingsPayload(now) {
  return {
    rhAnnualQuota: 2,
    saturdayDepartureStartsMonday: true,
    defaultStartOffsetDays: 1,
    skipSundayOnClStart: true,
    skipGhOnClStart: true,
    skipRhOnClStart: true,
    clSundayNotDeducted: true,
    clGhNotDeducted: true,
    clAutoUseRh: true,
    elSundayCounts: true,
    excludeSundayBeforeEl: true,
    excludeSundayAfterEl: true,
    elGhCounts: true,
    elRhCounts: true,
    saturdayEndJoinsMonday: true,
    joinSkipSunday: true,
    joinSkipMondayGh: true,
    joinSkipAnyGh: false,
    welcomeMessage: "Welcome to BSF Leave Calculator App",
    officialNote: "Verify lunar dates against official orders.",
    createdAt: now,
    updatedAt: now,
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

test("Public user can read official holidays and global settings without login", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("holidays").doc("gh_2027_01_26").set({
      name: "Republic Day",
      date: "2027-01-26",
      type: "GH",
      year: 2027,
      createdAt: now,
      updatedAt: now,
    });
    await ctx.firestore().collection("settings").doc("global").set(validSettingsPayload(now));
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("holidays").get());
  await assertSucceeds(unauthDb.collection("holidays").doc("gh_2027_01_26").get());
  await assertSucceeds(unauthDb.collection("settings").doc("global").get());
  await assertFails(unauthDb.collection("settings").get()); // list disabled on settings
});

test("Public and non-admin users cannot modify holidays, settings, or backups", async () => {
  const now = new Date(Date.now() - 2000);
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const regularDb = testEnv.authenticatedContext(USER_UID, {
    email: "random@example.com",
    email_verified: true,
  }).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false, // Spoof attack: unverified email
  }).firestore();

  const holidayPayload = {
    name: "Fake Holiday",
    date: "2027-05-01",
    type: "GH",
    year: 2027,
    createdAt: now,
    updatedAt: now,
  };

  await assertFails(unauthDb.collection("holidays").doc("h1").set(holidayPayload));
  await assertFails(regularDb.collection("holidays").doc("h1").set(holidayPayload));
  await assertFails(spoofedAdminDb.collection("holidays").doc("h1").set(holidayPayload));
  await assertFails(regularDb.collection("settings").doc("global").set(validSettingsPayload(now)));
  await assertFails(regularDb.collection("admin_backups").get());
  await assertFails(unauthDb.collection("admin_backups").doc("b1").get());
  await assertFails(regularDb.collection("admins").doc(USER_UID).set({ role: "admin" }));
});

test("Verified owner admin can create, update, and delete holidays and reject bad payloads", async () => {
  const now = new Date(Date.now() - 5000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    adminDb.collection("holidays").doc("gh_2027_01_26").set({
      name: "Republic Day",
      date: "2027-01-26",
      type: "GH",
      year: 2027,
      notes: "Mandatory",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid partial update preserving createdAt
  await assertSucceeds(
    adminDb.collection("holidays").doc("gh_2027_01_26").update({
      name: "Republic Day of India",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    adminDb.collection("holidays").doc("gh_2027_01_26").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / @DocumentId 'id' leakage
  await assertFails(
    adminDb.collection("holidays").doc("gh_bad_1").set({
      id: "gh_bad_1",
      name: "Bad",
      date: "2027-01-27",
      type: "GH",
      year: 2027,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject invalid date format & future timestamp
  await assertFails(
    adminDb.collection("holidays").doc("gh_bad_2").set({
      name: "Bad Date",
      date: "26-01-2027",
      type: "GH",
      year: 2027,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    adminDb.collection("holidays").doc("gh_bad_3").set({
      name: "Future Time",
      date: "2027-01-27",
      type: "RH",
      year: 2027,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(adminDb.collection("holidays").doc("gh_2027_01_26").delete());
});

test("Verified owner admin can manage settings and private backups", async () => {
  const now = new Date(Date.now() - 5000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(adminDb.collection("settings").doc("global").set(validSettingsPayload(now)));
  await assertSucceeds(
    adminDb.collection("settings").doc("global").update({
      rhAnnualQuota: 3,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    adminDb.collection("settings").doc("global").update({
      rhAnnualQuota: 99,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(adminDb.collection("settings").doc("global").delete());

  await assertSucceeds(
    adminDb.collection("admin_backups").doc("backup_2027_01").set({
      label: "Initial 2027 Backup",
      holidayCount: 48,
      createdByEmail: ADMIN_EMAIL,
      payloadJson: "{\"holidays\":[]}",
      createdAt: now,
    })
  );
  await assertSucceeds(adminDb.collection("admin_backups").get());
  await assertFails(
    adminDb.collection("admin_backups").doc("backup_2027_01").update({ label: "Tampered" })
  );
  await assertSucceeds(adminDb.collection("admin_backups").doc("backup_2027_01").delete());
});
