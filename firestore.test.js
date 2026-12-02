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
const CHARLIE_UID = "charlie_uid_789";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("usersPublic").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("usersPrivate").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("conversations").get());
  await assertFails(unauthDb.collection("statuses").get());
  await assertFails(unauthDb.collection("calls").get());
});

test("UsersPublic & UsersPrivate enforce PII isolation and strict schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("usersPublic").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice_samir",
      displayName: "Alice",
      bio: "On SaMiR via Gmail",
      avatarColor: 1,
      publicKey: "pub_key_base64",
      online: true,
      lastSeenAtMillis: Date.now() - 2000,
      lastSeenPrivacy: "everyone",
      onlinePrivacy: "everyone",
      photoPrivacy: "everyone",
      aboutPrivacy: "everyone",
      readReceiptsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice can update online presence and lastSeenAtMillis
  await assertSucceeds(
    aliceDb.collection("usersPublic").doc(ALICE_UID).update({
      online: false,
      lastSeenAtMillis: Date.now() - 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("usersPrivate").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@gmail.com",
      blockedUids: [],
      archivedChatIds: [],
      pinnedChatIds: [],
      mutedChatIds: [],
      unreadChatIds: [],
      favoriteChatIds: [],
      hiddenChatIds: [],
      lockedChatIds: [],
      recentSearches: [],
      activeSessionInfo: "Pixel Android",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can get Alice's public profile, cannot read Alice's private PII vault, cannot scrape usersPublic list
  await assertSucceeds(bobDb.collection("usersPublic").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("usersPrivate").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("usersPublic").get());

  // Future timestamp and ghost field must fail
  await assertFails(
    aliceDb.collection("usersPublic").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("usersPublic").doc(ALICE_UID).update({
      displayName: "Future Alice",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Conversations & Messages enforce membership and query alignment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const convId = "direct_alice_bob";

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      type: "direct",
      visibility: "private",
      title: "Alice & Bob",
      ownerUid: ALICE_UID,
      adminUids: [ALICE_UID, BOB_UID],
      memberUids: [ALICE_UID, BOB_UID],
      disappearingSeconds: 0,
      announcementOnly: false,
      slowModeSeconds: 0,
      allowMemberMedia: true,
      allowMemberPolls: true,
      lastMessagePreview: "Hey!",
      lastMessageSenderUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").set({
      convId,
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Hello Bob!",
      encrypted: false,
      reactions: {},
      starredByUids: [],
      readByUids: [ALICE_UID],
      deliveredToUids: [ALICE_UID],
      edited: false,
      deleted: false,
      viewCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Scoped member queries succeed
  await assertSucceeds(
    bobDb.collection("conversations").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );

  // Unfiltered list queries fail
  await assertFails(bobDb.collection("conversations").get());

  // Non-member Charlie is denied
  await assertFails(charlieDb.collection("conversations").doc(convId).get());
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").get()
  );

  // Bob can react/mark delivered & read with timestamp maps, but cannot edit Alice's message text
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      deliveredToUids: [ALICE_UID, BOB_UID],
      [`deliveredAtMillis.${BOB_UID}`]: Date.now() - 1200,
      readByUids: [ALICE_UID, BOB_UID],
      [`readAtMillis.${BOB_UID}`]: Date.now() - 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Alice can forward with original timestamp metadata
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_fwd").set({
      convId,
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "text",
      text: "Forwarded text",
      forwardedFrom: "Charlie",
      forwardedOriginalTimestampMillis: Date.now() - 3600000,
      encrypted: false,
      reactions: {},
      starredByUids: [],
      readByUids: [ALICE_UID],
      deliveredToUids: [ALICE_UID],
      readAtMillis: { [ALICE_UID]: Date.now() - 500 },
      deliveredAtMillis: { [ALICE_UID]: Date.now() - 500 },
      edited: false,
      deleted: false,
      viewCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_url").set({
      convId,
      senderUid: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "voice",
      text: "Voice note (5s)",
      mediaName: "voice_note.m4a",
      mediaMimeType: "audio/mp4",
      mediaSizeBytes: 18432,
      mediaDurationSec: 5,
      mediaUrl: "https://firebasestorage.googleapis.com/v0/b/demo-no-project.firebasestorage.app/o/voice_notes%2Fmsg_voice_url.m4a?alt=media&token=abc",
      encrypted: false,
      reactions: {},
      starredByUids: [],
      readByUids: [ALICE_UID],
      deliveredToUids: [ALICE_UID],
      edited: false,
      deleted: false,
      viewCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_1").update({
      text: "Tampered by Bob",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Group creation with photoBase64 and multiple members succeeds
  await assertSucceeds(
    aliceDb.collection("conversations").doc("group_design_team").set({
      type: "group",
      visibility: "private",
      title: "Design Team",
      description: "Core group",
      photoBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==",
      ownerUid: ALICE_UID,
      adminUids: [ALICE_UID],
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      disappearingSeconds: 0,
      announcementOnly: false,
      slowModeSeconds: 0,
      allowMemberMedia: true,
      allowMemberPolls: true,
      lastMessagePreview: "Group created",
      lastMessageSenderUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Statuses & WebRTC Calls enforce visibility and participant isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorAvatarColor: 2,
      type: "text",
      textContent: "Obsidian Glass vibe!",
      caption: "First story",
      bgColorHex: "#10B981",
      privacyMode: "only",
      visibleToUids: [ALICE_UID, BOB_UID],
      viewerUids: [],
      reactions: {},
      expiresAtMillis: Date.now() + 86400000,
      archived: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("statuses").where("visibleToUids", "array-contains", BOB_UID).get()
  );
  await assertFails(charlieDb.collection("statuses").doc("st_1").get());

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerUid: ALICE_UID,
      callerName: "Alice",
      participantUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      offerSdp: "v=0...",
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "active",
      answerSdp: "v=0...",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(charlieDb.collection("calls").doc("call_1").get());
});
