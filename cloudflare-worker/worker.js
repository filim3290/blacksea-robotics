/**
 * BlackSea Robotics — Free Instant FCM Push Worker (Cloudflare Workers, no credit card required)
 *
 * Zero external dependencies: uses Web Crypto API + Fetch + Google FCM HTTP v1 + Firestore REST API.
 * Deploy either via Cloudflare Dashboard (paste this single file into Edit Code) or `npx wrangler deploy`.
 *
 * Required Secret in Cloudflare Worker Settings -> Variables and Secrets:
 *   - FIREBASE_SERVICE_ACCOUNT_JSON : full JSON content from Firebase Console -> Service Accounts -> Generate new private key
 *
 * Optional Variables (defaults already match BlackSea Robotics):
 *   - FIREBASE_PROJECT_ID     (default: "gen-lang-client-0922417463")
 *   - FIRESTORE_DATABASE_ID   (default: "ai-studio-android-blacksea-27125b24-558f-4010-a33d-dc3c32b154ad")
 *   - PLATFORM_FOUNDER_EMAIL  (default: "filim3290@gmail.com")
 *   - AUTHORIZED_TEACHER_EMAIL (default: "mehmetilkerbas@gmail.com")
 */

const DEFAULT_PROJECT_ID = "gen-lang-client-0922417463";
const DEFAULT_DATABASE_ID = "ai-studio-android-blacksea-27125b24-558f-4010-a33d-dc3c32b154ad";
const DEFAULT_FOUNDER_EMAIL = "filim3290@gmail.com";
const DEFAULT_TEACHER_EMAIL = "mehmetilkerbas@gmail.com";
const PLATFORM_MAIN_TEAM_ID = "blacksea_robotics";

const CHANNEL_TEAM = "bsr_team_notifications";
const CHANNEL_MESSAGES = "bsr_chat_messages_v3";
const CHANNEL_ANNOUNCEMENTS = "bsr_announcements";
const CHANNEL_UPDATES = "bsr_updates";

const MANAGER_ROLES = new Set([
  "Yönetici",
  "Okul Yöneticisi",
  "Takım Kaptanı",
  "Yetkili Öğretmen"
]);

const ALLOWED_NOTIFICATION_TYPES = new Set([
  "announcement",
  "broadcast",
  "team_notification",
  "task",
  "task_assigned",
  "task_updated",
  "calendar_event",
  "event",
  "competition_reminder",
  "system",
  "update",
  "info"
]);

const MANDATORY_TYPES = new Set([
  "member_pending",
  "member_appeal",
  "member_approved",
  "member_rejected",
  "team_application_pending",
  "team_application_approved",
  "team_application_rejected",
  "team_suspended",
  "team_under_review",
  "team_resumed",
  "team_appeal",
  "team_invite_received",
  "team_invite",
  "support_ticket",
  "support_reply",
  "access_revoked",
  "ugc_report"
]);

// =========================================================================
// PURE, UNIT-TESTABLE LOGIC (exported for Node tests)
// =========================================================================

function resolveAndroidChannelId(typeRaw) {
  const t = String(typeRaw || "").trim().toLowerCase();
  if (t === "message" || t === "mention" || t === "reply") return CHANNEL_MESSAGES;
  if (t === "announcement" || t === "broadcast" || t === "system") return CHANNEL_ANNOUNCEMENTS;
  if (t === "update") return CHANNEL_UPDATES;
  return CHANNEL_TEAM;
}

function normalizeSubTeam(raw) {
  return String(raw || "").trim().toLowerCase();
}

function isActiveStatus(status) {
  const clean = String(status || "").trim().toLowerCase();
  return clean === "active" || clean === "approved";
}

function isManagerMembership(m) {
  if (!m || !isActiveStatus(m.status)) return false;
  if (m.isTeamAdmin === true) return true;
  if (m.role && MANAGER_ROLES.has(String(m.role).trim())) return true;
  if (Array.isArray(m.roles) && m.roles.some((r) => MANAGER_ROLES.has(String(r).trim()))) {
    return true;
  }
  return false;
}

function isBroadcastSubTeam(subTeam) {
  const clean = normalizeSubTeam(subTeam);
  return clean === "" || clean === "all" || clean === "genel" || clean === "tüm takım" || clean === "tum takim";
}

function isManagementSubTeam(subTeam) {
  const clean = normalizeSubTeam(subTeam);
  return clean.includes("yönetim") || clean.includes("yonetim") || clean.includes("management");
}

function doesMemberMatchRoom(roomId, m) {
  const room = normalizeSubTeam(roomId);
  if (!room || room === "general" || room === "genel") return true;
  if (isManagerMembership(m) || isManagementSubTeam(m.subTeam)) return true;
  const sub = normalizeSubTeam(m.subTeam);
  if (room === "software") return sub.includes("yazılım") || sub.includes("yazilim") || sub.includes("software");
  if (room === "mechanic") return sub.includes("mekanik") || sub.includes("mechanic");
  if (room === "pr") return sub.includes("pr") || sub.includes("medya") || sub.includes("sosyal");
  return true;
}

function isValidDeepLink(raw) {
  if (raw === undefined || raw === null || raw === "") return true;
  if (typeof raw !== "string") return false;
  const clean = raw.trim();
  if (clean.length === 0) return true;
  if (clean.length > 160) return false;
  const lower = clean.toLowerCase();
  if (lower.includes("://") || lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("intent:")) {
    return false;
  }
  return /^[a-zA-Z0-9_\-:/.]+$/.test(clean);
}

function resolveDefaultDeepLink(typeRaw, roomId = "", targetId = "") {
  const t = String(typeRaw || "").trim().toLowerCase();
  if (t === "message" || t === "mention" || t === "reply") {
    return `rooms:${String(roomId || "").trim() || "general"}`;
  }
  if (t === "file") return "files";
  if (t === "idea" || t === "comment") return "ideas";
  if (t === "task" || t === "task_assigned" || t === "task_updated" || t === "task_overdue") {
    return targetId ? `tasks:${targetId}` : "tasks";
  }
  if (t === "calendar_event" || t === "event" || t === "competition_reminder") {
    return targetId ? `calendar:${targetId}` : "calendar";
  }
  if (t === "low_stock") return "inventory";
  if (t === "team_invite_received" || t === "team_invite") {
    return targetId ? `teams:invite:${targetId}` : "teams";
  }
  if (t === "member_pending") return "admin:approvals";
  if (t === "member_appeal") return "admin:members";
  if (t === "team_application_pending") return "admin:applications";
  if (t === "team_application_approved" || t === "team_application_rejected") return "teams";
  if (t === "support_ticket") return "admin:support";
  if (t === "support_reply") return "profile";
  if (t === "ugc_report") return "admin:moderation";
  if (t === "update") return "update_dialog";
  if (t === "system") return "system";
  return "announcements";
}

function isNotificationEnabledForUserSettings(settings, typeRaw) {
  const t = String(typeRaw || "").trim().toLowerCase();
  if (MANDATORY_TYPES.has(t)) return true;
  if (!settings) return true;
  if (t === "message" || t === "mention" || t === "reply" || t === "file") {
    return settings.chatNotifications !== false;
  }
  if (t === "task" || t === "task_assigned" || t === "task_updated" || t === "task_overdue") {
    return settings.taskNotifications !== false;
  }
  if (t === "calendar_event" || t === "event" || t === "competition_reminder") {
    return settings.eventNotifications !== false;
  }
  if (t === "low_stock") {
    return settings.inventoryNotifications !== false;
  }
  if (t === "update") {
    return settings.updateNotifications !== false;
  }
  if (t === "system") {
    return settings.systemNotifications !== false;
  }
  if (t === "team_notification") {
    return settings.teamNotifications !== false && settings.announcements !== false;
  }
  return settings.announcements !== false;
}

function evaluateRateLimit(recentTimestampsMs, nowMs, maxPerWindow, windowMs = 60_000) {
  const cutoff = nowMs - windowMs;
  const kept = (Array.isArray(recentTimestampsMs) ? recentTimestampsMs : [])
    .filter((ts) => typeof ts === "number" && ts > cutoff)
    .sort((a, b) => a - b);

  if (kept.length >= maxPerWindow) {
    const oldest = kept[0];
    const retryAfterSeconds = Math.max(1, Math.ceil((oldest + windowMs - nowMs) / 1000));
    return { allowed: false, retryAfterSeconds, keptTimestampsMs: kept };
  }
  kept.push(nowMs);
  return { allowed: true, retryAfterSeconds: 0, keptTimestampsMs: kept };
}

function resolveTeamNotificationRecipients(notif, teamMemberships, platformAdminUids = []) {
  const teamId = String(notif.teamId || PLATFORM_MAIN_TEAM_ID).trim() || PLATFORM_MAIN_TEAM_ID;
  const recipient = String(notif.recipientUserId || "all").trim() || "all";
  const actorId = String(notif.actorId || "").trim();
  const targetId = String(notif.targetId || "").trim();
  const type = String(notif.type || "info").trim().toLowerCase();

  if (teamId === "platform_admin" || recipient === "platform_admins") {
    return Array.from(new Set(platformAdminUids.filter((u) => u && u !== actorId)));
  }

  if (teamId === "platform") {
    if (recipient !== "all" && recipient !== "managers") {
      return recipient === actorId ? [] : [recipient];
    }
    return [];
  }

  const sameTeamMembers = teamMemberships.filter((m) => m.teamId === teamId);
  const activeMembers = sameTeamMembers.filter((m) => isActiveStatus(m.status));

  if (recipient === "managers") {
    return Array.from(
      new Set(
        activeMembers
          .filter((m) => isManagerMembership(m))
          .map((m) => m.userId)
          .filter((uid) => uid && uid !== actorId)
      )
    );
  }

  if (recipient !== "all") {
    if (recipient === actorId) return [];
    const allowNonMemberRecipient =
      type === "team_invite_received" ||
      type === "team_invite" ||
      type === "team_application_approved" ||
      type === "team_application_rejected" ||
      type === "team_suspended" ||
      type === "team_under_review" ||
      type === "team_resumed" ||
      type === "support" ||
      type === "support_reply";
    if (allowNonMemberRecipient) {
      return [recipient];
    }
    const allowPendingSelfDecision =
      type === "approval" ||
      type === "team_approval" ||
      type === "member_approved" ||
      type === "member_rejected";
    const isKnownMember = sameTeamMembers.some(
      (m) => m.userId === recipient && (allowPendingSelfDecision || isActiveStatus(m.status))
    );
    if (isKnownMember) return [recipient];
    return activeMembers.some((m) => m.userId === recipient) ? [recipient] : [];
  }

  const targetSub = notif.targetSubTeam || "";
  const isRoomScopedType = type === "message" || type === "mention" || type === "reply" || type === "file";
  const matched = activeMembers.filter((m) => {
    if (!m.userId || m.userId === actorId) return false;
    if (type === "new_member" && targetId && m.userId === targetId) return false;
    if (!isBroadcastSubTeam(targetSub)) {
      return normalizeSubTeam(m.subTeam) === normalizeSubTeam(targetSub);
    }
    if (isRoomScopedType && notif.roomId) {
      return doesMemberMatchRoom(notif.roomId, m);
    }
    return true;
  });

  return Array.from(new Set(matched.map((m) => m.userId)));
}

function authorizeManagedNotification(caller, rawReq) {
  if (!caller || !caller.uid) {
    return { allowed: false, statusCode: 401, error: "unauthorized" };
  }
  const title = typeof rawReq?.title === "string" ? rawReq.title.trim() : "";
  const body = typeof rawReq?.body === "string" ? rawReq.body.trim() : "";
  const type = typeof rawReq?.type === "string" ? rawReq.type.trim().toLowerCase() : "announcement";
  const targetType = typeof rawReq?.targetType === "string" ? rawReq.targetType.trim().toLowerCase() : "";
  const targetId = typeof rawReq?.targetId === "string" ? rawReq.targetId.trim() : "";
  const deepLink = typeof rawReq?.deepLink === "string" ? rawReq.deepLink.trim() : "";
  const idempotencyKey = typeof rawReq?.idempotencyKey === "string" ? rawReq.idempotencyKey.trim() : "";

  if (title.length < 2 || title.length > 120) {
    return { allowed: false, statusCode: 400, error: "invalid_title" };
  }
  if (body.length < 2 || body.length > 1000) {
    return { allowed: false, statusCode: 400, error: "invalid_body" };
  }
  if (!ALLOWED_NOTIFICATION_TYPES.has(type)) {
    return { allowed: false, statusCode: 400, error: "invalid_type" };
  }
  if (targetType !== "all" && targetType !== "team" && targetType !== "user") {
    return { allowed: false, statusCode: 400, error: "invalid_target_type" };
  }
  if ((targetType === "team" || targetType === "user") && !/^[a-zA-Z0-9_\-]{1,128}$/.test(targetId)) {
    return { allowed: false, statusCode: 400, error: "invalid_target_id" };
  }
  if (!isValidDeepLink(deepLink)) {
    return { allowed: false, statusCode: 400, error: "invalid_deep_link" };
  }
  if (idempotencyKey && !/^[a-zA-Z0-9_\-:.]{4,80}$/.test(idempotencyKey)) {
    return { allowed: false, statusCode: 400, error: "invalid_idempotency_key" };
  }

  const normalized = { title, body, type, targetType, targetId, deepLink, idempotencyKey };

  if (caller.isPlatformAdmin) {
    return { allowed: true, statusCode: 200, normalized };
  }

  if (type === "system" || type === "update") {
    return { allowed: false, statusCode: 403, error: "admin_only_notification_type" };
  }

  if (targetType === "all") {
    return { allowed: false, statusCode: 403, error: "admin_only_broadcast" };
  }

  if (targetType === "team") {
    const canManageTeam = caller.managedTeamIds.includes(targetId);
    const isTeacherTeam = caller.isAuthorizedTeacher && caller.authorizedTeamIds.includes(targetId);
    if (canManageTeam || isTeacherTeam) {
      return { allowed: true, statusCode: 200, normalized };
    }
    return { allowed: false, statusCode: 403, error: "forbidden_team_target" };
  }

  if (targetType === "user") {
    if (caller.isAuthorizedTeacher && caller.teacherReachableUserIds.includes(targetId)) {
      return { allowed: true, statusCode: 200, normalized };
    }
    return { allowed: false, statusCode: 403, error: "forbidden_user_target" };
  }

  return { allowed: false, statusCode: 403, error: "forbidden" };
}

function groupTokensByToken(entries) {
  const byToken = new Map();
  for (const entry of entries || []) {
    const cleanToken = String(entry.token || "").trim();
    const cleanUid = String(entry.uid || "").trim();
    if (!cleanUid || cleanToken.length < 20) continue;
    let group = byToken.get(cleanToken);
    if (!group) {
      group = { token: cleanToken, targetUids: [], refs: [] };
      byToken.set(cleanToken, group);
    }
    if (!group.targetUids.includes(cleanUid)) {
      group.targetUids.push(cleanUid);
    }
    if (!group.refs.some((r) => r.uid === cleanUid && r.tokenDocId === entry.tokenDocId)) {
      group.refs.push({ uid: cleanUid, tokenDocId: entry.tokenDocId });
    }
  }
  return Array.from(byToken.values());
}

function buildFcmDataForTargetUids(baseData, targetUids, channelId) {
  const cleanUids = Array.from(new Set((targetUids || []).filter(Boolean)));
  const singleUid = cleanUids.length === 1 ? cleanUids[0] : "";
  return {
    ...baseData,
    target_uid: singleUid,
    target_uids: cleanUids.join(","),
    channel_id: channelId
  };
}

function isInvalidFcmHttpError(statusCode, errorBody) {
  if (statusCode === 404) return true;
  const err = errorBody?.error;
  if (!err) return false;
  const details = Array.isArray(err.details) ? err.details : [];
  for (const d of details) {
    if (d?.errorCode === "UNREGISTERED") return true;
    if (d?.errorCode === "INVALID_ARGUMENT" && /registration token/i.test(String(err.message || ""))) {
      return true;
    }
  }
  const status = String(err.status || "").toUpperCase();
  if (status === "NOT_FOUND") return true;
  if (status === "UNREGISTERED") return true;
  if (/not a valid fcm registration token|requested entity was not found|unregistered/i.test(String(err.message || ""))) {
    return true;
  }
  return false;
}

// =========================================================================
// FIRESTORE REST VALUE CONVERSION
// =========================================================================

function parseFirestoreValue(val) {
  if (!val || typeof val !== "object") return undefined;
  if ("stringValue" in val) return val.stringValue;
  if ("integerValue" in val) return Number(val.integerValue);
  if ("doubleValue" in val) return Number(val.doubleValue);
  if ("booleanValue" in val) return Boolean(val.booleanValue);
  if ("timestampValue" in val) return val.timestampValue;
  if ("nullValue" in val) return null;
  if ("arrayValue" in val) {
    return (val.arrayValue.values || []).map(parseFirestoreValue);
  }
  if ("mapValue" in val) {
    const out = {};
    const fields = val.mapValue.fields || {};
    for (const [k, v] of Object.entries(fields)) {
      out[k] = parseFirestoreValue(v);
    }
    return out;
  }
  return undefined;
}

function parseFirestoreDoc(doc) {
  if (!doc || !doc.name) return null;
  const id = String(doc.name).split("/").pop();
  const data = {};
  const fields = doc.fields || {};
  for (const [k, v] of Object.entries(fields)) {
    data[k] = parseFirestoreValue(v);
  }
  return { id, name: doc.name, data };
}

function toFirestoreValue(v) {
  if (v === null || v === undefined) return { nullValue: null };
  if (typeof v === "boolean") return { booleanValue: v };
  if (typeof v === "number") {
    if (Number.isInteger(v)) return { integerValue: String(v) };
    return { doubleValue: v };
  }
  if (typeof v === "string") return { stringValue: v };
  if (v instanceof Date) return { timestampValue: v.toISOString() };
  if (Array.isArray(v)) {
    return { arrayValue: { values: v.map(toFirestoreValue) } };
  }
  if (typeof v === "object") {
    const fields = {};
    for (const [k, val] of Object.entries(v)) {
      if (val !== undefined) fields[k] = toFirestoreValue(val);
    }
    return { mapValue: { fields } };
  }
  return { stringValue: String(v) };
}

function toFirestoreFields(obj) {
  const fields = {};
  for (const [k, v] of Object.entries(obj || {})) {
    if (v !== undefined) fields[k] = toFirestoreValue(v);
  }
  return fields;
}

function extractBearerToken(header) {
  if (typeof header !== "string") return "";
  const match = header.match(/^Bearer\s+(.+)$/i);
  return match ? match[1].trim() : "";
}

function safeDocIdFromPath(raw) {
  return String(raw || "").trim().replace(/[^a-zA-Z0-9_\-:.]/g, "_").slice(0, 120);
}

// =========================================================================
// BASE64URL & WEB CRYPTO JWT HELPERS
// =========================================================================

function base64UrlEncodeBytes(bytes) {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function base64UrlEncodeString(str) {
  return base64UrlEncodeBytes(new TextEncoder().encode(str));
}

function base64UrlDecodeToBytes(b64u) {
  const padded = b64u.replace(/-/g, "+").replace(/_/g, "/").padEnd(Math.ceil(b64u.length / 4) * 4, "=");
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function pemToDerBytes(pem) {
  const clean = String(pem)
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  const binary = atob(clean);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

// In-isolate caches
let cachedOAuthToken = { token: "", expiresAtMs: 0, clientEmail: "" };
let cachedJwks = { keys: [], expiresAtMs: 0 };

function getConfig(env) {
  return {
    projectId: String(env.FIREBASE_PROJECT_ID || DEFAULT_PROJECT_ID).trim(),
    databaseId: String(env.FIRESTORE_DATABASE_ID || DEFAULT_DATABASE_ID).trim(),
    founderEmail: String(env.PLATFORM_FOUNDER_EMAIL || DEFAULT_FOUNDER_EMAIL).trim().toLowerCase(),
    teacherEmail: String(env.AUTHORIZED_TEACHER_EMAIL || DEFAULT_TEACHER_EMAIL).trim().toLowerCase(),
    serviceAccountRaw: env.FIREBASE_SERVICE_ACCOUNT_JSON || ""
  };
}

function parseServiceAccount(raw) {
  if (!raw || typeof raw !== "string") {
    throw new Error("missing_service_account_secret");
  }
  const sa = JSON.parse(raw);
  if (!sa.client_email || !sa.private_key) {
    throw new Error("invalid_service_account_secret");
  }
  return sa;
}

async function getGoogleAccessToken(sa, forceRefresh = false) {
  const nowMs = Date.now();
  if (
    !forceRefresh &&
    cachedOAuthToken.token &&
    cachedOAuthToken.clientEmail === sa.client_email &&
    cachedOAuthToken.expiresAtMs > nowMs + 60_000
  ) {
    return cachedOAuthToken.token;
  }

  const nowSec = Math.floor(nowMs / 1000);
  const headerB64 = base64UrlEncodeString(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claimB64 = base64UrlEncodeString(JSON.stringify({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: nowSec,
    exp: nowSec + 3600
  }));
  const signingInput = `${headerB64}.${claimB64}`;

  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToDerBytes(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(signingInput)
  );
  const assertion = `${signingInput}.${base64UrlEncodeBytes(new Uint8Array(signature))}`;

  const tokenResp = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion
    })
  });
  if (!tokenResp.ok) {
    throw new Error(`oauth_token_failed_${tokenResp.status}`);
  }
  const tokenJson = await tokenResp.json();
  cachedOAuthToken = {
    token: tokenJson.access_token,
    expiresAtMs: nowMs + (Number(tokenJson.expires_in || 3600) * 1000),
    clientEmail: sa.client_email
  };
  return cachedOAuthToken.token;
}

async function getFirebaseJwks(forceRefresh = false) {
  const nowMs = Date.now();
  if (!forceRefresh && cachedJwks.keys.length > 0 && cachedJwks.expiresAtMs > nowMs) {
    return cachedJwks.keys;
  }
  const resp = await fetch("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com");
  if (!resp.ok) throw new Error("jwks_fetch_failed");
  const json = await resp.json();
  const cc = resp.headers.get("cache-control") || "";
  const maxAgeMatch = cc.match(/max-age=(\d+)/);
  const ttlSec = maxAgeMatch ? Math.min(Number(maxAgeMatch[1]), 3600) : 1800;
  cachedJwks = {
    keys: Array.isArray(json.keys) ? json.keys : [],
    expiresAtMs: nowMs + ttlSec * 1000
  };
  return cachedJwks.keys;
}

async function verifyFirebaseIdToken(idToken, projectId, jwksLoader = getFirebaseJwks) {
  const parts = String(idToken || "").split(".");
  if (parts.length !== 3) throw new Error("invalid_jwt_format");
  const [headerB64, payloadB64, sigB64] = parts;
  const header = JSON.parse(new TextDecoder().decode(base64UrlDecodeToBytes(headerB64)));
  const payload = JSON.parse(new TextDecoder().decode(base64UrlDecodeToBytes(payloadB64)));

  if (header.alg !== "RS256" || !header.kid) throw new Error("invalid_jwt_alg");

  const nowSec = Math.floor(Date.now() / 1000);
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) throw new Error("invalid_jwt_iss");
  if (payload.aud !== projectId) throw new Error("invalid_jwt_aud");
  if (!payload.sub || typeof payload.sub !== "string" || payload.sub.length > 128) throw new Error("invalid_jwt_sub");
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) throw new Error("expired_jwt");
  if (typeof payload.iat !== "number" || payload.iat > nowSec + 300) throw new Error("invalid_jwt_iat");

  let keys = await jwksLoader(false);
  let jwk = keys.find((k) => k.kid === header.kid);
  if (!jwk) {
    // Google may have rotated signing keys while our isolate cache was warm — refresh once
    keys = await jwksLoader(true);
    jwk = keys.find((k) => k.kid === header.kid);
  }
  if (!jwk) throw new Error("unknown_jwt_kid");

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );
  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    cryptoKey,
    base64UrlDecodeToBytes(sigB64),
    new TextEncoder().encode(`${headerB64}.${payloadB64}`)
  );
  if (!valid) throw new Error("invalid_jwt_signature");

  return {
    uid: payload.sub,
    email: typeof payload.email === "string" ? payload.email : "",
    emailVerified: payload.email_verified === true
  };
}

// =========================================================================
// FIRESTORE REST HELPERS
// =========================================================================

function fsBaseUrl(cfg) {
  return `https://firestore.googleapis.com/v1/projects/${cfg.projectId}/databases/${cfg.databaseId}/documents`;
}

async function fsGetDoc(cfg, accessToken, docPath) {
  const resp = await fetch(`${fsBaseUrl(cfg)}/${docPath}`, {
    headers: { Authorization: `Bearer ${accessToken}` }
  });
  if (resp.status === 404) return null;
  if (!resp.ok) throw new Error(`fs_get_failed_${resp.status}`);
  return parseFirestoreDoc(await resp.json());
}

async function fsCreateDoc(cfg, accessToken, collectionPath, docId, data) {
  const url = docId
    ? `${fsBaseUrl(cfg)}/${collectionPath}?documentId=${encodeURIComponent(docId)}`
    : `${fsBaseUrl(cfg)}/${collectionPath}`;
  const resp = await fetch(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ fields: toFirestoreFields(data) })
  });
  if (resp.status === 409) return { conflict: true, doc: null };
  if (!resp.ok) throw new Error(`fs_create_failed_${resp.status}`);
  return { conflict: false, doc: parseFirestoreDoc(await resp.json()) };
}

async function fsSetDoc(cfg, accessToken, docPath, data) {
  const resp = await fetch(`${fsBaseUrl(cfg)}/${docPath}`, {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ fields: toFirestoreFields(data) })
  });
  if (!resp.ok) throw new Error(`fs_set_failed_${resp.status}`);
  return parseFirestoreDoc(await resp.json());
}

async function fsDeleteDoc(cfg, accessToken, docPath) {
  await fetch(`${fsBaseUrl(cfg)}/${docPath}`, {
    method: "DELETE",
    headers: { Authorization: `Bearer ${accessToken}` }
  });
}

async function fsRunQuery(cfg, accessToken, structuredQuery, parentPath = "") {
  const url = parentPath
    ? `${fsBaseUrl(cfg)}/${parentPath}:runQuery`
    : `${fsBaseUrl(cfg)}:runQuery`;
  const resp = await fetch(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ structuredQuery })
  });
  if (!resp.ok) throw new Error(`fs_query_failed_${resp.status}`);
  const rows = await resp.json();
  return rows
    .filter((r) => r.document)
    .map((r) => parseFirestoreDoc(r.document))
    .filter(Boolean);
}

function fsDocResourceName(cfg, docPath) {
  return `projects/${cfg.projectId}/databases/${cfg.databaseId}/documents/${docPath}`;
}

function parseBatchGetDocsByName(rows) {
  const byName = new Map();
  for (const row of Array.isArray(rows) ? rows : []) {
    if (row && row.found) {
      const parsed = parseFirestoreDoc(row.found);
      if (parsed) byName.set(parsed.name, parsed);
    }
  }
  return byName;
}

async function fsBatchGetDocs(cfg, accessToken, docPaths) {
  const uniquePaths = Array.from(new Set((docPaths || []).filter(Boolean)));
  const result = new Map();
  if (uniquePaths.length === 0) return result;

  // Firestore batchGet supports up to 100 documents per single HTTP subrequest
  const CHUNK_SIZE = 100;
  for (let i = 0; i < uniquePaths.length; i += CHUNK_SIZE) {
    const chunk = uniquePaths.slice(i, i + CHUNK_SIZE);
    const fullNames = chunk.map((p) => fsDocResourceName(cfg, p));
    const resp = await fetch(`${fsBaseUrl(cfg)}:batchGet`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({ documents: fullNames })
    });
    if (!resp.ok) throw new Error(`fs_batch_get_failed_${resp.status}`);
    const rows = await resp.json();
    const parsedMap = parseBatchGetDocsByName(rows);
    chunk.forEach((docPath, idx) => {
      const found = parsedMap.get(fullNames[idx]) || null;
      if (found) result.set(docPath, found);
    });
  }
  return result;
}

// =========================================================================
// DOMAIN HELPERS (TOKENS, ROLES, SETTINGS, DEDUPE, RATE LIMIT, FCM SEND)
// =========================================================================

async function claimDedupeKey(cfg, accessToken, rawKey, meta) {
  const cleanKey = safeDocIdFromPath(rawKey);
  const res = await fsCreateDoc(cfg, accessToken, "fcm_dispatch_dedupe", cleanKey, {
    ...meta,
    dispatchedAt: new Date(),
    createdAtMs: Date.now()
  });
  return !res.conflict;
}

async function enforceRateLimit(cfg, accessToken, uid, maxPerMinute) {
  const docPath = `notification_rate_limits/${uid}`;
  const nowMs = Date.now();
  const snap = await fsGetDoc(cfg, accessToken, docPath);
  const existing = Array.isArray(snap?.data?.timestampsMs) ? snap.data.timestampsMs : [];
  const check = evaluateRateLimit(existing, nowMs, maxPerMinute);
  if (!check.allowed) {
    return check;
  }
  await fsSetDoc(cfg, accessToken, docPath, {
    timestampsMs: check.keptTimestampsMs,
    updatedAt: new Date()
  });
  return check;
}

async function getPlatformAdminUids(cfg, accessToken) {
  const [adminDocs, founderDocs] = await Promise.all([
    fsRunQuery(cfg, accessToken, {
      from: [{ collectionId: "users" }],
      where: {
        fieldFilter: {
          field: { fieldPath: "isPlatformAdmin" },
          op: "EQUAL",
          value: { booleanValue: true }
        }
      }
    }).catch(() => []),
    fsRunQuery(cfg, accessToken, {
      from: [{ collectionId: "users" }],
      where: {
        fieldFilter: {
          field: { fieldPath: "email" },
          op: "EQUAL",
          value: { stringValue: cfg.founderEmail }
        }
      }
    }).catch(() => [])
  ]);
  const set = new Set();
  for (const d of [...adminDocs, ...founderDocs]) set.add(d.id);
  return Array.from(set);
}

async function getTeamMemberships(cfg, accessToken, teamId) {
  const docs = await fsRunQuery(cfg, accessToken, {
    from: [{ collectionId: "team_memberships" }],
    where: {
      fieldFilter: {
        field: { fieldPath: "teamId" },
        op: "EQUAL",
        value: { stringValue: teamId }
      }
    }
  });
  return docs.map((doc) => {
    const d = doc.data || {};
    return {
      userId: String(d.userId || doc.id.replace(`${teamId}_`, "")),
      teamId: String(d.teamId || teamId),
      subTeam: typeof d.subTeam === "string" ? d.subTeam : "",
      role: typeof d.role === "string" ? d.role : "",
      roles: Array.isArray(d.roles) ? d.roles.map(String) : [],
      status: typeof d.status === "string" ? d.status : "",
      isTeamAdmin: Boolean(d.isTeamAdmin)
    };
  });
}

function extractActiveTokenEntries(docs, allowedUidSet = null) {
  const rawEntries = [];
  const uidSet = new Set();
  for (const doc of docs || []) {
    const d = doc?.data || {};
    if (d.isActive === false) continue;
    const token = String(d.fcmToken || d.token || "").trim();
    if (token.length < 20) continue;
    const parts = String(doc.name || "").split("/");
    const usersIdx = parts.lastIndexOf("users");
    const pathUid = usersIdx >= 0 && parts[usersIdx + 1] ? parts[usersIdx + 1] : "";
    const uid = String(d.userId || pathUid || "").trim();
    if (!uid) continue;
    if (allowedUidSet && !allowedUidSet.has(uid)) continue;
    uidSet.add(uid);
    rawEntries.push({ uid, tokenDocId: doc.id, token });
  }
  return { rawEntries, uidSet };
}

async function filterUsersByNotificationSettings(cfg, accessToken, uids, type) {
  const unique = Array.from(new Set((uids || []).filter(Boolean)));
  if (unique.length === 0) return [];
  if (MANDATORY_TYPES.has(String(type || "").trim().toLowerCase())) return unique;

  const docPaths = unique.map((uid) => `users/${uid}/notificationSettings/preferences`);
  const docsByPath = await fsBatchGetDocs(cfg, accessToken, docPaths).catch(() => new Map());
  return unique.filter((uid) => {
    const doc = docsByPath.get(`users/${uid}/notificationSettings/preferences`);
    return isNotificationEnabledForUserSettings(doc?.data, type);
  });
}

async function collectGroupedTokensForUsers(cfg, accessToken, uids) {
  const unique = Array.from(new Set((uids || []).filter(Boolean)));
  if (unique.length === 0) return [];
  const allowedUidSet = new Set(unique);
  // Single collectionGroup query uses 1 subrequest regardless of team size
  // (avoids hitting Cloudflare Workers Free tier's 50-subrequest limit).
  const docs = await fsRunQuery(cfg, accessToken, {
    from: [{ collectionId: "fcm_tokens", allDescendants: true }]
  }).catch(() => []);
  const { rawEntries } = extractActiveTokenEntries(docs, allowedUidSet);
  return groupTokensByToken(rawEntries);
}

async function collectAllBroadcastTokenGroups(cfg, accessToken, notifType) {
  const docs = await fsRunQuery(cfg, accessToken, {
    from: [{ collectionId: "fcm_tokens", allDescendants: true }]
  });
  const { rawEntries, uidSet } = extractActiveTokenEntries(docs, null);
  const allowed = new Set(await filterUsersByNotificationSettings(cfg, accessToken, Array.from(uidSet), notifType));
  return groupTokensByToken(rawEntries.filter((e) => allowed.has(e.uid)));
}

async function loadCallerRoleContext(cfg, accessToken, callerJwt, requestedTargetId) {
  const uid = callerJwt.uid;
  const lowerEmail = callerJwt.email.trim().toLowerCase();
  const isVerifiedFounder = callerJwt.emailVerified && lowerEmail === cfg.founderEmail;
  const isVerifiedTeacher = callerJwt.emailVerified && lowerEmail === cfg.teacherEmail;

  const [userDoc, membershipDocs] = await Promise.all([
    fsGetDoc(cfg, accessToken, `users/${uid}`).catch(() => null),
    fsRunQuery(cfg, accessToken, {
      from: [{ collectionId: "team_memberships" }],
      where: {
        fieldFilter: {
          field: { fieldPath: "userId" },
          op: "EQUAL",
          value: { stringValue: uid }
        }
      }
    }).catch(() => [])
  ]);

  const userData = userDoc?.data || {};
  const senderName = [userData.firstName, userData.lastName].filter(Boolean).join(" ").trim()
    || String(userData.username || userData.email || "Yönetici");
  const isPlatformAdmin = isVerifiedFounder || userData.isPlatformAdmin === true || userData.isSuperAdmin === true;

  const managedTeamIds = [];
  const authorizedTeamIds = [];
  let hasTeacherRole = isVerifiedTeacher;

  if (isVerifiedTeacher) {
    authorizedTeamIds.push(PLATFORM_MAIN_TEAM_ID);
    managedTeamIds.push(PLATFORM_MAIN_TEAM_ID);
  }

  for (const doc of membershipDocs) {
    const d = doc.data || {};
    const m = {
      userId: uid,
      teamId: String(d.teamId || ""),
      role: typeof d.role === "string" ? d.role : "",
      roles: Array.isArray(d.roles) ? d.roles.map(String) : [],
      status: typeof d.status === "string" ? d.status : "",
      isTeamAdmin: Boolean(d.isTeamAdmin)
    };
    if (!m.teamId || !isActiveStatus(m.status)) continue;
    if (isManagerMembership(m)) managedTeamIds.push(m.teamId);
    const hasTeacher = m.role === "Yetkili Öğretmen" || m.roles.includes("Yetkili Öğretmen");
    if (hasTeacher) {
      hasTeacherRole = true;
      authorizedTeamIds.push(m.teamId);
    }
  }

  let teacherReachableUserIds = [];
  if (hasTeacherRole && requestedTargetId && !isPlatformAdmin && authorizedTeamIds.length > 0) {
    const targetMems = await fsRunQuery(cfg, accessToken, {
      from: [{ collectionId: "team_memberships" }],
      where: {
        fieldFilter: {
          field: { fieldPath: "userId" },
          op: "EQUAL",
          value: { stringValue: requestedTargetId }
        }
      }
    }).catch(() => []);
    const sharesTeam = targetMems.some(
      (doc) => isActiveStatus(doc.data?.status) && authorizedTeamIds.includes(String(doc.data?.teamId || ""))
    );
    if (sharesTeam) teacherReachableUserIds = [requestedTargetId];
  }

  return {
    senderName,
    context: {
      uid,
      isPlatformAdmin,
      isAuthorizedTeacher: hasTeacherRole,
      managedTeamIds: Array.from(new Set(managedTeamIds)),
      authorizedTeamIds: Array.from(new Set(authorizedTeamIds)),
      teacherReachableUserIds
    }
  };
}

async function sendFcmDataMessagesAndPrune(cfg, accessToken, notif, groups, extraData = {}) {
  if (groups.length === 0) return { sentCount: 0, failedCount: 0, prunedCount: 0 };

  const notifType = String(notif.type || "info").trim();
  const teamId = String(notif.teamId || PLATFORM_MAIN_TEAM_ID).trim() || PLATFORM_MAIN_TEAM_ID;
  const roomId = String(notif.roomId || "").trim();
  const baseData = {
    notif_id: String(notif.id || ""),
    notifId: String(notif.id || ""),
    type: notifType,
    notif_type: notifType,
    teamId,
    notif_team_id: teamId,
    teamName: String(notif.teamName || ""),
    roomId,
    notif_room_id: roomId,
    targetId: String(notif.targetId || ""),
    title: String(notif.title || "BlackSea Robotics"),
    body: String(notif.message || ""),
    deepLink: extraData.deepLink || resolveDefaultDeepLink(notifType, roomId, notif.targetId || ""),
    targetType: extraData.targetType || (notif.recipientUserId === "all" ? "all" : "user")
  };

  const channelId = resolveAndroidChannelId(notifType);
  const isUpdate = notifType.toLowerCase() === "update";
  const isAllBroadcast = isUpdate || notifType.toLowerCase() === "system";
  const ttlSeconds = isUpdate ? "604800s" : "86400s";
  const collapseKey = isUpdate
    ? "bsr_app_update"
    : (roomId ? `${teamId}_${roomId}`.slice(0, 64) : undefined);

  const fcmUrl = `https://fcm.googleapis.com/v1/projects/${cfg.projectId}/messages:send`;
  let sentCount = 0;
  let failedCount = 0;
  let prunedCount = 0;
  let deadRefQueue = [];
  let activeAccessToken = accessToken;
  let refreshedOnce = false;

  // Stay comfortably under Cloudflare Workers Free tier's 50-subrequest cap
  const MAX_FCM_DEVICES_PER_CALL = 35;
  const targetGroups = groups.slice(0, MAX_FCM_DEVICES_PER_CALL);
  const skippedForBudget = Math.max(0, groups.length - targetGroups.length);

  // Send in small concurrent batches to stay well within Worker latency budgets
  const BATCH_SIZE = 15;
  for (let i = 0; i < targetGroups.length; i += BATCH_SIZE) {
    const batch = targetGroups.slice(i, i + BATCH_SIZE);
    const sendOne = async (group) => {
      const androidCfg = {
        priority: "HIGH",
        ttl: ttlSeconds
      };
      if (collapseKey) androidCfg.collapse_key = collapseKey;
      const bodyStr = JSON.stringify({
        message: {
          token: group.token,
          data: buildFcmDataForTargetUids(baseData, isAllBroadcast ? [] : group.targetUids, channelId),
          android: androidCfg
        }
      });

      let resp = await fetch(fcmUrl, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${activeAccessToken}`,
          "Content-Type": "application/json"
        },
        body: bodyStr
      });
      if (resp.status === 401 && !refreshedOnce && extraData.serviceAccount) {
        refreshedOnce = true;
        activeAccessToken = await getGoogleAccessToken(extraData.serviceAccount, true);
        resp = await fetch(fcmUrl, {
          method: "POST",
          headers: {
            Authorization: `Bearer ${activeAccessToken}`,
            "Content-Type": "application/json"
          },
          body: bodyStr
        });
      }
      if (resp.ok) return { ok: true, dead: false };
      let errJson = null;
      try {
        errJson = await resp.json();
      } catch {
        errJson = null;
      }
      return { ok: false, dead: isInvalidFcmHttpError(resp.status, errJson) };
    };

    const results = await Promise.all(batch.map(sendOne));
    results.forEach((res, idx) => {
      if (res.ok) {
        sentCount += 1;
      } else {
        failedCount += 1;
        if (res.dead) {
          for (const ref of batch[idx].refs) {
            deadRefQueue.push(ref);
          }
        }
      }
    });
  }

  // Cap token pruning subrequests to avoid exceeding Free tier's 50-subrequest limit
  const maxPruneOps = Math.max(0, 40 - targetGroups.length);
  const refsToPrune = deadRefQueue.slice(0, maxPruneOps);
  if (refsToPrune.length > 0) {
    await Promise.all(
      refsToPrune.map((ref) =>
        fsDeleteDoc(cfg, activeAccessToken, `users/${ref.uid}/fcm_tokens/${ref.tokenDocId}`).catch(() => {})
      )
    );
    prunedCount = refsToPrune.length;
  }

  return { sentCount, failedCount: failedCount + skippedForBudget, prunedCount };
}

async function dispatchStoredNotificationRecord(cfg, accessToken, notif, dedupeKey, extraData = {}) {
  const claimed = await claimDedupeKey(cfg, accessToken, dedupeKey, {
    teamId: notif.teamId || PLATFORM_MAIN_TEAM_ID,
    type: notif.type || "info"
  });
  if (!claimed) {
    return { sentCount: 0, failedCount: 0, prunedCount: 0, deduplicated: true };
  }

  const type = String(notif.type || "info").trim().toLowerCase();
  const teamId = String(notif.teamId || PLATFORM_MAIN_TEAM_ID).trim() || PLATFORM_MAIN_TEAM_ID;
  const recipient = String(notif.recipientUserId || "all").trim();

  let groups = [];
  if (type === "update" || ((teamId === "platform" || type === "system") && recipient === "all")) {
    groups = await collectAllBroadcastTokenGroups(cfg, accessToken, type);
  } else {
    const needsAdmins = teamId === "platform_admin" || recipient === "platform_admins";
    const [memberships, adminUids] = await Promise.all([
      teamId === "platform" || teamId === "platform_admin" ? Promise.resolve([]) : getTeamMemberships(cfg, accessToken, teamId),
      needsAdmins ? getPlatformAdminUids(cfg, accessToken) : Promise.resolve([])
    ]);
    const targetUids = resolveTeamNotificationRecipients(notif, memberships, adminUids);
    const enabledUids = await filterUsersByNotificationSettings(cfg, accessToken, targetUids, type);
    groups = await collectGroupedTokensForUsers(cfg, accessToken, enabledUids);
  }

  if (groups.length === 0) {
    return { sentCount: 0, failedCount: 0, prunedCount: 0, deduplicated: false };
  }
  const stats = await sendFcmDataMessagesAndPrune(cfg, accessToken, notif, groups, extraData);
  return { ...stats, deduplicated: false };
}

function jsonResp(status, obj) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store"
    }
  });
}

// =========================================================================
// WORKER HTTP HANDLER
// =========================================================================

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const cfg = getConfig(env);

    if (request.method === "GET" && (url.pathname === "/" || url.pathname === "/health")) {
      return jsonResp(200, {
        ok: true,
        service: "blacksea-fcm-worker",
        projectId: cfg.projectId,
        configured: Boolean(cfg.serviceAccountRaw)
      });
    }

    if (request.method !== "POST") {
      return jsonResp(405, { ok: false, error: "method_not_allowed" });
    }

    const idToken = extractBearerToken(request.headers.get("authorization"));
    if (!idToken) {
      return jsonResp(401, { ok: false, error: "missing_auth_token" });
    }

    let callerJwt;
    try {
      callerJwt = await verifyFirebaseIdToken(idToken, cfg.projectId);
    } catch {
      return jsonResp(401, { ok: false, error: "invalid_or_expired_token" });
    }

    let sa;
    let accessToken;
    try {
      sa = parseServiceAccount(cfg.serviceAccountRaw);
      accessToken = await getGoogleAccessToken(sa);
    } catch {
      return jsonResp(500, { ok: false, error: "server_not_configured" });
    }

    let bodyObj = {};
    try {
      bodyObj = await request.json();
    } catch {
      return jsonResp(400, { ok: false, error: "invalid_json" });
    }

    // ---------------------------------------------------------------------
    // 1. Instant push for an already-created Firestore notifications/{id}
    // ---------------------------------------------------------------------
    if (url.pathname === "/dispatch-notification") {
      const notificationId = typeof bodyObj?.notificationId === "string" ? bodyObj.notificationId.trim() : "";
      if (!/^[a-zA-Z0-9_\-]{1,128}$/.test(notificationId)) {
        return jsonResp(400, { ok: false, error: "invalid_notification_id" });
      }

      const notifDoc = await fsGetDoc(cfg, accessToken, `notifications/${notificationId}`);
      if (!notifDoc) {
        return jsonResp(404, { ok: false, error: "notification_not_found" });
      }
      const d = notifDoc.data || {};
      if (d.dispatchedByServer === true) {
        return jsonResp(200, { ok: true, deduplicated: true, sentCount: 0, failedCount: 0, prunedCount: 0 });
      }

      const senderId = String(d.senderId || d.actorId || "").trim();
      const isVerifiedFounder = callerJwt.emailVerified && callerJwt.email.trim().toLowerCase() === cfg.founderEmail;
      if (senderId !== callerJwt.uid && !isVerifiedFounder) {
        const callerDoc = await fsGetDoc(cfg, accessToken, `users/${callerJwt.uid}`).catch(() => null);
        if (callerDoc?.data?.isPlatformAdmin !== true && callerDoc?.data?.isSuperAdmin !== true) {
          return jsonResp(403, { ok: false, error: "forbidden_sender_mismatch" });
        }
      }

      const rate = await enforceRateLimit(cfg, accessToken, callerJwt.uid, 60);
      if (!rate.allowed) {
        return new Response(JSON.stringify({ ok: false, error: "rate_limited", retryAfterSeconds: rate.retryAfterSeconds }), {
          status: 429,
          headers: {
            "Content-Type": "application/json; charset=utf-8",
            "Retry-After": String(rate.retryAfterSeconds)
          }
        });
      }

      const notifRecord = {
        id: notificationId,
        teamId: String(d.teamId || PLATFORM_MAIN_TEAM_ID),
        teamName: String(d.teamName || ""),
        title: String(d.title || "BlackSea Robotics"),
        message: String(d.message || d.body || ""),
        type: String(d.type || "info"),
        targetId: String(d.targetId || ""),
        roomId: String(d.roomId || d.targetRoomId || ""),
        targetSubTeam: String(d.targetSubTeam || ""),
        recipientUserId: String(d.recipientUserId || "all"),
        actorId: senderId
      };
      const dedupeKey = notifRecord.type === "team_invite_received" && notifRecord.targetId
        ? `team_invite_${notifRecord.targetId}`
        : `notif_root_${notificationId}`;

      const stats = await dispatchStoredNotificationRecord(cfg, accessToken, notifRecord, dedupeKey, {
        deepLink: typeof d.deepLink === "string" ? d.deepLink : "",
        targetType: typeof d.targetType === "string" ? d.targetType : "",
        serviceAccount: sa
      });
      return jsonResp(200, { ok: true, notificationId, ...stats });
    }

    // ---------------------------------------------------------------------
    // 2. Role-authorized managed push dispatch (replaces sendManagedNotification)
    // ---------------------------------------------------------------------
    if (url.pathname === "/send-managed-notification") {
      const rawTargetId = typeof bodyObj?.targetId === "string" ? bodyObj.targetId.trim() : "";
      const { context: callerCtx, senderName } = await loadCallerRoleContext(cfg, accessToken, callerJwt, rawTargetId);
      const authz = authorizeManagedNotification(callerCtx, bodyObj);
      if (!authz.allowed || !authz.normalized) {
        return jsonResp(authz.statusCode, { ok: false, error: authz.error || "forbidden" });
      }

      const reqData = authz.normalized;
      const rate = await enforceRateLimit(cfg, accessToken, callerCtx.uid, callerCtx.isPlatformAdmin ? 30 : 10);
      if (!rate.allowed) {
        return new Response(JSON.stringify({ ok: false, error: "rate_limited", retryAfterSeconds: rate.retryAfterSeconds }), {
          status: 429,
          headers: {
            "Content-Type": "application/json; charset=utf-8",
            "Retry-After": String(rate.retryAfterSeconds)
          }
        });
      }

      const dedupeKey = reqData.idempotencyKey
        ? `managed_${callerCtx.uid}_${reqData.idempotencyKey}`
        : `managed_${callerCtx.uid}_${reqData.targetType}_${reqData.targetId}_${reqData.type}_${Math.floor(Date.now() / 10_000)}`;
      const claimed = await claimDedupeKey(cfg, accessToken, dedupeKey, {
        senderId: callerCtx.uid,
        targetType: reqData.targetType,
        targetId: reqData.targetId,
        type: reqData.type
      });
      if (!claimed) {
        return jsonResp(200, { ok: true, deduplicated: true, sentCount: 0, failedCount: 0, prunedCount: 0 });
      }

      const effectiveTeamId = reqData.targetType === "team"
        ? reqData.targetId
        : (reqData.targetType === "all" ? "platform" : PLATFORM_MAIN_TEAM_ID);
      const effectiveRecipient = reqData.targetType === "user" ? reqData.targetId : "all";
      const resolvedDeepLink = reqData.deepLink || resolveDefaultDeepLink(reqData.type, "", reqData.targetId);

      let teamName = "BlackSea Robotics Platform";
      if (reqData.targetType === "team") {
        const teamDoc = await fsGetDoc(cfg, accessToken, `teams/${reqData.targetId}`).catch(() => null);
        if (typeof teamDoc?.data?.name === "string" && teamDoc.data.name.trim()) {
          teamName = teamDoc.data.name.trim();
        }
      }

      const created = await fsCreateDoc(cfg, accessToken, "notifications", "", {
        teamId: effectiveTeamId,
        teamName,
        recipientUserId: effectiveRecipient,
        targetType: reqData.targetType,
        targetId: reqData.targetId,
        title: reqData.title,
        message: reqData.body,
        body: reqData.body,
        type: reqData.type,
        deepLink: resolvedDeepLink,
        senderName,
        senderId: callerCtx.uid,
        isRead: false,
        dispatchedByServer: true,
        createdAt: new Date()
      });
      const notifId = created.doc?.id || `srv_${Date.now()}`;

      let groups = [];
      if (reqData.targetType === "all") {
        groups = await collectAllBroadcastTokenGroups(cfg, accessToken, reqData.type);
      } else if (reqData.targetType === "user") {
        const allowed = await filterUsersByNotificationSettings(cfg, accessToken, [reqData.targetId], reqData.type);
        groups = await collectGroupedTokensForUsers(cfg, accessToken, allowed);
      } else {
        const memberships = await getTeamMemberships(cfg, accessToken, reqData.targetId);
        const rawUids = resolveTeamNotificationRecipients(
          {
            id: notifId,
            teamId: reqData.targetId,
            type: reqData.type,
            recipientUserId: "all",
            actorId: callerCtx.uid
          },
          memberships
        );
        const allowed = await filterUsersByNotificationSettings(cfg, accessToken, rawUids, reqData.type);
        groups = await collectGroupedTokensForUsers(cfg, accessToken, allowed);
      }

      const stats = await sendFcmDataMessagesAndPrune(
        cfg,
        accessToken,
        {
          id: notifId,
          teamId: effectiveTeamId,
          teamName,
          title: reqData.title,
          message: reqData.body,
          type: reqData.type,
          targetId: reqData.targetId,
          recipientUserId: effectiveRecipient,
          actorId: callerCtx.uid
        },
        groups,
        {
          deepLink: resolvedDeepLink,
          targetType: reqData.targetType,
          serviceAccount: sa
        }
      );

      const logStatus = stats.failedCount > 0 && stats.sentCount === 0
        ? "failed"
        : (stats.failedCount > 0 ? "partial" : "sent");

      await fsCreateDoc(cfg, accessToken, "notification_dispatch_logs", "", {
        notificationId: notifId,
        senderId: callerCtx.uid,
        senderName,
        title: reqData.title,
        category: reqData.type,
        targetType: reqData.targetType,
        targetId: reqData.targetId,
        deepLink: resolvedDeepLink,
        targetDeviceCount: groups.length,
        sentCount: stats.sentCount,
        failedCount: stats.failedCount,
        prunedCount: stats.prunedCount,
        status: logStatus,
        dedupeKey,
        createdAt: new Date()
      }).catch(() => {});

      return jsonResp(200, {
        ok: true,
        notificationId: notifId,
        status: logStatus,
        targetDeviceCount: groups.length,
        ...stats
      });
    }

    // ---------------------------------------------------------------------
    // 3. Server-verified XP Award (deterministic dedupe + xp_rules config)
    // ---------------------------------------------------------------------
    if (url.pathname === "/award-xp") {
      const targetUserId = typeof bodyObj?.targetUserId === "string" ? bodyObj.targetUserId.trim() : "";
      const teamId = typeof bodyObj?.teamId === "string" ? bodyObj.teamId.trim() : "";
      const sourceType = typeof bodyObj?.sourceType === "string" ? bodyObj.sourceType.trim().toLowerCase() : "";
      const sourceId = typeof bodyObj?.sourceId === "string" ? bodyObj.sourceId.trim() : "";
      const reason = typeof bodyObj?.reason === "string" ? bodyObj.reason.trim().slice(0, 240) : "";

      if (!/^[a-zA-Z0-9_\-]{1,128}$/.test(targetUserId) || !/^[a-zA-Z0-9_\-]{1,128}$/.test(teamId)) {
        return jsonResp(400, { ok: false, error: "invalid_target_or_team" });
      }
      if (!/^[a-zA-Z0-9_\-]{1,128}$/.test(sourceId)) {
        return jsonResp(400, { ok: false, error: "invalid_source_id" });
      }
      if (!ALLOWED_XP_SOURCE_TYPES.has(sourceType)) {
        return jsonResp(400, { ok: false, error: "invalid_xp_source_type" });
      }

      const { context: callerCtx, senderName } = await loadCallerRoleContext(cfg, accessToken, callerJwt, targetUserId);
      const isAuthorizedManager = callerCtx.isPlatformAdmin || callerCtx.managedTeamIds.includes(teamId);
      const isSelfTaskCompletion = sourceType === "task_completed" && targetUserId === callerCtx.uid;

      if (!isAuthorizedManager && !isSelfTaskCompletion) {
        return jsonResp(403, { ok: false, error: "forbidden_xp_award" });
      }

      // Verify the actual backing Firestore document exists and matches status before granting XP
      if (sourceType === "task_completed") {
        const taskDoc = await fsGetDoc(cfg, accessToken, `teams/${teamId}/tasks/${sourceId}`).catch(() => null);
        if (!taskDoc) {
          return jsonResp(404, { ok: false, error: "task_not_found" });
        }
        const st = String(taskDoc.data?.status || "").trim().toLowerCase();
        if (st !== "done") {
          return jsonResp(409, { ok: false, error: "task_not_completed" });
        }
        const assignees = Array.isArray(taskDoc.data?.assigneeIds) ? taskDoc.data.assigneeIds.map(String) : [];
        const single = String(taskDoc.data?.assignedToId || "");
        const isAssigned = assignees.includes(targetUserId) || single === targetUserId || taskDoc.data?.createdById === targetUserId;
        if (!isAuthorizedManager && !isAssigned) {
          return jsonResp(403, { ok: false, error: "not_task_assignee" });
        }
      }

      const rulesDoc = await fsGetDoc(cfg, accessToken, "app_config/xp_rules").catch(() => null);
      const amount = resolveXpAmountForSource(sourceType, rulesDoc?.data || null);
      if (amount <= 0) {
        return jsonResp(200, { ok: true, awardedXp: 0, duplicate: false, unlockedBadges: [] });
      }

      const txId = buildXpTxId(sourceType, teamId, sourceId, targetUserId);
      const created = await fsCreateDoc(cfg, accessToken, "xpTransactions", txId, {
        userId: targetUserId,
        teamId,
        amount,
        sourceType,
        sourceId,
        reason: reason || sourceType,
        actorId: callerCtx.uid,
        actorName: senderName,
        reversed: false,
        createdAt: new Date()
      });

      if (created.conflict) {
        return jsonResp(200, { ok: true, awardedXp: 0, duplicate: true, unlockedBadges: [], message: "XP zaten tanımlandı." });
      }

      return jsonResp(200, {
        ok: true,
        txId,
        awardedXp: amount,
        duplicate: false,
        unlockedBadges: [],
        message: `+${amount} XP eklendi!`
      });
    }

    // ---------------------------------------------------------------------
    // 4. Server-verified XP Reversal (immutable ledger reversal entry)
    // ---------------------------------------------------------------------
    if (url.pathname === "/revoke-xp") {
      const targetUserId = typeof bodyObj?.targetUserId === "string" ? bodyObj.targetUserId.trim() : "";
      const teamId = typeof bodyObj?.teamId === "string" ? bodyObj.teamId.trim() : "";
      const sourceType = typeof bodyObj?.sourceType === "string" ? bodyObj.sourceType.trim().toLowerCase() : "";
      const sourceId = typeof bodyObj?.sourceId === "string" ? bodyObj.sourceId.trim() : "";
      const reason = typeof bodyObj?.reason === "string" ? bodyObj.reason.trim().slice(0, 240) : "Görev geri alındı / iptal edildi";

      if (!/^[a-zA-Z0-9_\-]{1,128}$/.test(targetUserId) || !/^[a-zA-Z0-9_\-]{1,128}$/.test(teamId) || !/^[a-zA-Z0-9_\-]{1,128}$/.test(sourceId)) {
        return jsonResp(400, { ok: false, error: "invalid_revoke_payload" });
      }
      if (!ALLOWED_XP_SOURCE_TYPES.has(sourceType)) {
        return jsonResp(400, { ok: false, error: "invalid_xp_source_type" });
      }

      const { context: callerCtx, senderName } = await loadCallerRoleContext(cfg, accessToken, callerJwt, targetUserId);
      const isAuthorizedManager = callerCtx.isPlatformAdmin || callerCtx.managedTeamIds.includes(teamId);
      if (!isAuthorizedManager && !(sourceType === "task_completed" && targetUserId === callerCtx.uid)) {
        return jsonResp(403, { ok: false, error: "forbidden_xp_revoke" });
      }

      const origTxId = buildXpTxId(sourceType, teamId, sourceId, targetUserId);
      const origDoc = await fsGetDoc(cfg, accessToken, `xpTransactions/${origTxId}`).catch(() => null);
      if (!origDoc) {
        return jsonResp(200, { ok: true, awardedXp: 0, duplicate: true });
      }
      const origAmount = Number(origDoc.data?.amount || 0);
      if (origAmount <= 0) {
        return jsonResp(200, { ok: true, awardedXp: 0, duplicate: true });
      }
      const revId = `rev_${origTxId}`.slice(0, 120);
      const created = await fsCreateDoc(cfg, accessToken, "xpTransactions", revId, {
        userId: targetUserId,
        teamId,
        amount: -origAmount,
        sourceType: "reversal",
        sourceId: origTxId,
        reason,
        actorId: callerCtx.uid,
        actorName: senderName,
        reversed: false,
        createdAt: new Date()
      });
      if (created.conflict) {
        return jsonResp(200, { ok: true, awardedXp: 0, duplicate: true });
      }
      return jsonResp(200, { ok: true, txId: revId, awardedXp: -origAmount, duplicate: false });
    }

    return jsonResp(404, { ok: false, error: "not_found" });
  }
};

const DEFAULT_XP_RULES = {
  taskCompleted: 20,
  projectContribution: 50,
  trainingCompleted: 15,
  kbContentApproved: 25,
  competitionParticipation: 100,
  eventParticipation: 20
};

const ALLOWED_XP_SOURCE_TYPES = new Set([
  "task_completed",
  "project_contribution",
  "training_completed",
  "kb_approved",
  "competition_participation",
  "event_participation"
]);

function resolveXpAmountForSource(sourceType, rulesData) {
  const cfg = rulesData || DEFAULT_XP_RULES;
  const pick = (key, defVal) => {
    const num = Number(cfg[key]);
    return Number.isFinite(num) && num >= 0 ? Math.min(250, Math.round(num)) : defVal;
  };
  switch (String(sourceType || "").trim().toLowerCase()) {
    case "task_completed": return pick("taskCompleted", DEFAULT_XP_RULES.taskCompleted);
    case "project_contribution": return pick("projectContribution", DEFAULT_XP_RULES.projectContribution);
    case "training_completed": return pick("trainingCompleted", DEFAULT_XP_RULES.trainingCompleted);
    case "kb_approved": return pick("kbContentApproved", DEFAULT_XP_RULES.kbContentApproved);
    case "competition_participation": return pick("competitionParticipation", DEFAULT_XP_RULES.competitionParticipation);
    case "event_participation": return pick("eventParticipation", DEFAULT_XP_RULES.eventParticipation);
    default: return 0;
  }
}

function buildXpTxId(sourceType, teamId, sourceId, userId) {
  const clean = (s) => String(s || "").trim().replace(/[^a-zA-Z0-9_\-]/g, "_").slice(0, 40);
  return `${clean(String(sourceType || "").toLowerCase())}_${clean(teamId || PLATFORM_MAIN_TEAM_ID)}_${clean(sourceId)}_${clean(userId)}`.slice(0, 120);
}

export {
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
  parseFirestoreValue,
  resolveAndroidChannelId,
  resolveDefaultDeepLink,
  resolveTeamNotificationRecipients,
  resolveXpAmountForSource,
  toFirestoreFields,
  toFirestoreValue,
  verifyFirebaseIdToken
};
