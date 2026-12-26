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

test("Unauthenticated user: cannot read/write users, ratings, or app_config", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({ lastUpdated: Date.now() })
  );
  await assertFails(
    unauthDb.collection("app_config").doc("endpoints").get()
  );
  await assertFails(
    unauthDb
      .collection("podcasts")
      .doc("lydra_123")
      .collection("ratings")
      .doc(ALICE_UID)
      .get()
  );
});

test("Authenticated owner: user backup create, full upload, and partial theme update succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Initial theme-only merge (create)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      {
        themePreference: "DARK",
        lastUpdated: Date.now(),
      },
      { merge: true }
    )
  );

  // Full PodcastBackupFirestoreDto upload
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      subscribedPodcastIds: ["https://anchor.fm/s/test/podcast/rss"],
      subscribedChannels: [],
      playlistIds: [],
      episodeProgress: { ep1: 12000 },
      likedEpisodeIds: ["ep1"],
      savedEpisodeIds: [],
      historyEpisodeIds: ["ep1"],
      lastUpdated: Date.now(),
      themePreference: "DARK",
      lastTabRoute: "for_you",
      activeEpisodeId: "ep1",
      lastPlaybackPositionMs: 12000,
      queue: [],
      selectedTopic: "Todos",
      playbackSpeed: 1.0,
      skipIntroMs: 0,
      skipOutroMs: 0,
      autoPlayNext: true,
      completedEpisodeIds: [],
      downloadedEpisodeIds: [],
      bookmarks: [],
      listeningStats: { totalMinutesListened: 10 },
      likedShowIds: [],
      blacklistedShowIds: [],
      followedCreatorIds: [],
      sharedEpisodeIds: [],
      userBehaviorProfile: { sessionCount: 1 },
      creationDate: Date.now(),
      smartFolders: [],
      smartFolderCrossRefs: [],
      collectionFolders: [],
      streakDays: 1,
      lastStreakDateMs: Date.now(),
      lastDeviceId: "device-pixel-8",
      lastDeviceName: "Google Pixel 8",
      activePlaybackUpdatedAt: Date.now(),
      activeEpisodeSnapshot: {
        id: "ep1",
        title: "Episódio X",
        creatorName: "Autor",
        creatorAvatar: "https://example.com/art.jpg",
        audioUrl: "https://example.com/ep1.mp3",
        feedUrl: "https://anchor.fm/s/test/podcast/rss",
        topic: "Tecnologia",
        fullDurationMs: 1800000,
        description: "Resumo",
        chaptersUrl: "",
      },
    })
  );

  // Valid handoff partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activeEpisodeId: "ep1",
      lastPlaybackPositionMs: 872000,
      lastDeviceId: "device-pixel-8",
      lastDeviceName: "Google Pixel 8",
      activePlaybackUpdatedAt: Date.now(),
      lastUpdated: Date.now(),
    })
  );

  // Invalid handoff field type fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activePlaybackUpdatedAt: "not-an-int",
      lastUpdated: Date.now(),
    })
  );

  // Shadow update with unexpected field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      lastUpdated: Date.now(),
    })
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's backup or rating", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({ lastUpdated: Date.now() })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ lastUpdated: Date.now() })
  );
  await assertFails(bobDb.collection("users").get());
});

test("Podcast ratings: owner can write valid 1-5 rating with server timestamp; invalid range or spoofing fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ratingRef = aliceDb
    .collection("podcasts")
    .doc("lydra_999")
    .collection("ratings")
    .doc(ALICE_UID);

  await assertSucceeds(
    ratingRef.set({
      userId: ALICE_UID,
      podcastId: "lydra_999",
      rating: 5,
      timestamp: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    ratingRef.update({
      rating: 4,
      timestamp: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Out of bounds rating fails
  await assertFails(
    ratingRef.update({
      rating: 6,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user spoof fails
  await assertFails(
    bobDb
      .collection("podcasts")
      .doc("lydra_999")
      .collection("ratings")
      .doc(ALICE_UID)
      .set({
        userId: ALICE_UID,
        podcastId: "lydra_999",
        rating: 1,
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("App config: signed-in targeted doc get succeeds; list and write fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("app_config").doc("endpoints").get());
  await assertFails(aliceDb.collection("app_config").get());
  await assertFails(
    aliceDb.collection("app_config").doc("endpoints").set({ hack: true })
  );
});

test("Live rooms: host create, LIVE list query, listener join/hand-raise, host promote, chat, and terminal ENDED lock", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const roomRefAlice = aliceDb.collection("live_rooms").doc("room_alpha");
  const roomRefBob = bobDb.collection("live_rooms").doc("room_alpha");

  await assertFails(unauthDb.collection("live_rooms").doc("room_alpha").get());

  // Unscoped list must fail (Query Enforcer)
  await assertFails(aliceDb.collection("live_rooms").get());

  // Spoofed hostId fails
  await assertFails(
    bobDb.collection("live_rooms").doc("room_spoof").set({
      hostId: ALICE_UID,
      hostName: "Bob",
      title: "Fake Room",
      category: "Geral",
      status: "LIVE",
      contentType: "voice",
      viewerCount: 1,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice creates a valid LIVE room
  await assertSucceeds(
    roomRefAlice.set({
      hostId: ALICE_UID,
      hostName: "Alice",
      title: "Clube de Tecnologia",
      category: "Tecnologia",
      status: "LIVE",
      contentType: "podcast",
      currentContentUrl: "https://example.com/feed.rss",
      viewerCount: 1,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Scoped LIVE query succeeds for signed-in users
  await assertSucceeds(
    bobDb.collection("live_rooms").where("status", "==", "LIVE").get()
  );

  // Host joins as HOST; Bob cannot self-assign HOST/SPEAKER on create
  await assertSucceeds(
    roomRefAlice.collection("participants").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      role: "HOST",
      handRaised: false,
      muted: false,
      joinedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    roomRefBob.collection("participants").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      role: "HOST",
      handRaised: false,
      muted: false,
      joinedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob joins as LISTENER and raises hand
  await assertSucceeds(
    roomRefBob.collection("participants").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      role: "LISTENER",
      handRaised: false,
      muted: true,
      joinedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    roomRefBob.collection("participants").doc(BOB_UID).update({ handRaised: true })
  );

  // Bob cannot self-promote to SPEAKER
  await assertFails(
    roomRefBob.collection("participants").doc(BOB_UID).update({ role: "SPEAKER" })
  );

  // Host Alice promotes Bob to SPEAKER
  await assertSucceeds(
    roomRefAlice.collection("participants").doc(BOB_UID).update({
      role: "SPEAKER",
      muted: false,
      handRaised: false,
    })
  );

  // Chat message creation works; update denied
  await assertSucceeds(
    roomRefBob.collection("messages").doc("msg_1").set({
      senderId: BOB_UID,
      senderName: "Bob",
      message: "Bom tópico!",
      systemMsg: false,
      createdAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    roomRefBob.collection("messages").doc("msg_1").update({ message: "Editado" })
  );

  // Bob cannot end Alice's room
  await assertFails(
    roomRefBob.update({ status: "ENDED", updatedAt: new Date(Date.now() - 200) })
  );

  // Alice ends room; terminal state blocks further room updates and chat posts
  await assertSucceeds(
    roomRefAlice.update({ status: "ENDED", updatedAt: new Date(Date.now() - 200) })
  );
  await assertFails(
    roomRefAlice.update({ status: "LIVE", updatedAt: new Date(Date.now() - 100) })
  );
  await assertFails(
    roomRefBob.collection("messages").doc("msg_2").set({
      senderId: BOB_UID,
      senderName: "Bob",
      message: "Depois do fim",
      systemMsg: false,
      createdAt: new Date(Date.now() - 100),
    })
  );
});

