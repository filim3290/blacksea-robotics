export type NotificationTargetType = "all" | "team" | "user";

export interface CallerRoleContext {
  uid: string;
  isPlatformAdmin: boolean;
  isAuthorizedTeacher: boolean;
  managedTeamIds: string[];
  authorizedTeamIds: string[];
  teacherReachableUserIds?: string[];
}

export interface ManagedNotificationRequest {
  title?: unknown;
  body?: unknown;
  type?: unknown;
  targetType?: unknown;
  targetId?: unknown;
  deepLink?: unknown;
  idempotencyKey?: unknown;
}

export interface ValidatedManagedNotification {
  title: string;
  body: string;
  type: string;
  targetType: NotificationTargetType;
  targetId: string;
  deepLink: string;
  idempotencyKey: string;
}

export interface AuthorizationResult {
  allowed: boolean;
  statusCode: number;
  error?: string;
  normalized?: ValidatedManagedNotification;
}

export interface UserNotificationSettingsRecord {
  announcements?: boolean;
  teamNotifications?: boolean;
  taskNotifications?: boolean;
  eventNotifications?: boolean;
  systemNotifications?: boolean;
  chatNotifications?: boolean;
  inventoryNotifications?: boolean;
  updateNotifications?: boolean;
}

const ALLOWED_TYPES = new Set([
  "announcement",
  "broadcast",
  "team_notification",
  "task",
  "calendar_event",
  "system",
  "update"
]);

const PLATFORM_ONLY_TYPES = new Set(["system", "update"]);

const MANDATORY_WORKFLOW_TYPES = new Set([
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
  "support_ticket",
  "support_reply",
  "access_revoked",
  "ugc_report"
]);

export function sanitizeNotificationText(raw: unknown, maxLen: number): string {
  if (typeof raw !== "string") return "";
  return raw
    .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, "")
    .trim()
    .slice(0, maxLen);
}

export function isValidDeepLink(raw: string): boolean {
  if (!raw) return true;
  if (raw.length > 120) return false;
  // Block external schemes (http:, https:, javascript:, data:) to prevent phishing redirects
  if (raw.includes("://") || raw.toLowerCase().startsWith("javascript:") || raw.toLowerCase().startsWith("data:")) {
    return false;
  }
  return /^[a-zA-Z0-9_:\/\-]{1,120}$/.test(raw);
}

/**
 * Authorizes a notification dispatch request strictly on the server based on the caller's
 * verified role context from Firestore.
 */
export function authorizeManagedNotification(
  caller: CallerRoleContext,
  rawReq: ManagedNotificationRequest
): AuthorizationResult {
  if (!caller.uid) {
    return { allowed: false, statusCode: 401, error: "unauthenticated" };
  }

  const title = sanitizeNotificationText(rawReq.title, 120);
  const body = sanitizeNotificationText(rawReq.body, 500);
  const type = sanitizeNotificationText(rawReq.type, 40).toLowerCase() || "announcement";
  const targetTypeRaw = sanitizeNotificationText(rawReq.targetType, 20).toLowerCase();
  const targetId = sanitizeNotificationText(rawReq.targetId, 128);
  const deepLink = sanitizeNotificationText(rawReq.deepLink, 120);
  const idempotencyKey = sanitizeNotificationText(rawReq.idempotencyKey, 100);

  if (title.length < 2) {
    return { allowed: false, statusCode: 400, error: "title_too_short" };
  }
  if (body.length < 2) {
    return { allowed: false, statusCode: 400, error: "body_too_short" };
  }
  if (!ALLOWED_TYPES.has(type)) {
    return { allowed: false, statusCode: 400, error: "invalid_category" };
  }
  if (targetTypeRaw !== "all" && targetTypeRaw !== "team" && targetTypeRaw !== "user") {
    return { allowed: false, statusCode: 400, error: "invalid_target_type" };
  }
  if (!isValidDeepLink(deepLink)) {
    return { allowed: false, statusCode: 400, error: "invalid_deep_link" };
  }
  if ((targetTypeRaw === "team" || targetTypeRaw === "user") && !targetId) {
    return { allowed: false, statusCode: 400, error: "missing_target_id" };
  }

  const targetType: NotificationTargetType = targetTypeRaw;
  const normalized: ValidatedManagedNotification = {
    title,
    body,
    type,
    targetType,
    targetId: targetType === "all" ? "all" : targetId,
    deepLink,
    idempotencyKey
  };

  if (caller.isPlatformAdmin) {
    return { allowed: true, statusCode: 200, normalized };
  }

  if (PLATFORM_ONLY_TYPES.has(type)) {
    return { allowed: false, statusCode: 403, error: "platform_admin_required_for_system_notice" };
  }

  if (targetType === "all") {
    return { allowed: false, statusCode: 403, error: "platform_admin_required_for_broadcast" };
  }

  if (caller.isAuthorizedTeacher) {
    if (targetType === "team" && caller.authorizedTeamIds.includes(targetId)) {
      return { allowed: true, statusCode: 200, normalized };
    }
    if (
      targetType === "user" &&
      Array.isArray(caller.teacherReachableUserIds) &&
      caller.teacherReachableUserIds.includes(targetId)
    ) {
      return { allowed: true, statusCode: 200, normalized };
    }
    return { allowed: false, statusCode: 403, error: "teacher_outside_authorized_scope" };
  }

  if (caller.managedTeamIds.length > 0) {
    if (targetType === "team" && caller.managedTeamIds.includes(targetId)) {
      return { allowed: true, statusCode: 200, normalized };
    }
    return { allowed: false, statusCode: 403, error: "captain_restricted_to_own_team" };
  }

  return { allowed: false, statusCode: 403, error: "insufficient_permissions" };
}

/**
 * Evaluates a user's Firestore notificationSettings/preferences document for a notification type.
 * Mandatory approval, moderation, and security alerts always bypass mute toggles.
 */
export function isNotificationEnabledForUserSettings(
  settings: UserNotificationSettingsRecord | undefined,
  typeRaw: string | undefined
): boolean {
  const t = (typeRaw ?? "").trim().toLowerCase();
  if (MANDATORY_WORKFLOW_TYPES.has(t)) return true;
  if (!settings) return true;

  if (t === "task" || t === "task_assigned" || t === "task_updated" || t === "task_overdue") {
    return settings.taskNotifications !== false;
  }
  if (t === "calendar" || t === "calendar_event" || t === "competition" || t === "competition_reminder") {
    return settings.eventNotifications !== false;
  }
  if (t === "system") {
    return settings.systemNotifications !== false;
  }
  if (t === "update") {
    return settings.updateNotifications !== false;
  }
  if (t === "message" || t === "mention" || t === "reply" || t === "file") {
    return settings.chatNotifications !== false;
  }
  if (t === "inventory" || t === "low_stock") {
    return settings.inventoryNotifications !== false;
  }
  if (t === "team_notification" || t === "team_invite_received" || t === "new_member") {
    return settings.teamNotifications !== false;
  }
  if (t === "announcement" || t === "broadcast") {
    return settings.announcements !== false;
  }
  return true;
}

/**
 * Enforces a sliding 60-second rate limit per sender UID.
 */
export function evaluateRateLimit(
  recentTimestampsMs: number[],
  nowMs: number,
  isPlatformAdmin: boolean,
  windowMs = 60_000
): { allowed: boolean; keptTimestampsMs: number[]; retryAfterSeconds: number; limit: number } {
  const limit = isPlatformAdmin ? 30 : 10;
  const cutoff = nowMs - windowMs;
  const kept = recentTimestampsMs.filter((ts) => typeof ts === "number" && ts >= cutoff && ts <= nowMs + 5_000);
  if (kept.length >= limit) {
    const oldest = Math.min(...kept);
    const retryAfterSeconds = Math.max(1, Math.ceil((oldest + windowMs - nowMs) / 1000));
    return { allowed: false, keptTimestampsMs: kept, retryAfterSeconds, limit };
  }
  return { allowed: true, keptTimestampsMs: [...kept, nowMs], retryAfterSeconds: 0, limit };
}

export function resolveDefaultDeepLink(typeRaw: string, roomId = "", targetId = ""): string {
  const t = typeRaw.trim().toLowerCase();
  if (t === "update") return "update_dialog";
  if (roomId && (t === "message" || t === "mention" || t === "reply")) return `room:${roomId}`;
  if (t === "task" || t === "task_assigned" || t === "task_updated" || t === "task_overdue") {
    return targetId ? `tasks:${targetId}` : "tasks";
  }
  if (t === "calendar" || t === "calendar_event" || t === "competition" || t === "competition_reminder") {
    return targetId ? `calendar:${targetId}` : "calendar";
  }
  if (t === "inventory" || t === "low_stock") return "inventory";
  if (t === "team_invite_received" || t === "team_invite") return targetId ? `teams:invite:${targetId}` : "teams";
  if (t === "member_pending" || t === "member_appeal") return "admin:approvals";
  if (t === "team_application_pending" || t === "team_appeal") return "admin:applications";
  if (t === "system") return "system";
  if (t === "announcement" || t === "broadcast") return "announcements";
  return "notifications";
}
