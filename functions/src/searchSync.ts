import { DocumentData, getFirestore, Timestamp } from "firebase-admin/firestore";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { REGION } from "./common.js";


export type IndexField = {
  key: string;
  type: { kind: string; max?: number; code?: string };
  value: unknown;
};

export type IndexBlock = {
  id: string;
  ownerId: string;
  keyword: string;
  title: string;
  fields: IndexField[];
  listable: boolean;
};

export type IndexLink = {
  postId: string;
  postAuthorId: string;
  postListable: boolean;
};

export type IndexPost = {
  id: string;
  authorId: string;
  title: string;
  body: string;
  listable: boolean;
  reactionScore: number;
  publishedAt: number;
};

export type BlockIndexDoc = {
  id: string;
  ownerId: string;
  keyword: string;
  title: string;
  keys: string[];
  v: Record<string, Record<string, string | number | string[]>>;
  postIds: string[];
  myPostIds: string[];
  listable: boolean;
  updatedAt: number;
};

export type PostIndexDoc = {
  id: string;
  authorId: string;
  title: string;
  body: string;
  blockKeywords: string[];
  blockTitles: string[];
  blockText: string;
  keys: string[];
  listable: boolean;
  reactionScore: number;
  publishedAt: number;
};

/** 블록 하나 = 검색 문서 하나. 비공개 글은 postIds에서 빠지고 myPostIds에만 남는다. */
export function blockIndexDoc(block: IndexBlock, links: IndexLink[], updatedAt: number): BlockIndexDoc {
  const postIds: string[] = [];
  const myPostIds: string[] = [];
  for (const link of links) {
    if (!link.postId) continue;
    if (link.postListable) pushUnique(postIds, link.postId);
    if (link.postListable || link.postAuthorId === block.ownerId) pushUnique(myPostIds, link.postId);
  }
  return {
    id: block.id,
    ownerId: block.ownerId,
    keyword: block.keyword,
    title: block.title,
    keys: block.fields.map((field) => field.key).filter((key) => key.length > 0),
    v: indexValues(block.fields),
    postIds,
    myPostIds,
    listable: block.listable,
    updatedAt,
  };
}

/** 글 하나. 남에게 보이는 블록만 키워드·타이틀·값을 싣는다. */
export function postIndexDoc(post: IndexPost, blocks: IndexBlock[]): PostIndexDoc {
  const visible = blocks.filter((block) => block.listable);
  return {
    id: post.id,
    authorId: post.authorId,
    title: post.title,
    body: post.body,
    blockKeywords: uniqueTexts(visible.map((block) => block.keyword)),
    blockTitles: uniqueTexts(visible.map((block) => block.title)),
    blockText: visible.map(blockPlainText).filter((text) => text.length > 0).join("\n"),
    keys: uniqueTexts(visible.flatMap((block) => block.fields.map((field) => field.key))),
    listable: post.listable,
    reactionScore: post.reactionScore,
    publishedAt: post.publishedAt,
  };
}

function indexValues(fields: IndexField[]): Record<string, Record<string, string | number | string[]>> {
  const v: Record<string, Record<string, string | number | string[]>> = {};
  for (const field of fields) {
    if (!field.key) continue;
    if (field.type.kind === "place") {
      // 장소: 이름·주소는 단어 검색(place), 동네는 시·구·동 낱말 정확 일치(area). db.md
      const place = (field.value ?? {}) as { name?: unknown; address?: unknown; area?: unknown };
      const name = typeof place.name === "string" ? place.name.trim() : "";
      if (!name) continue;
      const address = typeof place.address === "string" ? place.address.trim() : "";
      const area = typeof place.area === "string" ? place.area.split(/\s+/).filter((p) => p) : [];
      const slot = v[field.key] ?? {};
      slot.place = address ? `${name} ${address}` : name;
      if (area.length > 0) slot.area = area;
      v[field.key] = slot;
      continue;
    }
    if (field.type.kind === "block" || field.type.kind === "parent") {
      // 블록 자료형: 가리킨 블록의 글자(@키워드 타이틀)를 단어 검색에(block). 2026-11-06
      // 한 칸에 여러 블록이면 글자를 이어 붙인다(2026-11-09).
      const refs = Array.isArray(field.value) ? field.value : [field.value ?? {}];
      const label = refs
        .map((r) => ((r as { label?: unknown })?.label))
        .filter((l): l is string => typeof l === "string" && l.trim().length > 0)
        .map((l) => l.trim())
        .join(" ");
      if (!label) continue;
      const slot = v[field.key] ?? {};
      slot.block = label;
      v[field.key] = slot;
      continue;
    }
    const tag = indexTag(field.type);
    const value = tag == null ? undefined : indexValue(field.type.kind, field.value);
    if (tag == null || value === undefined) continue;
    const slot = v[field.key] ?? {};
    slot[tag] = value;
    v[field.key] = slot;
  }
  return v;
}

function indexTag(type: IndexField["type"]): string | null {
  switch (type.kind) {
    case "text":
      return "text";
    case "url":
    case "link":
      return "url";
    case "items":
    case "list":
      return "items";
    case "pct":
    case "percent":
      return "pct";
    case "num":
    case "number":
      return "num";
    case "score":
      return type.max != null && type.max > 0 ? `score${type.max}` : null;
    case "money":
    case "currency":
      return type.code ? `money_${type.code}` : null;
    case "pairs":
    case "table":
      return "pairs";
    case "date":
      return "date";
    case "check":
      return "check";
    default:
      return null;
  }
}

function indexValue(kind: string, value: unknown): string | number | string[] | undefined {
  if (value == null) return undefined;
  switch (kind) {
    case "check":
      // 체크(2026-11-13): 검색은 "네"/"아니요" 글자로.
      return value === true ? "네" : value === false ? "아니요" : undefined;
    case "text":
    case "url":
    case "link":
    case "date":
      return typeof value === "string" && value.trim() ? value.trim() : undefined;
    case "items":
    case "list": {
      if (!Array.isArray(value)) return undefined;
      const items = value.filter((item): item is string => typeof item === "string" && item.trim().length > 0);
      return items.length > 0 ? items : undefined;
    }
    case "pct":
    case "percent":
    case "num":
    case "number":
    case "score":
    case "money":
    case "currency":
      return typeof value === "number" && Number.isFinite(value) ? value : undefined;
    case "pairs":
    case "table":
      return pairsOf(value);
    default:
      return undefined;
  }
}

function pairsOf(value: unknown): string[] | undefined {
  if (!Array.isArray(value)) return undefined;
  const pairs: string[] = [];
  for (const item of value) {
    if (!item || typeof item !== "object") continue;
    const pair = item as { k?: unknown; v?: unknown };
    const key = typeof pair.k === "string" ? pair.k.trim() : "";
    if (!key) continue;
    const raw = pair.v == null ? "" : String(pair.v).trim().replace(/^\((.*)\)$/, "$1");
    pairs.push(`${key}=${raw}`);
  }
  return pairs.length > 0 ? pairs : undefined;
}

function blockPlainText(block: IndexBlock): string {
  const parts: string[] = [];
  for (const field of block.fields) {
    const value = field.value;
    if (typeof value === "string" && value.trim()) parts.push(value.trim());
    else if (typeof value === "number" && Number.isFinite(value)) parts.push(String(value));
    else if (Array.isArray(value)) {
      for (const item of value) {
        if (typeof item === "string" && item.trim()) parts.push(item.trim());
        else if (item && typeof item === "object") {
          const pair = item as { k?: unknown; v?: unknown };
          if (typeof pair.k === "string" && pair.k.trim()) parts.push(pair.k.trim());
          if (pair.v != null && String(pair.v).trim()) {
            parts.push(String(pair.v).trim().replace(/^\((.*)\)$/, "$1"));
          }
        }
      }
    }
    else if (value && typeof value === "object" && typeof (value as { label?: unknown }).label === "string") {
      // 블록 자료형: 가리킨 블록의 글자
      parts.push((value as { label: string }).label.trim());
    }
    else if (value && typeof value === "object" && typeof (value as { name?: unknown }).name === "string") {
      // 장소: 이름과 주소
      const place = value as { name: string; address?: unknown };
      parts.push(place.name.trim());
      if (typeof place.address === "string" && place.address.trim()) parts.push(place.address.trim());
    }
  }
  return parts.join(" ");
}

function uniqueTexts(values: string[]): string[] {
  const out: string[] = [];
  for (const value of values) {
    const text = value.trim();
    if (text && !out.includes(text)) out.push(text);
  }
  return out;
}

function pushUnique(values: string[], value: string) {
  if (!values.includes(value)) values.push(value);
}

/** 글이 쓰이거나 지워지면 posts_idx를 맞춘다. */
export const syncPostSearch = onDocumentWritten(
  { document: "posts/{postId}", region: REGION },
  async (event) => {
    const postId = event.params.postId;
    const after = event.data?.after;
    if (!after?.exists) {
      await getFirestore().collection("posts_idx").doc(postId).delete();
      return;
    }
    await writePostIndex(postId);
  },
);

/** 블록이 쓰이거나 지워지면 blocks_idx와, 그 블록을 링크한 글의 posts_idx를 맞춘다. */
export const syncBlockSearch = onDocumentWritten(
  { document: "blocks/{blockId}", region: REGION },
  async (event) => {
    const blockId = event.params.blockId;
    const db = getFirestore();
    if (!event.data?.after?.exists) {
      await db.collection("blocks_idx").doc(blockId).delete();
    } else {
      await writeBlockIndex(blockId);
    }
    await refreshLinkedPosts(blockId);
  },
);

/** 링크가 바뀌면 그 블록의 글 목록과 그 글의 검색 문서를 맞춘다. */
export const syncLinkSearch = onDocumentWritten(
  { document: "links/{linkId}", region: REGION },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    const blockId = stringField(after?.blockId ?? before?.blockId);
    const postId = stringField(after?.postId ?? before?.postId);
    if (blockId) await writeBlockIndex(blockId);
    if (postId) await writePostIndex(postId);
  },
);

async function writePostIndex(postId: string) {
  const db = getFirestore();
  const post = await db.collection("posts").doc(postId).get();
  if (!post.exists) {
    await db.collection("posts_idx").doc(postId).delete();
    return;
  }
  const data = post.data() ?? {};
  const blocks = await readBlocks(blockIdsOf(data.frames));
  await db.collection("posts_idx").doc(postId).set(postIndexDoc(asPost(postId, data), blocks));
}

async function writeBlockIndex(blockId: string) {
  const db = getFirestore();
  const block = await db.collection("blocks").doc(blockId).get();
  if (!block.exists) {
    await db.collection("blocks_idx").doc(blockId).delete();
    return;
  }
  const data = block.data() ?? {};
  const links = await db.collection("links").where("blockId", "==", blockId).get();
  const postIds = links.docs.map((link) => stringField(link.get("postId"))).filter((id) => id.length > 0);
  const posts = await readPosts(postIds);
  const indexLinks: IndexLink[] = links.docs.flatMap((link) => {
    const postId = stringField(link.get("postId"));
    if (!postId) return [];
    const stored = posts.get(postId);
    return [{
      postId,
      postAuthorId: stringField(link.get("postAuthorId")),
      postListable: stored?.listable === true,
    }];
  });
  await db.collection("blocks_idx").doc(blockId).set(
    blockIndexDoc(asBlock(blockId, data), indexLinks, Date.now()),
  );
}

async function refreshLinkedPosts(blockId: string) {
  const links = await getFirestore().collection("links").where("blockId", "==", blockId).get();
  const postIds = uniqueTexts(links.docs.map((link) => stringField(link.get("postId"))));
  for (const postId of postIds) await writePostIndex(postId);
}

async function readBlocks(ids: string[]): Promise<IndexBlock[]> {
  if (ids.length === 0) return [];
  const db = getFirestore();
  const snaps = await db.getAll(...ids.map((id) => db.collection("blocks").doc(id)));
  return snaps.filter((snap) => snap.exists).map((snap) => asBlock(snap.id, snap.data() ?? {}));
}

async function readPosts(ids: string[]): Promise<Map<string, { listable: boolean }>> {
  const out = new Map<string, { listable: boolean }>();
  if (ids.length === 0) return out;
  const db = getFirestore();
  const snaps = await db.getAll(...ids.map((id) => db.collection("posts").doc(id)));
  for (const snap of snaps) {
    if (!snap.exists) continue;
    out.set(snap.id, { listable: snap.get("listable") === true });
  }
  return out;
}

function asPost(id: string, data: DocumentData): IndexPost {
  return {
    id,
    authorId: stringField(data.authorId),
    title: stringField(data.title),
    body: stringField(data.body),
    listable: data.listable === true,
    reactionScore: typeof data.reactionScore === "number" && Number.isFinite(data.reactionScore) ? data.reactionScore : 0,
    publishedAt: millis(data.publishedAt),
  };
}

function asBlock(id: string, data: DocumentData): IndexBlock {
  return {
    id,
    ownerId: stringField(data.ownerId),
    keyword: stringField(data.keyword),
    title: stringField(data.title),
    fields: asFields(data.fields),
    listable: data.listable === true,
  };
}

function asFields(value: unknown): IndexField[] {
  if (!Array.isArray(value)) return [];
  const fields: IndexField[] = [];
  for (const item of value) {
    if (!item || typeof item !== "object") continue;
    const field = item as Record<string, unknown>;
    const key = stringField(field.key);
    const type = field.type;
    if (!key || !type || typeof type !== "object") continue;
    const typed = type as Record<string, unknown>;
    fields.push({
      key,
      type: {
        kind: stringField(typed.kind),
        max: typeof typed.max === "number" ? typed.max : undefined,
        code: typeof typed.code === "string" ? typed.code : undefined,
      },
      value: field.value,
    });
  }
  return fields;
}

function blockIdsOf(frames: unknown): string[] {
  if (!Array.isArray(frames)) return [];
  const ids: string[] = [];
  for (const frame of frames) {
    if (!frame || typeof frame !== "object") continue;
    const item = frame as Record<string, unknown>;
    if (item.kind === "block") {
      const id = stringField(item.blockId);
      if (id) pushUnique(ids, id);
    }
  }
  return ids;
}

function stringField(value: unknown): string {
  return typeof value === "string" ? value : "";
}

function millis(value: unknown): number {
  if (typeof value === "number" && Number.isFinite(value)) return value;
  if (value instanceof Timestamp) return value.toMillis();
  return 0;
}
