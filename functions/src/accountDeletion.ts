export interface ActiveMembershipLike {
  teamId: string;
  userId: string;
  status: string;
}

export interface StorageObjectLike {
  name: string;
  ownerId?: string;
}

export function extractBearerToken(authHeader: string | undefined): string | null {
  if (!authHeader) return null;
  const trimmed = authHeader.trim();
  if (!trimmed.toLowerCase().startsWith("bearer ")) return null;
  const token = trimmed.slice(7).trim();
  return token.length > 0 ? token : null;
}

export function collectAffectedTeamIdsForDeletedUser(
  memberships: ActiveMembershipLike[],
  userId: string
): string[] {
  const cleanUid = userId.trim();
  if (!cleanUid) return [];
  const affected = new Set<string>();
  for (const m of memberships) {
    const tId = (m.teamId || "").trim();
    const mUid = (m.userId || "").trim();
    const status = (m.status || "").trim().toLowerCase();
    if (tId && mUid === cleanUid && (status === "active" || status === "approved")) {
      affected.add(tId);
    }
  }
  return Array.from(affected).sort();
}

export function selectOwnedStorageObjectNames(
  objects: StorageObjectLike[],
  userId: string,
  extraKnownPaths: string[] = []
): string[] {
  const cleanUid = userId.trim();
  if (!cleanUid) return [];
  const selected = new Set<string>();
  for (const obj of objects) {
    const name = (obj.name || "").trim();
    const owner = (obj.ownerId || "").trim();
    if (name && owner === cleanUid) {
      selected.add(name);
    }
  }
  for (const extra of extraKnownPaths) {
    const clean = (extra || "").trim();
    if (clean && !clean.startsWith("local:")) {
      selected.add(clean);
    }
  }
  return Array.from(selected).sort();
}

export function buildConfidentialUgcReportAlertPayload(params: {
  reportId: string;
  teamId: string;
  targetType: string;
  reason: string;
}): {
  id: string;
  teamId: string;
  title: string;
  message: string;
  type: string;
  recipientUserId: string;
} {
  const typeLabel =
    params.targetType === "message"
      ? "Sohbet Mesajı"
      : params.targetType === "idea"
      ? "Fikir"
      : params.targetType === "comment"
      ? "Yorum"
      : "Dosya";
  // Intentionally omits reporter identity and details for strict reporter confidentiality.
  return {
    id: `ugc_report_${params.reportId}`,
    teamId: params.teamId,
    title: "Yeni İçerik Bildirimi",
    message: `${typeLabel} içeriği "${params.reason.slice(0, 80)}" gerekçesiyle inceleme bekliyor.`,
    type: "ugc_report",
    recipientUserId: "managers"
  };
}
