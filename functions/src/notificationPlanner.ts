export const FIRESTORE_DATABASE_ID = "ai-studio-android-blacksea-27125b24-558f-4010-a33d-dc3c32b154ad";
export const PLATFORM_MAIN_TEAM_ID = "blacksea_robotics";
export const PLATFORM_FOUNDER_EMAIL = "filim3290@gmail.com";

export interface TeamMembershipRecord {
  userId: string;
  teamId: string;
  subTeam?: string;
  role?: string;
  roles?: string[];
  status?: string;
  isTeamAdmin?: boolean;
}

export interface NotificationRecord {
  id: string;
  teamId?: string;
  teamName?: string;
  title?: string;
  message?: string;
  type?: string;
  targetId?: string;
  roomId?: string;
  targetSubTeam?: string;
  recipientUserId?: string;
  actorId?: string;
  createdAtMs?: number;
}

export interface TokenEntry {
  uid: string;
  tokenDocId: string;
  token: string;
}

export interface GroupedTokenEntry {
  token: string;
  targetUids: string[];
  refs: Array<{ uid: string; tokenDocId: string }>;
}

export interface AppUpdateDocLike {
  versionCode?: number;
  versionName?: string;
  tagName?: string;
  title?: string;
  apkDownloadUrl?: string;
}

export interface ReminderTaskRecord {
  id: string;
  teamId: string;
  title: string;
  subTeam?: string;
  status?: string;
  assignedToId?: string;
  assigneeIds?: string[];
  dueDateMs?: number;
}

export interface ReminderCalendarEventRecord {
  id: string;
  teamId: string;
  title: string;
  subTeam?: string;
  dateTimeMs?: number;
  reminderEnabled?: boolean;
}

export interface ReminderCompetitionRecord {
  id: string;
  teamId: string;
  name: string;
  deadlineMs?: number;
  competitionDateMs?: number;
}

export interface ReminderCandidate {
  dedupeKey: string;
  teamId: string;
  type: string;
  title: string;
  body: string;
  recipientUserId: string;
  targetSubTeam: string;
  roomId: string;
}

const MANAGER_ROLES = new Set([
  "Yönetici",
  "Okul Yöneticisi",
  "Takım Kaptanı",
  "Yetkili Öğretmen"
]);

const UNREGISTERED_FCM_ERROR_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token"
]);

export function isActiveStatus(status: string | undefined): boolean {
  const clean = (status ?? "").trim().toLowerCase();
  return clean === "active" || clean === "approved";
}

export function isManagerMembership(m: TeamMembershipRecord): boolean {
  if (!isActiveStatus(m.status)) return false;
  if (m.isTeamAdmin === true) return true;
  if (m.role && MANAGER_ROLES.has(m.role.trim())) return true;
  if (Array.isArray(m.roles) && m.roles.some((r) => MANAGER_ROLES.has(String(r).trim()))) {
    return true;
  }
  return false;
}

export function normalizeSubTeam(raw: string | undefined): string {
  return (raw ?? "").trim().toLowerCase();
}

export function isBroadcastSubTeam(subTeam: string | undefined): boolean {
  const clean = normalizeSubTeam(subTeam);
  return (
    clean === "" ||
    clean === "all" ||
    clean === "genel" ||
    clean === "tüm takım" ||
    clean === "tum takim"
  );
}

function isManagementSubTeam(subTeam: string | undefined): boolean {
  const clean = normalizeSubTeam(subTeam);
  return (
    clean.includes("yönetim") ||
    clean.includes("yonetim") ||
    clean.includes("management")
  );
}

function doesMemberMatchRoom(roomId: string | undefined, m: TeamMembershipRecord): boolean {
  const room = normalizeSubTeam(roomId);
  if (!room || room === "general" || room === "genel") return true;
  if (isManagerMembership(m) || isManagementSubTeam(m.subTeam)) return true;
  const sub = normalizeSubTeam(m.subTeam);
  if (room === "software") return sub.includes("yazılım") || sub.includes("yazilim") || sub.includes("software");
  if (room === "mechanic") return sub.includes("mekanik") || sub.includes("mechanic");
  if (room === "pr") return sub.includes("pr") || sub.includes("medya") || sub.includes("sosyal");
  return true;
}

/**
 * Resolves exact recipient UIDs strictly bounded to the notification's team memberships.
 * Cross-team delivery is never permitted unless notification teamId is "platform" / "platform_admin"
 * or notification type is an app-wide "update".
 */
export function resolveTeamNotificationRecipients(
  notif: NotificationRecord,
  teamMemberships: TeamMembershipRecord[],
  platformAdminUids: string[] = []
): string[] {
  const teamId = (notif.teamId ?? PLATFORM_MAIN_TEAM_ID).trim() || PLATFORM_MAIN_TEAM_ID;
  const recipient = (notif.recipientUserId ?? "all").trim() || "all";
  const actorId = (notif.actorId ?? "").trim();
  const targetId = (notif.targetId ?? "").trim();
  const type = (notif.type ?? "info").trim().toLowerCase();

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
    const allowPendingSelfDecision =
      type === "approval" ||
      type === "team_approval" ||
      type === "member_approved" ||
      type === "member_rejected" ||
      type === "support" ||
      type === "support_reply";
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
    const isKnownMember = sameTeamMembers.some(
      (m) => m.userId === recipient && (allowPendingSelfDecision || isActiveStatus(m.status))
    );
    if (isKnownMember) {
      return [recipient];
    }
    return activeMembers.some((m) => m.userId === recipient) ? [recipient] : [];
  }

  const targetSub = notif.targetSubTeam ?? "";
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

/**
 * Groups FCM token documents by physical device token while preserving ALL matching
 * recipient UIDs sharing that device (Instagram-style multi-account push delivery).
 */
export function groupTokensByToken(entries: TokenEntry[]): GroupedTokenEntry[] {
  const byToken = new Map<string, GroupedTokenEntry>();
  for (const entry of entries) {
    const cleanToken = (entry.token ?? "").trim();
    const cleanUid = (entry.uid ?? "").trim();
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

export function buildNotificationDataPayload(notif: NotificationRecord): Record<string, string> {
  const type = (notif.type ?? "info").trim() || "info";
  const teamId = (notif.teamId ?? PLATFORM_MAIN_TEAM_ID).trim() || PLATFORM_MAIN_TEAM_ID;
  const roomId = (notif.roomId ?? "").trim();
  const title = (notif.title ?? "BlackSea Robotics").trim() || "BlackSea Robotics";
  const body = (notif.message ?? "").trim();
  const targetSubTeam = (notif.targetSubTeam ?? "").trim();

  let deepLinkTarget = "notifications";
  if (type === "update") deepLinkTarget = "update_dialog";
  else if (roomId) deepLinkTarget = `room:${roomId}`;
  else if (type === "task") deepLinkTarget = "tasks";
  else if (type === "calendar" || type === "competition") deepLinkTarget = "calendar";
  else if (type === "inventory") deepLinkTarget = "inventory";
  else if (type === "approval" || type === "team_approval" || type === "member_pending") deepLinkTarget = "admin";
  else if (type === "announcement" || type === "broadcast") deepLinkTarget = "announcements";

  return {
    notifId: String(notif.id || ""),
    type,
    teamId,
    teamName: String(notif.teamName || ""),
    roomId,
    targetId: String(notif.targetId || ""),
    targetSubTeam,
    title,
    body,
    deepLinkTarget,
    openUpdateDialog: type === "update" ? "true" : "false"
  };
}

export function buildFcmDataForTargetUids(
  baseData: Record<string, string>,
  targetUids: string[],
  channelId: string
): Record<string, string> {
  const cleanUids = Array.from(new Set(targetUids.map((u) => u.trim()).filter(Boolean)));
  return {
    ...baseData,
    notif_id: baseData.notifId,
    notif_type: baseData.type,
    notif_room_id: baseData.roomId,
    notif_team_id: baseData.teamId,
    channel_id: channelId,
    target_uid: cleanUids.length === 1 ? cleanUids[0] : "",
    target_uids: cleanUids.join(","),
    open_update_dialog: baseData.openUpdateDialog
  };
}

/**
 * Determines whether a write to app_config/latest_update represents a genuinely new release
 * that should trigger an instant FCM update notification.
 */
export function shouldSendAppUpdatePush(
  before: AppUpdateDocLike | undefined,
  after: AppUpdateDocLike | undefined
): { shouldSend: boolean; dedupeKey: string; versionName: string; versionCode: number } {
  const nextVersionName = String(after?.versionName ?? "").trim();
  const nextVersionCode = Number(after?.versionCode ?? 0) || 0;
  const nextUrl = String(after?.apkDownloadUrl ?? "").trim();
  if (!nextVersionName || !nextUrl.startsWith("https://")) {
    return { shouldSend: false, dedupeKey: "", versionName: nextVersionName, versionCode: nextVersionCode };
  }
  const prevVersionName = String(before?.versionName ?? "").trim();
  const prevVersionCode = Number(before?.versionCode ?? 0) || 0;
  const changed = nextVersionCode !== prevVersionCode || nextVersionName !== prevVersionName;
  if (!changed) {
    return { shouldSend: false, dedupeKey: "", versionName: nextVersionName, versionCode: nextVersionCode };
  }
  const dedupeKey = `app_update_${nextVersionCode}_${nextVersionName}`;
  return { shouldSend: true, dedupeKey, versionName: nextVersionName, versionCode: nextVersionCode };
}

export function isInvalidFcmErrorCode(code: string | undefined): boolean {
  if (!code) return false;
  return UNREGISTERED_FCM_ERROR_CODES.has(code.trim());
}

export function formatUtcDateBucket(nowMs: number): string {
  const d = new Date(nowMs);
  const y = d.getUTCFullYear();
  const m = String(d.getUTCMonth() + 1).padStart(2, "0");
  const day = String(d.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

/**
 * Computes due-soon, overdue, calendar, and competition reminder notifications for a single team.
 */
export function evaluateScheduledReminders(params: {
  teamId: string;
  nowMs: number;
  tasks: ReminderTaskRecord[];
  calendarEvents: ReminderCalendarEventRecord[];
  competitions: ReminderCompetitionRecord[];
}): ReminderCandidate[] {
  const { teamId, nowMs, tasks, calendarEvents, competitions } = params;
  const dateBucket = formatUtcDateBucket(nowMs);
  const oneDayMs = 24 * 60 * 60 * 1000;
  const twoDaysMs = 48 * 60 * 60 * 1000;
  const threeDaysMs = 72 * 60 * 60 * 1000;
  const candidates: ReminderCandidate[] = [];

  for (const task of tasks) {
    const status = (task.status ?? "todo").trim().toLowerCase();
    if (status === "done" || status === "cancelled") continue;
    const dueMs = task.dueDateMs ?? 0;
    if (dueMs <= 0) continue;

    const assignees = Array.from(
      new Set([
        ...(Array.isArray(task.assigneeIds) ? task.assigneeIds : []),
        ...(task.assignedToId ? [task.assignedToId] : [])
      ].filter(Boolean))
    );

    if (dueMs > nowMs && dueMs - nowMs <= oneDayMs) {
      if (assignees.length > 0) {
        for (const uid of assignees) {
          candidates.push({
            dedupeKey: `task_due_24h_${teamId}_${task.id}_${uid}_${dateBucket}`,
            teamId,
            type: "task",
            title: "Görev Son Tarihi Yaklaşıyor",
            body: `"${task.title}" görevinin teslim tarihi 24 saat içinde.`,
            recipientUserId: uid,
            targetSubTeam: task.subTeam ?? "",
            roomId: ""
          });
        }
      } else {
        candidates.push({
          dedupeKey: `task_due_24h_${teamId}_${task.id}_sub_${dateBucket}`,
          teamId,
          type: "task",
          title: "Görev Son Tarihi Yaklaşıyor",
          body: `"${task.title}" görevinin teslim tarihi 24 saat içinde.`,
          recipientUserId: "all",
          targetSubTeam: task.subTeam ?? "",
          roomId: ""
        });
      }
    } else if (dueMs < nowMs && nowMs - dueMs <= twoDaysMs) {
      candidates.push({
        dedupeKey: `task_overdue_${teamId}_${task.id}_${dateBucket}`,
        teamId,
        type: "task",
        title: "Geciken Görev Hatırlatması",
        body: `"${task.title}" görevinin planlanan son tarihi geçti.`,
        recipientUserId: assignees.length === 1 ? assignees[0] : "managers",
        targetSubTeam: task.subTeam ?? "",
        roomId: ""
      });
    }
  }

  for (const ev of calendarEvents) {
    if (ev.reminderEnabled === false) continue;
    const evMs = ev.dateTimeMs ?? 0;
    if (evMs > nowMs && evMs - nowMs <= oneDayMs) {
      candidates.push({
        dedupeKey: `cal_24h_${teamId}_${ev.id}_${dateBucket}`,
        teamId,
        type: "calendar",
        title: "Yaklaşan Takım Etkinliği",
        body: `"${ev.title}" etkinliği 24 saat içinde başlıyor.`,
        recipientUserId: "all",
        targetSubTeam: ev.subTeam ?? "",
        roomId: ""
      });
    }
  }

  for (const comp of competitions) {
    const targetMs = comp.competitionDateMs || comp.deadlineMs || 0;
    if (targetMs > nowMs && targetMs - nowMs <= threeDaysMs) {
      candidates.push({
        dedupeKey: `comp_72h_${teamId}_${comp.id}_${dateBucket}`,
        teamId,
        type: "competition",
        title: "Yaklaşan Yarışma / Son Başvuru",
        body: `"${comp.name}" için son 3 gün içerisindesiniz.`,
        recipientUserId: "all",
        targetSubTeam: "",
        roomId: ""
      });
    }
  }

  return candidates;
}
