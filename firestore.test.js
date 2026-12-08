const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_redeemed_warrior";
const OWNER_EMAIL = "godsredeemedwarrior@gmail.com";
const ALICE_UID = "warrior_alice_123";
const BOB_UID = "warrior_bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validTrackPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    authorName: "Warrior Composer",
    title: "Siege of Iron Dawn",
    subtitle: "Neural war drums and celestial brass",
    warCryTagline: "Rise from the ashes of silence",
    genre: "Orchestral War Drums",
    neuralAlgorithm: "Transformer-Harmony v4",
    musicalKey: "D Minor",
    bpm: 138,
    durationSeconds: 32,
    rootMidiNote: 38,
    brassIntensity: 0.85,
    choirPadDepth: 0.72,
    subBassWeight: 0.9,
    distortionDrive: 0.35,
    scaleIntervals: [0, 2, 3, 5, 7, 8, 10],
    chordProgression: [0, 5, 3, 4],
    drumKickPattern: [100, 0, 40, 0, 95, 0, 50, 0, 100, 0, 40, 0, 95, 60, 80, 0],
    drumSnarePattern: [0, 0, 0, 0, 100, 0, 0, 30, 0, 0, 0, 0, 100, 0, 50, 70],
    drumHatPattern: [70, 50, 80, 50, 70, 50, 85, 50, 70, 50, 80, 50, 70, 60, 90, 60],
    melodyNotes: [0, -1, 2, 4, 7, -1, 5, 4, 3, -1, 2, 0, 4, 5, 7, -1],
    arpNotes: [0, 2, 4, 7, 0, 2, 4, 7, 5, 7, 9, 12, 4, 6, 7, 11],
    neuralSummary: "Synthesized via Transformer-Harmony v4 in D Minor with war taiko polyrhythms.",
    lyrics: "[Verse 1]\nHold the line in thunder\n[Chorus]\nRise redeemed warrior",
    styleTags: "orchestral war drums, epic brass, heroic choir",
    instrumentalOnly: false,
    coverArtKey: "obsidian",
    audioFormat: "WAV 44.1kHz 16-bit",
    visibility: "PUBLIC",
    exportStatus: "READY",
    playCount: 0,
    shareCount: 0,
    exportCount: 0,
    youtubeShares: 0,
    spotifyShares: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validUserPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    displayName: "Warrior Alice",
    email: "alice@example.com",
    subscriptionTier: "SQUIRE_FREE",
    subscriptionStatus: "ACTIVE",
    monthlyExportsLimit: 5,
    exportsUsed: 0,
    preferredGenre: "Orchestral War Drums",
    preferredBpm: 136,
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("tracks").where("visibility", "==", "PUBLIC").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("tracks").doc("track_1").set(validTrackPayload(ALICE_UID)));
});

test("User profile isolation, self-escalation prevention, and Owner Always Free admin control", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const spoofedOwnerDb = testEnv.authenticatedContext("spoof_uid", { email: OWNER_EMAIL, email_verified: false }).firestore();

  // Alice can create SQUIRE_FREE profile
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));

  // Alice CANNOT create self with WARLORD_STUDIO or OWNER_FREE
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID + "_2").set(
      validUserPayload(ALICE_UID + "_2", { subscriptionTier: "WARLORD_STUDIO", monthlyExportsLimit: 500 })
    )
  );

  // Alice CANNOT self-escalate her tier on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionTier: "WARLORD_STUDIO",
      monthlyExportsLimit: 500,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice CAN update her listening preference
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredBpm: 145,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob CANNOT read or list users (PII isolation)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Spoofed unverified owner email CANNOT list users or claim OWNER_FREE
  await assertFails(spoofedOwnerDb.collection("users").get());
  await assertFails(
    spoofedOwnerDb.collection("users").doc("spoof_uid").set(
      validUserPayload("spoof_uid", { email: OWNER_EMAIL, subscriptionTier: "OWNER_FREE", monthlyExportsLimit: 999999 })
    )
  );

  // Verified Owner CAN create OWNER_FREE profile, list all users, and upgrade Alice's tier
  await assertSucceeds(
    ownerDb.collection("users").doc(OWNER_UID).set(
      validUserPayload(OWNER_UID, {
        displayName: "Redeemed Warrior Owner",
        email: OWNER_EMAIL,
        subscriptionTier: "OWNER_FREE",
        monthlyExportsLimit: 999999,
      })
    )
  );
  await assertSucceeds(ownerDb.collection("users").get());
  await assertSucceeds(
    ownerDb.collection("users").doc(ALICE_UID).update({
      subscriptionTier: "VANGUARD_PRO",
      monthlyExportsLimit: 50,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Tracks collection: Kotlin payloads, query alignment, @DocumentId guard, and engagement increments", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();

  // Create PUBLIC and PRIVATE tracks
  await assertSucceeds(aliceDb.collection("tracks").doc("track_pub").set(validTrackPayload(ALICE_UID)));
  await assertSucceeds(
    aliceDb.collection("tracks").doc("track_priv").set(validTrackPayload(ALICE_UID, { visibility: "PRIVATE" }))
  );

  // Reject payload containing redundant @DocumentId `id` key
  await assertFails(
    aliceDb.collection("tracks").doc("track_bad").set(validTrackPayload(ALICE_UID, { id: "track_bad" }))
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("tracks").doc("track_future").set(
      validTrackPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );

  // Reject oversized lyrics (> 1500 chars)
  await assertFails(
    aliceDb.collection("tracks").doc("track_long_lyrics").set(
      validTrackPayload(ALICE_UID, { lyrics: "x".repeat(1501) })
    )
  );

  // Reject oversized lyrics (> 1500 chars)
  await assertFails(
    aliceDb.collection("tracks").doc("track_long_lyrics").set(
      validTrackPayload(ALICE_UID, { lyrics: "x".repeat(1501) })
    )
  );

  // Query alignment: Bob can query visibility == PUBLIC and userId == BOB_UID, but NOT unfiltered tracks or Alice's private track
  await assertSucceeds(bobDb.collection("tracks").where("visibility", "==", "PUBLIC").get());
  await assertSucceeds(bobDb.collection("tracks").where("userId", "==", BOB_UID).get());
  await assertFails(bobDb.collection("tracks").get());
  await assertFails(bobDb.collection("tracks").doc("track_priv").get());

  // Bob can increment engagement counters on PUBLIC track, but cannot decrease them or edit title
  await assertSucceeds(
    bobDb.collection("tracks").doc("track_pub").update({
      playCount: 1,
      youtubeShares: 1,
      shareCount: 1,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    bobDb.collection("tracks").doc("track_pub").update({
      title: "Hijacked Title",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Owner can list all tracks and update exportStatus
  await assertSucceeds(ownerDb.collection("tracks").get());
  await assertSucceeds(
    ownerDb.collection("tracks").doc("track_priv").update({
      exportStatus: "EXPORTED",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Export jobs, analytics events, and user listening history rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  // Alice creates a PENDING export job (cannot claim ownerComplimentary = true)
  await assertFails(
    aliceDb.collection("export_jobs").doc("job_spoof").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      trackId: "track_pub",
      trackTitle: "Siege of Iron Dawn",
      format: "WAV_24_48",
      status: "PENDING",
      ownerComplimentary: true,
      fileSizeKb: 5400,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("export_jobs").doc("job_1").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      trackId: "track_pub",
      trackTitle: "Siege of Iron Dawn",
      format: "WAV_16_44",
      status: "PENDING",
      ownerComplimentary: false,
      fileSizeKb: 2800,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice cannot update job status herself; Owner CAN
  await assertFails(
    aliceDb.collection("export_jobs").doc("job_1").update({
      status: "COMPLETED",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertSucceeds(
    ownerDb.collection("export_jobs").doc("job_1").update({
      status: "COMPLETED",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Analytics events: Alice can create & query own events; Bob cannot query Alice's; Owner can query all
  await assertSucceeds(
    aliceDb.collection("analytics_events").doc("evt_1").set({
      userId: ALICE_UID,
      trackId: "track_pub",
      trackTitle: "Siege of Iron Dawn",
      genre: "Orchestral War Drums",
      eventType: "SHARE_YOUTUBE",
      platform: "YouTube",
      createdAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("analytics_events").where("userId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("analytics_events").get());
  await assertSucceeds(ownerDb.collection("analytics_events").get());

  // Listening history subcollection under /users/{uid}/listening_history
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("listening_history").doc("hist_1").set({
      trackId: "track_pub",
      trackTitle: "Siege of Iron Dawn",
      genre: "Orchestral War Drums",
      musicalKey: "D Minor",
      bpm: 138,
      intensity: 0.85,
      playedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("listening_history").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("listening_history").get());
});
