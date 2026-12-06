const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";
const CHARLIE_UID = "charlie_uid_303";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const pastTime = () => new Date(Date.now() - 5000);
const futureTime = () => new Date(Date.now() + 120000);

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

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("private_chats").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("groups").where("visibility", "==", "PUBLIC").get());
});

test("User PII profile & settings: owner CRUD succeeds, cross-user read/write & shadow fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد زياد",
      handle: "ahmed_z",
      email: "ahmed@example.com",
      phoneNumber: "+201001234567",
      bio: "مرحباً بكم في تواصل",
      onlineStatus: "ONLINE",
      avatarColorIndex: 2,
      discoverable: true,
      darkModeEnabled: false,
      notificationsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Partial update on mutable fields succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "متاح للمحادثة",
      darkModeEnabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user direct PII get/write denied, and unfiltered users list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      bio: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Batch phoneNumber whereIn query succeeds for signed-in contact matching
  const phoneSnap = await assertSucceeds(
    bobDb.collection("users").where("phoneNumber", "in", ["+201001234567", "+201119998877"]).get()
  );
  assert.strictEqual(phoneSnap.size, 1);

  // Shadow field & future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Future",
      updatedAt: futureTime(),
    })
  );
});

test("Public profiles: discoverable query succeeds, unfiltered query fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime();

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد",
      handle: "ahmed_1",
      bio: "أهلاً",
      onlineStatus: "ONLINE",
      avatarColorIndex: 1,
      discoverable: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered query matches allow list rule
  await assertSucceeds(
    bobDb.collection("public_profiles").where("discoverable", "==", true).get()
  );

  // Unfiltered query denied
  await assertFails(bobDb.collection("public_profiles").get());

  // Cannot inject PII into public_profiles
  await assertFails(
    bobDb.collection("public_profiles").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "بوب",
      handle: "bob_1",
      bio: "",
      phoneNumber: "+12345",
      onlineStatus: "ONLINE",
      avatarColorIndex: 0,
      discoverable: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Private chats & messages: participants can create/read/send, outsiders are denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const chatId = `${ALICE_UID}_${BOB_UID}`;
  const ts = pastTime();

  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).set({
      userOneId: ALICE_UID,
      userOneName: "أحمد",
      userOneColor: 0,
      userTwoId: BOB_UID,
      userTwoName: "سارة",
      userTwoColor: 3,
      participantUids: [ALICE_UID, BOB_UID],
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered list query succeeds for participants
  await assertSucceeds(
    bobDb.collection("private_chats").where("participantUids", "array-contains", BOB_UID).get()
  );
  // Unfiltered list query fails
  await assertFails(aliceDb.collection("private_chats").get());

  // Send message as Bob
  await assertSucceeds(
    bobDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_1").set({
      senderId: BOB_UID,
      senderName: "سارة",
      text: "السلام عليكم!",
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Send reply message with replyToMessageId & replyToText as Alice
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_2").set({
      senderId: ALICE_UID,
      senderName: "أحمد",
      text: "وعليكم السلام!",
      participantUids: [ALICE_UID, BOB_UID],
      replyToMessageId: "msg_1",
      replyToText: "السلام عليكم!",
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Update chat preview
  await assertSucceeds(
    bobDb.collection("private_chats").doc(chatId).update({
      lastMessageText: "السلام عليكم!",
      lastMessageSenderId: BOB_UID,
      lastMessageAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Charlie cannot read chat, unfiltered messages, or spoof Alice's filter; own filter returns 0 docs
  await assertFails(charlieDb.collection("private_chats").doc(chatId).get());
  await assertFails(
    charlieDb.collection("private_chats").doc(chatId).collection("messages").get()
  );
  await assertFails(
    charlieDb.collection("private_chats").doc(chatId).collection("messages").where("participantUids", "array-contains", ALICE_UID).get()
  );
  const charlieSnap = await assertSucceeds(
    charlieDb.collection("private_chats").doc(chatId).collection("messages").where("participantUids", "array-contains", CHARLIE_UID).get()
  );
  assert.strictEqual(charlieSnap.size, 0);
  await assertFails(
    charlieDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_bad").set({
      senderId: CHARLIE_UID,
      senderName: "متطفل",
      text: "Hello",
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 1000),
    })
  );
});

test("Groups & group messages: public join, private isolation, and messaging work securely", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastTime();

  // Public group created by Alice
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_pub").set({
      name: "مقهى المطورين",
      description: "نقاشات تقنية يومية",
      ownerId: ALICE_UID,
      ownerName: "أحمد",
      visibility: "PUBLIC",
      avatarColorIndex: 4,
      memberUids: [ALICE_UID],
      lastMessageText: "",
      lastMessageSenderName: "",
      lastMessageAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot post message before joining
  await assertFails(
    bobDb.collection("groups").doc("grp_pub").collection("messages").doc("m_fail").set({
      senderId: BOB_UID,
      senderName: "سارة",
      senderColorIndex: 2,
      text: "قبل الانضمام",
      groupVisibility: "PUBLIC",
      memberUids: [ALICE_UID],
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Bob joins public group
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_pub").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob posts message and reply after joining
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_pub").collection("messages").doc("m_1").set({
      senderId: BOB_UID,
      senderName: "سارة",
      senderColorIndex: 2,
      text: "أهلاً بالجميع!",
      groupVisibility: "PUBLIC",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_pub").collection("messages").doc("m_2").set({
      senderId: ALICE_UID,
      senderName: "أحمد",
      senderColorIndex: 0,
      text: "مرحباً بك!",
      groupVisibility: "PUBLIC",
      memberUids: [ALICE_UID, BOB_UID],
      replyToMessageId: "m_1",
      replyToText: "أهلاً بالجميع!",
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Private group created by Alice
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_priv").set({
      name: "العائلة",
      description: "مجموعة خاصة",
      ownerId: ALICE_UID,
      ownerName: "أحمد",
      visibility: "PRIVATE",
      avatarColorIndex: 1,
      memberUids: [ALICE_UID, BOB_UID],
      lastMessageText: "",
      lastMessageSenderName: "",
      lastMessageAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Charlie cannot read or join private group
  await assertFails(charlieDb.collection("groups").doc("grp_priv").get());
  await assertFails(
    charlieDb.collection("groups").doc("grp_priv").update({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Filtered queries match allow list rules
  await assertSucceeds(
    bobDb.collection("groups").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    charlieDb.collection("groups").where("visibility", "==", "PUBLIC").get()
  );
  await assertFails(charlieDb.collection("groups").get());
});
