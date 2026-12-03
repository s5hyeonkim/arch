import { test } from "node:test";
import assert from "node:assert/strict";
import { allows, kstDay, quoted } from "./notices.js";

test("kstDay uses Seoul date", () => {
  // UTC 2026-12-02 16:00 = 서울 12-03 01:00
  assert.equal(kstDay(Date.UTC(2026, 11, 2, 16, 0)), "20261203");
});

test("settings default on, push follows kind and push switch", () => {
  assert.deepEqual(allows(undefined, "ShareInvite"), { inbox: true, push: true });
  assert.deepEqual(allows({ push: false }, "ShareRecord"), { inbox: true, push: false });
  assert.deepEqual(allows({ shareInvite: false }, "ShareInvite"), { inbox: false, push: false });
  // 가려짐은 끌 수 없음(예전 recordHidden 키는 무시).
  assert.deepEqual(allows({ recordHidden: false }, "Report"), { inbox: true, push: true });
  assert.deepEqual(allows({ push: false, recordHidden: false }, "Report"), { inbox: true, push: false });
  // 새 기록·새 멤버는 공유 기록마다.
  assert.deepEqual(allows({ mutedShares: ["s1"] }, "ShareRecord", "s1"), { inbox: false, push: false });
  assert.deepEqual(allows({ mutedShares: ["s1"] }, "ShareJoined", "s1"), { inbox: false, push: false });
  assert.deepEqual(allows({ mutedShares: ["s1"] }, "ShareRecord", "s2"), { inbox: true, push: true });
  assert.deepEqual(allows({ shareRecord: false }, "ShareRecord", "s2"), { inbox: true, push: true });
});

test("josa: 받침에 따라 을/를, 이/가", () => {
  assert.equal(quoted("긴카쿠지", "을를"), "'긴카쿠지'를");
  assert.equal(quoted("교토 여행", "을를"), "'교토 여행'을");
  assert.equal(quoted("산책", "이가"), "'산책'이");
  assert.equal(quoted("카페", "이가"), "'카페'가");
  assert.equal(quoted("Cafe", "이가"), "'Cafe'이");
});
