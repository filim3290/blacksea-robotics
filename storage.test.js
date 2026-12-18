const { initializeTestEnvironment, assertFails, assertSucceeds } = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const PROJECT_ID = "gen-lang-client-0922417463";
const FIRESTORE_DB_ID = "ai-studio-android-blacksea-27125b24-558f-4010-a33d-dc3c32b154ad";

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync("firestore.rules", "utf8"),
      host: "127.0.0.1",
      port: 8085
    },
    storage: {
      rules: fs.readFileSync("storage.rules", "utf8"),
      host: "127.0.0.1",
      port: 9199
    }
  });
});

function toFirestoreValue(v) {
  if (v === null || v === undefined) return { nullValue: null };
  if (typeof v === "boolean") return { booleanValue: v };
  if (typeof v === "number") return Number.isInteger(v) ? { integerValue: String(v) } : { doubleValue: v };
  if (typeof v === "string") return { stringValue: v };
  if (Array.isArray(v)) return { arrayValue: { values: v.map(toFirestoreValue) } };
  if (typeof v === "object") {
    const fields = {};
    for (const [k, val] of Object.entries(v)) {
      fields[k] = toFirestoreValue(val);
    }
    return { mapValue: { fields } };
  }
  return { stringValue: String(v) };
}

async function seedDoc(collection, docId, data) {
  const fields = {};
  for (const [k, val] of Object.entries(data)) {
    fields[k] = toFirestoreValue(val);
  }
  const url = `http://127.0.0.1:8085/v1/projects/${PROJECT_ID}/databases/${FIRESTORE_DB_ID}/documents/${collection}/${docId}`;
  const resp = await fetch(url, {
    method: "PATCH",
    headers: {
      "Content-Type": "application/json",
      "Authorization": "Bearer owner"
    },
    body: JSON.stringify({ fields })
  });
  if (!resp.ok) {
    throw new Error(`Failed seeding ${collection}/${docId}: ${resp.status} ${await resp.text()}`);
  }
}

async function clearNamedFirestoreDb() {
  const url = `http://127.0.0.1:8085/emulator/v1/projects/${PROJECT_ID}/databases/${FIRESTORE_DB_ID}/documents`;
  const resp = await fetch(url, { method: "DELETE" });
  if (!resp.ok) {
    throw new Error(`Failed clearing named DB: ${resp.status} ${await resp.text()}`);
  }
}

beforeEach(async () => {
  await testEnv.clearStorage();
  await clearNamedFirestoreDb();
  // Seed approved teams: team_a, team_b, pending_team, blacksea_robotics
  await seedDoc("teams", "team_a", {
    name: "Team Alpha",
    shortCode: "TA",
    competition: "FRC",
    schoolName: "Alpha High",
    city: "Trabzon",
    description: "Team Alpha robotics workspace",
    managerName: "Manager A",
    managerContact: "managera@test.com",
    founderId: "team_a_mgr",
    founderEmail: "managera@test.com",
    status: "approved",
    isMainTeam: false
  });
  await seedDoc("teams", "team_b", {
    name: "Team Beta",
    shortCode: "TB",
    competition: "TEKNOFEST",
    schoolName: "Beta High",
    city: "Samsun",
    description: "Team Beta robotics workspace",
    managerName: "Manager B",
    managerContact: "managerb@test.com",
    founderId: "team_b_mgr",
    founderEmail: "managerb@test.com",
    status: "approved",
    isMainTeam: false
  });
  await seedDoc("teams", "team_pending", {
    name: "Team Pending",
    shortCode: "TP",
    competition: "VEX",
    schoolName: "Pending High",
    city: "Rize",
    description: "Pending team awaiting approval",
    managerName: "Pending Mgr",
    managerContact: "pending@test.com",
    founderId: "team_pending_mgr",
    founderEmail: "pending@test.com",
    status: "pending",
    isMainTeam: false
  });
  await seedDoc("teams", "blacksea_robotics", {
    name: "BlackSea Robotics",
    shortCode: "BSR",
    competition: "FRC",
    schoolName: "BlackSea",
    city: "Ordu",
    description: "Main team",
    managerName: "BSR Founder",
    managerContact: "filim3290@gmail.com",
    founderId: "bsr_founder",
    founderEmail: "filim3290@gmail.com",
    status: "approved",
    isMainTeam: true
  });

  // Users
  await seedDoc("users", "team_a_member1", {
    userId: "team_a_member1",
    displayName: "A Member 1",
    email: "a1@test.com",
    status: "active",
    role: "Takım Üyesi",
    roles: ["Takım Üyesi"],
    activeTeamId: "team_a"
  });
  await seedDoc("users", "team_a_member2", {
    userId: "team_a_member2",
    displayName: "A Member 2",
    email: "a2@test.com",
    status: "active",
    role: "Takım Üyesi",
    roles: ["Takım Üyesi"],
    activeTeamId: "team_a"
  });
  await seedDoc("users", "team_a_mgr", {
    userId: "team_a_mgr",
    displayName: "A Manager",
    email: "managera@test.com",
    status: "active",
    role: "Takım Kaptanı",
    roles: ["Takım Kaptanı"],
    activeTeamId: "team_a"
  });
  await seedDoc("users", "team_b_member", {
    userId: "team_b_member",
    displayName: "B Member",
    email: "b@test.com",
    status: "active",
    role: "Takım Üyesi",
    roles: ["Takım Üyesi"],
    activeTeamId: "team_b"
  });
  await seedDoc("users", "team_a_pending", {
    userId: "team_a_pending",
    displayName: "Pending Member",
    email: "pending_a@test.com",
    status: "active",
    role: "Takım Üyesi",
    roles: ["Takım Üyesi"],
    activeTeamId: ""
  });
  await seedDoc("users", "bsr_member", {
    userId: "bsr_member",
    displayName: "BSR Member",
    email: "bsr@test.com",
    status: "active",
    role: "Takım Üyesi",
    roles: ["Takım Üyesi"],
    activeTeamId: "blacksea_robotics"
  });

  // Memberships
  await seedDoc("team_memberships", "team_a_team_a_member1", {
    teamId: "team_a",
    userId: "team_a_member1",
    userName: "A Member 1",
    userEmail: "a1@test.com",
    subTeam: "Yazılım",
    role: "Takım Üyesi",
    roles: ["Takım Üyesi"],
    status: "active",
    isTeamAdmin: false
  });
  await seedDoc("team_memberships", "team_a_team_a_member2", {
    teamId: "team_a",
    userId: "team_a_member2",
    userName: "A Member 2",
    userEmail: "a2@test.com",
    subTeam: "Mekanik",
    role: "Takım Üyesi",
    roles: ["Takım Üyesi"],
    status: "active",
    isTeamAdmin: false
  });
  await seedDoc("team_memberships", "team_a_team_a_mgr", {
    teamId: "team_a",
    userId: "team_a_mgr",
    userName: "A Manager",
    userEmail: "managera@test.com",
    subTeam: "Yönetim",
    role: "Takım Kaptanı",
    roles: ["Takım Kaptanı"],
    status: "active",
    isTeamAdmin: true
  });
  await seedDoc("team_memberships", "team_a_team_a_pending", {
    teamId: "team_a",
    userId: "team_a_pending",
    userName: "Pending Member",
    userEmail: "pending_a@test.com",
    subTeam: "Yazılım",
    role: "Takım Üyesi",
    roles: ["Takım Üyesi"],
    status: "pending",
    isTeamAdmin: false
  });
  await seedDoc("team_memberships", "team_b_team_b_member", {
    teamId: "team_b",
    userId: "team_b_member",
    userName: "B Member",
    userEmail: "b@test.com",
    subTeam: "PR",
    role: "Takım Üyesi",
    roles: ["Takım Üyesi"],
    status: "active",
    isTeamAdmin: false
  });
  await seedDoc("team_memberships", "blacksea_robotics_bsr_member", {
    teamId: "blacksea_robotics",
    userId: "bsr_member",
    userName: "BSR Member",
    userEmail: "bsr@test.com",
    subTeam: "Yazılım",
    role: "Takım Üyesi",
    roles: ["Takım Üyesi"],
    status: "active",
    isTeamAdmin: false
  });
  await seedDoc("team_memberships", "team_pending_team_a_member1", {
    teamId: "team_pending",
    userId: "team_a_member1",
    userName: "A Member 1",
    userEmail: "a1@test.com",
    subTeam: "Yazılım",
    role: "Takım Kaptanı",
    roles: ["Takım Kaptanı"],
    status: "active",
    isTeamAdmin: true
  });
});

after(async () => {
  await testEnv.cleanup();
});

test("Unauthenticated users cannot read or write any storage path", async () => {
  const unauthedStorage = testEnv.unauthenticatedContext().storage();
  await assertFails(
    unauthedStorage.ref("teams/team_a/workspace_files/spec.pdf").put(Buffer.from("%PDF-1.4"), {
      contentType: "application/pdf"
    })
  );
  await assertFails(unauthedStorage.ref("teams/team_a/workspace_files/spec.pdf").getDownloadURL());
  await assertFails(unauthedStorage.ref("workspace_files/legacy.pdf").getDownloadURL());
  await assertFails(unauthedStorage.ref("team_logos/logo.jpg").getDownloadURL());
});

test("Team A active member can upload and read allowed types; Team B outsider is denied", async () => {
  const memberAStorage = testEnv.authenticatedContext("team_a_member1", { email: "a1@test.com" }).storage();
  const memberBStorage = testEnv.authenticatedContext("team_b_member", { email: "b@test.com" }).storage();

  const pdfRef = memberAStorage.ref("teams/team_a/workspace_files/cad_report.pdf");
  await assertSucceeds(
    pdfRef.put(Buffer.from("%PDF-1.4 sample"), {
      contentType: "application/pdf",
      customMetadata: { ownerId: "team_a_member1", teamId: "team_a" }
    })
  );

  // Team A member can read it
  await assertSucceeds(pdfRef.getDownloadURL());

  // Team A member can also upload CAD (.step), code (.py), task attachment, robot lab cover, and inventory photo
  await assertSucceeds(
    memberAStorage.ref("teams/team_a/robot_lab/chassis.step").put(Buffer.from("ISO-10303-21"), {
      contentType: "model/step",
      customMetadata: { ownerId: "team_a_member1", teamId: "team_a" }
    })
  );
  await assertSucceeds(
    memberAStorage.ref("teams/team_a/task_attachments/script.py").put(Buffer.from("print('ok')"), {
      contentType: "text/x-python",
      customMetadata: { ownerId: "team_a_member1", teamId: "team_a" }
    })
  );
  await assertSucceeds(
    memberAStorage.ref("teams/team_a/inventory_photos/motor.jpg").put(Buffer.from([0xff, 0xd8, 0xff]), {
      contentType: "image/jpeg",
      customMetadata: { ownerId: "team_a_member1", teamId: "team_a" }
    })
  );

  // Team B member is denied read, write, and delete in Team A workspace
  await assertFails(memberBStorage.ref("teams/team_a/workspace_files/cad_report.pdf").getDownloadURL());
  await assertFails(memberBStorage.ref("teams/team_a/inventory_photos/motor.jpg").getDownloadURL());
  await assertFails(
    memberBStorage.ref("teams/team_a/workspace_files/intruder.pdf").put(Buffer.from("%PDF"), {
      contentType: "application/pdf",
      customMetadata: { ownerId: "team_b_member", teamId: "team_a" }
    })
  );
  await assertFails(memberBStorage.ref("teams/team_a/workspace_files/cad_report.pdf").delete());
});

test("Pending member and unapproved team uploads are denied", async () => {
  const pendingStorage = testEnv.authenticatedContext("team_a_pending", { email: "pending_a@test.com" }).storage();
  await assertFails(
    pendingStorage.ref("teams/team_a/workspace_files/pending.pdf").put(Buffer.from("%PDF"), {
      contentType: "application/pdf",
      customMetadata: { ownerId: "team_a_pending", teamId: "team_a" }
    })
  );
  await assertFails(pendingStorage.ref("teams/team_a/workspace_files/cad_report.pdf").getDownloadURL());

  const memberAStorage = testEnv.authenticatedContext("team_a_member1", { email: "a1@test.com" }).storage();
  await assertFails(
    memberAStorage.ref("teams/team_pending/workspace_files/not_approved.pdf").put(Buffer.from("%PDF"), {
      contentType: "application/pdf",
      customMetadata: { ownerId: "team_a_member1", teamId: "team_pending" }
    })
  );
});

test("Creator can delete own file; peer member cannot; team manager can delete any team file", async () => {
  const member1Storage = testEnv.authenticatedContext("team_a_member1", { email: "a1@test.com" }).storage();
  const member2Storage = testEnv.authenticatedContext("team_a_member2", { email: "a2@test.com" }).storage();
  const managerStorage = testEnv.authenticatedContext("team_a_mgr", { email: "managera@test.com" }).storage();

  await assertSucceeds(
    member1Storage.ref("teams/team_a/task_attachments/task1.pdf").put(Buffer.from("%PDF-1"), {
      contentType: "application/pdf",
      customMetadata: { ownerId: "team_a_member1", teamId: "team_a" }
    })
  );

  // Another member cannot delete member1's file
  await assertFails(member2Storage.ref("teams/team_a/task_attachments/task1.pdf").delete());

  // Team manager CAN delete member1's file
  await assertSucceeds(managerStorage.ref("teams/team_a/task_attachments/task1.pdf").delete());

  // Upload again and verify creator can delete their own file
  await assertSucceeds(
    member1Storage.ref("teams/team_a/task_attachments/task2.pdf").put(Buffer.from("%PDF-2"), {
      contentType: "application/pdf",
      customMetadata: { ownerId: "team_a_member1", teamId: "team_a" }
    })
  );
  await assertSucceeds(member1Storage.ref("teams/team_a/task_attachments/task2.pdf").delete());
});

test("Dangerous MIME types, executables, spoofed ownerId, and wrong path-type assets are denied", async () => {
  const member1Storage = testEnv.authenticatedContext("team_a_member1", { email: "a1@test.com" }).storage();

  // .apk / executable extension denied even if image MIME is spoofed
  await assertFails(
    member1Storage.ref("teams/team_a/workspace_files/malware.apk").put(Buffer.from("PK..."), {
      contentType: "image/png",
      customMetadata: { ownerId: "team_a_member1", teamId: "team_a" }
    })
  );

  // Disallowed MIME type denied
  await assertFails(
    member1Storage.ref("teams/team_a/workspace_files/payload.bin").put(Buffer.from("MZ"), {
      contentType: "application/x-msdownload",
      customMetadata: { ownerId: "team_a_member1", teamId: "team_a" }
    })
  );

  // Non-image rejected on inventory_photos
  await assertFails(
    member1Storage.ref("teams/team_a/inventory_photos/spec.pdf").put(Buffer.from("%PDF"), {
      contentType: "application/pdf",
      customMetadata: { ownerId: "team_a_member1", teamId: "team_a" }
    })
  );

  // Spoofed ownerId rejected
  await assertFails(
    member1Storage.ref("teams/team_a/workspace_files/spoof.pdf").put(Buffer.from("%PDF"), {
      contentType: "application/pdf",
      customMetadata: { ownerId: "team_a_mgr", teamId: "team_a" }
    })
  );

  // Oversized team logo (> 5 MB) rejected
  const sixMb = Buffer.alloc(6 * 1024 * 1024, 1);
  await assertFails(
    member1Storage.ref("team_logos/too_big.jpg").put(sixMb, {
      contentType: "image/jpeg",
      customMetadata: { ownerId: "team_a_member1" }
    })
  );
});

test("Legacy BlackSea Robotics paths are accessible to BSR members only and blocked for outsiders", async () => {
  const bsrStorage = testEnv.authenticatedContext("bsr_member", { email: "bsr@test.com" }).storage();
  const teamBStorage = testEnv.authenticatedContext("team_b_member", { email: "b@test.com" }).storage();

  await assertSucceeds(
    bsrStorage.ref("workspace_files/legacy_bsr_doc.pdf").put(Buffer.from("%PDF-legacy"), {
      contentType: "application/pdf",
      customMetadata: { ownerId: "bsr_member", teamId: "blacksea_robotics" }
    })
  );
  await assertSucceeds(bsrStorage.ref("workspace_files/legacy_bsr_doc.pdf").getDownloadURL());

  await assertSucceeds(
    bsrStorage.ref("task_attachments/t1.pdf").put(Buffer.from("%PDF-task"), {
      contentType: "application/pdf",
      customMetadata: { ownerId: "bsr_member", teamId: "blacksea_robotics" }
    })
  );
  await assertSucceeds(
    bsrStorage.ref("robot_lab/covers/robot.jpg").put(Buffer.from([0xff, 0xd8, 0xff]), {
      contentType: "image/jpeg",
      customMetadata: { ownerId: "bsr_member", teamId: "blacksea_robotics" }
    })
  );
  await assertSucceeds(
    bsrStorage.ref("robot_lab/mechanical/arm.step").put(Buffer.from("ISO-10303-21"), {
      contentType: "model/step",
      customMetadata: { ownerId: "bsr_member", teamId: "blacksea_robotics" }
    })
  );
  await assertSucceeds(
    bsrStorage.ref("inventory_photos/sensor.png").put(Buffer.from([0x89, 0x50, 0x4e, 0x47]), {
      contentType: "image/png",
      customMetadata: { ownerId: "bsr_member", teamId: "blacksea_robotics" }
    })
  );

  await assertFails(teamBStorage.ref("workspace_files/legacy_bsr_doc.pdf").getDownloadURL());
  await assertFails(teamBStorage.ref("task_attachments/t1.pdf").getDownloadURL());
  await assertFails(teamBStorage.ref("inventory_photos/sensor.png").getDownloadURL());
  await assertFails(
    teamBStorage.ref("workspace_files/hijack.pdf").put(Buffer.from("%PDF-bad"), {
      contentType: "application/pdf",
      customMetadata: { ownerId: "team_b_member", teamId: "blacksea_robotics" }
    })
  );
  await assertFails(
    teamBStorage.ref("robot_lab/covers/bad.jpg").put(Buffer.from([0xff, 0xd8, 0xff]), {
      contentType: "image/jpeg",
      customMetadata: { ownerId: "team_b_member", teamId: "blacksea_robotics" }
    })
  );
});
