import { test } from "node:test";
import assert from "node:assert/strict";
import { canAdd, canEditBlock, handleOf, inviteExpired, peopleCount, readRole, roleOf, type ShareDoc } from "./share.js";

const share: ShareDoc = {
  rootId: "r",
  ownerUid: "own",
  members: { own: "owner", ed: "editor", vw: "viewer" },
  memberIds: ["own", "ed", "vw"],
  pending: { new: "viewer" },
};

test("공유 역할: 주인·편집·보기, 대기 중이거나 모르는 사람은 없음", () => {
  assert.equal(roleOf(share, "own"), "owner");
  assert.equal(roleOf(share, "ed"), "editor");
  assert.equal(roleOf(share, "vw"), "viewer");
  assert.equal(roleOf(share, "new"), null);
  assert.equal(roleOf(share, "x"), null);
  assert.equal(roleOf(null, "own"), null);
  // 끝난 공유: 주인만 남는다
  const ended = { ...share, ended: true };
  assert.equal(roleOf(ended, "own"), "owner");
  assert.equal(roleOf(ended, "ed"), null);
});

test("기록 더하기는 주인·편집만", () => {
  assert.equal(canAdd(share, "own"), true);
  assert.equal(canAdd(share, "ed"), true);
  assert.equal(canAdd(share, "vw"), false);
  assert.equal(canAdd(share, "x"), false);
  assert.equal(canAdd({ ...share, ended: true }, "ed"), false);
});

test("고치기·지우기: 주인은 모두, 편집은 자기 것만, 보기는 못 함, 나간 사람은 자기 것", () => {
  assert.equal(canEditBlock(share, "own", "ed"), true);
  assert.equal(canEditBlock(share, "ed", "ed"), true);
  assert.equal(canEditBlock(share, "ed", "own"), false);
  assert.equal(canEditBlock(share, "vw", "vw"), false);
  assert.equal(canEditBlock(share, "left", "left"), true);
  assert.equal(canEditBlock(share, "left", "ed"), false);
  // 공유가 아니면 쓴 사람만
  assert.equal(canEditBlock(null, "a", "a"), true);
  assert.equal(canEditBlock(null, "a", "b"), false);
});

test("초대 입력과 수", () => {
  assert.equal(readRole("editor"), "editor");
  assert.throws(() => readRole("owner"));
  assert.equal(handleOf(" @Sohyeon "), "sohyeon");
  assert.throws(() => handleOf(""));
  assert.throws(() => handleOf("a/b"));
  assert.equal(peopleCount(share), 4);
  assert.equal(peopleCount(null), 1);
  const now = Date.UTC(2026, 10, 14);
  assert.equal(inviteExpired(now - 13 * 86_400_000, now), false);
  assert.equal(inviteExpired(now - 15 * 86_400_000, now), true);
  assert.equal(inviteExpired(undefined, now), true);
});
