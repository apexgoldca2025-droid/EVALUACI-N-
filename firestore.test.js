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
const ADMIN_UID = "admin_uid_789";
const ADMIN_EMAIL = "belandrialfredo@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPinHash() {
  return "a".repeat(64);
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

test("Unauthenticated user cannot read or write submissions, settings, or questions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("submissions").get());
  await assertFails(
    unauthDb.collection("submissions").doc("sub_1").set({
      userId: ALICE_UID,
      studentInfo: "5A - Juan Perez",
      status: "in_progress",
      totalQuestions: 8,
      answeredCount: 0,
      correctCount: 0,
      gradeScore: 0.0,
      answers: [],
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("admin_config").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("questions").get()
  );
});

test("Student/owner can create in-progress submission, record live answers, and complete quiz", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const t1 = new Date(Date.now() - 5000);
  const t2 = new Date(Date.now() - 2000);
  const t3 = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("submissions").doc("sub_1").set({
      userId: ALICE_UID,
      studentInfo: "6°B - Sofía Mendoza",
      status: "in_progress",
      totalQuestions: 2,
      answeredCount: 0,
      correctCount: 0,
      gradeScore: 0.0,
      answers: [],
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Live partial update after question 1
  await assertSucceeds(
    aliceDb.collection("submissions").doc("sub_1").update({
      status: "in_progress",
      answeredCount: 1,
      correctCount: 1,
      gradeScore: 5.0,
      answers: [
        {
          questionId: "q1",
          questionText: "¿Cuál es el planeta más grande del sistema solar?",
          selectedIndex: 0,
          selectedText: "Júpiter",
          correctIndex: 0,
          correctText: "Júpiter",
          correct: true,
        },
      ],
      updatedAt: t2,
    })
  );

  // Complete quiz after question 2
  await assertSucceeds(
    aliceDb.collection("submissions").doc("sub_1").update({
      status: "completed",
      answeredCount: 2,
      correctCount: 1,
      gradeScore: 5.0,
      answers: [
        {
          questionId: "q1",
          questionText: "¿Cuál es el planeta más grande del sistema solar?",
          selectedIndex: 0,
          selectedText: "Júpiter",
          correctIndex: 0,
          correctText: "Júpiter",
          correct: true,
        },
        {
          questionId: "q2",
          questionText: "¿Capital de Colombia?",
          selectedIndex: 1,
          selectedText: "Medellín",
          correctIndex: 0,
          correctText: "Bogotá",
          correct: false,
        },
      ],
      updatedAt: t3,
    })
  );

  // Terminal state lock: non-admin cannot tamper after completion
  await assertFails(
    aliceDb.collection("submissions").doc("sub_1").update({
      correctCount: 2,
      gradeScore: 10.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Red Team: Shadow Update, @DocumentId injection, future timestamp, and cross-user isolation fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 2000);

  // Reject @DocumentId `id` field
  await assertFails(
    aliceDb.collection("submissions").doc("sub_bad_id").set({
      id: "sub_bad_id",
      userId: ALICE_UID,
      studentInfo: "4A - Luis",
      status: "in_progress",
      totalQuestions: 5,
      answeredCount: 0,
      correctCount: 0,
      gradeScore: 0.0,
      answers: [],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject Shadow Update ghost field
  await assertFails(
    aliceDb.collection("submissions").doc("sub_shadow").set({
      userId: ALICE_UID,
      studentInfo: "4A - Luis",
      status: "in_progress",
      totalQuestions: 5,
      answeredCount: 0,
      correctCount: 0,
      gradeScore: 0.0,
      answers: [],
      isVerified: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("submissions").doc("sub_future").set({
      userId: ALICE_UID,
      studentInfo: "4A - Luis",
      status: "in_progress",
      totalQuestions: 5,
      answeredCount: 0,
      correctCount: 0,
      gradeScore: 0.0,
      answers: [],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: past,
    })
  );

  // Create valid submission for Alice
  await assertSucceeds(
    aliceDb.collection("submissions").doc("sub_alice").set({
      userId: ALICE_UID,
      studentInfo: "4A - Luis",
      status: "in_progress",
      totalQuestions: 5,
      answeredCount: 0,
      correctCount: 0,
      gradeScore: 0.0,
      answers: [],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob cannot get, list unfiltered, update, or delete Alice's submission
  await assertFails(bobDb.collection("submissions").doc("sub_alice").get());
  await assertFails(bobDb.collection("submissions").get());
  await assertFails(
    bobDb.collection("submissions").doc("sub_alice").update({
      answeredCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("submissions").doc("sub_alice").delete());

  // Alice's filtered query succeeds
  await assertSucceeds(
    aliceDb.collection("submissions").where("userId", "==", ALICE_UID).get()
  );
});

test("Email Spoofing & Admin Global Access: verified admin succeeds, unverified spoof fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("submissions").doc("sub_alice").set({
      userId: ALICE_UID,
      studentInfo: "5B - Carlos Ruiz",
      status: "in_progress",
      totalQuestions: 5,
      answeredCount: 0,
      correctCount: 0,
      gradeScore: 0.0,
      answers: [],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Spoofed admin with email_verified: false must fail
  const spoofAdminDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  await assertFails(spoofAdminDb.collection("submissions").get());
  await assertFails(spoofAdminDb.collection("submissions").doc("sub_alice").get());

  // Verified admin can list all submissions globally
  const verifiedAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  await assertSucceeds(verifiedAdminDb.collection("submissions").get());
  await assertSucceeds(verifiedAdminDb.collection("submissions").doc("sub_alice").get());
});

test("User-scoped admin PIN settings and custom questions enforce strict ownership & schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t1 = new Date(Date.now() - 3000);
  const t2 = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("admin_config").set({
      pinHash: validPinHash(),
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Reject invalid hash format
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("bad_config").set({
      pinHash: "1234",
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Bob cannot read Alice's settings
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("admin_config").get()
  );

  // Alice can create, list, update, and delete custom questions
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("questions").doc("q_1").set({
      prompt: "¿En qué año llegó el ser humano a la Luna?",
      options: ["1969", "1959", "1979", "1965"],
      correctIndex: 0,
      category: "Historia",
      orderIndex: 0,
      createdAt: t1,
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("questions").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("questions").doc("q_1").update({
      prompt: "¿En qué año ocurrió el alunizaje del Apolo 11?",
      options: ["1969", "1959", "1979", "1965"],
      correctIndex: 0,
      category: "Historia",
      orderIndex: 0,
      updatedAt: t2,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("questions").get()
  );
});

test("Shared /questions collection syncs published questions to all links while locking writes to verified admin", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const spoofAdminDb = testEnv
    .authenticatedContext("spoof_admin", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  const verifiedAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  const t1 = new Date(Date.now() - 3000);
  const t2 = new Date(Date.now() - 1000);

  // Non-admin and spoofed admin cannot create shared questions
  await assertFails(
    aliceDb.collection("questions").doc("q_1").set({
      prompt: "¿Qué es la hipoxia?",
      options: ["Falta de oxígeno", "Exceso de presión", "Mareo leve", "Frío extremo"],
      correctIndex: 0,
      category: "Fisiología",
      orderIndex: 0,
      published: true,
      createdAt: t1,
      updatedAt: t1,
    })
  );
  await assertFails(
    spoofAdminDb.collection("questions").doc("q_1").set({
      prompt: "¿Qué es la hipoxia?",
      options: ["Falta de oxígeno", "Exceso de presión", "Mareo leve", "Frío extremo"],
      correctIndex: 0,
      category: "Fisiología",
      orderIndex: 0,
      published: true,
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Verified admin creates a published question and an unpublished draft
  await assertSucceeds(
    verifiedAdminDb.collection("questions").doc("q_1").set({
      prompt: "¿Qué es la hipoxia?",
      options: ["Falta de oxígeno", "Exceso de presión", "Mareo leve", "Frío extremo"],
      correctIndex: 0,
      category: "Fisiología",
      orderIndex: 0,
      published: true,
      createdAt: t1,
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    verifiedAdminDb.collection("questions").doc("q_draft").set({
      prompt: "Borrador interno de evaluación",
      options: ["Opción A", "Opción B", "Opción C", "Opción D"],
      correctIndex: 1,
      category: "Fisiología",
      orderIndex: 1,
      published: false,
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Shadow update with ghost field fails even for verified admin
  await assertFails(
    verifiedAdminDb.collection("questions").doc("q_shadow").set({
      prompt: "Pregunta con campo extra",
      options: ["A", "B", "C", "D"],
      correctIndex: 0,
      category: "General",
      orderIndex: 2,
      published: true,
      extraSecret: "ghost",
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Published query succeeds across web links (unauth) and student devices (Alice)
  await assertSucceeds(
    unauthDb.collection("questions").where("published", "==", true).get()
  );
  await assertSucceeds(
    aliceDb.collection("questions").where("published", "==", true).get()
  );

  // Unfiltered list or unpublished draft access fails for non-admins
  await assertFails(unauthDb.collection("questions").get());
  await assertFails(aliceDb.collection("questions").doc("q_draft").get());

  // Non-admin cannot update or delete shared questions
  await assertFails(
    aliceDb.collection("questions").doc("q_1").update({
      prompt: "Modificado por alumno",
      updatedAt: t2,
    })
  );
  await assertFails(aliceDb.collection("questions").doc("q_1").delete());

  // Verified admin can edit and delete shared questions
  await assertSucceeds(
    verifiedAdminDb.collection("questions").doc("q_1").update({
      prompt: "¿Cuál es la causa principal de la hipoxia hipóxica?",
      options: ["Disminución de presión parcial de oxígeno", "Exceso de CO2", "Deshidratación", "Fatiga muscular"],
      correctIndex: 0,
      category: "Fisiología",
      orderIndex: 0,
      published: true,
      updatedAt: t2,
    })
  );
  await assertSucceeds(verifiedAdminDb.collection("questions").doc("q_draft").delete());
});

test("Shared /link_submissions accepts student web link responses while locking reads strictly to verified admin", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const verifiedAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  const linkId = "web_a1b2c3d4e5f6789012345678";
  const t1 = new Date(Date.now() - 3000);
  const t2 = new Date(Date.now() - 1000);

  // Short or non-web_ ID fails
  await assertFails(
    unauthDb.collection("link_submissions").doc("short_id").set({
      studentInfo: "5A - Sofía",
      status: "in_progress",
      totalQuestions: 4,
      answeredCount: 0,
      correctCount: 0,
      gradeScore: 0.0,
      answers: [],
      source: "web_link",
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Valid link submission creation and progress update succeeds without auth
  await assertSucceeds(
    unauthDb.collection("link_submissions").doc(linkId).set({
      studentInfo: "5A - Sofía",
      status: "in_progress",
      totalQuestions: 4,
      answeredCount: 0,
      correctCount: 0,
      gradeScore: 0.0,
      answers: [],
      source: "web_link",
      createdAt: t1,
      updatedAt: t1,
    })
  );

  await assertSucceeds(
    unauthDb.collection("link_submissions").doc(linkId).update({
      status: "completed",
      answeredCount: 1,
      correctCount: 1,
      gradeScore: 2.5,
      answers: [
        {
          questionId: "q_1",
          questionText: "Pregunta 1",
          selectedIndex: 0,
          selectedText: "Correcta",
          correctIndex: 0,
          correctText: "Correcta",
          correct: true,
        },
      ],
      updatedAt: t2,
    })
  );

  // Terminal state lock prevents tampering after completion
  await assertFails(
    unauthDb.collection("link_submissions").doc(linkId).update({
      correctCount: 4,
      gradeScore: 10.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Unauthenticated and non-admin users CANNOT read, list, or delete link_submissions (zero PII leak)
  await assertFails(unauthDb.collection("link_submissions").get());
  await assertFails(unauthDb.collection("link_submissions").doc(linkId).get());
  await assertFails(aliceDb.collection("link_submissions").get());
  await assertFails(aliceDb.collection("link_submissions").doc(linkId).delete());

  // Verified admin can list, inspect, and delete link_submissions
  await assertSucceeds(verifiedAdminDb.collection("link_submissions").get());
  await assertSucceeds(verifiedAdminDb.collection("link_submissions").doc(linkId).get());
  await assertSucceeds(verifiedAdminDb.collection("link_submissions").doc(linkId).delete());
});

test("Shared /quiz_settings timer rules and zero-answer timeout completion work securely", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const verifiedAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  const t1 = new Date(Date.now() - 3000);
  const t2 = new Date(Date.now() - 1000);

  // Non-admin cannot create or update timer settings
  await assertFails(
    aliceDb.collection("quiz_settings").doc("default").set({
      timerSeconds: 300,
      updatedAt: t1,
    })
  );

  // Admin rejects invalid timerSeconds (> 14400 or negative)
  await assertFails(
    verifiedAdminDb.collection("quiz_settings").doc("default").set({
      timerSeconds: 20000,
      updatedAt: t1,
    })
  );

  // Verified admin creates and updates timer duration
  await assertSucceeds(
    verifiedAdminDb.collection("quiz_settings").doc("default").set({
      timerSeconds: 180,
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    verifiedAdminDb.collection("quiz_settings").doc("default").update({
      timerSeconds: 300,
      updatedAt: t2,
    })
  );

  // Students and unauthenticated links can read /quiz_settings/default, cannot list collection
  await assertSucceeds(unauthDb.collection("quiz_settings").doc("default").get());
  await assertSucceeds(aliceDb.collection("quiz_settings").doc("default").get());
  await assertFails(unauthDb.collection("quiz_settings").get());

  // Student link timeout with 0 answered questions closes cleanly as completed
  const timeoutLinkId = "web_timeout_1234567890abcdef1234";
  await assertSucceeds(
    unauthDb.collection("link_submissions").doc(timeoutLinkId).set({
      studentInfo: "6A - Mateo Gómez",
      status: "in_progress",
      totalQuestions: 4,
      answeredCount: 0,
      correctCount: 0,
      gradeScore: 0.0,
      answers: [],
      source: "web_link",
      createdAt: t1,
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    unauthDb.collection("link_submissions").doc(timeoutLinkId).update({
      status: "completed",
      answeredCount: 0,
      correctCount: 0,
      gradeScore: 0.0,
      answers: [],
      updatedAt: t2,
    })
  );
});


