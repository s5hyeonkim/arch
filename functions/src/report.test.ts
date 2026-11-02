import assert from "node:assert/strict";
import test from "node:test";
import { judge, parseTarget } from "./report.js";

test("report target: kinds are the lowercase values the rules accept", () => {
  assert.deepEqual(parseTarget("post", "p1"), { kind: "post", id: "p1", postId: "p1" });
  assert.deepEqual(parseTarget("block", "b1"), { kind: "block", id: "b1", postId: "" });
  assert.deepEqual(parseTarget("user", "u1"), { kind: "user", id: "u1", postId: "" });
  assert.equal(parseTarget("Post", "p1"), null);
  assert.equal(parseTarget("story", "s1"), null);
});

test("report target: a comment id carries its post as postId/commentId", () => {
  assert.deepEqual(parseTarget("comment", "p1/c9"), { kind: "comment", id: "c9", postId: "p1" });
  assert.equal(parseTarget("comment", "c9"), null);
  assert.equal(parseTarget("comment", "p1/c9/x"), null);
  assert.equal(parseTarget("post", "p1/c9"), null);
});

test("report judge: lowercase reasons map to severity", () => {
  assert.equal(judge("sexual", "short").severity, "High");
  assert.equal(judge("hate", "short").severity, "Medium");
  assert.equal(judge("spam", "short").severity, "Low");
  assert.equal(judge("other", "아주 길게 적은 신고 사유와 본문 내용").severity, "Medium");
});
