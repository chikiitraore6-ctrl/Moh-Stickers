const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "aliceUid123";
const BOB_UID = "bobUid456";
const CHARLIE_UID = "charlieUid789";
const FOUNDER_UID = "mohFounderUid001";
const FOUNDER_EMAIL = "tmahamane805@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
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
  await assertFails(unauthDb.collection("public_profiles").where("suspended", "==", false).get());
  await assertFails(unauthDb.collection("community_posts").where("published", "==", true).where("removedByAdmin", "==", false).get());
  await assertFails(unauthDb.collection("channels").where("suspended", "==", false).get());
  await assertFails(unauthDb.collection("dm_chats").where("participantUids", "array-contains", ALICE_UID).get());
});

test("Private Google account PII is strictly isolated from other users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@gmail.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@gmail.com", email_verified: true }).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").set({
      userId: ALICE_UID,
      email: "alice@gmail.com",
      googleDisplayName: "Alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot read or write Alice's private Google account info
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("account").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("account").set({
      userId: ALICE_UID,
      email: "spoof@gmail.com",
      googleDisplayName: "Bob",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Public profiles cannot self-assign verified badge; founder admin can verify; email spoofing blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@gmail.com", email_verified: true }).firestore();
  const spoofFounderDb = testEnv.authenticatedContext("spoofUid", { email: FOUNDER_EMAIL, email_verified: false }).firestore();
  const founderDb = testEnv.authenticatedContext(FOUNDER_UID, { email: FOUNDER_EMAIL, email_verified: true }).firestore();
  const ts = pastDate(5000);

  // Alice cannot create an already-verified profile
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "AliceArt",
      usernameLower: "aliceart",
      verified: true,
      verificationRequested: false,
      followersCount: 0,
      followingCount: 0,
      postsCount: 0,
      packsCount: 0,
      suspended: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid unverified profile succeeds
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "AliceArt",
      usernameLower: "aliceart",
      bio: "Créatrice de stickers",
      verified: false,
      verificationRequested: true,
      followersCount: 0,
      followingCount: 0,
      postsCount: 0,
      packsCount: 0,
      suspended: false,
      createdAt: ts,
      updatedAt: pastDate(1000),
    })
  );

  // Alice cannot self-promote verified
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      verified: true,
      updatedAt: pastDate(500),
    })
  );

  // Unverified email spoofing founder cannot grant badge
  await assertFails(
    spoofFounderDb.collection("public_profiles").doc(ALICE_UID).update({
      verified: true,
      updatedAt: pastDate(500),
    })
  );

  // True verified founder MOH HOUTAROU grants MOH VERIFIED badge
  await assertSucceeds(
    founderDb.collection("public_profiles").doc(ALICE_UID).update({
      verified: true,
      verificationRequested: false,
      updatedAt: pastDate(200),
    })
  );
});

test("Community unpublished packs stay private to author; published packs support likes & comments", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  // Unpublished post created by Alice
  await assertSucceeds(
    aliceDb.collection("community_posts").doc("post_1").set({
      authorUid: ALICE_UID,
      authorUsername: "AliceArt",
      authorVerified: false,
      localPackId: "local_pack_1",
      title: "Pack Brouillon",
      category: "Humour",
      hashtags: ["humour", "moh"],
      stickerCount: 4,
      published: false,
      viewsCount: 0,
      downloadsCount: 0,
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      removedByAdmin: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot read Alice's unpublished post
  await assertFails(bobDb.collection("community_posts").doc("post_1").get());

  // Alice publishes it
  await assertSucceeds(
    aliceDb.collection("community_posts").doc("post_1").update({
      published: true,
      updatedAt: pastDate(1000),
    })
  );

  // Now Bob can query published posts and comment
  await assertSucceeds(
    bobDb.collection("community_posts").where("published", "==", true).where("removedByAdmin", "==", false).get()
  );
  await assertSucceeds(
    bobDb.collection("community_posts").doc("post_1").collection("comments").doc("c_1").set({
      postId: "post_1",
      authorUid: BOB_UID,
      authorUsername: "BobDesign",
      authorVerified: false,
      text: "Super pack !",
      removedByAdmin: false,
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

test("Channels enforce 10-member max team cap, ownership transfer, and workspace isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("channels").doc("chan_1").set({
      name: "Studio Crimson",
      description: "Chaîne officielle",
      ownerUid: ALICE_UID,
      ownerUsername: "AliceArt",
      teamMemberUids: [ALICE_UID],
      inviteCode: "INVITE01",
      subscribersCount: 0,
      postsCount: 0,
      suspended: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-member Charlie cannot create a team message or workspace project
  await assertFails(
    charlieDb.collection("channels").doc("chan_1").collection("team_messages").doc("tm_1").set({
      channelId: "chan_1",
      senderUid: CHARLIE_UID,
      senderUsername: "Charlie",
      teamMemberUids: [ALICE_UID, CHARLIE_UID],
      messageType: "TEXT",
      text: "Intrusion",
      reactions: {},
      deletedForAll: false,
      createdAt: pastDate(500),
    })
  );

  // Bob joins team via invite
  await assertSucceeds(
    bobDb.collection("channels").doc("chan_1").update({
      teamMemberUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(400),
    })
  );

  // Bob can now send team message and create workspace project
  await assertSucceeds(
    bobDb.collection("channels").doc("chan_1").collection("team_messages").doc("tm_2").set({
      channelId: "chan_1",
      senderUid: BOB_UID,
      senderUsername: "BobDesign",
      teamMemberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      text: "Prêt pour le pack collectif",
      reactions: {},
      deletedForAll: false,
      createdAt: pastDate(300),
    })
  );

  // Seed 10 members and verify 11th member join is strictly rejected
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("channels").doc("chan_full").set({
      name: "Full Team",
      description: "10 seats taken",
      ownerUid: ALICE_UID,
      ownerUsername: "AliceArt",
      teamMemberUids: [ALICE_UID, "u2", "u3", "u4", "u5", "u6", "u7", "u8", "u9", "u10"],
      inviteCode: "FULL10",
      subscribersCount: 0,
      postsCount: 0,
      suspended: false,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  await assertFails(
    charlieDb.collection("channels").doc("chan_full").update({
      teamMemberUids: [ALICE_UID, "u2", "u3", "u4", "u5", "u6", "u7", "u8", "u9", "u10", CHARLIE_UID],
      updatedAt: pastDate(100),
    })
  );

  // Owner Alice transfers ownership to Bob; Alice stays in team
  await assertSucceeds(
    aliceDb.collection("channels").doc("chan_1").update({
      ownerUid: BOB_UID,
      ownerUsername: "BobDesign",
      updatedAt: pastDate(100),
    })
  );
});

test("Messenger enforces strict 1-on-1 chats and server-side blocking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const chatId = `${ALICE_UID}_${BOB_UID}`;
  const ts = pastDate(5000);

  // Group chat (>2 participants) must fail
  await assertFails(
    aliceDb.collection("dm_chats").doc("bad_group").set({
      participantUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      participantNames: {},
      participantAvatars: {},
      lastMessagePreview: "Hi",
      lastMessageType: "TEXT",
      lastSenderUid: ALICE_UID,
      deletedByUids: [],
      clearedAtMillis: {},
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid 1-on-1 chat succeeds
  await assertSucceeds(
    aliceDb.collection("dm_chats").doc(chatId).set({
      participantUids: [ALICE_UID, BOB_UID],
      participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      participantAvatars: {},
      lastMessagePreview: "Salut",
      lastMessageType: "TEXT",
      lastSenderUid: ALICE_UID,
      deletedByUids: [],
      clearedAtMillis: {},
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Charlie cannot read or write to Alice-Bob DM
  await assertFails(charlieDb.collection("dm_chats").doc(chatId).get());

  // Bob blocks Alice
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("blocked").doc(ALICE_UID).set({
      userId: BOB_UID,
      blockedUserId: ALICE_UID,
      blockedUsername: "Alice",
      createdAt: pastDate(1000),
    })
  );

  // Alice's message to Bob is now rejected by security rules
  await assertFails(
    aliceDb.collection("dm_chats").doc(chatId).collection("messages").doc("m_blocked").set({
      chatId,
      participantUids: [ALICE_UID, BOB_UID],
      senderUid: ALICE_UID,
      senderUsername: "Alice",
      messageType: "TEXT",
      text: "Tu me reçois ?",
      reactions: {},
      hiddenForUids: [],
      deletedForAll: false,
      forwarded: false,
      createdAt: pastDate(200),
    })
  );
});

test("Founder admin MOH HOUTAROU alone can review and update moderation reports", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const founderDb = testEnv.authenticatedContext(FOUNDER_UID, { email: FOUNDER_EMAIL, email_verified: true }).firestore();
  const ts = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterUid: ALICE_UID,
      reporterUsername: "Alice",
      targetType: "POST",
      targetId: "post_bad",
      targetOwnerUid: BOB_UID,
      reason: "SPAM",
      details: "Contenu répétitif",
      status: "OPEN",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Regular user Bob cannot read or modify Alice's report
  await assertFails(bobDb.collection("reports").doc("rep_1").get());
  await assertFails(
    bobDb.collection("reports").doc("rep_1").update({
      status: "DISMISSED",
      updatedAt: pastDate(100),
    })
  );

  // Founder admin MOH HOUTAROU can list and resolve
  await assertSucceeds(founderDb.collection("reports").get());
  await assertSucceeds(
    founderDb.collection("reports").doc("rep_1").update({
      status: "RESOLVED",
      adminActionNote: "Publication retirée",
      updatedAt: pastDate(100),
    })
  );
});
