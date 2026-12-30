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
const DATE_KEY = "2026-12-30";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function nowMinus(ms = 5000) {
  return new Date(Date.now() - ms);
}

function validProfilePayload(uid, ts = nowMinus()) {
  return {
    userId: uid,
    displayName: "Alice",
    email: "alice@example.com",
    photoUrl: "https://example.com/avatar.png",
    sleepGoalMinutes: 480,
    dailyStudyGoalMinutes: 60,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated and anonymous users are rejected across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const anonDb = testEnv.authenticatedContext(ALICE_UID, {
    firebase: { sign_in_provider: "anonymous" },
  }).firestore();
  const ts = nowMinus();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/habits`).get());
  await assertFails(anonDb.collection(`users/${ALICE_UID}/habits`).doc("h1").set({
    title: "Walk",
    scheduleDays: [1, 2, 3],
    active: true,
    createdAt: ts,
    updatedAt: ts,
  }));
});

test("User profile security checks pass", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  const ts = nowMinus();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).update({ sleepGoalMinutes: 450, updatedAt: nowMinus(1000) }));
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({
    ...validProfilePayload(ALICE_UID, ts),
    photoUrl: "javascript:alert(1)",
  }));
});

test("Habits and deterministic completions enforce schedule bounds and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowMinus();

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/habits`).doc("habit_1").set({
    title: "Morning Walk",
    notes: "20 minutes outdoors",
    scheduleDays: [1, 2, 3, 4, 5, 6, 7],
    active: true,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/habits`).get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/habits`).doc("habit_1").update({
    title: "Morning Walk 30m",
    updatedAt: nowMinus(1000),
  }));

  // Reject invalid schedule day or empty title or cross-user read
  await assertFails(aliceDb.collection(`users/${ALICE_UID}/habits`).doc("habit_bad").set({
    title: "Bad",
    scheduleDays: [0, 8],
    active: true,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(bobDb.collection(`users/${ALICE_UID}/habits`).get());

  // Completion requires matching deterministic ID habitId_dateKey
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/habit_completions`).doc(`habit_1_${DATE_KEY}`).set({
      habitId: "habit_1",
      dateKey: DATE_KEY,
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/habit_completions`).doc("random_id").set({
      habitId: "habit_1",
      dateKey: DATE_KEY,
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/habit_completions`).doc(`habit_1_${DATE_KEY}`).update({
      dateKey: "2026-12-31",
    })
  );
});

test("Mindset entries enforce dateKey ID, mood enum, confidence 1-10, and privacy", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowMinus();

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/mindset_entries`).doc(DATE_KEY).set({
    dateKey: DATE_KEY,
    mood: "STEADY",
    confidenceScore: 7,
    wentWellNote: "Finished Linux basics",
    createdAt: ts,
    updatedAt: ts,
  }));

  await assertFails(bobDb.collection(`users/${ALICE_UID}/mindset_entries`).doc(DATE_KEY).get());
  await assertFails(aliceDb.collection(`users/${ALICE_UID}/mindset_entries`).doc("2026-12-31").set({
    dateKey: DATE_KEY,
    mood: "STEADY",
    confidenceScore: 7,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(aliceDb.collection(`users/${ALICE_UID}/mindset_entries`).doc("2026-12-29").set({
    dateKey: "2026-12-29",
    mood: "INVALID",
    confidenceScore: 11,
    createdAt: ts,
    updatedAt: ts,
  }));
});

test("Study sessions, fitness logs, and sleep logs validate bounds and reject bad payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowMinus();

  // Study
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/study_sessions`).doc("s1").set({
    dateKey: DATE_KEY,
    topic: "Linux File Permissions",
    durationMinutes: 45,
    notes: "Practiced chmod and chown",
    lessonCompleted: true,
    source: "TIMER",
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(aliceDb.collection(`users/${ALICE_UID}/study_sessions`).doc("s2").set({
    dateKey: DATE_KEY,
    topic: "Negative",
    durationMinutes: -10,
    lessonCompleted: false,
    source: "MANUAL",
    createdAt: ts,
    updatedAt: ts,
  }));

  // Fitness
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/fitness_logs`).doc("f1").set({
    dateKey: DATE_KEY,
    activityType: "WALK",
    title: "Evening walk",
    durationMinutes: 35,
    distanceKm: 2.8,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(aliceDb.collection(`users/${ALICE_UID}/fitness_logs`).doc("f2").set({
    dateKey: DATE_KEY,
    activityType: "WALK",
    title: "Huge",
    durationMinutes: 35,
    distanceKm: 500,
    createdAt: ts,
    updatedAt: ts,
  }));

  // Sleep
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/sleep_logs`).doc(DATE_KEY).set({
    dateKey: DATE_KEY,
    bedtimeHour: 23,
    bedtimeMinute: 30,
    wakeHour: 7,
    wakeMinute: 15,
    durationMinutes: 465,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(aliceDb.collection(`users/${ALICE_UID}/sleep_logs`).doc("2026-12-29").set({
    dateKey: "2026-12-29",
    bedtimeHour: 25,
    bedtimeMinute: 0,
    wakeHour: 7,
    wakeMinute: 0,
    durationMinutes: 420,
    createdAt: ts,
    updatedAt: ts,
  }));
});
