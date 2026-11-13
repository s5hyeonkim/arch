import { test } from "node:test";
import assert from "node:assert/strict";
import { checkLimits, perDay, perMinute } from "./ratelimit.js";

test("횟수 제한: 창 안에서 max까지 통과, 넘으면 막고 세지 않는다", () => {
  const limits = [perMinute(2), perDay(3)];
  let s = checkLimits(undefined, 0, limits);
  assert.equal(s.ok, true);
  s = checkLimits(s.next, 1_000, limits);
  assert.equal(s.ok, true);
  const blocked = checkLimits(s.next, 2_000, limits);
  assert.equal(blocked.ok, false);
  assert.deepEqual(blocked.next, s.next);
  // 1분이 지나면 분 창은 새로 세지만 하루 창은 이어진다(3번째).
  const later = checkLimits(s.next, 61_000, limits);
  assert.equal(later.ok, true);
  assert.equal(later.next["60"].count, 1);
  assert.equal(later.next["86400"].count, 3);
  // 하루 창이 차면 분 창이 비어도 막는다.
  assert.equal(checkLimits(later.next, 130_000, limits).ok, false);
  // 하루가 지나면 다시 통과.
  assert.equal(checkLimits(later.next, 86_400_000, limits).ok, true);
});

test("횟수 제한: 깨진 상태는 새로 센다", () => {
  const s = checkLimits({ "60": { start: "x" as unknown as number, count: 99 } }, 5, [perMinute(1)]);
  assert.equal(s.ok, true);
  assert.equal(s.next["60"].count, 1);
});

test("횟수 제한 호출이 throw 뒤(같은 if 안)에 묻혀 실행 안 되는 일이 없다", async () => {
  const { readdirSync, readFileSync } = await import("node:fs");
  const { join } = await import("node:path");
  const dir = join(__dirname, "../src");
  const dead = /\n[ \t]*throw fail\([^;]*\);[ \t]*\n[ \t]*await (rateLimit|allowRate)\(/; // 줄 첫머리 throw 바로 다음 줄은 실행되지 않는다
  for (const name of readdirSync(dir).filter((n: string) => n.endsWith(".ts") && !n.endsWith(".test.ts"))) {
    assert.equal(dead.test(readFileSync(join(dir, name), "utf8")), false, name);
  }
});

test("횟수 제한: weight만큼 센다(가져오기 줄 수)", () => {
  const limits = [perDay(1000)];
  const a = checkLimits(undefined, 0, limits, 200);
  assert.equal(a.next["86400"].count, 200);
  const b = checkLimits(a.next, 1, limits, 800);
  assert.equal(b.ok, true);
  assert.equal(checkLimits(b.next, 2, limits, 1).ok, false);
});
