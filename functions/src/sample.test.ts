import { test } from "node:test";
import assert from "node:assert/strict";
import { sampleBlocks, SAMPLE_SETS } from "./sample.js";
import { parentIdOf } from "./publishPost.js";

test("예시 블록: 조부모 → 부모 → 자식, 같은 기록 2번, 블록 링크", () => {
  const blocks = sampleBlocks("u1");
  const byId = new Map(blocks.map((b) => [b.id, b]));
  const japan = blocks.find((b) => b.title === "서울")!;
  const kyoto = blocks.find((b) => b.title === "1일차")!;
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

test("관심사 예시는 통계가 나오게: 형제 3곳·같은 기록 2회·공통 숫자 항목", () => {
  for (const set of SAMPLE_SETS) {
    const blocks = set.blocks("u1");
    const groups = new Map<string, typeof blocks>();
    for (const b of blocks) {
      const p = parentIdOf(b.fields);
      if (!p) continue;
      const k = `${p}|${b.keyword}`;
      groups.set(k, [...(groups.get(k) ?? []), b]);
    }
    // 하위·비교 탭: 같은 상위·같은 분류에 서로 다른 타이틀 3개 + 공통 숫자/통화/점수
    const rankReady = [...groups.values()].some((list) => {
      if (new Set(list.map((b) => b.title)).size < 3) return false;
      const numericKeys = (b: (typeof blocks)[number]) =>
        new Set(b.fields.filter((f) => ["money", "number", "score"].includes((f.type as { kind: string }).kind)).map((f) => f.key));
      // 같은 타이틀은 최근만(형제 한 곳) — 타이틀마다 대표 하나
      const reps = [...new Map(list.map((b) => [b.title, b])).values()];
      if (reps.length < 3) return false;
      const first = numericKeys(reps[0]);
      return [...first].some((k) => reps.every((b) => numericKeys(b).has(k)));
    });
    assert.ok(rankReady, `${set.key}: 타이틀 3+·공통 숫자`);
    // 비교 탭 "지난번": 같은 기록(분류·타이틀·상위)이 2회 이상이고 숫자 값이 달라야 함
    const keys = blocks.map((b) => `${b.keyword}|${b.title}|${parentIdOf(b.fields)}`);
    const dup = keys.find((k, i) => keys.indexOf(k) !== i);
    assert.ok(dup, `${set.key}: 같은 기록 2회`);
    const same = blocks.filter((b) => `${b.keyword}|${b.title}|${parentIdOf(b.fields)}` === dup);
    const numVals = (b: (typeof blocks)[number]) =>
      b.fields.filter((f) => ["money", "number", "score"].includes((f.type as { kind: string }).kind)).map((f) => `${f.key}:${f.value}`);
    assert.ok(same.some((b, i) => same.some((o, j) => i !== j && numVals(b).join() !== numVals(o).join())), `${set.key}: 같은 기록 숫자 변화`);
  }
});

test("살림 지출은 금액·구분·냈음을 공통으로 쓰고, 장보기만 품목", () => {
  const blocks = SAMPLE_SETS.find((x) => x.key === "home")!.blocks("u1").filter((b) => b.keyword === "지출");
  assert.equal(blocks.length, 7);
  for (const b of blocks) {
    const keys = new Set(b.fields.map((f) => f.key));
    assert.ok(keys.has("금액") && keys.has("구분") && keys.has("냈음"), b.title);
    if (b.title === "이마트") assert.ok(keys.has("품목"), b.title);
    else assert.ok(!keys.has("품목"), b.title);
  }
});

test("관심사 예시는 묶음마다 깊이 3·기록 9개 안팎(여행은 일정 둘이라 더 큼)", () => {
  for (const set of SAMPLE_SETS) {
    const blocks = set.blocks("u1");
    if (set.key === "travel") assert.ok(blocks.length >= 9 && blocks.length <= 14, set.key);
    else assert.equal(blocks.length, 9, set.key);
    const byId = new Map(blocks.map((b) => [b.id, b]));
    const depthOf = (id: string): number => {
      let d = 1;
      let p = parentIdOf(byId.get(id)!.fields);
      while (p) {
        d += 1;
        p = parentIdOf(byId.get(p)!.fields);
      }
      return d;
    };
    const depths = blocks.map((b) => depthOf(b.id));
    assert.equal(Math.max(...depths), 3, set.key);
    assert.ok(depths.includes(1) && depths.includes(2) && depths.includes(3), set.key);
  }
  const travel = SAMPLE_SETS.find((x) => x.key === "travel")!.blocks("u1");
  // 2026-11-18: 위치만 나타내는 지역 기록은 두지 않는다(장소 항목이 맡음). 가운데는 하루 일정.
  assert.equal(travel.filter((b) => b.keyword === "지역").length, 0);
  const days = travel.filter((b) => b.keyword === "일정").map((b) => b.title).sort();
  assert.deepEqual(days, ["1일차", "2일차"]);
  const stay = travel.find((b) => b.keyword === "숙박")!;
  assert.equal(parentIdOf(stay.fields), travel.find((b) => b.title === "서울")!.id);
});

test("여행·맛집 링크는 최근 같은 기록(빈대떡·대림창고 2회째)을 가리킨다", () => {
  const travel = SAMPLE_SETS.find((x) => x.key === "travel")!.blocks("u1");
  const food = SAMPLE_SETS.find((x) => x.key === "food")!.blocks("u1");
  const palace = travel.find((b) => b.title === "경복궁")!;
  const noodle = food.find((b) => b.title === "성수 칼국수")!;
  const linkOf = (b: (typeof travel)[number]) => b.fields.find((f) => (f.type as { kind: string }).kind === "block")!;
  assert.equal((linkOf(palace).value as { blockId: string }).blockId, "sample_u1_ramen2");
  assert.equal((linkOf(noodle).value as { blockId: string }).blockId, "sample_u1_food_cafe2");
});

test("여행·맛집 예시는 장소 보기용 좌표가 있다", () => {
  const placeOf = (b: { fields: { key: string; type: { kind: string }; value: unknown }[] }) =>
    b.fields.find((f) => f.type.kind === "place" && f.key === "장소");
  const travel = SAMPLE_SETS.find((x) => x.key === "travel")!.blocks("u1");
  const food = SAMPLE_SETS.find((x) => x.key === "food")!.blocks("u1");
  // 종로 잎(맛집·명소·숙박) · 성수 잎(카페·맛집)에 좌표.
  const jongnoLeaves = travel.filter((b) => ["맛집", "명소", "숙박"].includes(b.keyword) && b.title !== "연남동 칼국수" && b.title !== "경의선숲길");
  for (const b of jongnoLeaves) {
    const p = placeOf(b)?.value as { name?: string; x?: number; y?: number } | undefined;
    assert.ok(p && typeof p.x === "number" && typeof p.y === "number", b.title);
  }
  const seongsuLeaves = food.filter((b) => ["카페", "맛집"].includes(b.keyword));
  const coords = new Set<string>();
  for (const b of seongsuLeaves) {
    const p = placeOf(b)?.value as { name?: string; x?: number; y?: number } | undefined;
    assert.ok(p && typeof p.x === "number" && typeof p.y === "number", b.title);
    coords.add(`${p!.x},${p!.y}`);
  }
  // 같은 좌표만 있으면 장소 보기에서 한 점으로 뭉친다.
  assert.ok(coords.size >= 5, "성수 장소 좌표가 서로 달라야 함");
});

test("선택 칸 예시: 주인 기록에 옵션·색·하위기록도 사용, 아래 기록은 값만", () => {
  const kind = (f: { type: unknown }) => (f.type as { kind: string }).kind;
  const travel = SAMPLE_SETS.find((x) => x.key === "travel")!.blocks("u1");
  const seoul = travel.find((b) => b.title === "서울")!;
  const theme = seoul.fields.find((f) => f.key === "테마")!;
  const t = theme.type as { kind: string; options: string[]; scope: string; colors: Record<string, string> };
  assert.equal(t.kind, "choices");
  assert.equal(t.scope, "subtree");
  assert.deepEqual(t.options, ["궁궐", "시장", "산책", "정원"]);
  assert.equal(Object.keys(t.colors).length, 4);
  const picks = travel.flatMap((b) => b.fields.filter((f) => f.key === "테마" && b !== seoul));
  assert.ok(picks.length >= 4);
  for (const p of picks) {
    assert.equal(kind(p), "choices");
    assert.equal((p.type as { options?: unknown }).options, undefined);
    for (const v of p.value as string[]) assert.ok(t.options.includes(v), v);
  }
  const home = SAMPLE_SETS.find((x) => x.key === "home")!.blocks("u1");
  const bag = home.find((b) => b.title === "생활비")!;
  const def = bag.fields.find((f) => f.key === "구분")!;
  assert.equal(kind(def), "choice");
  for (const b of home.filter((x) => x.keyword === "지출")) {
    const f = b.fields.find((x) => x.key === "구분")!;
    assert.ok(((def.type as { options: string[] }).options).includes(f.value as string), b.title);
  }
});
