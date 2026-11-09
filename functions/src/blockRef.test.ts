import { test } from "node:test";
import assert from "node:assert/strict";
import { blockRefValue, resolveBlockRefs } from "./publishPost.js";

const field = (value: unknown) => ({ key: "증류소", type: { kind: "block" as const }, value });

test("blockRefValue keeps label and drops unknown keys", () => {
  assert.deepEqual(blockRefValue("@방문 글렌"), { label: "@방문 글렌" });
  assert.deepEqual(blockRefValue({ label: " @방문 글렌 ", blockId: "b1", extra: 1 }), { label: "@방문 글렌", blockId: "b1" });
  assert.equal(blockRefValue({ label: "  " }), null);
  assert.deepEqual(blockRefValue({ label: "@a", blockId: "x/y" }), { label: "@a" });
});

test("resolveBlockRefs fills from a public or own block", async () => {
  const read = async (id: string) =>
    id === "pub"
      ? { exists: true, data: { ownerId: "other", visibility: "public", keyword: "방문", title: "글렌 증류소" } }
      : id === "mine"
        ? { exists: true, data: { ownerId: "me", visibility: "private", keyword: "방문", title: "집" } }
        : id === "secret"
          ? { exists: true, data: { ownerId: "other", visibility: "private", keyword: "x", title: "y" } }
          : { exists: false };
  const [pub, mine, secret, gone] = await resolveBlockRefs(read, "me", [
    field({ label: "@방문 글렌", blockId: "pub", keyword: "fake" }),
    field({ label: "@방문 집", blockId: "mine" }),
    field({ label: "@x y", blockId: "secret" }),
    field({ label: "@z", blockId: "gone" }),
  ]);
  assert.deepEqual(pub.value, { label: "@방문 글렌", blockId: "pub", keyword: "방문", title: "글렌 증류소", ownerId: "other" });
  assert.deepEqual(mine.value, { label: "@방문 집", blockId: "mine", keyword: "방문", title: "집", ownerId: "me" });
  assert.deepEqual(secret.value, { label: "@x y" });
  assert.deepEqual(gone.value, { label: "@z" });
});
