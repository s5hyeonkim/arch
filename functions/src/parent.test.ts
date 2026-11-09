import { test } from "node:test";
import assert from "node:assert/strict";
import { hasParentCycle, parentFieldCount, parentIdOf } from "./publishPost.js";

const pf = (blockId?: string) => ({ key: "여행", type: { kind: "parent" } as never, value: blockId ? { label: "@x", blockId } : { label: "@x" } });

test("parent field count and id", () => {
  assert.equal(parentFieldCount([pf("a"), { key: "b", type: { kind: "text" } as never, value: "" }]), 1);
  assert.equal(parentFieldCount([pf("a"), pf("b")]), 2);
  assert.equal(parentIdOf([pf("a")]), "a");
  assert.equal(parentIdOf([pf()]), null);
});

test("parent cycle is found through ancestors", async () => {
  const tree: Record<string, string | null> = { b: "c", c: "a", d: null };
  const parentOf = async (id: string) => tree[id] ?? null;
  assert.equal(await hasParentCycle("a", "b", parentOf), true); // a > b > c > a
  assert.equal(await hasParentCycle("a", "d", parentOf), false);
  assert.equal(await hasParentCycle("a", "a", parentOf), true); // 자기 자신
  assert.equal(await hasParentCycle("a", null, parentOf), false);
});
