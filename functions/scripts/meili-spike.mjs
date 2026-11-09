/**
 * Meilisearch에 검색 문서를 넣고 명세 조회가 되는지 확인한다.
 * 앱 검색을 바꾸지 않는다. 서버는 127.0.0.1:7700 개발 모드.
 *
 *   node scripts/meili-spike.mjs
 */
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { blockIndexDoc, postIndexDoc } = require("../lib/searchSync.js");

const host = process.env.MEILI_HOST ?? "http://127.0.0.1:7700";

const tasting = {
  id: "blk_public",
  ownerId: "u_julie",
  keyword: "시음",
  title: "글렌그란트 15년",
  listable: true,
  fields: [
    { key: "바틀명", type: { kind: "text" }, value: "글렌그란트 15년" },
    { key: "노즈", type: { kind: "items" }, value: ["복숭아", "자두"] },
    { key: "도수", type: { kind: "pct" }, value: 40 },
    { key: "점수", type: { kind: "score", max: 5 }, value: 4.5 },
    { key: "가격", type: { kind: "money", code: "KRW" }, value: 18000 },
    { key: "정보", type: { kind: "pairs" }, value: [{ k: "a", v: "(1)" }] },
  ],
};

const jam = {
  ...tasting,
  id: "blk_jam",
  title: "달콤한 잼",
  fields: [
    { key: "노즈", type: { kind: "items" }, value: ["복숭아 잼"] },
    { key: "도수", type: { kind: "pct" }, value: 30 },
    { key: "점수", type: { kind: "score", max: 5 }, value: 3 },
  ],
};

const cooking = {
  id: "blk_cook",
  ownerId: "u_kim",
  keyword: "요리",
  title: "파스타",
  listable: true,
  fields: [{ key: "점수", type: { kind: "score", max: 5 }, value: 5 }],
};

const hidden = { ...tasting, id: "blk_hidden", listable: false, keyword: "시음" };

const links = (postId, authorId, listable) => [{ postId, postAuthorId: authorId, postListable: listable }];

const blocks = [
  blockIndexDoc(tasting, links("pst_1", "u_julie", true), 1),
  blockIndexDoc(jam, links("pst_2", "u_julie", true), 1),
  blockIndexDoc(cooking, links("pst_3", "u_kim", true), 1),
  blockIndexDoc(hidden, links("pst_4", "u_julie", false), 1),
];

const posts = [
  postIndexDoc(
    { id: "pst_1", authorId: "u_julie", title: "오늘", body: "잔을 비웠다", listable: true, reactionScore: 2, publishedAt: 300 },
    [tasting],
  ),
  postIndexDoc(
    { id: "pst_2", authorId: "u_julie", title: "잼", body: "달다", listable: true, reactionScore: 0.4, publishedAt: 200 },
    [jam],
  ),
  postIndexDoc(
    { id: "pst_3", authorId: "u_kim", title: "저녁", body: "파스타를 먹었다", listable: true, reactionScore: 1.2, publishedAt: 100 },
    [cooking],
  ),
  postIndexDoc(
    { id: "pst_4", authorId: "u_julie", title: "숨긴 기록", body: "비공개 본문", listable: false, reactionScore: 3, publishedAt: 400 },
    [hidden],
  ),
];

const blockFilters = [
  "keyword",
  "listable",
  "ownerId",
  "keys",
  "postIds",
  "myPostIds",
  "v.도수.pct",
  "v.점수.score5",
  "v.노즈.items",
  "v.정보.pairs",
  "v.향.text",
];

async function main() {
  const health = await fetch(`${host}/health`).then((res) => res.json()).catch((error) => {
    throw new Error(`Meilisearch에 연결하지 못했습니다. ${error.message}`);
  });
  const version = await fetch(`${host}/version`).then((res) => res.json());
  console.log(`server ${version.pkgVersion} health ${health.status}`);

  await reset("blocks_idx");
  await reset("posts_idx");

  await update("blocks_idx", {
    filterableAttributes: blockFilters,
    searchableAttributes: ["keyword", "title", "keys"],
  });
  console.log("filterable *: 패턴으로 받아 주지만 listable이나 v.도수.pct에 적용되지 않음");
  await update("posts_idx", {
    filterableAttributes: ["listable", "authorId"],
    searchableAttributes: ["title", "body", "blockKeywords", "blockTitles", "blockText", "keys"],
    sortableAttributes: ["reactionScore", "publishedAt"],
  });

  await add("blocks_idx", blocks);
  await add("posts_idx", posts);

  const cases = [
    ["blocks @시음 공개", "blocks_idx", { filter: 'keyword = "시음" AND listable = true' }],
    ["blocks 도수·점수·노즈", "blocks_idx", {
      filter: 'keyword = "시음" AND listable = true AND v.도수.pct >= 40 AND v.점수.score5 >= 4 AND v.노즈.items = "복숭아"',
    }],
    ["blocks 노즈 복숭아 잼은 복숭아와 다름", "blocks_idx", { filter: 'v.노즈.items = "복숭아 잼"' }],
    ["blocks 정보 a=1 공개만", "blocks_idx", { filter: 'v.정보.pairs = "a=1" AND listable = true' }],
    ["blocks 주인 비공개 글", "blocks_idx", { filter: 'listable = false AND myPostIds = "pst_4"' }],
    ["posts 글렌", "posts_idx", { q: "글렌" }],
    ["posts 글렌그란트", "posts_idx", { q: "글렌그란트" }],
    ["posts 복숭아", "posts_idx", { q: "복숭아" }],
    ["posts 복숭", "posts_idx", { q: "복숭" }],
    ["posts 비웠", "posts_idx", { q: "비웠" }],
    ["posts 공개만 반응순", "posts_idx", { q: "", filter: "listable = true", sort: ["reactionScore:desc"] }],
    ["posts 비공개 본문", "posts_idx", { q: "비공개" }],
    ["posts 비공개 본문 공개만", "posts_idx", { q: "비공개", filter: "listable = true" }],
  ];

  for (const [name, index, body] of cases) {
    console.log(`${name}: ${await idsOf(index, body)}`);
  }

  const late = blockIndexDoc(
    {
      id: "blk_late",
      ownerId: "u_julie",
      keyword: "시음",
      title: "나중",
      listable: true,
      fields: [{ key: "여운", type: { kind: "text" }, value: "스모키" }],
    },
    links("pst_1", "u_julie", true),
    2,
  );
  await add("blocks_idx", [late]);
  console.log(`blocks 설정에 없던 여운 칸: ${await idsOf("blocks_idx", { filter: 'v.여운.text = "스모키"' })}`);
}

async function reset(uid) {
  const deleted = await fetch(`${host}/indexes/${uid}`, { method: "DELETE" });
  if (deleted.status !== 404) await waitTask((await deleted.json()).taskUid);
  const created = await fetch(`${host}/indexes`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ uid, primaryKey: "id" }),
  }).then((res) => res.json());
  await waitTask(created.taskUid);
}

async function update(uid, settings) {
  const task = await fetch(`${host}/indexes/${uid}/settings`, {
    method: "PATCH",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(settings),
  }).then((res) => res.json());
  const done = await waitTask(task.taskUid);
  if (done.status !== "succeeded") throw new Error(`${uid} settings ${done.error?.message}`);
}

async function add(uid, documents) {
  const task = await fetch(`${host}/indexes/${uid}/documents`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(documents),
  }).then((res) => res.json());
  const done = await waitTask(task.taskUid);
  if (done.status !== "succeeded") throw new Error(`${uid} documents ${done.error?.message}`);
}

async function idsOf(uid, body) {
  try {
    const hit = await search(uid, body);
    return hit.hits.map((row) => row.id).join(", ") || "(없음)";
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error);
    const available = message.includes("not filterable") ? "필터 속성에 없음" : message;
    return available;
  }
}

async function search(uid, body) {
  const res = await fetch(`${host}/indexes/${uid}/search`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ limit: 20, ...body }),
  });
  const json = await res.json();
  if (!res.ok) throw new Error(`${uid} search ${JSON.stringify(json)}`);
  return json;
}

async function waitTask(taskUid) {
  for (let i = 0; i < 100; i += 1) {
    const task = await fetch(`${host}/tasks/${taskUid}`).then((res) => res.json());
    if (task.status === "succeeded" || task.status === "failed") return task;
    await new Promise((resolve) => setTimeout(resolve, 50));
  }
  throw new Error(`task ${taskUid} timed out`);
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
