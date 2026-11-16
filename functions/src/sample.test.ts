import { test } from "node:test";
import assert from "node:assert/strict";
import { sampleBlocks, SAMPLE_SETS } from "./sample.js";
import { parentIdOf } from "./publishPost.js";

test("예시 블록: 조부모 → 부모 → 자식, 같은 기록 2번, 블록 링크", () => {
  const blocks = sampleBlocks("u1");
  const byId = new Map(blocks.map((b) => [b.id, b]));
  const japan = blocks.find((b) => b.title === "서울")!;
  const kyoto = blocks.find((b) => b.title === "종로")!;
  assert.equal(parentIdOf(japan.fields), null);
  assert.equal(parentIdOf(kyoto.fields), japan.id);
  const ramen = blocks.filter((b) => b.keyword === "맛집" && b.title === "광장시장 빈대떡");
  assert.equal(ramen.length, 2);
  for (const r of ramen) assert.equal(parentIdOf(r.fields), kyoto.id);
  const inari = blocks.find((b) => b.title === "경복궁")!;
  const link = inari.fields.find((f) => (f.type as { kind: string }).kind === "block")!;
  assert.ok(byId.has((link.value as { blockId: string }).blockId));
  assert.equal(new Set(blocks.map((b) => b.id)).size, blocks.length);
});

import { dateValue } from "./publishPost.js";

test("날짜 값은 실제 있는 날짜만, YYYY/MM/DD로 저장", () => {
  assert.equal(dateValue("2025/04/03"), "2025/04/03");
  assert.equal(dateValue("2025-04-03"), "2025/04/03");
  assert.equal(dateValue("2025.4.3"), "2025/04/03");
  assert.equal(dateValue("2025/02/30"), null);
  assert.equal(dateValue(20250403), null);
  // 기간(2026-11-11)
  assert.equal(dateValue("2025/04/03~2025/04/05"), "2025/04/03~2025/04/05");
  assert.equal(dateValue("2025/04/03 ~ 04/05"), "2025/04/03~2025/04/05");
  assert.equal(dateValue("2025/04/03~5"), "2025/04/03~2025/04/05");
  assert.equal(dateValue("2025-04-03 - 2025-04-05"), "2025/04/03~2025/04/05");
  assert.equal(dateValue("2025/04/03~2025/04/03"), "2025/04/03");
  assert.equal(dateValue("2025/04/05~04/03"), null);
});

test("관심사 예시: 묶음마다 맨 위 → 하위, 같은 기록이 있고, id가 겹치지 않음", () => {
  const all = SAMPLE_SETS.flatMap((x) => x.blocks("u1"));
  assert.equal(new Set(all.map((b) => b.id)).size, all.length);
  for (const set of SAMPLE_SETS) {
    const blocks = set.blocks("u1");
    const byId = new Map(blocks.map((b) => [b.id, b]));
    assert.equal(parentIdOf(blocks[0].fields), null, set.key);
    // 상위는 같은 묶음 안 기록
    for (const b of blocks) {
      const p = parentIdOf(b.fields);
      if (p) assert.ok(byId.has(p), `${set.key} ${b.title}`);
      assert.ok([...b.title].length <= 40);
      assert.ok(!/\(\d+\)$/.test(b.title));
    }
    // 같은 기록(분류·타이틀·상위가 같은 것) 두 번 이상
    const keys = blocks.map((b) => `${b.keyword}|${b.title}|${parentIdOf(b.fields)}`);
    assert.ok(keys.some((k, i) => keys.indexOf(k) !== i), set.key);
  }
});

test("관심사 예시는 통계가 나오게: 같은 상위 아래 같은 분류에 서로 다른 타이틀이 둘 이상이고 같은 숫자 항목을 쓴다", () => {
  for (const set of SAMPLE_SETS) {
    const blocks = set.blocks("u1");
    const groups = new Map<string, typeof blocks>();
    for (const b of blocks) {
      const p = parentIdOf(b.fields);
      if (!p) continue;
      const k = `${p}|${b.keyword}`;
      groups.set(k, [...(groups.get(k) ?? []), b]);
    }
    const good = [...groups.values()].some((list) => {
      if (new Set(list.map((b) => b.title)).size < 2) return false;
      const numericKeys = (b: (typeof blocks)[number]) =>
        new Set(b.fields.filter((f) => ["money", "number", "score"].includes((f.type as { kind: string }).kind)).map((f) => f.key));
      const first = numericKeys(list[0]);
      return [...first].some((k) => list.every((b) => numericKeys(b).has(k)));
    });
    assert.ok(good, set.key);
  }
});
