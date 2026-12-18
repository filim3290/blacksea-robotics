const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const libPath = path.join(__dirname, "..", "lib", "accountDeletion.js");
const srcPath = path.join(__dirname, "..", "src", "accountDeletion.ts");
let accountDeletionModule;
if (fs.existsSync(libPath)) {
  accountDeletionModule = require(libPath);
} else {
  try {
    accountDeletionModule = require(srcPath);
  } catch (err) {
    throw new Error(
      `Compiled accountDeletion.js missing at ${libPath}. Run 'npm run build' in functions/ first. (${err.message})`
    );
  }
}

const {
  extractBearerToken,
  collectAffectedTeamIdsForDeletedUser,
  selectOwnedStorageObjectNames,
  collectOwnedStorageObjectNamesPaginated,
  buildConfidentialUgcReportAlertPayload
} = accountDeletionModule;

test("extractBearerToken parses valid Authorization header safely", () => {
  assert.equal(extractBearerToken("Bearer abc.def.ghi"), "abc.def.ghi");
  assert.equal(extractBearerToken("bearer   tok123  "), "tok123");
  assert.equal(extractBearerToken("Basic xyz"), null);
  assert.equal(extractBearerToken("Bearer "), null);
  assert.equal(extractBearerToken(undefined), null);
});

test("collectAffectedTeamIdsForDeletedUser returns unique active team IDs sorted", () => {
  const result = collectAffectedTeamIdsForDeletedUser(
    [
      { teamId: "team_b", userId: "u1", status: "active" },
      { teamId: "team_a", userId: "u1", status: "approved" },
      { teamId: "team_pending", userId: "u1", status: "pending" },
      { teamId: "team_other", userId: "u2", status: "active" },
      { teamId: "team_a", userId: "u1", status: "active" }
    ],
    "u1"
  );
  assert.deepEqual(result, ["team_a", "team_b"]);
});

test("selectOwnedStorageObjectNames filters by ownerId and ignores local: prefixes", () => {
  const names = selectOwnedStorageObjectNames(
    [
      { name: "teams/t1/files/f1.pdf", ownerId: "u1" },
      { name: "teams/t1/files/f2.pdf", ownerId: "u2" },
      { name: "users/u1/avatar.jpg", ownerId: "u1" }
    ],
    "u1",
    ["local:file:///cache/tmp.jpg", "users/u1/legacy.jpg"]
  );
  assert.deepEqual(names, [
    "teams/t1/files/f1.pdf",
    "users/u1/avatar.jpg",
    "users/u1/legacy.jpg"
  ]);
});

test("collectOwnedStorageObjectNamesPaginated traverses every page before selecting owned files", async () => {
  const pages = {
    page1: {
      files: [
        { name: "teams/t1/p1_a.pdf", ownerId: "u1" },
        { name: "teams/t1/p1_b.pdf", ownerId: "u2" }
      ],
      nextQuery: { pageToken: "page2" }
    },
    page2: {
      files: [
        { name: "teams/t1/p2_a.pdf", ownerId: "u1" }
      ],
      nextQuery: undefined
    }
  };
  const names = await collectOwnedStorageObjectNamesPaginated(
    async (q) => (q && q.pageToken ? pages[q.pageToken] : pages.page1),
    "u1"
  );
  assert.deepEqual(names, ["teams/t1/p1_a.pdf", "teams/t1/p2_a.pdf"]);
});

test("buildConfidentialUgcReportAlertPayload omits reporter identity and targets team managers", () => {
  const payload = buildConfidentialUgcReportAlertPayload({
    reportId: "rep_42",
    teamId: "team_alpha",
    targetType: "message",
    reason: "Hakaret veya taciz"
  });
  assert.equal(payload.recipientUserId, "managers");
  assert.equal(payload.type, "ugc_report");
  assert.equal(payload.teamId, "team_alpha");
  assert.ok(!payload.message.includes("reporter"));
});

