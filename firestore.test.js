const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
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

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("roadmapSteps").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Anon",
      currentStatus: "Student",
      targetRole: "Android Engineer",
      experienceYears: 0,
      bio: "",
      githubUsername: "",
      skills: [],
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );
});

test("CareerProfile: owner create, partial update, shadow field block, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Dev",
      currentStatus: "College Student",
      targetRole: "Android / Mobile Engineer",
      experienceYears: 1,
      bio: "Building Compose apps",
      githubUsername: "octocat",
      skills: ["Kotlin|INTERMEDIATE", "Jetpack Compose|INTERMEDIATE"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      targetRole: "AI / Machine Learning Engineer",
      updatedAt: pastTime(1000),
    })
  );

  // Reject ghost/shadow field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Future edit",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastTime(500),
      updatedAt: pastTime(500),
    })
  );

  // Cross-user read & write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      bio: "Hijacked",
      updatedAt: pastTime(500),
    })
  );
});

test("RoadmapSteps: owner CRUD, status partial update, list query, and invalid status rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(10000);

  const stepsRef = aliceDb.collection("users").doc(ALICE_UID).collection("roadmapSteps");

  await assertSucceeds(
    stepsRef.doc("step_1").set({
      userId: ALICE_UID,
      title: "Master Kotlin Coroutines & Flow",
      description: "Build structured concurrency pipelines with StateFlow",
      category: "Android",
      phase: "Core Build",
      status: "NOT_STARTED",
      priority: 1,
      resourceUrl: "https://github.com/Kotlin/kotlinx.coroutines",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List own subcollection succeeds
  await assertSucceeds(stepsRef.get());

  // Status update succeeds
  await assertSucceeds(
    stepsRef.doc("step_1").update({
      status: "COMPLETED",
      updatedAt: pastTime(1000),
    })
  );

  // Invalid status fails
  await assertFails(
    stepsRef.doc("step_1").update({
      status: "INVALID_STATE",
      updatedAt: pastTime(500),
    })
  );

  // Including @DocumentId "id" key in create fails
  await assertFails(
    stepsRef.doc("step_2").set({
      id: "step_2",
      userId: ALICE_UID,
      title: "Extra id key",
      description: "Should fail",
      category: "Android",
      phase: "Core Build",
      status: "NOT_STARTED",
      priority: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user list denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("roadmapSteps").get()
  );
});

test("ResumeAudits: owner create/list/delete succeeds, updates and invalid scores blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastTime(5000);
  const auditsRef = aliceDb.collection("users").doc(ALICE_UID).collection("resumeAudits");

  await assertSucceeds(
    auditsRef.doc("audit_1").set({
      userId: ALICE_UID,
      fileName: "resume_2026.pdf",
      targetRole: "Android / Mobile Engineer",
      wordCount: 410,
      atsScore: 82,
      summary: "Strong Kotlin fundamentals; add measurable impact metrics.",
      extractedEmail: "alice@example.com",
      extractedLinks: ["https://github.com/alice"],
      matchedKeywords: ["Kotlin", "Jetpack Compose"],
      missingKeywords: ["Gradle", "CI/CD"],
      strengths: ["Clear project bullets"],
      improvements: ["Quantify crash reduction"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(auditsRef.get());
  await assertFails(auditsRef.doc("audit_1").update({ atsScore: 100 }));
  await assertFails(
    auditsRef.doc("audit_2").set({
      userId: ALICE_UID,
      fileName: "bad.pdf",
      targetRole: "Android",
      wordCount: 100,
      atsScore: 150,
      summary: "Out of bounds score",
      extractedEmail: "Not detected",
      extractedLinks: [],
      matchedKeywords: [],
      missingKeywords: [],
      strengths: [],
      improvements: [],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(auditsRef.doc("audit_1").delete());
});

test("SavedRepos: owner create, studyStatus/notes update, cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(5000);
  const reposRef = aliceDb.collection("users").doc(ALICE_UID).collection("savedRepos");

  await assertSucceeds(
    reposRef.doc("repo_12345").set({
      userId: ALICE_UID,
      githubRepoId: 12345,
      fullName: "android/nowinandroid",
      description: "A fully functional Android app built entirely with Kotlin and Jetpack Compose",
      language: "Kotlin",
      stars: 18000,
      forks: 3400,
      htmlUrl: "https://github.com/android/nowinandroid",
      studyStatus: "SAVED",
      notes: "Study modularization and offline-first sync",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    reposRef.doc("repo_12345").update({
      studyStatus: "STUDYING",
      notes: "Completed core:data module review",
      updatedAt: pastTime(1000),
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("savedRepos").get()
  );
});

test("InterviewSessions: owner create/list succeeds, score bounds enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastTime(5000);
  const sessionsRef = aliceDb.collection("users").doc(ALICE_UID).collection("interviewSessions");

  await assertSucceeds(
    sessionsRef.doc("sess_1").set({
      userId: ALICE_UID,
      topic: "Android / Kotlin",
      targetRole: "Android / Mobile Engineer",
      question: "Explain structured concurrency and CoroutineScope cancellation.",
      userAnswer: "A parent coroutine cancels all children when it fails or is cancelled...",
      score: 88,
      feedbackSummary: "Accurate explanation of SupervisorJob vs Job semantics.",
      strengths: ["Correct cancellation propagation"],
      gaps: ["Mention NonCancellable for cleanup"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(sessionsRef.get());
  await assertFails(sessionsRef.doc("sess_1").update({ score: 99 }));
});
