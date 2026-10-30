import assert from "node:assert/strict";
import test from "node:test";
import { fail, requireUid } from "./common.js";

test("fail: details.reason is the reason, message keeps the old app string", () => {
  const e = fail("already-exists", "handle_taken", { message: "HandleTaken" });
  assert.equal(e.code, "already-exists");
  assert.equal(e.message, "HandleTaken");
  assert.deepEqual(e.details, { reason: "handle_taken" });
});

test("fail: items ride along in details", () => {
  const e = fail("permission-denied", "block_unavailable", { items: [{ blockId: "b1" }] });
  assert.equal(e.message, "block_unavailable");
  assert.deepEqual(e.details, { reason: "block_unavailable", items: [{ blockId: "b1" }] });
});

test("requireUid: no login is unauthenticated", () => {
  assert.throws(() => requireUid(undefined), (e: { code?: string }) => e.code === "unauthenticated");
  assert.equal(requireUid({ uid: "u1" }), "u1");
});
