import { test } from "node:test";
import assert from "node:assert/strict";
import { nextTemplates, sameTemplate } from "./publishPost.js";

const block = (keyword: string, fields: { key: string; kind: string; value?: unknown }[]) => ({
  kind: "newBlock" as const,
  localId: keyword,
  blockId: keyword,
  keyword,
  title: "t",
  fields: fields.map((f) => ({ key: f.key, type: { kind: f.kind } as never, value: f.value ?? "" })),
});

test("template is the latest block's fields, removed keys are dropped", () => {
  const next = nextTemplates([block("시음", [{ key: "노즈", kind: "list" }, { key: "도수", kind: "pct" }])]);
  assert.deepEqual(next.get("시음"), [
    { key: "노즈", type: { kind: "list" } },
    { key: "도수", type: { kind: "percent" } },
  ]);
  const stored = [
    { key: "노즈", type: { kind: "list" } },
    { key: "피니시", type: { kind: "text" } },
    { key: "도수", type: { kind: "percent" } },
  ] as never;
  assert.equal(sameTemplate(stored, next.get("시음")!), false);
  assert.equal(sameTemplate(next.get("시음")!, next.get("시음")!), true);
});

test("last block of the same keyword wins and order is kept", () => {
  const next = nextTemplates([
    { kind: "photo", path: "p" } as never,
    block("시음", [{ key: "a", kind: "text" }, { key: "b", kind: "text" }]),
    block("시음", [{ key: "b", kind: "text" }, { key: "c", kind: "number" }]),
  ]);
  assert.deepEqual(next.get("시음")!.map((f) => f.key), ["b", "c"]);
});

test("parent type keeps key and type, table keys follow the block", () => {
  const next = nextTemplates([
    block("방문", [
      { key: "여행", kind: "parent", value: { label: "@여행 스코틀랜드" } },
      { key: "정보", kind: "table", value: [{ k: "크기", v: "1" }, { k: "", v: "x" }] },
    ]),
  ]);
  assert.deepEqual(next.get("방문"), [
    { key: "여행", type: { kind: "parent" } },
    { key: "정보", type: { kind: "table", rows: 2, cols: 4 }, tableKeys: ["크기"] },
  ]);
  const stored = [{ key: "여행", type: { kind: "parent" } }, { key: "정보", type: { kind: "table", rows: 2, cols: 4 }, tableKeys: ["무게"] }] as never;
  assert.equal(sameTemplate(stored, next.get("방문")!), false);
});

test("체크 자료형은 true/false로 저장한다(2026-11-13)", async () => {
  const { storedFields, checkValue } = await import("./publishPost.js");
  assert.equal(checkValue(true), true);
  assert.equal(checkValue("네"), true);
  assert.equal(checkValue("아니요"), false);
  assert.equal(checkValue(undefined), false);
  const [f] = storedFields([{ key: "NCF", type: { kind: "check" }, value: "네" }]);
  assert.deepEqual(f, { key: "NCF", type: { kind: "check" }, value: true });
});
