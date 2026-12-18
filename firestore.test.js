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

test("Unauthenticated user: cannot read or write profiles, stats, history, rooms, leaderboards, or invites", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("gameStats").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("matchHistory").get());
  await assertFails(unauthDb.collection("matchRooms").where("status", "==", "waiting").get());
  await assertFails(unauthDb.collection("leaderboards").get());
  await assertFails(unauthDb.collection("friendInvites").where("toUid", "==", ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Hacker",
      avatarColor: "amber",
      totalMatchesPlayed: 0,
      totalWins: 0,
      arcadeXp: 0,
      soundEnabled: true,
      hapticsEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create and partially update PlayerProfile; invalid keys or immutable edits fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Royale",
      avatarColor: "amber",
      avatarIcon: "crown",
      boardTheme: "mahogany",
      totalMatchesPlayed: 0,
      totalWins: 0,
      arcadeXp: 0,
      soundEnabled: true,
      hapticsEnabled: true,
      achievements: [],
      dailyStreak: 0,
      lastDailyDate: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Pro",
      avatarColor: "emerald",
      avatarIcon: "diamond",
      boardTheme: "obsidian",
      soundEnabled: false,
      hapticsEnabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      totalMatchesPlayed: 1,
      totalWins: 1,
      arcadeXp: 150,
      achievements: ["first_victory"],
      dailyStreak: 1,
      lastDailyDate: "2026-12-17",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  await assertFails(aliceDb.collection("users").get());
});

test("Owner can manage GameStat and MatchRecord; cross-user access and bad payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("gameStats").doc("ludo").set({
      userId: ALICE_UID,
      gameKey: "ludo",
      highScore: 1200,
      bestLevel: 1,
      matchesPlayed: 1,
      wins: 1,
      currentStreak: 1,
      bestStreak: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("gameStats").doc("ludo").update({
      highScore: 1850,
      bestLevel: 2,
      matchesPlayed: 2,
      wins: 2,
      currentStreak: 2,
      bestStreak: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").doc("match_001").set({
      userId: ALICE_UID,
      gameKey: "carrom",
      modeLabel: "Freestyle vs AI",
      score: 160,
      outcome: "win",
      durationSeconds: 142,
      createdAt: created,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("matchHistory").doc("match_001").update({ score: 9999 })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("gameStats").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("matchHistory").get());
});

test("MatchRooms: public/private rooms, monotonic moveSeq anti-cheat, outsiders blocked, finished locked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Public waiting room
  await assertSucceeds(
    aliceDb.collection("matchRooms").doc("AB49K2").set({
      roomCode: "AB49K2",
      gameKey: "ludo",
      hostUid: ALICE_UID,
      hostName: "Alice",
      guestUid: "",
      guestName: "",
      memberUids: [ALICE_UID],
      isPrivate: false,
      invitedUids: [],
      status: "waiting",
      turnSeat: 1,
      winnerSeat: 0,
      boardPayload: "init",
      statusMessage: "Waiting for opponent...",
      moveSeq: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Private room inviting Bob only
  await assertSucceeds(
    aliceDb.collection("matchRooms").doc("PVT991").set({
      roomCode: "PVT991",
      gameKey: "carrom",
      hostUid: ALICE_UID,
      hostName: "Alice",
      guestUid: "",
      guestName: "",
      memberUids: [ALICE_UID],
      isPrivate: true,
      invitedUids: [BOB_UID],
      status: "waiting",
      turnSeat: 1,
      winnerSeat: 0,
      boardPayload: "init",
      statusMessage: "Private table",
      moveSeq: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Public waiting query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("matchRooms")
      .where("status", "==", "waiting")
      .where("isPrivate", "==", false)
      .get()
  );
  await assertSucceeds(
    bobDb.collection("matchRooms")
      .where("invitedUids", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(charlieDb.collection("matchRooms").get());

  // Bob joins public room
  await assertSucceeds(
    bobDb.collection("matchRooms").doc("AB49K2").update({
      guestUid: BOB_UID,
      guestName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      status: "active",
      statusMessage: "Match started!",
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  // Anti-cheat: skipping moveSeq (0 -> 2 instead of 0 -> 1) fails
  await assertFails(
    aliceDb.collection("matchRooms").doc("AB49K2").update({
      turnSeat: 2,
      winnerSeat: 0,
      status: "active",
      boardPayload: "cheat",
      statusMessage: "Skip seq",
      moveSeq: 2,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Charlie cannot read or write active room
  await assertFails(charlieDb.collection("matchRooms").doc("AB49K2").get());
  await assertFails(
    charlieDb.collection("matchRooms").doc("AB49K2").update({
      turnSeat: 2,
      moveSeq: 1,
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Valid sequential move & win (moveSeq: 0 -> 1)
  await assertSucceeds(
    aliceDb.collection("matchRooms").doc("AB49K2").update({
      turnSeat: 2,
      winnerSeat: 1,
      status: "finished",
      boardPayload: "final_state",
      statusMessage: "Alice wins!",
      moveSeq: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Finished room is locked
  await assertFails(
    bobDb.collection("matchRooms").doc("AB49K2").update({
      winnerSeat: 2,
      moveSeq: 2,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Global Leaderboards and Friend Invites enforce strict owner and recipient rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Leaderboard: Alice can write her own entry, Bob can list/read, Bob cannot forge Alice's entry
  await assertSucceeds(
    aliceDb.collection("leaderboards").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      avatarColor: "amber",
      avatarIcon: "crown",
      arcadeXp: 420,
      totalWins: 3,
      totalMatchesPlayed: 5,
      bestScore: 1850,
      updatedAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("leaderboards").orderBy("arcadeXp", "desc").limit(10).get());
  await assertFails(
    bobDb.collection("leaderboards").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Hacked",
      avatarColor: "amber",
      avatarIcon: "crown",
      arcadeXp: 999999,
      totalWins: 1,
      totalMatchesPlayed: 1,
      bestScore: 100,
      updatedAt: now,
    })
  );

  // Friend Invite: Alice invites Bob; Bob reads & accepts; Charlie cannot read or accept
  await assertSucceeds(
    aliceDb.collection("friendInvites").doc("inv_01").set({
      fromUid: ALICE_UID,
      fromName: "Alice",
      toUid: BOB_UID,
      roomCode: "PVT991",
      gameKey: "carrom",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("friendInvites").where("toUid", "==", BOB_UID).get()
  );
  await assertFails(charlieDb.collection("friendInvites").doc("inv_01").get());
  await assertFails(
    charlieDb.collection("friendInvites").doc("inv_01").update({
      status: "accepted",
      updatedAt: new Date(),
    })
  );
  await assertSucceeds(
    bobDb.collection("friendInvites").doc("inv_01").update({
      status: "accepted",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
