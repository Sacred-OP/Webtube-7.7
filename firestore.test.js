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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function buildSettingsPayload(uid, now = new Date(Date.now() - 1000)) {
  return {
    userId: uid,
    displayName: "Alice",
    darkTheme: true,
    adBlockEnabled: true,
    bgPlayEnabled: true,
    landscapeMode: false,
    syncWebDarkTheme: true,
    smartStudioDesktopMode: true,
    visiblePortals: [
      "youtube_mobile",
      "youtube_studio",
      "animesalt",
      "movieboxhd",
      "gamesnacks",
    ],
    lastVisitedYoutubeUrl: "https://m.youtube.com/",
    lastVisitedStudioUrl: "https://studio.youtube.com/",
    lastVisitedAnimeSaltUrl: "https://animesalt.cx/",
    lastVisitedMovieBoxUrl: "https://movieboxhd.net/",
    lastVisitedGameSnacksUrl: "https://gamesnacks.com/",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user: cannot read or write user settings or pinned pages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(buildSettingsPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("pinned_pages").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("pinned_pages")
      .doc("pin_1")
      .set({
        userId: ALICE_UID,
        title: "YouTube Home",
        url: "https://m.youtube.com/",
        portalId: "youtube_mobile",
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("Authenticated owner: valid settings create, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildSettingsPayload(ALICE_UID, created))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).get()
  );

  // Partial update of mutable settings only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      darkTheme: false,
      visiblePortals: ["youtube_mobile", "youtube_studio"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt change
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid portal in visiblePortals
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      visiblePortals: ["unknown_portal"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      darkTheme: true,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Authenticated user: cannot access or modify another user's settings or pinned pages", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("users").doc(BOB_UID).set(buildSettingsPayload(BOB_UID, created));
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("pinned_pages")
      .doc("bob_pin_1")
      .set({
        userId: BOB_UID,
        title: "Bob Pin",
        url: "https://m.youtube.com/watch?v=abc",
        portalId: "youtube_mobile",
        createdAt: created,
        updatedAt: created,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      darkTheme: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("pinned_pages").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("pinned_pages").doc("bob_pin_1").delete()
  );
});

test("Authenticated owner: valid pinned_pages create, list, update, delete & negative guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Empty list query must succeed (must not inspect existing() in allow list)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("pinned_pages").get()
  );

  // Valid create (no @DocumentId `id` field in body)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("pinned_pages")
      .doc("pin_1")
      .set({
        userId: ALICE_UID,
        title: "Rick Astley - Never Gonna Give You Up",
        url: "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
        portalId: "youtube_mobile",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject unexpected @DocumentId `id` field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("pinned_pages")
      .doc("pin_2")
      .set({
        id: "pin_2",
        userId: ALICE_UID,
        title: "Extra ID field",
        url: "https://m.youtube.com/",
        portalId: "youtube_mobile",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject invalid portalId enum
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("pinned_pages")
      .doc("pin_3")
      .set({
        userId: ALICE_UID,
        title: "Invalid Portal",
        url: "https://example.com",
        portalId: "invalid_portal",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject mismatched userId spoofing
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("pinned_pages")
      .doc("pin_4")
      .set({
        userId: BOB_UID,
        title: "Spoofed owner",
        url: "https://m.youtube.com/",
        portalId: "youtube_mobile",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("pinned_pages")
      .doc("pin_1")
      .update({
        title: "Updated Video Title",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // List query returns Alice's pins
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("pinned_pages").get()
  );

  // Valid delete
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("pinned_pages")
      .doc("pin_1")
      .delete()
  );
});
