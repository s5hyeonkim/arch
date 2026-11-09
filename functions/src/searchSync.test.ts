import assert from "node:assert/strict";
import test from "node:test";
import { blockIndexDoc, postIndexDoc, type IndexBlock, type IndexLink } from "./searchSync.js";

const tasting: IndexBlock = {
  id: "blk_9f2",
  ownerId: "u_julie",
  keyword: "시음",
  title: "글렌그란트 15년",
  listable: true,
  fields: [
    { key: "바틀명", type: { kind: "text" }, value: "글렌그란트 15년" },
    { key: "노즈", type: { kind: "items" }, value: ["복숭아", "자두", "사과"] },
    { key: "도수", type: { kind: "pct" }, value: 40 },
    { key: "점수", type: { kind: "score", max: 5 }, value: 4.5 },
    { key: "가격", type: { kind: "money", code: "KRW" }, value: 18000 },
    { key: "정보", type: { kind: "pairs", }, value: [{ k: "a", v: "(1)" }, { k: "b", v: "2" }] },
    { key: "빈칸", type: { kind: "text" }, value: null },
  ],
};

test("a block document unfolds each field by its type tag", () => {
  const doc = blockIndexDoc(tasting, [], 10);
  assert.equal(doc.v["도수"].pct, 40);
  assert.equal(doc.v["가격"].money_KRW, 18000);
  assert.deepEqual(doc.v["정보"].pairs, ["a=1", "b=2"]);
  assert.deepEqual(doc.v["노즈"].items, ["복숭아", "자두", "사과"]);
  assert.equal(doc.v["점수"].score5, 4.5);
  assert.equal(doc.v["바틀명"].text, "글렌그란트 15년");
  assert.equal(doc.v["빈칸"], undefined);
  assert.deepEqual(doc.keys, ["바틀명", "노즈", "도수", "점수", "가격", "정보", "빈칸"]);
});

test("public posts stay in postIds and the owner's private posts stay in myPostIds", () => {
  const links: IndexLink[] = [
    { postId: "pst_public", postAuthorId: "u_other", postListable: true },
    { postId: "pst_mine", postAuthorId: "u_julie", postListable: false },
    { postId: "pst_hidden", postAuthorId: "u_other", postListable: false },
  ];
  const doc = blockIndexDoc(tasting, links, 10);
  assert.deepEqual(doc.postIds, ["pst_public"]);
  assert.deepEqual(doc.myPostIds, ["pst_public", "pst_mine"]);
  assert.equal(doc.listable, true);
});

test("a private block drops out of the post document", () => {
  const hidden: IndexBlock = { ...tasting, id: "blk_hidden", listable: false, keyword: "비밀" };
  const doc = postIndexDoc(
    {
      id: "pst_1",
      authorId: "u_julie",
      title: "오늘",
      body: "잔을 비웠다",
      listable: true,
      reactionScore: 1.5,
      publishedAt: 20,
    },
    [tasting, hidden],
  );
  assert.deepEqual(doc.blockKeywords, ["시음"]);
  assert.deepEqual(doc.blockTitles, ["글렌그란트 15년"]);
  assert.equal(doc.blockText.includes("복숭아"), true);
  assert.equal(doc.blockText.includes("비밀"), false);
  assert.equal(doc.keys.includes("노즈"), true);
  assert.equal(doc.reactionScore, 1.5);
});
