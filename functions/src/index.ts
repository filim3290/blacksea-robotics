import { getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { getMessaging, Message } from "firebase-admin/messaging";
import { getStorage } from "firebase-admin/storage";
import { onDocumentCreated, onDocumentUpdated, onDocumentWritten } from "firebase-functions/v2/firestore";
import { onRequest } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions";
import {
  buildConfidentialUgcReportAlertPayload,
  collectAffectedTeamIdsForDeletedUser,
  collectOwnedStorageObjectNamesPaginated,
  extractBearerToken
} from "./accountDeletion";
import {
  FIRESTORE_DATABASE_ID,
  GroupedTokenEntry,
  NotificationRecord,
  PLATFORM_FOUNDER_EMAIL,
  PLATFORM_MAIN_TEAM_ID,
  TeamMembershipRecord,
  TokenEntry,
  buildFcmDataForTargetUids,
  buildNotificationDataPayload,
  evaluateScheduledReminders,
  groupTokensByToken,
  isInvalidFcmErrorCode,
  resolveTeamNotificationRecipients,
  shouldSendAppUpdatePush
} from "./notificationPlanner";

const app = getApps().length > 0 ? getApps()[0] : initializeApp();
const auth = getAuth(app);
const db = getFirestore(app, FIRESTORE_DATABASE_ID);
const messaging = getMessaging(app);
const storage = getStorage(app);

const CHANNEL_TEAM = "bsr_team_notifications";
const CHANNEL_MESSAGES = "bsr_chat_messages_v3";
const CHANNEL_ANNOUNCEMENTS = "bsr_announcements";
const CHANNEL_UPDATES = "bsr_updates";

function resolveAndroidChannelId(typeRaw: string): string {
  const t = typeRaw.trim().toLowerCase();
  if (t === "message" || t === "mention" || t === "reply") return CHANNEL_MESSAGES;
  if (t === "announcement" || t === "broadcast") return CHANNEL_ANNOUNCEMENTS;
  if (t === "update") return CHANNEL_UPDATES;
  return CHANNEL_TEAM;
}

async function claimDedupeKey(dedupeKey: string, metadata: Record<string, unknown> = {}): Promise<boolean> {
  const cleanKey = dedupeKey.replace(/[^a-zA-Z0-9_\-:.]/g, "_").slice(0, 120);
  const ref = db.collection("fcm_dispatch_dedupe").doc(cleanKey);
  try {
    const claimed = await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (snap.exists) {
        return false;
      }
      tx.set(ref, {
        ...metadata,
        dispatchedAt: FieldValue.serverTimestamp(),
        createdAtMs: Date.now()
      });
      return true;
    });
    return claimed;
  } catch (err) {
    logger.warn("Dedupe transaction failed", { cleanKey, err });
    return false;
  }
}

async function getPlatformAdminUids(): Promise<string[]> {
  try {
    const [adminsSnap, founderSnap] = await Promise.all([
      db.collection("users").where("isPlatformAdmin", "==", true).get(),
      db.collection("users").where("email", "==", PLATFORM_FOUNDER_EMAIL).get()
    ]);
    const uids = new Set<string>();
    adminsSnap.forEach((doc) => uids.add(doc.id));
    founderSnap.forEach((doc) => uids.add(doc.id));
    return Array.from(uids);
  } catch (err) {
    logger.warn("Failed loading platform admins", err);
    return [];
  }
}

async function getTeamMemberships(teamId: string): Promise<TeamMembershipRecord[]> {
  const snap = await db.collection("team_memberships").where("teamId", "==", teamId).get();
  return snap.docs.map((doc) => {
    const d = doc.data();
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

async function collectGroupedTokensForUsers(uids: string[]): Promise<GroupedTokenEntry[]> {
  if (uids.length === 0) return [];
  const uniqueUids = Array.from(new Set(uids.filter(Boolean)));
  const rawEntries: TokenEntry[] = [];

  for (let i = 0; i < uniqueUids.length; i += 25) {
    const chunk = uniqueUids.slice(i, i + 25);
    const results = await Promise.all(
      chunk.map((uid) => db.collection("users").doc(uid).collection("fcm_tokens").get())
    );
    results.forEach((snap, idx) => {
      const uid = chunk[idx];
      snap.docs.forEach((doc) => {
        const token = String(doc.data().token || "").trim();
        if (token.length >= 20) {
          rawEntries.push({ uid, tokenDocId: doc.id, token });
        }
      });
    });
  }
  return groupTokensByToken(rawEntries);
}

async function collectAllUpdateTokenGroups(): Promise<GroupedTokenEntry[]> {
  const rawEntries: TokenEntry[] = [];
  const snap = await db.collectionGroup("fcm_tokens").get();
  snap.docs.forEach((doc) => {
    const token = String(doc.data().token || "").trim();
    const uid = String(doc.data().userId || doc.ref.parent.parent?.id || "").trim();
    if (uid && token.length >= 20) {
      rawEntries.push({ uid, tokenDocId: doc.id, token });
    }
  });
  return groupTokensByToken(rawEntries);
}

/**
 * Sends high-priority data-only FCM messages per physical device token so Android always
 * invokes BlackseaFirebaseMessagingService.onMessageReceived (even when backgrounded) for:
 *  - multi-account [accountLabel] prefixing & unread badge increments
 *  - active-room suppression for the exact active UID
 *  - deduplication with in-app Firestore notification listeners
 */
async function sendGroupedDataMessagesAndPrune(
  notif: NotificationRecord,
  groups: GroupedTokenEntry[]
): Promise<{ sentCount: number; prunedCount: number }> {
  if (groups.length === 0) return { sentCount: 0, prunedCount: 0 };

  const baseData = buildNotificationDataPayload(notif);
  const channelId = resolveAndroidChannelId(baseData.type);
  const isUpdate = baseData.type.toLowerCase() === "update";

  let sentCount = 0;
  let prunedCount = 0;

  for (let i = 0; i < groups.length; i += 500) {
    const batch = groups.slice(i, i + 500);
    const messages: Message[] = batch.map((group) => ({
      token: group.token,
      data: buildFcmDataForTargetUids(baseData, isUpdate ? [] : group.targetUids, channelId),
      android: {
        priority: "high",
        ttl: isUpdate ? 7 * 24 * 60 * 60 * 1000 : 24 * 60 * 60 * 1000,
        collapseKey: isUpdate
          ? "bsr_app_update"
          : (baseData.roomId ? `${baseData.teamId}_${baseData.roomId}`.slice(0, 64) : undefined)
      }
    }));

    try {
      const response = await messaging.sendEach(messages);
      sentCount += response.successCount;

      const deletePromises: Promise<unknown>[] = [];
      response.responses.forEach((res, idx) => {
        if (!res.success && isInvalidFcmErrorCode(res.error?.code)) {
          const deadGroup = batch[idx];
          for (const ref of deadGroup.refs) {
            prunedCount += 1;
            deletePromises.push(
              db.collection("users").doc(ref.uid).collection("fcm_tokens").doc(ref.tokenDocId).delete()
            );
          }
        }
      });
      if (deletePromises.length > 0) {
        await Promise.allSettled(deletePromises);
      }
    } catch (err) {
      logger.error("FCM sendEach error", { notifId: notif.id, err });
    }
  }

  return { sentCount, prunedCount };
}

async function dispatchNotificationRecord(notif: NotificationRecord, dedupeKey: string): Promise<void> {
  const claimed = await claimDedupeKey(dedupeKey, {
    teamId: notif.teamId || PLATFORM_MAIN_TEAM_ID,
    type: notif.type || "info"
  });
  if (!claimed) {
    return;
  }

  const type = (notif.type || "info").trim().toLowerCase();
  const teamId = (notif.teamId || PLATFORM_MAIN_TEAM_ID).trim() || PLATFORM_MAIN_TEAM_ID;

  let groups: GroupedTokenEntry[] = [];
  if (type === "update") {
    groups = await collectAllUpdateTokenGroups();
  } else {
    const recipient = (notif.recipientUserId || "all").trim();
    const needsAdmins = teamId === "platform_admin" || recipient === "platform_admins";
    const [memberships, adminUids] = await Promise.all([
      teamId === "platform" || teamId === "platform_admin"
        ? Promise.resolve([])
        : getTeamMemberships(teamId),
      needsAdmins ? getPlatformAdminUids() : Promise.resolve([])
    ]);

    const targetUids = resolveTeamNotificationRecipients(notif, memberships, adminUids);
    groups = await collectGroupedTokensForUsers(targetUids);
  }

  if (groups.length === 0) return;

  const { sentCount, prunedCount } = await sendGroupedDataMessagesAndPrune(notif, groups);
  logger.info("Dispatched server FCM data push", {
    notifId: notif.id,
    teamId,
    type,
    devices: groups.length,
    sentCount,
    prunedCount
  });
}

function readNotificationRecordFromDoc(
  id: string,
  teamIdFallback: string,
  data: FirebaseFirestore.DocumentData
): NotificationRecord {
  // Android clients write `targetRoomId` and `senderId`; support both canonical field names.
  const roomId =
    typeof data.roomId === "string" && data.roomId.trim()
      ? data.roomId.trim()
      : (typeof data.targetRoomId === "string" ? data.targetRoomId.trim() : "");
  const actorId =
    typeof data.actorId === "string" && data.actorId.trim()
      ? data.actorId.trim()
      : (typeof data.senderId === "string" ? data.senderId.trim() : "");
  return {
    id,
    teamId: typeof data.teamId === "string" && data.teamId.trim() ? data.teamId.trim() : teamIdFallback,
    teamName: typeof data.teamName === "string" ? data.teamName : "",
    title: typeof data.title === "string" && data.title.trim() ? data.title : "BlackSea Robotics",
    message: typeof data.message === "string" ? data.message : "",
    type: typeof data.type === "string" && data.type.trim() ? data.type : "info",
    targetId: typeof data.targetId === "string" ? data.targetId : "",
    roomId,
    targetSubTeam: typeof data.targetSubTeam === "string" ? data.targetSubTeam : "",
    recipientUserId: typeof data.recipientUserId === "string" && data.recipientUserId.trim() ? data.recipientUserId : "all",
    actorId
  };
}

// =========================================================================
// 1. ROOT & TEAM NOTIFICATIONS + APP UPDATE TRIGGERS
// =========================================================================

export const onRootNotificationCreated = onDocumentCreated(
  {
    document: "notifications/{notificationId}",
    database: FIRESTORE_DATABASE_ID
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const record = readNotificationRecordFromDoc(snap.id, PLATFORM_MAIN_TEAM_ID, snap.data());
    await dispatchNotificationRecord(record, `notif_root_${snap.id}`);
  }
);

export const onTeamNotificationCreated = onDocumentCreated(
  {
    document: "teams/{teamId}/notifications/{notificationId}",
    database: FIRESTORE_DATABASE_ID
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const teamId = event.params.teamId;
    const record = readNotificationRecordFromDoc(snap.id, teamId, snap.data());
    await dispatchNotificationRecord(record, `notif_team_${teamId}_${snap.id}`);
  }
);

export const onLatestUpdateWritten = onDocumentWritten(
  {
    document: "app_config/latest_update",
    database: FIRESTORE_DATABASE_ID
  },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    const check = shouldSendAppUpdatePush(before, after);
    if (!check.shouldSend) return;
    const title = typeof after?.title === "string" && after.title.trim()
      ? after.title.trim()
      : "Yeni Güncelleme Mevcut";
    const body = `Blacksea Robotics için yeni bir sürüm (v${check.versionName}) yayınlandı.`;
    await dispatchNotificationRecord(
      {
        id: check.dedupeKey,
        teamId: "platform",
        teamName: "BlackSea Robotics Platform",
        title,
        message: body,
        type: "update",
        targetId: `update_v${check.versionName}`,
        recipientUserId: "all"
      },
      check.dedupeKey
    );
  }
);

// =========================================================================
// 2. MEMBERSHIP APPROVAL & DECISION TRIGGERS
// =========================================================================

export const onTeamMembershipUpdated = onDocumentUpdated(
  {
    document: "team_memberships/{membershipId}",
    database: FIRESTORE_DATABASE_ID
  },
  async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!before || !after) return;

    const prevStatus = String(before.status || "").toLowerCase();
    const nextStatus = String(after.status || "").toLowerCase();
    if (prevStatus === nextStatus) return;

    const teamId = String(after.teamId || PLATFORM_MAIN_TEAM_ID);
    const userId = String(after.userId || "");
    if (!userId) return;

    if (prevStatus === "pending" && (nextStatus === "active" || nextStatus === "approved")) {
      await dispatchNotificationRecord(
        {
          id: `mem_approved_${event.params.membershipId}`,
          teamId,
          title: "Takım Başvurunuz Onaylandı",
          message: "Takım çalışma alanına erişiminiz açıldı.",
          type: "approval",
          recipientUserId: userId
        },
        `mem_status_${event.params.membershipId}_active`
      );
    } else if (prevStatus === "pending" && nextStatus === "rejected") {
      await dispatchNotificationRecord(
        {
          id: `mem_rejected_${event.params.membershipId}`,
          teamId,
          title: "Takım Başvurusu Sonuçlandı",
          message: "Takım katılım başvurunuz yöneticiler tarafından reddedildi.",
          type: "approval",
          recipientUserId: userId
        },
        `mem_status_${event.params.membershipId}_rejected`
      );
    }
  }
);

// =========================================================================
// 3. INVENTORY LOW-STOCK TRIGGER
// =========================================================================

export const onInventoryItemUpdated = onDocumentUpdated(
  {
    document: "teams/{teamId}/inventory/{itemId}",
    database: FIRESTORE_DATABASE_ID
  },
  async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!before || !after) return;

    const teamId = event.params.teamId;
    const prevQty = Number(before.quantity ?? 0);
    const nextQty = Number(after.quantity ?? 0);
    const threshold = Number(after.minStockThreshold ?? 0);
    if (threshold <= 0) return;

    // Fire only when stock drops into low-stock threshold
    if (prevQty > threshold && nextQty <= threshold) {
      const name = String(after.name || "Malzeme");
      await dispatchNotificationRecord(
        {
          id: `low_stock_${event.params.itemId}_${Date.now()}`,
          teamId,
          title: "Düşük Stok Uyarısı",
          message: `${name} stoğu kritik seviyeye (${nextQty}) düştü.`,
          type: "inventory",
          recipientUserId: "managers"
        },
        `low_stock_${teamId}_${event.params.itemId}_${nextQty}`
      );
    }
  }
);

// =========================================================================
// 4. SCHEDULED DEADLINE, OVERDUE, CALENDAR & COMPETITION REMINDERS
// =========================================================================

export const onScheduledTeamReminders = onSchedule(
  {
    schedule: "every 60 minutes",
    timeZone: "Europe/Istanbul"
  },
  async () => {
    const nowMs = Date.now();
    const oneDayMs = 24 * 60 * 60 * 1000;
    const threeDaysMs = 72 * 60 * 60 * 1000;

    const teamsSnap = await db.collection("teams").where("status", "==", "approved").get();
    for (const teamDoc of teamsSnap.docs) {
      const teamId = teamDoc.id;
      const [tasksSnap, eventsSnap, compsSnap] = await Promise.all([
        db.collection("teams").doc(teamId).collection("tasks").get(),
        db
          .collection("teams")
          .doc(teamId)
          .collection("calendar_events")
          .where("dateTimeMs", ">", nowMs)
          .where("dateTimeMs", "<=", nowMs + oneDayMs)
          .get(),
        db.collection("teams").doc(teamId).collection("competitions").get()
      ]);

      const tasks = tasksSnap.docs.map((d) => {
        const data = d.data();
        return {
          id: d.id,
          teamId,
          title: String(data.title || "Görev"),
          subTeam: typeof data.subTeam === "string" ? data.subTeam : "",
          status: typeof data.status === "string" ? data.status : "todo",
          assignedToId: typeof data.assignedToId === "string" ? data.assignedToId : "",
          assigneeIds: Array.isArray(data.assigneeIds) ? data.assigneeIds.map(String) : [],
          dueDateMs: Number(data.dueDateMs ?? 0)
        };
      });

      const calendarEvents = eventsSnap.docs.map((d) => {
        const data = d.data();
        return {
          id: d.id,
          teamId,
          title: String(data.title || "Etkinlik"),
          subTeam: typeof data.subTeam === "string" ? data.subTeam : "",
          dateTimeMs: Number(data.dateTimeMs ?? 0),
          reminderEnabled: data.reminderEnabled !== false
        };
      });

      const competitions = compsSnap.docs
        .map((d) => {
          const data = d.data();
          return {
            id: d.id,
            teamId,
            name: String(data.name || "Yarışma"),
            deadlineMs: Number(data.deadlineMs ?? 0),
            competitionDateMs: Number(data.competitionDateMs ?? 0)
          };
        })
        .filter((c) => {
          const target = c.competitionDateMs || c.deadlineMs || 0;
          return target > nowMs && target <= nowMs + threeDaysMs;
        });

      const candidates = evaluateScheduledReminders({
        teamId,
        nowMs,
        tasks,
        calendarEvents,
        competitions
      });

      for (const candidate of candidates) {
        await dispatchNotificationRecord(
          {
            id: candidate.dedupeKey,
            teamId: candidate.teamId,
            title: candidate.title,
            message: candidate.body,
            type: candidate.type,
            recipientUserId: candidate.recipientUserId,
            targetSubTeam: candidate.targetSubTeam,
            roomId: candidate.roomId
          },
          candidate.dedupeKey
        );
      }
    }
  }
);

// =========================================================================
// 5. CONFIDENTIAL UGC REPORT MODERATION ALERT TRIGGER
// =========================================================================

export const onUgcReportCreated = onDocumentCreated(
  {
    document: "ugc_reports/{reportId}",
    database: FIRESTORE_DATABASE_ID
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data();
    const teamId = typeof data.teamId === "string" ? data.teamId : PLATFORM_MAIN_TEAM_ID;
    const targetType = typeof data.targetType === "string" ? data.targetType : "message";
    const reason = typeof data.reason === "string" ? data.reason : "İçerik Bildirimi";

    const alertPayload = buildConfidentialUgcReportAlertPayload({
      reportId: snap.id,
      teamId,
      targetType,
      reason
    });

    await dispatchNotificationRecord(alertPayload, `ugc_report_${snap.id}`);
  }
);

// =========================================================================
// 6. COMPLETE SELF-SERVICE USER ACCOUNT DELETION (PLAY STORE COMPLIANCE)
// =========================================================================

async function deleteDocRefsInBatches(refs: FirebaseFirestore.DocumentReference[]): Promise<void> {
  for (let i = 0; i < refs.length; i += 400) {
    const chunk = refs.slice(i, i + 400);
    const batch = db.batch();
    chunk.forEach((ref) => batch.delete(ref));
    await batch.commit();
  }
}

export const deleteUserAccount = onRequest(
  {
    cors: false
  },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).json({ deleted: false, error: "method_not_allowed" });
      return;
    }

    const token = extractBearerToken(req.headers.authorization);
    if (!token) {
      res.status(401).json({ deleted: false, error: "missing_auth_token" });
      return;
    }

    let uid = "";
    try {
      const decoded = await auth.verifyIdToken(token, true);
      uid = decoded.uid;
    } catch (err) {
      logger.warn("deleteUserAccount token verification failed", err);
      res.status(401).json({ deleted: false, error: "invalid_or_expired_token" });
      return;
    }

    if (!uid) {
      res.status(401).json({ deleted: false, error: "invalid_uid" });
      return;
    }

    try {
      const userRef = db.collection("users").doc(uid);
      const userSnap = await userRef.get();
      const extraPaths: string[] = [];
      if (userSnap.exists) {
        const photoStoragePath = userSnap.data()?.photoStoragePath;
        if (typeof photoStoragePath === "string" && photoStoragePath.trim()) {
          extraPaths.push(photoStoragePath.trim());
        }
      }

      const [
        fcmTokensSnap,
        membershipsSnap,
        watchersSnap,
        ticketsSnap,
        notificationsSnap,
        legalConsentsSnap,
        teamInvitesSnap
      ] = await Promise.all([
        userRef.collection("fcm_tokens").get(),
        db.collection("team_memberships").where("userId", "==", uid).get(),
        db.collection("team_reopen_watchers").where("userId", "==", uid).get(),
        db.collection("support_tickets").where("userId", "==", uid).get(),
        db.collection("notifications").where("recipientUserId", "==", uid).get(),
        db.collection("legal_consents").where("userId", "==", uid).get(),
        db.collection("team_invites").where("invitedUserId", "==", uid).get()
      ]);

      const affectedTeamIds = collectAffectedTeamIdsForDeletedUser(
        membershipsSnap.docs.map((d) => {
          const m = d.data();
          return {
            teamId: String(m.teamId || ""),
            userId: String(m.userId || uid),
            status: String(m.status || "")
          };
        }),
        uid
      );

      // Delete all owned Storage objects across paginated pages cleanly
      try {
        const bucket = storage.bucket();
        const ownedNames = await collectOwnedStorageObjectNamesPaginated(
          async (nextQuery) => {
            const queryObj = (nextQuery as Record<string, unknown> | undefined) || {
              maxResults: 500,
              autoPaginate: false
            };
            const [files, nextPageQuery] = await bucket.getFiles(queryObj as never);
            return {
              files: files.map((f) => ({
                name: f.name,
                ownerId: typeof f.metadata?.metadata?.ownerId === "string" ? f.metadata.metadata.ownerId : ""
              })),
              nextQuery: nextPageQuery || undefined
            };
          },
          uid,
          extraPaths
        );
        await Promise.allSettled(
          ownedNames.map((fileName) => bucket.file(fileName).delete({ ignoreNotFound: true }))
        );
      } catch (storageErr) {
        logger.warn("Storage cleanup warning during deleteUserAccount", { uid, storageErr });
      }

      const refsToDelete: FirebaseFirestore.DocumentReference[] = [
        ...fcmTokensSnap.docs.map((d) => d.ref),
        ...membershipsSnap.docs.map((d) => d.ref),
        ...watchersSnap.docs.map((d) => d.ref),
        ...ticketsSnap.docs.map((d) => d.ref),
        ...notificationsSnap.docs.map((d) => d.ref),
        ...legalConsentsSnap.docs.map((d) => d.ref),
        ...teamInvitesSnap.docs.map((d) => d.ref),
        db.collection("account_memberships").doc(uid),
        userRef
      ];

      await deleteDocRefsInBatches(refsToDelete);

      // Recompute memberCount on affected teams based on remaining active memberships
      for (const teamId of affectedTeamIds) {
        const remainingSnap = await db
          .collection("team_memberships")
          .where("teamId", "==", teamId)
          .where("status", "in", ["active", "approved"])
          .get();
        await db.collection("teams").doc(teamId).set(
          {
            memberCount: remainingSnap.size,
            updatedAt: FieldValue.serverTimestamp()
          },
          { merge: true }
        );
      }

      // Finally delete the Firebase Authentication record
      await auth.deleteUser(uid);
      logger.info("Deleted Firebase account and user data", { uid, affectedTeams: affectedTeamIds.length });
      res.status(200).json({ deleted: true });
    } catch (err) {
      logger.error("deleteUserAccount failed", { uid, err });
      res.status(500).json({ deleted: false, error: "deletion_failed" });
    }
  }
);

