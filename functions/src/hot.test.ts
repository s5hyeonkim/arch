import assert from "node:assert/strict";
import test from "node:test";
import { coverOf, pickHot, type HotSource } from "./hot.js";

const now = Date.parse("2026-10-30T06:00:00Z");
const day = 24 * 60 * 60 * 1000;

function post(partial: Partial<HotSource> & Pick<HotSource, "id">): HotSource {
  return {
    authorId: "u1",
    authorName: "줄리",
    title: partial.id,
    listable: true,
    reactionScore: 0,
    publishedAt: now - day,
    frames: [],
    ...partial,
  };
}

test("hot keeps the twenty highest reaction scores from the last seven days", () => {
  const posts = [
    post({ id: "old", reactionScore: 9, publishedAt: now - 8 * day }),
    post({ id: "quiet", reactionScore: 0.1, publishedAt: now - 1000 }),
    post({ id: "loud", reactionScore: 4, publishedAt: now - 2 * day }),
    post({ id: "hidden", reactionScore: 8, listable: false, publishedAt: now - day }),
    post({
      id: "photo",
      reactionScore: 2,
      publishedAt: now - day,
      frames: [{ kind: "photo", path: "users/u1/a.jpg" }],
    }),
  ];
  const extra = Array.from({ length: 20 }, (_, index) =>
    post({ id: `mid${index}`, reactionScore: 1, publishedAt: now - day - index }),
  );
  const items = pickHot([...posts, ...extra], now);
  assert.equal(items.length, 20);
  assert.equal(items[0].postId, "loud");
  assert.equal(items.some((item) => item.postId === "old" || item.postId === "hidden"), false);
  assert.equal(items.some((item) => item.postId === "quiet"), false);
  const photo = items.find((item) => item.postId === "photo");
  assert.deepEqual(photo?.cover, { photoPath: "users/u1/a.jpg" });
});

test("a block cover is the keyword and title", () => {
  assert.deepEqual(
    coverOf([{ kind: "block", summary: { keyword: "시음", title: "글렌그란트" } }]),
    { keyword: "시음", title: "글렌그란트" },
  );
});
