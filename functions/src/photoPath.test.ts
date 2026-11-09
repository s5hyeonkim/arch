import assert from "node:assert/strict";
import test from "node:test";
import { photoOwned } from "./publishPost.js";

test("a photo belongs under users/{uid}/posts/{postId}/", () => {
  assert.equal(photoOwned("u1", "post1", "users/u1/posts/post1/0.jpg"), true);
  assert.equal(photoOwned("u1", "post1", "users/u1/posts/tmp/0.jpg"), false);
  assert.equal(photoOwned("u1", "post1", "users/u1/posts/post1/nested/0.jpg"), false);
  assert.equal(photoOwned("u2", "post1", "users/u1/posts/post1/0.jpg"), false);
});
