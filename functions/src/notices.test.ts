import { test } from "node:test";
import assert from "node:assert/strict";
import { allows, kstDay } from "./notices.js";

test("kstDay uses Seoul date", () => {
  // UTC 2026-12-02 16:00 = 서울 12-03 01:00
  assert.equal(kstDay(Date.UTC(2026, 11, 2, 16, 0)), "20261203");
});

test("settings default on, push follows kind and push switch", () => {
  assert.deepEqual(allows(undefined, "ShareInvite"), { inbox: true, push: true });
  assert.deepEqual(allows({ push: false }, "ShareRecord"), { inbox: true, push: false });
  assert.deepEqual(allows({ shareRecord: false }, "ShareRecord"), { inbox: false, push: false });
  assert.deepEqual(allows({ recordHidden: false }, "Report"), { inbox: false, push: false });
});
