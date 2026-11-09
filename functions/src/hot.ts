import { FieldValue, getFirestore, Timestamp } from "firebase-admin/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";

const REGION = "asia-northeast3";
const WEEK_MS = 7 * 24 * 60 * 60 * 1000;
const HOT_LIMIT = 20;
const CANDIDATE_LIMIT = 500;

export type HotSource = {
  id: string;
  authorId: string;
  authorName: string;
  title: string;
  listable: boolean;
  reactionScore: number;
  publishedAt: number;
  frames: unknown;
};

export type HotCover = { photoPath: string } | { keyword: string; title: string };

export type HotDocItem = {
  postId: string;
  authorId: string;
  authorName: string;
  title: string;
  cover?: HotCover;
  reactionScore: number;
};

/** 최근 7일 공개 글을 반응 점수 순으로 20개. 점수가 같으면 더 최근 글이 앞이다. */
export function pickHot(posts: HotSource[], now: number, limit = HOT_LIMIT): HotDocItem[] {
  const cutoff = now - WEEK_MS;
  return posts
    .filter((post) => post.listable && post.publishedAt >= cutoff)
    .sort((a, b) => b.reactionScore - a.reactionScore || b.publishedAt - a.publishedAt)
    .slice(0, limit)
    .map((post) => {
      const cover = coverOf(post.frames);
      return {
        postId: post.id,
        authorId: post.authorId,
        authorName: post.authorName,
        title: post.title,
        ...(cover ? { cover } : {}),
        reactionScore: post.reactionScore,
      };
    });
}

export function coverOf(frames: unknown): HotCover | undefined {
  if (!Array.isArray(frames) || frames.length === 0) return undefined;
  const frame = frames[0];
  if (!frame || typeof frame !== "object") return undefined;
  const item = frame as Record<string, unknown>;
  if (item.kind === "photo") {
    const path = stringOf(item.path);
    return path ? { photoPath: path } : undefined;
  }
  if (item.kind === "block") {
    const summary = item.summary;
    if (!summary || typeof summary !== "object") return undefined;
    const block = summary as Record<string, unknown>;
    const keyword = stringOf(block.keyword);
    if (!keyword) return undefined;
    return { keyword, title: stringOf(block.title) };
  }
  return undefined;
}

/** 한 시간마다. 로그인한 사람은 explore/hot 을 읽고, 쓰기는 이 함수만 한다. */
export const refreshExploreHot = onSchedule(
  { schedule: "0 * * * *", timeZone: "Asia/Seoul", region: REGION },
  async () => {
    const db = getFirestore();
    const cutoff = Timestamp.fromMillis(Date.now() - WEEK_MS);
    const snap = await db
      .collection("posts")
      .where("listable", "==", true)
      .where("publishedAt", ">=", cutoff)
      .orderBy("publishedAt", "desc")
      .limit(CANDIDATE_LIMIT)
      .get();
    const names = await authorNames(snap.docs.map((doc) => stringOf(doc.get("authorId"))));
    const sources: HotSource[] = snap.docs.map((doc) => {
      const authorId = stringOf(doc.get("authorId"));
      return {
        id: doc.id,
        authorId,
        authorName: names.get(authorId) ?? "",
        title: stringOf(doc.get("title")),
        listable: doc.get("listable") === true,
        reactionScore: numberOf(doc.get("reactionScore")),
        publishedAt: millis(doc.get("publishedAt")),
        frames: doc.get("frames"),
      };
    });
    await db.collection("explore").doc("hot").set({
      items: pickHot(sources, Date.now()),
      updatedAt: FieldValue.serverTimestamp(),
    });
  },
);

async function authorNames(ids: string[]): Promise<Map<string, string>> {
  const unique = [...new Set(ids.filter(Boolean))];
  const names = new Map<string, string>();
  if (unique.length === 0) return names;
  const db = getFirestore();
  const refs = unique.map((id) => db.collection("users").doc(id));
  const snaps = await db.getAll(...refs);
  for (const snap of snaps) {
    if (!snap.exists) continue;
    const name = stringOf(snap.get("displayName")) || stringOf(snap.get("name")) || stringOf(snap.get("handle"));
    if (name) names.set(snap.id, name);
  }
  return names;
}

function stringOf(value: unknown): string {
  return typeof value === "string" ? value : "";
}

function numberOf(value: unknown): number {
  return typeof value === "number" && Number.isFinite(value) ? value : 0;
}

function millis(value: unknown): number {
  if (typeof value === "number" && Number.isFinite(value)) return value;
  if (value instanceof Timestamp) return value.toMillis();
  return 0;
}
