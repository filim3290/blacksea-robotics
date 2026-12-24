import test from "node:test";
import assert from "node:assert/strict";
import worker, {
  DEFAULT_XP_RULES,
  authorizeManagedNotification,
  buildFcmDataForTargetUids,
  buildXpTxId,
  evaluateRateLimit,
  extractActiveTokenEntries,
  extractBearerToken,
  fsDocResourceName,
  groupTokensByToken,
  isInvalidFcmHttpError,
  isNotificationEnabledForUserSettings,
  isValidDeepLink,
  parseBatchGetDocsByName,
  parseFirestoreDoc,
  resolveAndroidChannelId,
  resolveDefaultDeepLink,
  resolveTeamNotificationRecipients,
  resolveXpAmountForSource,
  toFirestoreFields,
  verifyFirebaseIdToken
} from "../worker.js";

test("worker health endpoint responds without exposing secrets", async () => {
  const resp = await worker.fetch(new Request("https://example.workers.dev/health"), {});
  assert.equal(resp.status, 200);
  const body = await resp.json();
  assert.equal(body.ok, true);
  assert.equal(body.service, "blacksea-fcm-worker");
  assert.equal(body.configured, false);
  assert.equal("FIREBASE_SERVICE_ACCOUNT_JSON" in body, false);
});

test("worker rejects unauthenticated POST requests with 401", async () => {
  const resp = await worker.fetch(
    new Request("https://example.workers.dev/dispatch-notification", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ notificationId: "abc" })
    }),
    {}
  );
  assert.equal(resp.status, 401);
});

test("authorizeManagedNotification enforces admin, captain, teacher, and regular user matrix", () => {
  const admin = { uid: "u_admin", isPlatformAdmin: true, isAuthorizedTeacher: false, managedTeamIds: [], authorizedTeamIds: [], teacherReachableUserIds: [] };
  const captain = { uid: "u_cap", isPlatformAdmin: false, isAuthorizedTeacher: false, managedTeamIds: ["team_a"], authorizedTeamIds: [], teacherReachableUserIds: [] };
  const teacher = { uid: "u_tch", isPlatformAdmin: false, isAuthorizedTeacher: true, managedTeamIds: ["team_a"], authorizedTeamIds: ["team_a"], teacherReachableUserIds: ["u_student"] };
  const member = { uid: "u_mem", isPlatformAdmin: false, isAuthorizedTeacher: false, managedTeamIds: [], authorizedTeamIds: [], teacherReachableUserIds: [] };

  assert.equal(authorizeManagedNotification(admin, { title: "Bakım", body: "Sistem bakımı", type: "system", targetType: "all" }).allowed, true);
  assert.equal(authorizeManagedNotification(captain, { title: "Toplantı", body: "Saat 16:00", type: "announcement", targetType: "team", targetId: "team_a" }).allowed, true);
  assert.equal(authorizeManagedNotification(captain, { title: "Yetkisiz", body: "Başka takım", type: "announcement", targetType: "team", targetId: "team_b" }).statusCode, 403);
  assert.equal(authorizeManagedNotification(captain, { title: "Toplu", body: "Herkese", type: "system", targetType: "all" }).statusCode, 403);
  assert.equal(authorizeManagedNotification(teacher, { title: "Not", body: "Ödev kontrolü", type: "task", targetType: "user", targetId: "u_student" }).allowed, true);
  assert.equal(authorizeManagedNotification(teacher, { title: "Not", body: "Dış kullanıcı", type: "task", targetType: "user", targetId: "u_other" }).statusCode, 403);
  assert.equal(authorizeManagedNotification(member, { title: "Test", body: "Yetkisiz", type: "announcement", targetType: "team", targetId: "team_a" }).statusCode, 403);
});

test("isValidDeepLink blocks external URLs and script schemes", () => {
  assert.equal(isValidDeepLink("tasks:t1"), true);
  assert.equal(isValidDeepLink("rooms:software"), true);
  assert.equal(isValidDeepLink("https://evil.example"), false);
  assert.equal(isValidDeepLink("javascript:alert(1)"), false);
  assert.equal(isValidDeepLink("intent://scan"), false);
});

test("resolveTeamNotificationRecipients handles room filtering, invites, and approvals", () => {
  const memberships = [
    { userId: "u_sw", teamId: "team_a", subTeam: "Yazılım Ekibi", status: "active", isTeamAdmin: false },
    { userId: "u_mech", teamId: "team_a", subTeam: "Mekanik Ekibi", status: "active", isTeamAdmin: false },
    { userId: "u_mgr", teamId: "team_a", subTeam: "Yönetim", role: "Takım Kaptanı", status: "active", isTeamAdmin: true }
  ];
  assert.deepEqual(
    resolveTeamNotificationRecipients({ id: "m1", teamId: "team_a", type: "message", roomId: "software", recipientUserId: "all", actorId: "u_mech" }, memberships).sort(),
    ["u_mgr", "u_sw"]
  );
  assert.deepEqual(
    resolveTeamNotificationRecipients({ id: "inv1", teamId: "team_a", type: "team_invite_received", targetId: "inv_1", recipientUserId: "outsider", actorId: "u_mgr" }, memberships),
    ["outsider"]
  );
  assert.deepEqual(
    resolveTeamNotificationRecipients({ id: "app1", teamId: "team_new", type: "team_application_approved", targetId: "team_new", recipientUserId: "founder", actorId: "admin" }, []),
    ["founder"]
  );
});

test("Firestore REST field conversion round-trips nested types cleanly", () => {
  const fields = toFirestoreFields({
    title: "Selam",
    count: 3,
    active: true,
    tags: ["a", "b"],
    meta: { ok: true }
  });
  const doc = parseFirestoreDoc({
    name: "projects/p/databases/d/documents/notifications/n123",
    fields
  });
  assert.equal(doc.id, "n123");
  assert.equal(doc.data.title, "Selam");
  assert.equal(doc.data.count, 3);
  assert.equal(doc.data.active, true);
  assert.deepEqual(doc.data.tags, ["a", "b"]);
  assert.deepEqual(doc.data.meta, { ok: true });
});

test("batchGet parsing and collectionGroup token filtering avoid per-user subrequests", () => {
  const cfg = { projectId: "proj-1", databaseId: "db-1" };
  const name1 = fsDocResourceName(cfg, "users/u1/notificationSettings/preferences");
  const name2 = fsDocResourceName(cfg, "users/u2/notificationSettings/preferences");
  const byName = parseBatchGetDocsByName([
    { found: { name: name1, fields: toFirestoreFields({ systemNotifications: false }) } },
    { missing: name2 }
  ]);
  assert.equal(byName.size, 1);
  assert.equal(byName.get(name1).data.systemNotifications, false);
  assert.equal(byName.get(name2), undefined);

  const docs = [
    { id: "dev_1", name: "projects/proj-1/databases/db-1/documents/users/u1/fcm_tokens/dev_1", data: { token: "tok_active_u1_1234567890", isActive: true } },
    { id: "dev_2", name: "projects/proj-1/databases/db-1/documents/users/u1/fcm_tokens/dev_2", data: { token: "tok_inactive_u1_1234567890", isActive: false } },
    { id: "dev_3", name: "projects/proj-1/databases/db-1/documents/users/u2/fcm_tokens/dev_3", data: { userId: "u2", fcmToken: "tok_active_u2_1234567890", isActive: true } },
    { id: "dev_4", name: "projects/proj-1/databases/db-1/documents/users/u3/fcm_tokens/dev_4", data: { token: "tok_short" } }
  ];
  const filtered = extractActiveTokenEntries(docs, new Set(["u1", "u3"]));
  assert.equal(filtered.rawEntries.length, 1);
  assert.equal(filtered.rawEntries[0].uid, "u1");
  assert.equal(filtered.rawEntries[0].token, "tok_active_u1_1234567890");

  const all = extractActiveTokenEntries(docs, null);
  assert.equal(all.rawEntries.length, 2);
  assert.deepEqual(Array.from(all.uidSet).sort(), ["u1", "u2"]);
});

test("verifyFirebaseIdToken force-refreshes JWKS once on rotated kid", async () => {
  const keyPair = await crypto.subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
    true,
    ["sign", "verify"]
  );
  const publicJwk = await crypto.subtle.exportKey("jwk", keyPair.publicKey);
  publicJwk.kid = "kid-new";

  const b64u = (str) => Buffer.from(str).toString("base64url");
  const nowSec = Math.floor(Date.now() / 1000);
  const header = b64u(JSON.stringify({ alg: "RS256", kid: "kid-new", typ: "JWT" }));
  const payload = b64u(JSON.stringify({
    iss: "https://securetoken.google.com/test-proj",
    aud: "test-proj",
    sub: "uid-42",
    email: "user@example.com",
    email_verified: true,
    iat: nowSec - 10,
    exp: nowSec + 3600
  }));
  const sigBuf = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    keyPair.privateKey,
    new TextEncoder().encode(`${header}.${payload}`)
  );
  const jwt = `${header}.${payload}.${Buffer.from(sigBuf).toString("base64url")}`;

  const calls = [];
  const verified = await verifyFirebaseIdToken(jwt, "test-proj", async (forceRefresh) => {
    calls.push(forceRefresh);
    return forceRefresh ? [publicJwk] : [{ kid: "kid-old" }];
  });
  assert.deepEqual(calls, [false, true]);
  assert.equal(verified.uid, "uid-42");
  assert.equal(verified.emailVerified, true);
});

test("rate limit, channel routing, token grouping, and invalid FCM detection work accurately", () => {
  const now = 100_000;
  const blocked = evaluateRateLimit([90_000, 95_000], now, 2, 60_000);
  assert.equal(blocked.allowed, false);
  assert.ok(blocked.retryAfterSeconds > 0);

  assert.equal(resolveAndroidChannelId("message"), "bsr_chat_messages_v3");
  assert.equal(resolveAndroidChannelId("update"), "bsr_updates");
  assert.equal(resolveDefaultDeepLink("task_assigned", "", "t7"), "tasks:t7");
  assert.equal(isNotificationEnabledForUserSettings({ systemNotifications: false }, "system"), false);
  assert.equal(isNotificationEnabledForUserSettings({ announcements: false }, "team_invite_received"), true);

  const groups = groupTokensByToken([
    { uid: "u1", tokenDocId: "d1", token: "token_shared_1234567890" },
    { uid: "u2", tokenDocId: "d2", token: "token_shared_1234567890" }
  ]);
  assert.equal(groups.length, 1);
  const data = buildFcmDataForTargetUids({ title: "T" }, groups[0].targetUids, "bsr_chat_messages_v3");
  assert.equal(data.target_uids, "u1,u2");
  assert.equal(data.target_uid, "");

  assert.equal(isInvalidFcmHttpError(404, { error: { details: [{ errorCode: "UNREGISTERED" }] } }), true);
  assert.equal(isInvalidFcmHttpError(429, { error: { status: "RESOURCE_EXHAUSTED" } }), false);
  assert.equal(extractBearerToken("Bearer my.jwt.token"), "my.jwt.token");
});

test("XP helper produces deterministic IDs and resolves configurable XP rules safely", () => {
  const id1 = buildXpTxId("task_completed", "team_a", "task_9", "user_1");
  const id2 = buildXpTxId("TASK_COMPLETED", "team_a", "task_9", "user_1");
  const idOther = buildXpTxId("task_completed", "team_a", "task_10", "user_1");
  assert.equal(id1, id2);
  assert.notEqual(id1, idOther);

  assert.equal(resolveXpAmountForSource("task_completed", null), DEFAULT_XP_RULES.taskCompleted);
  assert.equal(resolveXpAmountForSource("competition_participation", null), 100);
  assert.equal(resolveXpAmountForSource("task_completed", { taskCompleted: 45 }), 45);
  assert.equal(resolveXpAmountForSource("task_completed", { taskCompleted: 9999 }), 250);
  assert.equal(resolveXpAmountForSource("unknown_source", null), 0);
});
