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

test("Protected fields (userId, createdAt) and extra fields are rejected on create and update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  const ts = nowMinus(10000);
  const ts2 = nowMinus(1000);

  // Reject extra/unknown field on user profile create
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({
    ...validProfilePayload(ALICE_UID, ts),
    tokenBalance: 999999,
  }));

  // Create valid profile, then verify immutable fields cannot be mutated
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, ts)));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    userId: BOB_UID,
    updatedAt: ts2,
  }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    createdAt: ts2,
    updatedAt: ts2,
  }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    isAdmin: true,
    updatedAt: ts2,
  }));

  // Reject extra field and immutable createdAt on habit
  await assertFails(aliceDb.collection(`users/${ALICE_UID}/habits`).doc("h_extra").set({
    title: "Test",
    scheduleDays: [1],
    active: true,
    extra: "nope",
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/habits`).doc("h_ok").set({
    title: "Test",
    scheduleDays: [1],
    active: true,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(aliceDb.collection(`users/${ALICE_UID}/habits`).doc("h_ok").update({
    createdAt: ts2,
    updatedAt: ts2,
  }));
});

test("Cross-user deletes fail and owner cleanup/deletion flows succeed across all subcollections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  const ts = nowMinus();

  // Seed Alice's profile and one record in every subcollection
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/habits`).doc("h1").set({
    title: "Walk",
    scheduleDays: [1, 2, 3],
    active: true,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/habit_completions`).doc(`h1_${DATE_KEY}`).set({
    habitId: "h1",
    dateKey: DATE_KEY,
    createdAt: ts,
  }));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/mindset_entries`).doc(DATE_KEY).set({
    dateKey: DATE_KEY,
    mood: "STEADY",
    confidenceScore: 7,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/study_sessions`).doc("s1").set({
    dateKey: DATE_KEY,
    topic: "Terraform",
    durationMinutes: 30,
    lessonCompleted: false,
    source: "MANUAL",
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/fitness_logs`).doc("f1").set({
    dateKey: DATE_KEY,
    activityType: "WALK",
    title: "Morning Walk",
    durationMinutes: 25,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/sleep_logs`).doc(DATE_KEY).set({
    dateKey: DATE_KEY,
    bedtimeHour: 23,
    bedtimeMinute: 0,
    wakeHour: 7,
    wakeMinute: 0,
    durationMinutes: 480,
    createdAt: ts,
    updatedAt: ts,
  }));

  // Bob cannot query completions by habitId or delete any of Alice's documents
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/habit_completions`).where("habitId", "==", "h1").get()
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/habits`).doc("h1").delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/habit_completions`).doc(`h1_${DATE_KEY}`).delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/mindset_entries`).doc(DATE_KEY).delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/study_sessions`).doc("s1").delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/fitness_logs`).doc("f1").delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/sleep_logs`).doc(DATE_KEY).delete());

  // Alice can query completions by habitId for orphan cleanup and delete all her own docs
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/habit_completions`).where("habitId", "==", "h1").get()
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/habit_completions`).doc(`h1_${DATE_KEY}`).delete());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/habits`).doc("h1").delete());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/mindset_entries`).doc(DATE_KEY).delete());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/study_sessions`).doc("s1").delete());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/fitness_logs`).doc("f1").delete());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/sleep_logs`).doc(DATE_KEY).delete());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("Deep Focus sessions enforce owner isolation, immutability, bounds, and package count consistency", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    firebase: { sign_in_provider: "google.com" },
  }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const startTs = nowMinus(45 * 60 * 1000);
  const endTs = nowMinus(5000);

  const validSession = {
    sessionId: "df_session_1",
    userId: ALICE_UID,
    dateKey: DATE_KEY,
    startTimestamp: startTs,
    endTimestamp: endTs,
    durationMinutes: 45,
    targetDurationMinutes: 45,
    selectedAppCount: 2,
    selectedPackages: ["com.instagram.android", "com.google.android.youtube"],
    status: "COMPLETED",
    callsOnlyEnabled: true,
    createdAt: endTs,
    updatedAt: endTs,
  };

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).doc("df_session_1").set(validSession)
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).doc("df_session_1").get()
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).get()
  );

  // Immutable once saved
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).doc("df_session_1").update({
      durationMinutes: 60,
    })
  );

  // Cross-user and unauthenticated denied
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).doc("df_session_1").get()
  );
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).doc("df_session_1").delete()
  );
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).get()
  );

  // Reject mismatched count, end < start, invalid status, extra field, wrong userId
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).doc("df_bad_count").set({
      ...validSession,
      sessionId: "df_bad_count",
      selectedAppCount: 5,
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).doc("df_bad_time").set({
      ...validSession,
      sessionId: "df_bad_time",
      startTimestamp: endTs,
      endTimestamp: startTs,
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).doc("df_bad_status").set({
      ...validSession,
      sessionId: "df_bad_status",
      status: "ACTIVE",
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).doc("df_bad_extra").set({
      ...validSession,
      sessionId: "df_bad_extra",
      appLabels: ["Instagram"],
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).doc("df_bad_uid").set({
      ...validSession,
      sessionId: "df_bad_uid",
      userId: BOB_UID,
    })
  );

  // Owner can delete own session record
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/deep_focus_sessions`).doc("df_session_1").delete()
  );
});


