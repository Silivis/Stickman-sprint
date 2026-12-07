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
const CHARLIE_UID = "charlie_789";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("leaderboard")
      .where("wins", ">=", 0)
      .orderBy("wins", "desc")
      .get()
  );
  await assertFails(
    unauthDb.collection("races").where("visibility", "==", "public").get()
  );
  await assertFails(
    unauthDb.collection("races").doc("ROOM01").set({
      roomCode: "ROOM01",
      hostId: ALICE_UID,
    })
  );
});

test("User profile: owner can create and update, cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "AliceRunner",
      runnerColor: "LIME",
      racesPlayed: 0,
      wins: 0,
      bestTimeMs: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      runnerColor: "CYAN",
      racesPlayed: 1,
      wins: 1,
      bestTimeMs: 24500,
      updatedAt: pastTime(1000),
    })
  );

  // Immutable createdAt change fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastTime(500),
      updatedAt: pastTime(500),
    })
  );

  // Ghost field / shadow update fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );

  // Cross-user read & write fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastTime(500),
    })
  );
});

test("Leaderboard: owner can write own stats, any signed-in user can list with wins >= 0", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "AliceRunner",
      runnerColor: "LIME",
      wins: 3,
      racesPlayed: 5,
      bestTimeMs: 21400,
      updatedAt: pastTime(1000),
    })
  );

  // Query matching Kotlin repository: .whereGreaterThanOrEqualTo("wins", 0L).orderBy("wins", DESCENDING)
  await assertSucceeds(
    bobDb
      .collection("leaderboard")
      .where("wins", ">=", 0)
      .orderBy("wins", "desc")
      .limit(25)
      .get()
  );

  // Unfiltered leaderboard query fails (rules are not filters)
  await assertFails(bobDb.collection("leaderboard").get());

  // Bob cannot overwrite Alice's leaderboard entry
  await assertFails(
    bobDb.collection("leaderboard").doc(ALICE_UID).update({
      wins: 99,
      updatedAt: pastTime(500),
    })
  );

  // Invalid future timestamp fails
  await assertFails(
    bobDb.collection("leaderboard").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "BobRunner",
      runnerColor: "CYAN",
      wins: 0,
      racesPlayed: 0,
      bestTimeMs: 0,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Multiplayer race room & racers lifecycle: create, join, ready, start, telemetry, finish lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = pastTime(10000);

  // Alice creates a public race room
  await assertSucceeds(
    aliceDb.collection("races").doc("FAST42").set({
      roomCode: "FAST42",
      hostId: ALICE_UID,
      hostName: "AliceRunner",
      trackId: "stadium",
      trackSeed: 42199,
      visibility: "public",
      status: "waiting",
      maxPlayers: 2,
      memberUids: [ALICE_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Alice creates her own racer doc
  await assertSucceeds(
    aliceDb
      .collection("races")
      .doc("FAST42")
      .collection("racers")
      .doc(ALICE_UID)
      .set({
        userId: ALICE_UID,
        raceId: "FAST42",
        displayName: "AliceRunner",
        runnerColor: "LIME",
        ready: true,
        progress: 0.0,
        posX: 0.0,
        posY: 0.0,
        velX: 0.0,
        pose: "IDLE",
        finished: false,
        finishTimeMs: 0,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Bob cannot create his racer doc before joining memberUids
  await assertFails(
    bobDb
      .collection("races")
      .doc("FAST42")
      .collection("racers")
      .doc(BOB_UID)
      .set({
        userId: BOB_UID,
        raceId: "FAST42",
        displayName: "BobRunner",
        runnerColor: "CYAN",
        ready: false,
        progress: 0.0,
        posX: 0.0,
        posY: 0.0,
        velX: 0.0,
        pose: "IDLE",
        finished: false,
        finishTimeMs: 0,
        createdAt: pastTime(2000),
        updatedAt: pastTime(2000),
      })
  );

  // Bob lists public lobbies (matches Kotlin query)
  await assertSucceeds(
    bobDb.collection("races").where("visibility", "==", "public").get()
  );

  // Unfiltered list on races fails
  await assertFails(bobDb.collection("races").get());

  // Bob joins the room
  await assertSucceeds(
    bobDb.collection("races").doc("FAST42").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: pastTime(3000),
    })
  );

  // Charlie cannot join when maxPlayers (2) is reached
  await assertFails(
    charlieDb.collection("races").doc("FAST42").update({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      updatedAt: pastTime(2500),
    })
  );

  // Bob now creates his racer doc
  await assertSucceeds(
    bobDb
      .collection("races")
      .doc("FAST42")
      .collection("racers")
      .doc(BOB_UID)
      .set({
        userId: BOB_UID,
        raceId: "FAST42",
        displayName: "BobRunner",
        runnerColor: "CYAN",
        ready: true,
        progress: 0.0,
        posX: 0.0,
        posY: 0.0,
        velX: 0.0,
        pose: "IDLE",
        finished: false,
        finishTimeMs: 0,
        createdAt: pastTime(2000),
        updatedAt: pastTime(2000),
      })
  );

  // Bob cannot hijack Alice's racer doc
  await assertFails(
    bobDb
      .collection("races")
      .doc("FAST42")
      .collection("racers")
      .doc(ALICE_UID)
      .update({
        progress: 0.99,
        updatedAt: pastTime(1500),
      })
  );

  // Non-host Bob cannot start the countdown
  await assertFails(
    bobDb.collection("races").doc("FAST42").update({
      status: "countdown",
      countdownStartedAt: pastTime(1500),
      updatedAt: pastTime(1500),
    })
  );

  // Host Alice starts countdown
  await assertSucceeds(
    aliceDb.collection("races").doc("FAST42").update({
      status: "countdown",
      countdownStartedAt: pastTime(1500),
      updatedAt: pastTime(1500),
    })
  );

  // Race transitions to racing and live telemetry updates succeed
  await assertSucceeds(
    aliceDb.collection("races").doc("FAST42").update({
      status: "racing",
      updatedAt: pastTime(1200),
    })
  );

  await assertSucceeds(
    bobDb
      .collection("races")
      .doc("FAST42")
      .collection("racers")
      .doc(BOB_UID)
      .update({
        progress: 0.55,
        posX: 990.0,
        posY: 110.0,
        velX: 480.0,
        pose: "JUMP",
        updatedAt: pastTime(1000),
      })
  );

  // Alice finishes first and locks the room status to finished
  await assertSucceeds(
    aliceDb.collection("races").doc("FAST42").update({
      status: "finished",
      winnerId: ALICE_UID,
      winnerName: "AliceRunner",
      updatedAt: pastTime(800),
    })
  );

  // Terminal state lock: cannot alter winner or status once finished
  await assertFails(
    bobDb.collection("races").doc("FAST42").update({
      status: "finished",
      winnerId: BOB_UID,
      winnerName: "BobRunner",
      updatedAt: pastTime(500),
    })
  );

  // Bob can still record his own 2nd-place finish telemetry
  await assertSucceeds(
    bobDb
      .collection("races")
      .doc("FAST42")
      .collection("racers")
      .doc(BOB_UID)
      .update({
        progress: 1.0,
        posX: 1800.0,
        posY: 0.0,
        velX: 0.0,
        pose: "FINISH",
        finished: true,
        finishTimeMs: 25300,
        updatedAt: pastTime(400),
      })
  );
});

test("Private code rooms: hidden from public list, accessible via direct doc get", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTime(5000);

  await assertSucceeds(
    aliceDb.collection("races").doc("PRIV99").set({
      roomCode: "PRIV99",
      hostId: ALICE_UID,
      hostName: "AliceRunner",
      trackId: "rooftop",
      trackSeed: 91234,
      visibility: "code",
      status: "waiting",
      maxPlayers: 4,
      memberUids: [ALICE_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot list private code rooms
  await assertFails(
    bobDb.collection("races").where("visibility", "==", "code").get()
  );

  // Bob can fetch PRIV99 directly if he has the room code
  await assertSucceeds(bobDb.collection("races").doc("PRIV99").get());
});
