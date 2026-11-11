import { test } from "node:test";
import assert from "node:assert/strict";
import { sampleBlocks } from "./sample.js";
import { parentIdOf } from "./publishPost.js";

test("예시 블록: 조부모 → 부모 → 자식, 같은 기록 2번, 블록 링크", () => {
  const blocks = sampleBlocks("u1");
  const byId = new Map(blocks.map((b) => [b.id, b]));
  const japan = blocks.find((b) => b.title === "2025 서울")!;
  const kyoto = blocks.find((b) => b.title === "종로 2박")!;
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
