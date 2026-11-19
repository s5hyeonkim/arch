import { test } from "node:test";
import assert from "node:assert/strict";
import { createMeta } from "./blockOps.js";

test("createBlock에 같이 온 언제·상태·요약을 읽는다", () => {
  const now = Date.UTC(2026, 10, 17);
  assert.deepEqual(createMeta("b", { recordedAt: now + 86_400_000, planStatus: "planned", subtitle: "  점심  " }, now), {
    recordedAt: now + 86_400_000,
    planStatus: "planned",
    subtitle: "점심",
  });
  // 없으면 비운다
  assert.deepEqual(createMeta("b", {}, now), {});
  assert.deepEqual(createMeta("b", { recordedAt: null, planStatus: null, subtitle: "" }, now), {});
  // 맞지 않으면 같은 오류
  assert.throws(() => createMeta("b", { planStatus: "later" }, now));
  assert.throws(() => createMeta("b", { recordedAt: now + 400 * 86_400_000 }, now));
});
