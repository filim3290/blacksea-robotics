const test = require("node:test");
const assert = require("node:assert/strict");
const path = require("node:path");
const fs = require("node:fs");

const libPath = path.join(__dirname, "..", "lib", "notificationPlanner.js");
const srcPath = path.join(__dirname, "..", "src", "notificationPlanner.ts");
let notificationPlannerModule;
if (fs.existsSync(libPath)) {
  notificationPlannerModule = require(libPath);
} else {
  try {
    notificationPlannerModule = require(srcPath);
  } catch (err) {
    throw new Error(
      `Compiled notificationPlanner.js missing at ${libPath}. Run 'npm run build' in functions/ first. (${err.message})`
    );
  }
}

const {
  resolveTeamNotificationRecipients,
  groupTokensByToken,
  buildFcmDataForTargetUids,
  buildNotificationDataPayload,
  shouldSendAppUpdatePush,
  isInvalidFcmErrorCode,
  evaluateScheduledReminders
} = notificationPlannerModule;

test("resolveTeamNotificationRecipients isolates members strictly to notif.teamId and excludes actor", () => {
  const memberships = [
    { userId: "u_a1", teamId: "team_a", subTeam: "Yazılım", role: "Takım Üyesi", status: "active", isTeamAdmin: false },
    { userId: "u_a2", teamId: "team_a", subTeam: "Mekanik", role: "Takım Üyesi", status: "active", isTeamAdmin: false },
    { userId: "u_amgr", teamId: "team_a", subTeam: "Yönetim", role: "Takım Kaptanı", status: "active", isTeamAdmin: true },
    { userId: "u_apend", teamId: "team_a", subTeam: "Yazılım", role: "Takım Üyesi", status: "pending", isTeamAdmin: false },
    { userId: "u_b1", teamId: "team_b", subTeam: "Yazılım", role: "Takım Kaptanı", status: "active", isTeamAdmin: true }
  ];

  // Sub-team broadcast in team_a reaches only active Yazılım members excluding actor, NEVER team_b or pending
  const subTeamRecipients = resolveTeamNotificationRecipients(
    {
      id: "n1",
      teamId: "team_a",
      type: "message",
      targetSubTeam: "Yazılım",
      recipientUserId: "all",
      actorId: "u_amgr"
    },
    memberships
  );
  assert.deepEqual(subTeamRecipients, ["u_a1"]);

  // Managers target in team_a excludes team_b captain and regular members
  const managerRecipients = resolveTeamNotificationRecipients(
    {
      id: "n2",
      teamId: "team_a",
      type: "approval",
      recipientUserId: "managers",
      actorId: "u_a1"
    },
    memberships
  );
  assert.deepEqual(managerRecipients, ["u_amgr"]);

  // Direct cross-team spoof is blocked (requesting team_b user from team_a notif)
  const crossTeamAttempt = resolveTeamNotificationRecipients(
    {
      id: "n3",
      teamId: "team_a",
      type: "message",
      recipientUserId: "u_b1"
    },
    memberships
  );
  assert.deepEqual(crossTeamAttempt, []);

  // Personal approval decision can reach newly approved or pending applicant inside same team
  const approvalSelf = resolveTeamNotificationRecipients(
    {
      id: "n4",
      teamId: "team_a",
      type: "approval",
      recipientUserId: "u_apend"
    },
    memberships
  );
  assert.deepEqual(approvalSelf, ["u_apend"]);
});

test("buildNotificationDataPayload maps deep-link targets cleanly", () => {
  const roomPayload = buildNotificationDataPayload({
    id: "n10",
    teamId: "team_a",
    type: "message",
    roomId: "software",
    title: "Yazılım",
    message: "PID tuned"
  });
  assert.equal(roomPayload.deepLinkTarget, "room:software");
  assert.equal(roomPayload.openUpdateDialog, "false");

  const updatePayload = buildNotificationDataPayload({
    id: "n11",
    teamId: "platform",
    type: "update",
    title: "Yeni Sürüm",
    message: "v1.0.13 yayında"
  });
  assert.equal(updatePayload.deepLinkTarget, "update_dialog");
  assert.equal(updatePayload.openUpdateDialog, "true");
});

test("isInvalidFcmErrorCode identifies unregistered/invalid tokens for cleanup", () => {
  assert.equal(isInvalidFcmErrorCode("messaging/registration-token-not-registered"), true);
  assert.equal(isInvalidFcmErrorCode("messaging/invalid-registration-token"), true);
  assert.equal(isInvalidFcmErrorCode("messaging/internal-error"), false);
});

test("evaluateScheduledReminders detects due-soon tasks, overdue tasks, calendar events, and competitions", () => {
  const now = Date.UTC(2026, 4, 10, 12, 0, 0);
  const candidates = evaluateScheduledReminders({
    teamId: "team_a",
    nowMs: now,
    tasks: [
      {
        id: "t_due",
        teamId: "team_a",
        title: "Sürücü testi",
        status: "in_progress",
        assignedToId: "u_a1",
        dueDateMs: now + 4 * 3600 * 1000
      },
      {
        id: "t_done",
        teamId: "team_a",
        title: "Biten görev",
        status: "done",
        assignedToId: "u_a1",
        dueDateMs: now + 2 * 3600 * 1000
      },
      {
        id: "t_late",
        teamId: "team_a",
        title: "CAD kontrolü",
        status: "todo",
        assignedToId: "u_a2",
        dueDateMs: now - 6 * 3600 * 1000
      }
    ],
    calendarEvents: [
      {
        id: "ev1",
        teamId: "team_a",
        title: "Atölye Toplantısı",
        subTeam: "Genel",
        dateTimeMs: now + 6 * 3600 * 1000,
        reminderEnabled: true
      }
    ],
    competitions: [
      {
        id: "comp1",
        teamId: "team_a",
        name: "TEKNOFEST Samsun",
        competitionDateMs: now + 48 * 3600 * 1000
      }
    ]
  });

  assert.equal(candidates.length, 4);
  assert.ok(candidates.some((c) => c.type === "task" && c.recipientUserId === "u_a1"));
  assert.ok(candidates.some((c) => c.type === "task" && c.recipientUserId === "u_a2"));
  assert.ok(candidates.some((c) => c.type === "calendar" && c.recipientUserId === "all"));
  assert.ok(candidates.some((c) => c.type === "competition"));
});

test("resolveTeamNotificationRecipients filters message rooms when targetSubTeam is blank and excludes new_member target", () => {
  const memberships = [
    { userId: "u_sw", teamId: "team_a", subTeam: "Yazılım Ekibi", role: "Takım Üyesi", status: "active", isTeamAdmin: false },
    { userId: "u_mech", teamId: "team_a", subTeam: "Mekanik Ekibi", role: "Takım Üyesi", status: "active", isTeamAdmin: false },
    { userId: "u_mgr", teamId: "team_a", subTeam: "Genel Yönetim", role: "Takım Kaptanı", status: "active", isTeamAdmin: true }
  ];

  const swRoom = resolveTeamNotificationRecipients(
    {
      id: "m_sw",
      teamId: "team_a",
      type: "message",
      roomId: "software",
      recipientUserId: "all",
      actorId: "u_mech"
    },
    memberships
  );
  assert.deepEqual(swRoom.sort(), ["u_mgr", "u_sw"]);

  const joined = resolveTeamNotificationRecipients(
    {
      id: "nm_1",
      teamId: "team_a",
      type: "new_member",
      targetId: "u_sw",
      recipientUserId: "all",
      actorId: "u_mgr"
    },
    memberships
  );
  assert.deepEqual(joined, ["u_mech"]);

  const invite = resolveTeamNotificationRecipients(
    {
      id: "inv_1",
      teamId: "team_a",
      type: "team_invite_received",
      targetId: "invite_doc_1",
      recipientUserId: "outsider_uid",
      actorId: "u_mgr"
    },
    memberships
  );
  assert.deepEqual(invite, ["outsider_uid"]);

  const teamApproved = resolveTeamNotificationRecipients(
    {
      id: "app_1",
      teamId: "team_new",
      type: "team_application_approved",
      targetId: "team_new",
      recipientUserId: "founder_uid",
      actorId: "platform_admin"
    },
    []
  );
  assert.deepEqual(teamApproved, ["founder_uid"]);
});

test("groupTokensByToken preserves all UIDs sharing a physical device token and builds target_uids payload", () => {
  const shared = "fcm_token_device_1234567890_shared";
  const other = "fcm_token_device_0987654321_other";
  const groups = groupTokensByToken([
    { uid: "u_1", tokenDocId: "dev_a", token: shared },
    { uid: "u_2", tokenDocId: "dev_a", token: shared },
    { uid: "u_3", tokenDocId: "dev_b", token: other }
  ]);

  assert.equal(groups.length, 2);
  assert.deepEqual(groups[0].targetUids, ["u_1", "u_2"]);
  assert.equal(groups[0].refs.length, 2);

  const sharedData = buildFcmDataForTargetUids(
    buildNotificationDataPayload({ id: "n1", teamId: "team_a", type: "message", roomId: "general", title: "Test", message: "Selam" }),
    groups[0].targetUids,
    "bsr_chat_messages_v3"
  );
  assert.equal(sharedData.target_uid, "");
  assert.equal(sharedData.target_uids, "u_1,u_2");
  assert.equal(sharedData.notif_room_id, "general");

  const singleData = buildFcmDataForTargetUids(
    buildNotificationDataPayload({ id: "n2", teamId: "team_a", type: "message", roomId: "software", title: "Test", message: "Hi" }),
    groups[1].targetUids,
    "bsr_chat_messages_v3"
  );
  assert.equal(singleData.target_uid, "u_3");
  assert.equal(singleData.target_uids, "u_3");
});

test("shouldSendAppUpdatePush triggers only when versionCode or versionName advances with https APK URL", () => {
  assert.equal(
    shouldSendAppUpdatePush(
      { versionCode: 13, versionName: "1.0.12", apkDownloadUrl: "https://example.com/a.apk" },
      { versionCode: 13, versionName: "1.0.12", apkDownloadUrl: "https://example.com/a.apk" }
    ).shouldSend,
    false
  );
  const next = shouldSendAppUpdatePush(
    { versionCode: 13, versionName: "1.0.12", apkDownloadUrl: "https://example.com/a.apk" },
    { versionCode: 14, versionName: "1.0.13", apkDownloadUrl: "https://example.com/b.apk" }
  );
  assert.equal(next.shouldSend, true);
  assert.equal(next.dedupeKey, "app_update_14_1.0.13");
});

const authLibPath = path.join(__dirname, "..", "lib", "notificationAuth.js");
const authSrcPath = path.join(__dirname, "..", "src", "notificationAuth.ts");
const notificationAuthModule = fs.existsSync(authLibPath) ? require(authLibPath) : require(authSrcPath);
const {
  authorizeManagedNotification,
  isNotificationEnabledForUserSettings,
  evaluateRateLimit,
  isValidDeepLink
} = notificationAuthModule;

test("authorizeManagedNotification enforces admin, captain, teacher, and regular user role matrix", () => {
  const admin = { uid: "adm", isPlatformAdmin: true, isAuthorizedTeacher: false, managedTeamIds: [], authorizedTeamIds: [] };
  const captain = { uid: "cap", isPlatformAdmin: false, isAuthorizedTeacher: false, managedTeamIds: ["team_a"], authorizedTeamIds: ["team_a"] };
  const teacher = { uid: "tch", isPlatformAdmin: false, isAuthorizedTeacher: true, managedTeamIds: [], authorizedTeamIds: ["team_a"], teacherReachableUserIds: ["u_in_a"] };
  const member = { uid: "mem", isPlatformAdmin: false, isAuthorizedTeacher: false, managedTeamIds: [], authorizedTeamIds: [] };

  // Admin can send broadcast & system alerts
  assert.equal(authorizeManagedNotification(admin, { title: "Bakım", body: "Planlı bakım", type: "system", targetType: "all" }).allowed, true);
  assert.equal(authorizeManagedNotification(admin, { title: "Özel", body: "Selam", type: "announcement", targetType: "user", targetId: "u1" }).allowed, true);

  // Captain can send ONLY to own team, blocked from all/other team/system
  assert.equal(authorizeManagedNotification(captain, { title: "Toplantı", body: "15:00 atölye", type: "announcement", targetType: "team", targetId: "team_a" }).allowed, true);
  assert.equal(authorizeManagedNotification(captain, { title: "Spam", body: "Cross team", type: "announcement", targetType: "team", targetId: "team_b" }).statusCode, 403);
  assert.equal(authorizeManagedNotification(captain, { title: "All", body: "Global", type: "announcement", targetType: "all" }).statusCode, 403);
  assert.equal(authorizeManagedNotification(captain, { title: "Sys", body: "System", type: "system", targetType: "team", targetId: "team_a" }).statusCode, 403);

  // Teacher can notify authorized team & member in that team, blocked from others/system
  assert.equal(authorizeManagedNotification(teacher, { title: "Ders", body: "Atölye saati", type: "team_notification", targetType: "team", targetId: "team_a" }).allowed, true);
  assert.equal(authorizeManagedNotification(teacher, { title: "Not", body: "Kontrol et", type: "team_notification", targetType: "user", targetId: "u_in_a" }).allowed, true);
  assert.equal(authorizeManagedNotification(teacher, { title: "Yabancı", body: "Olmaz", type: "team_notification", targetType: "user", targetId: "u_other" }).statusCode, 403);
  assert.equal(authorizeManagedNotification(teacher, { title: "Sistem", body: "Olmaz", type: "system", targetType: "all" }).statusCode, 403);

  // Regular user cannot send notifications at all
  assert.equal(authorizeManagedNotification(member, { title: "Test", body: "Yetkisiz", type: "announcement", targetType: "team", targetId: "team_a" }).statusCode, 403);
});

test("isValidDeepLink blocks external phishing/script URLs and allows safe internal targets", () => {
  assert.equal(isValidDeepLink("tasks:abc_123"), true);
  assert.equal(isValidDeepLink("room:software"), true);
  assert.equal(isValidDeepLink("javascript:alert(1)"), false);
  assert.equal(isValidDeepLink("https://evil.example"), false);
});

test("evaluateRateLimit throttles excessive notification dispatches per minute", () => {
  const now = 1_700_000_000_000;
  const tenRecent = Array.from({ length: 10 }, (_, i) => now - i * 1000);
  const capRes = evaluateRateLimit(tenRecent, now, false);
  assert.equal(capRes.allowed, false);
  assert.ok(capRes.retryAfterSeconds >= 1);

  const admRes = evaluateRateLimit(tenRecent, now, true);
  assert.equal(admRes.allowed, true);
});

test("isNotificationEnabledForUserSettings respects user category toggles while keeping mandatory alerts enabled", () => {
  const muted = {
    announcements: false,
    teamNotifications: false,
    taskNotifications: false,
    eventNotifications: false,
    systemNotifications: false,
    chatNotifications: false
  };
  assert.equal(isNotificationEnabledForUserSettings(muted, "announcement"), false);
  assert.equal(isNotificationEnabledForUserSettings(muted, "task_assigned"), false);
  assert.equal(isNotificationEnabledForUserSettings(muted, "calendar_event"), false);
  assert.equal(isNotificationEnabledForUserSettings(muted, "system"), false);
  assert.equal(isNotificationEnabledForUserSettings(muted, "member_approved"), true);
  assert.equal(isNotificationEnabledForUserSettings(muted, "team_suspended"), true);
  assert.equal(isNotificationEnabledForUserSettings(muted, "access_revoked"), true);
});


