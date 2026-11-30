import { test } from "node:test";
import assert from "node:assert/strict";
import { esc, javaHash, keywordColor, KEYWORD_COLORS, moneyText, newToken, renderPage, valueHtml, whenText, type PublicPage, type PublicRecord } from "./publicLink.js";

const rec = (id: string, over: Partial<PublicRecord> = {}): PublicRecord => ({
  id, keyword: "여행", title: id, subtitle: "", body: "", at: Date.UTC(2026, 3, 2, 5, 30), end: null, photos: [], fields: [], childIds: [], ...over,
});

test("javaHash matches Java String.hashCode", () => {
  assert.equal(javaHash(""), 0);
  assert.equal(javaHash("a"), 97);
  assert.equal(javaHash("hello"), 99162322);
  assert.equal(javaHash("맛집"), 0xb9db * 31 + 0xc9d1 | 0);
});

test("keyword color uses assigned index, else name hash", () => {
  assert.equal(keywordColor("맛집", { 맛집: 3 }), KEYWORD_COLORS[3]);
  assert.equal(keywordColor("hello", {}), KEYWORD_COLORS[(99162322 & 0x7fffffff) % 10]);
});

test("escape and money and when", () => {
  assert.equal(esc(`<a href="x">'&`), "&lt;a href=&quot;x&quot;&gt;&#39;&amp;");
  assert.equal(moneyText(15000), "15,000원");
  assert.equal(moneyText(1200, "JPY"), "1,200엔");
  // 서울 14:30(UTC 05:30), 목요일
  assert.equal(whenText(Date.UTC(2026, 3, 2, 5, 30), null), "2026년 4월 2일 목 14:30");
  assert.equal(whenText(Date.UTC(2026, 3, 2, 5, 30), Date.UTC(2026, 3, 4, 5, 30)), "2026년 4월 2일 ~ 4일");
  assert.match(newToken(), /^[A-Za-z0-9_-]{22}$/);
});

test("links inside scope are anchors, outside are plain text", () => {
  const records = new Map([["in", rec("in", { title: "긴카쿠지" })]]);
  const outside = new Map([["out", "다른 여행"]]);
  const f = { key: "근처", type: { kind: "block" }, value: [{ blockId: "in" }, { blockId: "out" }, { blockId: "gone" }] };
  const html = valueHtml(f, { records, outside });
  assert.match(html, /<a class="ref" href="#r-in">긴카쿠지<\/a>/);
  assert.match(html, /<span class="ref off">다른 여행<\/span>/);
  assert.ok(!html.includes("gone"));
});

test("page has noindex, no parent, body, children and report form; escapes user text", () => {
  const kid = rec("kid", { title: "찻집", keyword: "카페" });
  const root = rec("root", {
    title: "교토 <사흘>", body: "첫날은 비\n둘째 날 해", childIds: ["kid"],
    fields: [
      { key: "상위", type: { kind: "parent" }, value: { blockId: "secret-parent", title: "비밀 여행 묶음" } },
      { key: "예산", type: { kind: "money", code: "KRW" }, value: 820000 },
      { key: "재방문", type: { kind: "check" }, value: true },
    ],
  });
  const page: PublicPage = { token: "tok_tok_tok_tok_tok", root, records: new Map([["root", root], ["kid", kid]]), colors: {}, outside: new Map() };
  const html = renderPage(page, () => "");
  assert.match(html, /name="robots" content="noindex/);
  assert.ok(html.includes("교토 &lt;사흘&gt;"));
  assert.ok(!html.includes("비밀 여행 묶음"), "상위는 끊는다");
  assert.ok(html.includes("820,000원"));
  assert.ok(html.includes("첫날은 비\n둘째 날 해"));
  assert.ok(html.includes('href="#r-kid"'));
  assert.ok(html.includes('id="r-kid"'));
  assert.ok(html.includes('action="/r/tok_tok_tok_tok_tok/report/"'));
  assert.ok(!html.includes("<img"), "주소 없는 사진은 그리지 않음");
});
