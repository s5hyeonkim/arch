import { test } from "node:test";
import assert from "node:assert/strict";
import { isSameRecord, withParentValue } from "./blockOps.js";

test("같은 기록은 분류, 타이틀, 상위가 모두 같아야 한다", () => {
  const a = { keyword: "맛집", title: "광장시장 빈대떡", parentId: "jongno" };
  assert.equal(isSameRecord(a, { keyword: "맛집", title: "광장시장빈대떡", parentId: "jongno" }), true); // 띄어쓰기 무시
  assert.equal(isSameRecord(a, { keyword: "맛집", title: "광장시장 빈대떡", parentId: "trip" }), false); // 상위가 다름
  assert.equal(isSameRecord(a, { keyword: "카페", title: "광장시장 빈대떡", parentId: "jongno" }), false);
  assert.equal(isSameRecord({ ...a, parentId: null }, { ...a, parentId: undefined }), true); // 상위 없음끼리
});

test("상위 칸 값만 바꾸고, 없으면 붙이고, null이면 비운다", () => {
  const pf = { key: "지역", type: { kind: "parent" }, value: { label: "@지역 종로", blockId: "jongno" } };
  const text = { key: "메뉴", type: { kind: "text" }, value: "빈대떡" };
  const to = { label: "@출장 서울", blockId: "trip" };
  assert.deepEqual(withParentValue([text, pf], to), [text, { ...pf, value: to }]);
  assert.deepEqual(withParentValue([text], to, pf), [text, { ...pf, value: to }]);
  assert.deepEqual(withParentValue([text, pf], null), [text, { ...pf, value: null }]);
  assert.deepEqual(withParentValue([text], null, pf), [text]);
});
