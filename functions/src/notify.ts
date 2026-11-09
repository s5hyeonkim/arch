import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { onDocumentCreated, onDocumentDeleted } from "firebase-functions/v2/firestore";
import { REGION } from "./common.js";


/** 팔로우하면 상대 알림함에 한 줄 생긴다. 언팔로우하면 그 줄을 지운다. */
export const notifyFollow = onDocumentCreated(
  { document: "follows/{followId}", region: REGION },
  async (event) => {
    const followerId = String(event.data?.get("followerId") ?? "");
    const followeeId = String(event.data?.get("followeeId") ?? "");
    if (!followerId || !followeeId || followerId === followeeId) return;
    await getFirestore().collection("users").doc(followeeId).collection("notifications").doc(`follow_${followerId}_${followeeId}`).set({
      kind: "Follow",
      actorIds: [followerId],
      actorCount: 1,
      targetPostId: null,
      targetBlockId: null,
      read: false,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
  },
);

export const notifyUnfollow = onDocumentDeleted(
  { document: "follows/{followId}", region: REGION },
  async (event) => {
    const followerId = String(event.data?.get("followerId") ?? "");
    const followeeId = String(event.data?.get("followeeId") ?? "");
    if (!followerId || !followeeId) return;
    await getFirestore()
      .collection("users").doc(followeeId)
      .collection("notifications").doc(`follow_${followerId}_${followeeId}`)
      .delete();
  },
);

/** 같은 글의 좋아요는 한 알림으로 묶는다. 담기는 알리지 않는다. */
export const notifyLike = onDocumentCreated(
  { document: "posts/{postId}/likes/{uid}", region: REGION },
  async (event) => {
    const postId = event.params.postId;
    const uid = event.params.uid;
    await syncLike(postId, uid, true);
  },
);

export const notifyUnlike = onDocumentDeleted(
  { document: "posts/{postId}/likes/{uid}", region: REGION },
  async (event) => {
    await syncLike(event.params.postId, event.params.uid, false);
  },
);

export const notifyComment = onDocumentCreated(
  { document: "posts/{postId}/comments/{commentId}", region: REGION },
  async (event) => {
    const postId = event.params.postId;
    const authorId = String(event.data?.get("authorId") ?? "");
    const post = await getFirestore().collection("posts").doc(postId).get();
    const ownerId = String(post.get("authorId") ?? "");
    if (!authorId || !ownerId || authorId === ownerId) return;
    await getFirestore().collection("users").doc(ownerId).collection("notifications").doc(`comment_${event.params.commentId}`).set({
      kind: "Comment",
      actorIds: [authorId],
      actorCount: 1,
      targetPostId: postId,
      targetBlockId: null,
      read: false,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
  },
);

async function syncLike(postId: string, uid: string, added: boolean) {
  const db = getFirestore();
  const post = await db.collection("posts").doc(postId).get();
  const ownerId = String(post.get("authorId") ?? "");
  if (!ownerId || ownerId === uid) return;
  const ref = db.collection("users").doc(ownerId).collection("notifications").doc(`like_${ownerId}_${postId}`);
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const previousIds = (snap.get("actorIds") as string[] | undefined) ?? [];
    const previousCount = typeof snap.get("actorCount") === "number" ? snap.get("actorCount") as number : previousIds.length;
    const next = nextNoticeActors(previousIds, previousCount, uid, added);
    if (!next) {
      if (snap.exists) tx.delete(ref);
      return;
    }
    tx.set(ref, {
      kind: "Like",
      actorIds: next.actorIds,
      actorCount: next.actorCount,
      targetPostId: postId,
      targetBlockId: null,
      read: added ? false : snap.get("read") === true,
      createdAt: snap.get("createdAt") ?? FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
  });
}

/** actorIds는 최근 3명. actorCount는 그 알림에 묶인 전체 수. */
export function nextNoticeActors(
  previousIds: readonly string[],
  previousCount: number,
  uid: string,
  added: boolean,
): { actorIds: string[]; actorCount: number } | null {
  const known = previousIds.filter((id) => id.length > 0);
  const count = Math.max(previousCount, known.length);
  if (added) {
    return {
      actorIds: [...known.filter((id) => id !== uid), uid].slice(-3),
      actorCount: known.includes(uid) ? count : count + 1,
    };
  }
  const inWindow = known.includes(uid);
  const outside = !inWindow && count > known.length;
  if (!inWindow && !outside) {
    return count === 0 ? null : { actorIds: known.slice(-3), actorCount: count };
  }
  const actorCount = count - 1;
  if (actorCount <= 0) return null;
  return { actorIds: known.filter((id) => id !== uid).slice(-3), actorCount };
}
