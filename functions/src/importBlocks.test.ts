import { test } from "node:test";
import assert from "node:assert/strict";
import { importValue, pickExisting, planImport, readImport, sameTitle, type ExistingBlock } from "./importBlocks.js";

const whisky = {
  levels: ["위스키", "계열", "지역", "증류소", "위스키명"],
  fields: [
    { key: "캐스크", type: { kind: "text" } },
    { key: "NCF", type: { kind: "check" } },
    { key: "ABV", type: { kind: "percent" } },
    { key: "숙성년수", type: { kind: "number" } },
  ],
  rows: [
    { path: ["싱글몰트", "스카치", "아일라", "라프로익", "라프로익 10년"], values: ["버번", false, 40, 10] },
    { path: ["싱글몰트", "스카치", "아일라", "라프로익", "라프로익 쿼터캐스크"], values: ["버번", true, 48, null] },
    { path: ["싱글몰트", "스카치", "스페이사이드", "글렌파클라스", "글렌파클라스 12년"], values: ["셰리", false, 43, 12] },
  ],
};

test("가져오기: 같은 경로의 위 단계는 한 번만 만들고 마지막 단계에 항목을 넣는다", () => {
  const plan = planImport(readImport(whisky), []);
  const titles = plan.blocks.map((b) => `${b.keyword}:${b.title}`);
  assert.deepEqual(titles, [
    "위스키:싱글몰트", "계열:스카치", "지역:아일라", "증류소:라프로익", "위스키명:라프로익 10년",
    "위스키명:라프로익 쿼터캐스크",
    "지역:스페이사이드", "증류소:글렌파클라스", "위스키명:글렌파클라스 12년",
  ]);
  const ten = plan.blocks[4];
  assert.equal(ten.leaf, true);
  assert.equal(ten.parent, plan.blocks[3].ref);
  assert.deepEqual(ten.fields.map((f) => f.key), ["증류소", "캐스크", "NCF", "ABV", "숙성년수"]);
  assert.deepEqual((ten.fields[0].value as { label: string }).label, "@증류소 라프로익");
  // 빈 칸(숙성년수 null)은 그 줄에서 뺀다
  assert.deepEqual(plan.blocks[5].fields.map((f) => f.key), ["증류소", "캐스크", "NCF", "ABV"]);
  assert.equal(plan.blocks[6].parent, plan.blocks[1].ref); // 스페이사이드는 같은 스카치 아래
  assert.equal(plan.blocks[0].parent, null);
  assert.equal(plan.reused + plan.merged + plan.skipped.length, 0);
});

test("가져오기: 이미 있는 내 기록은 같은 상위 아래일 때만 다시 쓴다", () => {
  const existing: ExistingBlock[] = [
    { id: "a", keyword: "위스키", title: "싱글 몰트", parentId: null, at: 1 },
    { id: "b", keyword: "계열", title: "스카치", parentId: "a", at: 1 },
    { id: "x", keyword: "계열", title: "스카치", parentId: "다른곳", at: 9 },
    { id: "c", keyword: "위스키명", title: "글렌파클라스 12년", parentId: "zzz", at: 1 },
  ];
  const plan = planImport(readImport(whisky), existing);
  assert.equal(plan.reused, 2); // 싱글몰트(띄어쓰기 무시), 스카치(a 아래 b)
  assert.equal(plan.blocks[0].keyword, "지역");
  assert.equal(plan.blocks[0].parent, "b");
  assert.equal(plan.merged, 0); // 글렌파클라스 12년은 다른 상위 아래라 같은 기록이 아님
});

test("가져오기: 같은 경로의 마지막 단계가 또 나오면 같은 기록으로 추가", () => {
  const input = readImport({
    levels: ["시음"],
    fields: [{ key: "점수", type: { kind: "score", max: 5 } }],
    rows: [{ path: ["라프로익 10"], values: [4] }, { path: ["라프로익 10"], values: [4.5] }],
  });
  const plan = planImport(input, [{ id: "old", keyword: "시음", title: "라프로익10", parentId: null, at: 1 }]);
  assert.equal(plan.blocks.length, 2);
  assert.equal(plan.merged, 2);
  assert.ok(plan.blocks.every((b) => b.leaf && b.parent === null));
});

test("상위 회차: 줄 언제와 같은 날 · 없으면 최근 언제(하위 유무 무시)", () => {
  const day2025 = Date.UTC(2025, 2, 12);
  const day2026 = Date.UTC(2026, 2, 12);
  const oldWithKids = { id: "old", keyword: "박람회", title: "서울카페쇼", parentId: null, at: day2025 };
  const neu = { id: "neu", keyword: "박람회", title: "서울카페쇼", parentId: null, at: day2026 };
  assert.equal(pickExisting([oldWithKids, neu])?.id, "neu");
  assert.equal(pickExisting([oldWithKids, neu], day2025)?.id, "old");
  assert.equal(pickExisting([oldWithKids, neu], day2026)?.id, "neu");
  const input = readImport({
    levels: ["박람회", "부스"],
    fields: [{ key: "위치", type: { kind: "text" } }],
    rows: [{ path: ["서울카페쇼", "지에스티"], values: ["A1"], at: day2026 }],
  });
  const plan = planImport(input, [oldWithKids, neu]);
  assert.equal(plan.reused, 1);
  assert.equal(plan.blocks[0].parent, "neu");
  assert.equal(plan.blocks[0].keyword, "부스");
});

test("가져오기: 빈 계층 칸은 건너뛰고, 앞 줄의 마지막 단계도 위 단계로 다시 쓴다", () => {
  const input = readImport({
    levels: ["여행", "지역", "일정"],
    fields: [{ key: "메모", type: { kind: "text" } }],
    rows: [
      { path: ["국내", "", "여름휴가"], values: ["a"] },
      { path: ["국내", "서울", ""], values: ["b"] },
      { path: ["국내", "서울", "가을"], values: ["c"] },
      { path: ["", "", ""], values: ["d"] },
    ],
  });
  const plan = planImport(input, []);
  const s = plan.blocks.map((b) => `${b.keyword}:${b.title}<${b.parent ?? "-"}`);
  assert.deepEqual(s, ["여행:국내<-", "일정:여름휴가<new:0", "지역:서울<new:0", "일정:가을<new:2"]);
  assert.deepEqual(plan.skipped, [{ row: 4, reason: "path_empty" }]);
});

test("가져오기: 틀린 값·긴 타이틀·시간은 그 줄만 건너뛴다", () => {
  const input = readImport({
    levels: ["시음"],
    fields: [{ key: "점수", type: { kind: "number" } }, { key: "보유", type: { kind: "check" } }],
    rows: [
      { path: ["a"], values: ["많이", true] },
      { path: ["x".repeat(41)], values: [] },
      { path: ["b"], values: [1, "네"] },
      { path: ["c"], values: [1, true], at: Date.UTC(1999, 0, 1) },
      { path: ["d"], values: [2, false], at: Date.UTC(2026, 0, 1) },
    ],
  });
  const plan = planImport(input, []);
  assert.deepEqual(plan.skipped, [
    { row: 1, reason: "value_bad", key: "점수" },
    { row: 2, reason: "title_long", key: "시음" },
    { row: 3, reason: "value_bad", key: "보유" },
    { row: 4, reason: "time_bad" },
  ]);
  assert.equal(plan.blocks.length, 1);
  assert.equal(plan.blocks[0].at, Date.UTC(2026, 0, 1));
});

test("가져오기 요청 모양 검사", () => {
  const reason = (data: unknown) => {
    try { readImport(data); return "ok"; } catch (e) { return ((e as { details?: { items?: { problem: string }[] } }).details?.items?.[0]?.problem) ?? "?"; }
  };
  const base = { levels: ["시음"], fields: [], rows: [{ path: ["a"], values: [] }] };
  assert.equal(reason(base), "ok");
  assert.equal(reason({ ...base, levels: [] }), "levels_shape");
  assert.equal(reason({ ...base, levels: Array(9).fill("a") }), "levels_shape");
  assert.equal(reason({ ...base, levels: ["시 음"] }), "keyword_char");
  assert.equal(reason({ ...base, fields: [{ key: "x", type: { kind: "place" } }] }), "kind_bad");
  assert.equal(reason({ ...base, fields: [{ key: "시음", type: { kind: "text" } }] }), "key_is_level");
  assert.equal(reason({ ...base, fields: [{ key: "a", type: { kind: "text" } }, { key: "a", type: { kind: "text" } }] }), "key_duplicate");
  assert.equal(reason({ ...base, rows: Array(201).fill({ path: ["a"], values: [] }) }), "rows_shape");
  assert.equal(reason({ ...base, rows: [{ path: ["a", "b"], values: [] }] }), "row_shape");
  const r = readImport({ ...base, fields: [{ key: "점수", type: { kind: "score", max: 7 } }, { key: "가격", type: { kind: "money" } }] });
  assert.deepEqual(r.fields.map((f) => f.type), [{ kind: "score", max: 5 }, { kind: "money", code: "KRW" }]);
});

test("가져오기 값 읽기", () => {
  assert.equal(importValue("text", "  "), undefined);
  assert.equal(importValue("text", 3), null);
  assert.deepEqual(importValue("items", [" 복숭아", "", "꿀"]), ["복숭아", "꿀"]);
  assert.deepEqual(importValue("choices", [" 친구", "가족", "친구"]), ["친구", "가족"]);
  assert.equal(importValue("choice", " 골목 "), "골목");
  assert.equal(importValue("check", false), false);
  assert.equal(importValue("date", "2026-10-03"), "2026/10/03");
  assert.equal(importValue("date", "어제"), null);
  assert.equal(sameTitle(" 라프로익 10년 "), sameTitle("라프로익10년"));
});

test("가져오기: 다중 선택 옵션을 받아 칸에 넣는다", () => {
  const input = readImport({
    levels: ["여행"],
    fields: [{ key: "동행", type: { kind: "choices", options: ["친구", "가족", "혼자"] } }],
    rows: [{ path: ["서울"], values: [["친구", "가족"]] }],
  });
  assert.deepEqual(input.fields[0].type, { kind: "choices", options: ["친구", "가족", "혼자"] });
  const plan = planImport(input, []);
  const leaf = plan.blocks.find((b) => b.leaf)!;
  assert.equal((leaf.fields.find((f) => f.key === "동행")!.type as { kind: string }).kind, "choices");
  assert.deepEqual(leaf.fields.find((f) => f.key === "동행")!.value, ["친구", "가족"]);
});

test("가져오기: 칸에 종류를 따로 적으면(@종류 타이틀) 그 칸만 그 종류", () => {
  const input = readImport({
    levels: ["여행", "지역"],
    fields: [{ key: "메모", type: { kind: "text" } }],
    rows: [
      { path: ["국내", { keyword: "도시", title: "부산" }], values: ["a"] },
      { path: ["국내", "서울"], values: ["b"] },
      { path: [{ keyword: "메모", title: "x" }, "y"], values: ["c"] },
    ],
  });
  const plan = planImport(input, []);
  assert.deepEqual(plan.blocks.map((b) => `${b.keyword}:${b.title}`), ["여행:국내", "도시:부산", "지역:서울"]);
  assert.deepEqual(plan.skipped, [{ row: 3, reason: "key_is_level", key: "메모" }]);
});

test("가져오기: 요약·본문 열은 맨 아래 기록에만, 길면 그 줄을 건너뛴다(12-08)", () => {
  const plan = planImport(readImport({
    levels: ["위스키"],
    fields: [],
    rows: [
      { path: ["라프로익 10년"], values: [], subtitle: " 바닷가\n스모크 ", body: "첫 잔\r\n\r\n\r\n\r\n둘째 잔" },
      { path: ["라프로익 쿼터캐스크"], values: [], subtitle: "가".repeat(41) },
      { path: ["글렌파클라스 12년"], values: [], body: "  " },
    ],
  }), []);
  assert.equal(plan.blocks.length, 2);
  assert.equal(plan.blocks[0].subtitle, "바닷가 스모크");
  assert.equal(plan.blocks[0].body, "첫 잔\n\n둘째 잔");
  assert.equal(plan.blocks[1].body, undefined);
  assert.deepEqual(plan.skipped, [{ row: 2, reason: "subtitle_long" }]);
});

test("가져오기: 날짜가 기간이면 끝을 적고, 끝이 앞서거나 1년을 넘으면 건너뛴다(12-09)", () => {
  const day = 86_400_000;
  const at = Date.UTC(2025, 3, 3);
  const plan = planImport(readImport({
    levels: ["여행"],
    fields: [],
    rows: [
      { path: ["제주"], values: [], at, end: at + 2 * day },
      { path: ["부산"], values: [], at, end: at - day },
      { path: ["강릉"], values: [], at, end: at + 400 * day },
      { path: ["서울"], values: [], at },
    ],
  }), [], Date.UTC(2026, 0, 1));
  assert.deepEqual(plan.blocks.map((b) => [b.title, b.end]), [["제주", at + 2 * day], ["서울", undefined]]);
  assert.deepEqual(plan.skipped, [{ row: 2, reason: "time_bad" }, { row: 3, reason: "period_long" }]);
});
