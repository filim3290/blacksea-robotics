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
  buildNotificationDataPayload,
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
