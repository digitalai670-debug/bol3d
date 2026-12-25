const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_host_1";
const BOB_UID = "bob_guest_2";
const EVE_UID = "eve_intruder_3";
const ROOM_CODE = "BOL842";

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

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated users cannot read or write profiles or rooms", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("rooms").doc(ROOM_CODE).get());
  await assertFails(unauth.collection("rooms").get());
  await assertFails(
    unauth.collection("rooms").doc(ROOM_CODE).set({
      roomCode: ROOM_CODE,
      hostId: ALICE_UID,
      memberUids: [ALICE_UID],
      hostName: "Alice",
      hostSpokenLang: "ur",
      hostTargetLang: "en",
      hostAvatar: "FEMALE",
      mode: "LIVE_ROOM",
      status: "WAITING",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User profile isolation and strict schema enforcement", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Zainab",
      spokenLanguage: "ur",
      targetLanguage: "en",
      avatarStyle: "FEMALE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Zainab K",
      spokenLanguage: "pa",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: pastDate(1000) }));

  // Shadow/ghost field blocked
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Future timestamp blocked
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Immutable createdAt blocked
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

test("Call room create, join, update, terminal lock, and list alignment", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const eve = testEnv.authenticatedContext(EVE_UID).firestore();
  const ts = pastDate(10000);

  // Host creates WAITING live room
  await assertSucceeds(
    alice.collection("rooms").doc(ROOM_CODE).set({
      roomCode: ROOM_CODE,
      hostId: ALICE_UID,
      memberUids: [ALICE_UID],
      hostName: "Ayesha",
      hostSpokenLang: "ur",
      hostTargetLang: "en",
      hostAvatar: "FEMALE",
      mode: "LIVE_ROOM",
      status: "WAITING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject mismatched document ID / roomCode
  await assertFails(
    alice.collection("rooms").doc("BAD999").set({
      roomCode: ROOM_CODE,
      hostId: ALICE_UID,
      memberUids: [ALICE_UID],
      hostName: "Ayesha",
      hostSpokenLang: "ur",
      hostTargetLang: "en",
      hostAvatar: "FEMALE",
      mode: "LIVE_ROOM",
      status: "WAITING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject extra @DocumentId `id` field
  await assertFails(
    alice.collection("rooms").doc("XYZ123").set({
      id: "XYZ123",
      roomCode: "XYZ123",
      hostId: ALICE_UID,
      memberUids: [ALICE_UID],
      hostName: "Ayesha",
      hostSpokenLang: "ur",
      hostTargetLang: "en",
      hostAvatar: "FEMALE",
      mode: "LIVE_ROOM",
      status: "WAITING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Guest can fetch WAITING room by code
  await assertSucceeds(bob.collection("rooms").doc(ROOM_CODE).get());

  // Unfiltered list query rejected; member filtered query succeeds
  await assertFails(alice.collection("rooms").get());
  await assertSucceeds(alice.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get());

  // Guest joins room
  await assertSucceeds(
    bob.collection("rooms").doc(ROOM_CODE).update({
      guestId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      guestName: "Zain",
      guestSpokenLang: "en",
      guestTargetLang: "ur",
      guestAvatar: "MALE",
      status: "ACTIVE",
      updatedAt: pastDate(2000),
    })
  );

  // Third party cannot read or hijack ACTIVE room
  await assertFails(eve.collection("rooms").doc(ROOM_CODE).get());
  await assertFails(
    eve.collection("rooms").doc(ROOM_CODE).update({
      guestId: EVE_UID,
      memberUids: [ALICE_UID, EVE_UID],
      guestName: "Eve",
      guestSpokenLang: "ar",
      guestTargetLang: "en",
      guestAvatar: "FEMALE",
      status: "ACTIVE",
      updatedAt: pastDate(1000),
    })
  );

  // Utterance create by participant succeeds, immutable on update, blocked for Eve
  const uttRef = alice.collection("rooms").doc(ROOM_CODE).collection("utterances").doc("utt_1");
  await assertSucceeds(
    uttRef.set({
      senderId: ALICE_UID,
      senderName: "Ayesha",
      senderAvatar: "FEMALE",
      memberUids: [ALICE_UID, BOB_UID],
      sourceLang: "ur",
      targetLang: "en",
      originalText: "Assalam o Alaikum, kaise hain aap?",
      translatedText: "Peace be upon you, how are you?",
      createdAt: pastDate(1500),
    })
  );

  await assertFails(
    eve.collection("rooms").doc(ROOM_CODE).collection("utterances").doc("utt_2").set({
      senderId: EVE_UID,
      senderName: "Eve",
      senderAvatar: "FEMALE",
      memberUids: [ALICE_UID, BOB_UID],
      sourceLang: "en",
      targetLang: "ur",
      originalText: "Spam",
      translatedText: "Spam",
      createdAt: pastDate(1000),
    })
  );

  // Filtered utterances query succeeds for member; unfiltered fails
  await assertSucceeds(
    bob.collection("rooms").doc(ROOM_CODE).collection("utterances").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bob.collection("rooms").doc(ROOM_CODE).collection("utterances").get());

  // Utterances cannot be updated
  await assertFails(uttRef.update({ translatedText: "Tampered" }));

  // Host ends room -> terminal lock prevents further updates or utterances
  await assertSucceeds(
    alice.collection("rooms").doc(ROOM_CODE).update({
      status: "ENDED",
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    bob.collection("rooms").doc(ROOM_CODE).update({
      guestTargetLang: "ar",
      updatedAt: pastDate(100),
    })
  );

  await assertFails(
    bob.collection("rooms").doc(ROOM_CODE).collection("utterances").doc("utt_3").set({
      senderId: BOB_UID,
      senderName: "Zain",
      senderAvatar: "MALE",
      memberUids: [ALICE_UID, BOB_UID],
      sourceLang: "en",
      targetLang: "ur",
      originalText: "Too late",
      translatedText: "بہت دیر ہو گئی",
      createdAt: pastDate(100),
    })
  );
});
