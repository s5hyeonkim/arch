import assert from "node:assert/strict";
import test from "node:test";
import { countLedgerId, nextReaction, nextSocialCount } from "./counts.js";

test("one bookmark raises reaction by ln(4)", () => {
  const next = nextReaction(
    { likeCount: 0, commentCount: 0, bookmarkCount: 0 },
    { bookmarkCount: 1 },
  );
  assert.equal(next.bookmarkCount, 1);
  assert.equal(next.reactionScore, Math.log(4));
});

test("unlike does not drop the like count below zero", () => {
  const next = nextReaction(
    { likeCount: 0, commentCount: 2, bookmarkCount: 0 },
    { likeCount: -1 },
  );
  assert.equal(next.likeCount, 0);
  assert.equal(next.reactionScore, Math.log(1 + 4));
});

test("likes comments and bookmarks add together", () => {
  const next = nextReaction(
    { likeCount: 1, commentCount: 1, bookmarkCount: 1 },
    { likeCount: 1 },
  );
  assert.equal(next.likeCount, 2);
  assert.equal(next.reactionScore, Math.log(1 + 3 + 2 + 2));
});

test("unfollow does not drop a follower count below zero", () => {
  assert.equal(nextSocialCount(0, -1), 0);
  assert.equal(nextSocialCount(3, -1), 2);
});

test("like and unlike do not share a ledger id", () => {
  const created = countLedgerId({
    id: "uid",
    type: "google.cloud.firestore.document.v1.created",
    document: "posts/p/likes/uid",
  });
  const deleted = countLedgerId({
    id: "uid",
    type: "google.cloud.firestore.document.v1.deleted",
    document: "posts/p/likes/uid",
  });
  assert.notEqual(created, deleted);
  assert.equal(created.includes("/"), false);
});


import { pickLastComment } from "./counts.js";

test("lastComment: newest visible comment, body cut to 80 chars", () => {
  const long = "가".repeat(100);
  const picked = pickLastComment([
    { id: "c3", authorId: "u3", body: "숨김", createdAt: 3, moderation: "review" },
    { id: "c2", authorId: "u2", body: long, createdAt: 2 },
    { id: "c1", authorId: "u1", body: "첫 댓글", createdAt: 1 },
  ]);
  assert.equal(picked?.id, "c2");
  assert.equal([...(picked?.body ?? "")].length, 80);
  assert.equal(pickLastComment([{ id: "x", authorId: "u", body: "a", createdAt: 1, moderation: "removed" }]), null);
  assert.equal(pickLastComment([]), null);
});
