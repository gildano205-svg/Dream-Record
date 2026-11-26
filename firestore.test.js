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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("directory").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("statuses").where("active", "==", true).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      bio: "Salut!",
      avatarColor: "#C95D78",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Users private profile enforces strict owner isolation and rejects ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      bio: "Disponible sur Antssoy",
      avatarColor: "#C95D78",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob cannot read Alice's private PII doc or list /users
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Shadow update with ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      bio: "Bio",
      avatarColor: "#C95D78",
      isAdmin: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "En pause café",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Directory requires discoverable == true query and isolates writes to owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      bio: "Salut !",
      avatarColor: "#C95D78",
      discoverable: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Filtered query matching Kotlin repository succeeds
  await assertSucceeds(
    bobDb.collection("directory").where("discoverable", "==", true).get()
  );

  // Unfiltered directory query fails
  await assertFails(bobDb.collection("directory").get());

  // Bob cannot overwrite Alice's directory entry
  await assertFails(
    bobDb.collection("directory").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Chats and messages enforce membership, parent existence, soft-delete lock, and query alignment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 3000);

  // Create 1-on-1 chat between Alice and Bob
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_alice_bob").set({
      memberUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      group: false,
      title: "",
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageAt: past,
      unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 0 },
      createdAt: past,
      updatedAt: past,
    })
  );

  // Member query succeeds; unfiltered query fails; Charlie (non-member) cannot read
  await assertSucceeds(
    bobDb.collection("chats").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("chats").get());
  await assertFails(charlieDb.collection("chats").doc("chat_alice_bob").get());

  // Alice sends a message (no @DocumentId 'id' field)
  await assertSucceeds(
    aliceDb
      .collection("chats")
      .doc("chat_alice_bob")
      .collection("messages")
      .doc("msg_1")
      .set({
        chatId: "chat_alice_bob",
        senderId: ALICE_UID,
        senderName: "Alice",
        memberUids: [ALICE_UID, BOB_UID],
        text: "Coucou Bob !",
        reactions: {},
        deleted: false,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Charlie cannot query chat_alice_bob messages unfiltered or for Alice's UID
  await assertFails(
    charlieDb
      .collection("chats")
      .doc("chat_alice_bob")
      .collection("messages")
      .get()
  );
  await assertFails(
    charlieDb
      .collection("chats")
      .doc("chat_alice_bob")
      .collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    charlieDb
      .collection("chats")
      .doc("chat_alice_bob")
      .collection("messages")
      .doc("msg_bad")
      .set({
        chatId: "chat_alice_bob",
        senderId: CHARLIE_UID,
        senderName: "Charlie",
        memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
        text: "Intrusion",
        reactions: {},
        deleted: false,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Bob can query messages with array-contains and react to Alice's message
  await assertSucceeds(
    bobDb
      .collection("chats")
      .doc("chat_alice_bob")
      .collection("messages")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  await assertSucceeds(
    bobDb
      .collection("chats")
      .doc("chat_alice_bob")
      .collection("messages")
      .doc("msg_1")
      .update({
        reactions: { [BOB_UID]: "❤️" },
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Bob cannot edit Alice's message text
  await assertFails(
    bobDb
      .collection("chats")
      .doc("chat_alice_bob")
      .collection("messages")
      .doc("msg_1")
      .update({
        text: "Modifié par Bob",
        deleted: false,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Alice can soft-delete her message, after which terminal lock blocks re-editing
  await assertSucceeds(
    aliceDb
      .collection("chats")
      .doc("chat_alice_bob")
      .collection("messages")
      .doc("msg_1")
      .update({
        text: "",
        deleted: true,
        updatedAt: new Date(Date.now() - 400),
      })
  );
  await assertFails(
    aliceDb
      .collection("chats")
      .doc("chat_alice_bob")
      .collection("messages")
      .doc("msg_1")
      .update({
        text: "Restauré",
        deleted: false,
        updatedAt: new Date(Date.now() - 200),
      })
  );

  // Future timestamp tampering fails
  await assertFails(
    aliceDb
      .collection("chats")
      .doc("chat_alice_bob")
      .collection("messages")
      .doc("msg_future")
      .set({
        chatId: "chat_alice_bob",
        senderId: ALICE_UID,
        senderName: "Alice",
        memberUids: [ALICE_UID, BOB_UID],
        text: "Futur",
        reactions: {},
        deleted: false,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );
});

test("Statuses enforce active filter, author ownership, and viewer receipts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").set({
      userId: ALICE_UID,
      authorName: "Alice",
      text: "Belle journée en rose et beige 🌸",
      colorHex: "#C95D78",
      active: true,
      viewerUids: [],
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    bobDb.collection("statuses").where("active", "==", true).get()
  );
  await assertFails(bobDb.collection("statuses").get());

  // Bob can record view receipt
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_1").update({
      viewerUids: [BOB_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot edit Alice's status text
  await assertFails(
    bobDb.collection("statuses").doc("st_1").update({
      text: "Hacked",
      updatedAt: new Date(Date.now() - 300),
    })
  );
});
