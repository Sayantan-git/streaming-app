const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_admin_uid";
const BOB_UID = "bob_viewer_uid";
const ADMIN_EMAIL = "sayantanb2000@gmail.com";
const PROFILE_A = "prof_main";
const PROFILE_B = "prof_guest";
const VIDEO_ID = "1aBcD_eFgHiJkLmN-01234";
const FOLDER_ID = "1qkPPTKxjcVUZZqOnPF2pAso1jB5gthyi";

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

test("Unauthenticated users cannot read or write profiles, watchProgress, watchlist, or server catalog", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("profiles").get());
  await assertFails(unauthDb.collection("serverConfig").doc("main").get());
  await assertFails(unauthDb.collection("serverCatalog").where("visibility", "==", "server_stock").get());
  await assertFails(unauthDb.collection("serverFolders").where("visibility", "==", "server_stock").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("profiles").doc(PROFILE_A).set({
      name: "Alice",
      avatarIndex: 0,
      kidsMode: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, update, list profiles and track per-profile watchProgress", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const profileRef = aliceDb.collection("users").doc(ALICE_UID).collection("profiles").doc(PROFILE_A);

  await assertSucceeds(
    profileRef.set({
      name: "Sayantan",
      avatarIndex: 2,
      kidsMode: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject watchProgress creation under non-existent profile (Parent Gate)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID)
      .collection("profiles").doc("missing_profile")
      .collection("watchProgress").doc(VIDEO_ID)
      .set({
        driveFileId: VIDEO_ID,
        title: "Orphan",
        mimeType: "video/mp4",
        positionMs: 1000,
        durationMs: 5000,
        completed: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Valid watchProgress under existing profile
  const progressRef = profileRef.collection("watchProgress").doc(VIDEO_ID);
  await assertSucceeds(
    progressRef.set({
      driveFileId: VIDEO_ID,
      title: "Blade Runner 2049",
      mimeType: "video/mp4",
      thumbnailLink: "https://lh3.googleusercontent.com/thumb123",
      positionMs: 42000,
      durationMs: 9800000,
      completed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    progressRef.update({
      positionMs: 120000,
      completed: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List subcollection
  await assertSucceeds(profileRef.collection("watchProgress").get());

  // Reject ghost field / @DocumentId 'id' injection
  await assertFails(
    profileRef.collection("watchProgress").doc("another_vid_1").set({
      id: "another_vid_1",
      driveFileId: "another_vid_1",
      title: "Ghost",
      mimeType: "video/mp4",
      positionMs: 0,
      durationMs: 1000,
      completed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    progressRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Each profile keeps independent watchlists and cross-user access is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const profARef = aliceDb.collection("users").doc(ALICE_UID).collection("profiles").doc(PROFILE_A);
  const profBRef = aliceDb.collection("users").doc(ALICE_UID).collection("profiles").doc(PROFILE_B);

  await assertSucceeds(profARef.set({ name: "Profile A", avatarIndex: 0, kidsMode: false, createdAt: created, updatedAt: created }));
  await assertSucceeds(profBRef.set({ name: "Profile B", avatarIndex: 1, kidsMode: true, createdAt: created, updatedAt: created }));

  await assertSucceeds(
    profARef.collection("watchlist").doc(VIDEO_ID).set({
      driveFileId: VIDEO_ID,
      title: "Dune Part Two",
      mimeType: "video/x-matroska",
      sizeBytes: 4294967296,
      durationMs: 9960000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Profile B watchlist stays empty/isolated
  const profBList = await assertSucceeds(profBRef.collection("watchlist").get());
  if (profBList.size !== 0) {
    throw new Error("Expected Profile B watchlist to be empty");
  }

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("profiles").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("profiles").doc(PROFILE_A).collection("watchlist").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("profiles").doc(PROFILE_A).collection("watchProgress").get());
});

test("Server admin publishes shared catalog and folders; other signed-in users can read stock but cannot mutate", async () => {
  const adminDb = testEnv.authenticatedContext(ALICE_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "friend@example.com",
    email_verified: true,
  }).firestore();
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  const created = new Date(Date.now() - 5000);

  // Non-existent serverConfig read by Bob succeeds cleanly
  await assertSucceeds(bobDb.collection("serverConfig").doc("main").get());

  // Spoofed unverified admin email is rejected
  await assertFails(
    spoofDb.collection("serverConfig").doc("main").set({
      adminUid: "spoof_uid",
      serverName: "Spoof Server",
      rootFolderId: "root",
      rootFolderName: "All My Drive",
      scanAllDrive: true,
      videoCount: 1,
      streamableCount: 1,
      visibility: "server_stock",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Admin publishes serverConfig, serverFolders, and serverCatalog
  await assertSucceeds(
    adminDb.collection("serverConfig").doc("main").set({
      adminUid: ALICE_UID,
      serverName: "CineDrive Server",
      rootFolderId: "root",
      rootFolderName: "All My Drive",
      scanAllDrive: true,
      videoCount: 1,
      streamableCount: 1,
      visibility: "server_stock",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    adminDb.collection("serverFolders").doc(FOLDER_ID).set({
      folderId: FOLDER_ID,
      name: "Cinema Library",
      parentId: "root",
      modifiedTime: "2026-12-01T10:00:00Z",
      visibility: "server_stock",
      ownerUid: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    adminDb.collection("serverCatalog").doc(VIDEO_ID).set({
      driveFileId: VIDEO_ID,
      rawName: "Blade_Runner_2049.mkv",
      title: "Blade Runner 2049",
      mimeType: "video/x-matroska",
      thumbnailLink: "https://lh3.googleusercontent.com/thumb123",
      sizeBytes: 4200000000,
      durationMs: 9800000,
      width: 1920,
      height: 1080,
      modifiedTime: "2026-12-01T10:00:00Z",
      parentFolderId: FOLDER_ID,
      folderName: "Cinema Library",
      publicStreamable: true,
      visibility: "server_stock",
      ownerUid: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    adminDb.collection("serverCatalog").doc(VIDEO_ID).update({
      title: "Blade Runner 2049 (Director Cut)",
      publicStreamable: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Different email user (Bob) reads server config & filtered server stock
  await assertSucceeds(bobDb.collection("serverConfig").doc("main").get());
  await assertSucceeds(bobDb.collection("serverCatalog").where("visibility", "==", "server_stock").get());
  await assertSucceeds(bobDb.collection("serverFolders").where("visibility", "==", "server_stock").get());

  // Unfiltered scraping query by Bob must fail
  await assertFails(bobDb.collection("serverCatalog").get());
  await assertFails(bobDb.collection("serverFolders").get());

  // Bob cannot modify or delete server stock
  await assertFails(
    bobDb.collection("serverCatalog").doc(VIDEO_ID).update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("serverCatalog").doc(VIDEO_ID).delete());
  await assertFails(bobDb.collection("serverConfig").doc("main").delete());
});
