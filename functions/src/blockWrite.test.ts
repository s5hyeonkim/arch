import { test } from "node:test";
import assert from "node:assert/strict";
import {
  blockRefValues,
  keywordProblem,
  linkFieldProblem,
  packRefs,
  previewText,
  resolveBlockRefs,
  storedFields,
} from "./publishPost.js";
import { detachParent, groupOrder, readCreateBlock, sameRecordTitle } from "./blockOps.js";

const f = (key: string, kind: string, value: unknown) => ({ key, type: { kind } as never, value });

test("block refs: old single value and new list both read", () => {
  assert.deepEqual(blockRefValues("@요리 봉골레"), [{ label: "@요리 봉골레" }]);
  assert.deepEqual(blockRefValues({ label: "@a", blockId: "x" }), [{ label: "@a", blockId: "x" }]);
  assert.deepEqual(blockRefValues([{ label: "@a" }, { label: " " }, "@b"]), [{ label: "@a" }, { label: "@b" }]);
  assert.equal(packRefs([]), null);
  assert.deepEqual(packRefs([{ label: "@a" }]), { label: "@a" });
  assert.deepEqual(packRefs([{ label: "@a" }, { label: "@b" }]), [{ label: "@a" }, { label: "@b" }]);
  const [stored] = storedFields([f("페어링", "block", [{ label: "@a", junk: 1 }, { label: "@b" }])]);
  assert.deepEqual(stored.value, [{ label: "@a" }, { label: "@b" }]);
});

test("link field rules: one parent field, one parent value, ten refs", () => {
  assert.equal(linkFieldProblem([f("여행", "parent", { label: "@a" }), f("메모", "text", "x")]), null);
  assert.deepEqual(linkFieldProblem([f("여행", "parent", {}), f("증류소", "parent", {})]), { key: "증류소", reason: "parent_many" });
  assert.deepEqual(linkFieldProblem([f("여행", "parent", [{ label: "@a" }, { label: "@b" }])]), { key: "여행", reason: "parent_many" });
  const eleven = Array.from({ length: 11 }, (_, i) => ({ label: `@k ${i}` }));
  assert.deepEqual(linkFieldProblem([f("페어링", "block", eleven)]), { key: "페어링", reason: "refs_many" });
  assert.equal(linkFieldProblem([f("페어링", "block", eleven.slice(0, 10))]), null);
});

test("resolve: each ref checked, parent must be mine", async () => {
  const blocks: Record<string, Record<string, unknown>> = {
    mine: { ownerId: "me", visibility: "private", keyword: "요리", title: "봉골레" },
    pub: { ownerId: "you", visibility: "public", keyword: "요리", title: "라구" },
    hid: { ownerId: "you", visibility: "private", keyword: "x", title: "y" },
  };
  const read = async (id: string) => (blocks[id] ? { exists: true, data: blocks[id] } : { exists: false });
  const [refs, up, upOther] = await resolveBlockRefs(read, "me", [
    f("페어링", "block", [{ label: "@요리 봉골레", blockId: "mine" }, { label: "@요리 라구", blockId: "pub" }, { label: "@x", blockId: "hid" }]),
    f("요리", "parent", { label: "@요리 봉골레", blockId: "mine" }),
    f("요리", "parent", { label: "@요리 라구", blockId: "pub" }),
  ]);
  assert.deepEqual(refs.value, [
    { label: "@요리 봉골레", blockId: "mine", keyword: "요리", title: "봉골레", ownerId: "me" },
    { label: "@요리 라구", blockId: "pub", keyword: "요리", title: "라구", ownerId: "you" },
    { label: "@x" },
  ]);
  assert.equal((up.value as { blockId?: string }).blockId, "mine");
  assert.deepEqual(upOther.value, { label: "@요리 라구" });
});

test("preview text uses labels and names", () => {
  assert.equal(previewText([{ label: "@a" }, { label: "@b" }]), "@a, @b");
  assert.equal(previewText({ name: "성수 바", kakaoId: "1" }), "성수 바");
  assert.equal(previewText(["복숭아", "꿀"]), "복숭아, 꿀");
  assert.equal(previewText(null), null);
});

test("keyword rules", () => {
  assert.equal(keywordProblem("시음"), null);
  assert.equal(keywordProblem(""), "keyword_empty");
  assert.equal(keywordProblem("1시음"), null); // 숫자로 시작해도 된다(2026-11-11)
  assert.equal(keywordProblem("2025"), null);
  assert.equal(keywordProblem("시 음"), "keyword_char");
  assert.equal(keywordProblem("가".repeat(21)), "keyword_long");
});

test("createBlock request: defaults to public and rejects bad input", () => {
  const ok = readCreateBlock({ blockId: "b1", keyword: " 시음 ", title: " 라프로익 10 ", fields: [f("노즈", "items", ["피트"])] });
  assert.equal(ok.keyword, "시음");
  assert.equal(ok.title, "라프로익 10");
  assert.equal(ok.visibility, "public");
  assert.throws(() => readCreateBlock({ blockId: "a/b", keyword: "시음", title: "t", fields: [] }));
  assert.throws(() => readCreateBlock({ blockId: "b", keyword: "시음", title: " ", fields: [] }));
  assert.throws(() => readCreateBlock({ blockId: "b", keyword: "시음", title: "t", fields: [f("a", "text", ""), f("a", "text", "")] }));
  assert.throws(() => readCreateBlock({ blockId: "b", keyword: "시음", title: "t", fields: [f("x", "parent", {}), f("y", "parent", {})] }));
});

test("deleting a parent leaves children with an unverified parent label", () => {
  const out = detachParent([f("여행", "parent", { label: "@여행 스코틀랜드", blockId: "p", keyword: "여행", title: "스코틀랜드", ownerId: "me" }), f("메모", "text", "x")], "p");
  assert.deepEqual(out[0].value, { label: "@여행 스코틀랜드" });
  assert.equal(out[1].value, "x");
  const other = detachParent([f("여행", "parent", { label: "@a", blockId: "q" })], "p");
  assert.deepEqual(other[0].value, { label: "@a", blockId: "q" });
});

import { photosValue, thumbOf } from "./blockOps.js";

test("기록 사진: 내 폴더의 이 기록 사진만, 3장까지, 겹치지 않게", () => {
  const p = (n: string) => `users/u1/blocks/b1/${n}.jpg`;
  assert.deepEqual(photosValue("u1", "b1", undefined), []);
  assert.deepEqual(photosValue("u1", "b1", [p("a"), p("b")]), [p("a"), p("b")]);
  assert.throws(() => photosValue("u1", "b1", [p("a"), p("b"), p("c"), p("d")]));
  assert.throws(() => photosValue("u1", "b1", ["users/u2/blocks/b1/a.jpg"]));
  assert.throws(() => photosValue("u1", "b1", ["users/u1/blocks/b2/a.jpg"]));
  assert.throws(() => photosValue("u1", "b1", [p("a"), p("a")]));
  assert.throws(() => photosValue("u1", "b1", ["users/u1/blocks/b1/../x.jpg"]));
  assert.equal(thumbOf(p("a")), "users/u1/blocks/b1/a_t.jpg");
});

import { recordedAtValue } from "./blockOps.js";

test("언제: 2000년부터 지금 + 1년까지의 밀리초", () => {
  const now = Date.UTC(2026, 10, 11);
  assert.equal(recordedAtValue("b1", Date.UTC(2025, 3, 3, 14, 30), now), Date.UTC(2025, 3, 3, 14, 30));
  assert.equal(recordedAtValue("b1", now + 30 * 86_400_000, now), now + 30 * 86_400_000);
  assert.throws(() => recordedAtValue("b1", Date.UTC(1999, 11, 31), now));
  assert.throws(() => recordedAtValue("b1", now + 366 * 86_400_000, now));
  assert.throws(() => recordedAtValue("b1", "2025/04/03", now));
});

import { bodyValue, planStatusValue, recordedEndValue, subtitleValue } from "./blockOps.js";

test("계획 상태: planned|held|done", () => {
  assert.equal(planStatusValue("b1", "planned"), "planned");
  assert.equal(planStatusValue("b1", "held"), "held");
  assert.equal(planStatusValue("b1", "done"), "done");
  assert.throws(() => planStatusValue("b1", "todo"));
  assert.throws(() => planStatusValue("b1", 1));
});

test("요약(subtitle): 상태와 무관, 40자까지", () => {
  assert.equal(subtitleValue("b1", "  예약 확인  "), "예약 확인");
  assert.equal(subtitleValue("b1", ""), null);
  assert.equal(subtitleValue("b1", undefined), null);
  assert.throws(() => subtitleValue("b1", 1));
  assert.throws(() => subtitleValue("b1", "가".repeat(41)));
});

test("기간 끝: 시작 뒤 1년 안, 비면 한때", () => {
  const at = Date.UTC(2026, 10, 13, 6, 0);
  assert.equal(recordedEndValue("b1", at, null), null);
  assert.equal(recordedEndValue("b1", at, 0), null);
  assert.equal(recordedEndValue("b1", at, at + 2 * 86_400_000), at + 2 * 86_400_000);
  assert.throws(() => recordedEndValue("b1", at, at - 1));
  assert.throws(() => recordedEndValue("b1", at, at + 400 * 86_400_000));
  assert.throws(() => recordedEndValue("b1", at, "x"));
});

test("본문: 줄바꿈 맞추기, 빈 줄 셋 이상은 둘로, 5000자까지", () => {
  assert.equal(bodyValue("b1", "  첫 줄\r\n둘째 줄\n\n\n\n셋째  "), "첫 줄\n둘째 줄\n\n셋째");
  assert.equal(bodyValue("b1", " \n "), null);
  assert.equal(bodyValue("b1", undefined), null);
  assert.throws(() => bodyValue("b1", 1));
  assert.equal(bodyValue("b1", "가".repeat(5000))?.length, 5000);
  assert.throws(() => bodyValue("b1", "가".repeat(5001)));
});

test("group order: whole parent tree from the root, deepest first, cycles once", () => {
  const blocks = [
    { id: "seoul" }, { id: "jongno", parentId: "seoul" }, { id: "stay", parentId: "jongno" },
    { id: "food", parentId: "jongno" }, { id: "other" }, { id: "x", parentId: "other" },
    { id: "loopA", parentId: "loopB" }, { id: "loopB", parentId: "loopA" },
  ];
  assert.deepEqual(groupOrder("seoul", blocks), ["food", "stay", "jongno", "seoul"]);
  assert.deepEqual(groupOrder("other", blocks), ["x", "other"]);
  assert.deepEqual(groupOrder("loopA", blocks), ["loopB", "loopA"]);
  assert.deepEqual(groupOrder("alone", blocks), ["alone"]);
});

test("같은 기록 타이틀: 띄어쓰기·대소문자 무시", () => {
  assert.equal(sameRecordTitle(" Laphroaig 10 년"), sameRecordTitle("laphroaig10년"));
  assert.notEqual(sameRecordTitle("라프로익 10"), sameRecordTitle("라프로익 12"));
});
