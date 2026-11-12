import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { onDocumentCreated, onDocumentDeleted } from "firebase-functions/v2/firestore";
import { REGION } from "./common.js";
import { allowRate, perDay, perMinute } from "./ratelimit.js";


export type ReactionCounts = {
  likeCount: number;
  commentCount: number;
  bookmarkCount: number;
};

/** ln(1 + 담기×3 + 댓글×2 + 좋아요). 0 아래로 내려가지 않는다. */
export function nextReaction(
  current: ReactionCounts,
  delta: Partial<ReactionCounts>,
): ReactionCounts & { reactionScore: number } {
  const likeCount = clamp((current.likeCount ?? 0) + (delta.likeCount ?? 0));
  const commentCount = clamp((current.commentCount ?? 0) + (delta.commentCount ?? 0));
  const bookmarkCount = clamp((current.bookmarkCount ?? 0) + (delta.bookmarkCount ?? 0));
  return {
    likeCount,
    commentCount,
    bookmarkCount,
    reactionScore: Math.log(1 + bookmarkCount * 3 + commentCount * 2 + likeCount),
  };
}

export function nextSocialCount(current: number, delta: number): number {
  return clamp(current + delta);
}

function clamp(value: number): number {
  if (!Number.isFinite(value) || value < 0) return 0;
  return Math.floor(value);
}

/** 좋아요 문서가 생기면 글의 좋아요 수와 반응 점수를 올린다. */
export const countLike = onDocumentCreated(
  { document: "posts/{postId}/likes/{uid}", region: REGION },
  async (event) => {
    await applyPost(event, event.params.postId, { likeCount: 1 });
  },
);

export const uncountLike = onDocumentDeleted(
  { document: "posts/{postId}/likes/{uid}", region: REGION },
  async (event) => {
    await applyPost(event, event.params.postId, { likeCount: -1 });
  },
);

export const countComment = onDocumentCreated(
  { document: "posts/{postId}/comments/{commentId}", region: REGION },
  async (event) => {
    await applyPost(event, event.params.postId, { commentCount: 1 });
    await refreshLastComment(event.params.postId);
    // 댓글은 앱이 직접 쓰므로 도배는 여기서 거른다(2026-11-12): 사람마다 1분 10개, 하루 200개를 넘으면 지운다.
    // 지우면 uncountComment가 수를 되돌린다.
    const authorId = event.data?.get("authorId");
    if (typeof authorId === "string" && !(await allowRate(authorId, "comment", [perMinute(10), perDay(200)]))) {
      await event.data?.ref.delete();
    }
  },
);

export const uncountComment = onDocumentDeleted(
  { document: "posts/{postId}/comments/{commentId}", region: REGION },
  async (event) => {
    await applyPost(event, event.params.postId, { commentCount: -1 });
    await refreshLastComment(event.params.postId);
  },
);

/** 피드 카드의 "최근 댓글 한 줄"(db.md posts.lastComment). 숨겨진(moderation=review) 댓글은 건너뛴다. */
export type LastComment = { id: string; authorId: string; authorHandle: string; body: string; createdAt: unknown };

export function pickLastComment(
  docs: { id: string; authorId: unknown; body: unknown; createdAt: unknown; moderation?: unknown }[],
): { id: string; authorId: string; body: string; createdAt: unknown } | null {
  for (const doc of docs) {
    if (doc.moderation === "review" || doc.moderation === "removed") continue;
    const authorId = typeof doc.authorId === "string" ? doc.authorId : "";
    const body = typeof doc.body === "string" ? doc.body.trim() : "";
    if (!authorId || !body) continue;
    return { id: doc.id, authorId, body: [...body].slice(0, 80).join(""), createdAt: doc.createdAt };
  }
  return null;
}

/** 가장 최근 보이는 댓글로 글의 lastComment를 다시 쓴다. 없으면 지운다. */
export async function refreshLastComment(postId: string): Promise<void> {
  const db = getFirestore();
  const postRef = db.collection("posts").doc(postId);
  const recent = await postRef.collection("comments").orderBy("createdAt", "desc").limit(10).get();
  const picked = pickLastComment(recent.docs.map((doc) => ({
    id: doc.id,
    authorId: doc.get("authorId"),
    body: doc.get("body"),
    createdAt: doc.get("createdAt"),
    moderation: doc.get("moderation"),
  })));
  const post = await postRef.get();
  if (!post.exists) return;
  if (!picked) {
    await postRef.update({ lastComment: FieldValue.delete() });
    return;
  }
  const author = await db.collection("users").doc(picked.authorId).get();
  const authorHandle = String(author.get("handle") ?? "");
  const value: LastComment = { ...picked, authorHandle };
  await postRef.update({ lastComment: value });
}

/** 담기는 알림 없이 수와 반응 점수만 바꾼다. */
export const countBookmark = onDocumentCreated(
  { document: "users/{uid}/bookmarks/{postId}", region: REGION },
  async (event) => {
    await applyPost(event, event.params.postId, { bookmarkCount: 1 });
  },
);

export const uncountBookmark = onDocumentDeleted(
  { document: "users/{uid}/bookmarks/{postId}", region: REGION },
  async (event) => {
    await applyPost(event, event.params.postId, { bookmarkCount: -1 });
  },
);

export const countFollow = onDocumentCreated(
  { document: "follows/{followId}", region: REGION },
  async (event) => {
    const followerId = String(event.data?.get("followerId") ?? "");
    const followeeId = String(event.data?.get("followeeId") ?? "");
    if (!followerId || !followeeId || followerId === followeeId) return;
    await applyFollow(event, followerId, followeeId, 1);
  },
);

export const uncountFollow = onDocumentDeleted(
  { document: "follows/{followId}", region: REGION },
  async (event) => {
    const followerId = String(event.data?.get("followerId") ?? "");
    const followeeId = String(event.data?.get("followeeId") ?? "");
    if (!followerId || !followeeId || followerId === followeeId) return;
    await applyFollow(event, followerId, followeeId, -1);
  },
);

type CountEvent = { id: string; type: string; document?: string };

/** 생성과 삭제가 같은 문서 id를 쓸 때도 원장이 겹치지 않게 한다. */
export function countLedgerId(event: CountEvent): string {
  return `${event.type}:${event.document ?? ""}:${event.id}`.replace(/\//g, "_");
}

async function applyPost(event: CountEvent, postId: string, delta: Partial<ReactionCounts>) {
  const db = getFirestore();
  const postRef = db.collection("posts").doc(postId);
  const ledgerRef = db.collection("countLedger").doc(countLedgerId(event));
  await db.runTransaction(async (tx) => {
    const ledger = await tx.get(ledgerRef);
    const post = await tx.get(postRef);
    if (ledger.exists || !post.exists) return;
    const next = nextReaction(
      {
        likeCount: numberField(post.get("likeCount")),
        commentCount: numberField(post.get("commentCount")),
        bookmarkCount: numberField(post.get("bookmarkCount")),
      },
      delta,
    );
    tx.update(postRef, next);
    tx.set(ledgerRef, { postId, at: FieldValue.serverTimestamp() });
  });
}

async function applyFollow(event: CountEvent, followerId: string, followeeId: string, delta: number) {
  const db = getFirestore();
  const followerRef = db.collection("users").doc(followerId);
  const followeeRef = db.collection("users").doc(followeeId);
  const ledgerRef = db.collection("countLedger").doc(countLedgerId(event));
  await db.runTransaction(async (tx) => {
    const ledger = await tx.get(ledgerRef);
    const follower = await tx.get(followerRef);
    const followee = await tx.get(followeeRef);
    if (ledger.exists) return;
    if (follower.exists) {
      tx.update(followerRef, {
        followingCount: nextSocialCount(numberField(follower.get("followingCount")), delta),
      });
    }
    if (followee.exists) {
      tx.update(followeeRef, {
        followerCount: nextSocialCount(numberField(followee.get("followerCount")), delta),
      });
    }
    tx.set(ledgerRef, { followerId, followeeId, at: FieldValue.serverTimestamp() });
  });
}

function numberField(value: unknown): number {
  return typeof value === "number" && Number.isFinite(value) ? value : 0;
}
