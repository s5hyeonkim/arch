import { test } from "node:test";
import assert from "node:assert/strict";
import { depthUnder, hasParentCycle, heightOf, MAX_DEPTH, parentFieldCount, parentIdOf } from "./publishPost.js";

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

test("단계 한도: 맨 위가 1단계, 8단계까지", async () => {
  // b1 › b2 › … › b8 (b1이 맨 위)
  const parent: Record<string, string | null> = { b1: null };
  for (let i = 2; i <= 8; i++) parent[`b${i}`] = `b${i - 1}`;
  const parentOf = async (id: string) => parent[id] ?? null;
  assert.equal(MAX_DEPTH, 8);
  assert.equal(await depthUnder(null, parentOf), 1);
  assert.equal(await depthUnder("b1", parentOf), 2);
  assert.equal(await depthUnder("b7", parentOf), 8);
  assert.equal(await depthUnder("b8", parentOf), 9); // 넘음
  // 순환이 있어도 멈춘다
  assert.ok(await depthUnder("x", async (id) => (id === "x" ? "y" : "x")) <= 10);
});

test("하위 높이: 옮길 때 아래 하위까지 센다", async () => {
  const kids: Record<string, string[]> = { a: ["b", "c"], b: ["d"], d: [], c: [] };
  const childrenOf = async (id: string) => kids[id] ?? [];
  assert.equal(await heightOf("a", childrenOf), 3);
  assert.equal(await heightOf("c", childrenOf), 1);
  assert.equal(await heightOf("x", async (id) => (id === "x" ? ["y"] : ["x"])), 2); // 순환은 한 번만
});
