const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_wallify_1";
const BOB_UID = "bob_wallify_2";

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

function buildProfilePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    displayName: "Alice Rivera",
    email: "alice@example.com",
    tier: "FREE",
    themeMode: "DARK",
    dailyDownloadsCount: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function buildFavoritePayload(uid, wallpaperId = "wh_abc123", overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    wallpaperId,
    title: "Alpine Twilight Mirror",
    category: "Nature",
    thumbnailUrl: "https://th.wallhaven.cc/lg/abc/abc123.jpg",
    fullUrl: "https://w.wallhaven.cc/full/ab/wallhaven-abc123.jpg",
    resolution: "2560 x 1440",
    creator: "Wallhaven Studio",
    premium: false,
    amoled: false,
    viewsCount: 12450,
    likesCount: 842,
    createdAt: now,
    ...overrides,
  };
}

function buildDownloadPayload(uid, wallpaperId = "wh_abc123", overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    wallpaperId,
    title: "Obsidian Eclipse Arc",
    category: "AMOLED",
    thumbnailUrl: "https://th.wallhaven.cc/lg/abc/abc123.jpg",
    fullUrl: "https://w.wallhaven.cc/full/ab/wallhaven-abc123.jpg",
    resolution: "1440 x 3200",
    creator: "Wallify Originals",
    premium: true,
    amoled: true,
    createdAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write any Wallify collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(buildProfilePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("favorites").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("downloads").get()
  );
});

test("UserProfile: owner create, partial update (tier/theme/downloads), and strict guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(profileRef.set(buildProfilePayload(ALICE_UID)));

  // Upgrade to PRO and switch theme mode
  await assertSucceeds(
    profileRef.update({
      tier: "PRO",
      themeMode: "AMOLED",
      dailyDownloadsCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List on /users collection is denied
  await assertFails(aliceDb.collection("users").get());

  // Invalid tier value rejected
  await assertFails(
    profileRef.update({
      tier: "ENTERPRISE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field injection rejected
  await assertFails(
    profileRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Mutating immutable createdAt rejected
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    profileRef.update({
      themeMode: "LIGHT",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("UserProfile: cross-user isolation enforced", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .set(buildProfilePayload(BOB_UID, { displayName: "Bob", email: "bob@example.com" }));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      tier: "PRO",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).delete());
});

test("Favorites subcollection: owner CRUD, list on empty, rejects ghost fields & @DocumentId id", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const favsCol = aliceDb.collection("users").doc(ALICE_UID).collection("favorites");

  // Empty collection list succeeds
  await assertSucceeds(favsCol.get());

  // Valid create
  await assertSucceeds(favsCol.doc("wh_abc123").set(buildFavoritePayload(ALICE_UID)));

  // Reject extra @DocumentId `id` field
  await assertFails(
    favsCol.doc("wh_badid").set(buildFavoritePayload(ALICE_UID, "wh_badid", { id: "wh_badid" }))
  );

  // Valid delete
  await assertSucceeds(favsCol.doc("wh_abc123").delete());

  // Cross-user access denied
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("favorites").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("favorites")
      .doc("wh_hack")
      .set(buildFavoritePayload(BOB_UID, "wh_hack"))
  );
});

test("Downloads subcollection: owner CRUD, empty list, cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const downloadsCol = aliceDb.collection("users").doc(ALICE_UID).collection("downloads");

  await assertSucceeds(downloadsCol.get());
  await assertSucceeds(downloadsCol.doc("dl_1").set(buildDownloadPayload(ALICE_UID)));
  await assertSucceeds(downloadsCol.doc("dl_1").delete());

  // Cross-user denied
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("downloads").get()
  );
});
