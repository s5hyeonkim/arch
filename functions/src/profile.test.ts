import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import test from "node:test";
import { checkProfile, normalizeHandle, needsVerifiedEmail } from "./profile.js";

type Case = {
  name: string;
  handle: string;
  normalized?: { name: string; handle: string };
  error?: string;
};

// 앱(core:domain)과 같은 사례 파일. lib/ 에서 실행되므로 저장소 루트의 spec-cases까지 올라간다.
const file = join(__dirname, "..", "..", "spec-cases", "validation", "profile.json");
const cases = (JSON.parse(readFileSync(file, "utf8")) as { cases: Case[] }).cases;

for (const c of cases) {
  test(`profile: ${JSON.stringify(c.name)} / ${JSON.stringify(c.handle)}`, () => {
    const result = checkProfile({ name: c.name, handle: c.handle });
    if (c.error) {
      assert.deepEqual(result, { ok: false, problem: c.error });
    } else {
      assert.deepEqual(result, { ok: true, ...c.normalized });
    }
  });
}

test("handle: the ~ search symbol is stripped like @", () => {
  assert.equal(normalizeHandle("~julie"), "julie");
});

test("handle: missing value is empty, not 'undefined'", () => {
  assert.equal(normalizeHandle(undefined), "");
  assert.deepEqual(checkProfile({ name: "줄리" }), { ok: false, problem: "handle_shape" });
});

test("이메일 가입은 확인해야 프로필을 만든다(2026-11-12)", () => {
  assert.equal(needsVerifiedEmail({ email_verified: false, firebase: { sign_in_provider: "password" } }), true);
  assert.equal(needsVerifiedEmail({ firebase: { sign_in_provider: "password" } }), true);
  assert.equal(needsVerifiedEmail({ email_verified: true, firebase: { sign_in_provider: "password" } }), false);
  assert.equal(needsVerifiedEmail({ email_verified: false, firebase: { sign_in_provider: "google.com" } }), false);
  assert.equal(needsVerifiedEmail(undefined), false);
});
