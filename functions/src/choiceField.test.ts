import assert from "node:assert/strict";
import test from "node:test";
import { storedFields } from "./publishPost.js";

test("choice fields keep clean options, colors and values", () => {
  const [f] = storedFields([
    {
      key: "테마",
      type: { kind: "choices", options: ["궁궐", " 시장 ", "궁궐", 3 as unknown as string], scope: "subtree", colors: { 궁궐: "#d9d2f0", 시장: "red", 없음: "#F4C7C3" } },
      value: ["궁궐", "없음", "궁궐"],
    },
  ]);
  assert.deepEqual(f.type, { kind: "choices", options: ["궁궐", "시장"], scope: "subtree", colors: { 궁궐: "#D9D2F0" } });
  assert.deepEqual(f.value, ["궁궐"]);
});

test("child choice without options keeps its picked value", () => {
  const [f] = storedFields([{ key: "동행", type: { kind: "choice" }, value: "친구" }]);
  assert.deepEqual(f, { key: "동행", type: { kind: "choice" }, value: "친구" });
});
