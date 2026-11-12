import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { fail, REGION, callable } from "./common.js";
import { perDay, perMinute, rateLimit } from "./ratelimit.js";
import { releaseName } from "./blockOps.js";

type DeleteRequest = {
  postId: string;
  /** true면 삭제하지 않고, 이 글에만 링크된 내 블록 목록만 돌려준다. */
  preview?: boolean;
};

/**
 * 글 삭제. preview면 확인용 블록 목록만, 아니면 글·링크·고아 내 블록을 지운다.
 */
export const deletePost = callable({}, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  await rateLimit(request.auth!.uid, "deletePost", [perMinute(20), perDay(300)]);
  }
  const uid = request.auth.uid;
  const data = (request.data ?? {}) as DeleteRequest;
  const postId = data.postId;
  if (typeof postId !== "string" || !postId) {
    throw fail("invalid-argument", "post_invalid");
  }

  const db = getFirestore();
  const postRef = db.collection("posts").doc(postId);
  const postSnap = await postRef.get();
  if (!postSnap.exists) {
    throw fail("not-found", "post_missing", { message: "post_invalid" });
  }
  if (postSnap.get("authorId") !== uid) {
    throw fail("permission-denied", "not_owner");
  }

  const linksSnap = await db.collection("links").where("postId", "==", postId).get();
  const orphanBlocks: { blockId: string; keyword: string; title: string }[] = [];

  for (const link of linksSnap.docs) {
    if (!link.get("publishedHere")) continue;
    const blockId = link.get("blockId") as string;
    if (link.get("blockOwnerId") !== uid) continue;
    const otherLinks = await db.collection("links").where("blockId", "==", blockId).get();
    const onlyHere = otherLinks.docs.every((d) => d.get("postId") === postId);
    if (!onlyHere) continue;
    const block = await db.collection("blocks").doc(blockId).get();
    if (!block.exists) continue;
    orphanBlocks.push({
      blockId,
      keyword: (block.get("keyword") as string) ?? "",
      title: (block.get("title") as string) ?? "",
    });
  }

  if (data.preview) {
    return { postId, orphanBlocks };
  }

  const batch = db.batch();
  for (const link of linksSnap.docs) {
    batch.delete(link.ref);
  }
  for (const orphan of orphanBlocks) {
    const blockRef = db.collection("blocks").doc(orphan.blockId);
    const block = await blockRef.get();
    const keyword = block.get("keyword") as string | undefined;
    const title = block.get("title") as string | undefined;
    if (keyword && title) {
      await releaseName(db, batch, uid, keyword, title, orphan.blockId);
    }
    const versions = await blockRef.collection("versions").get();
    for (const v of versions.docs) batch.delete(v.ref);
    batch.delete(blockRef);
  }

  const likes = await postRef.collection("likes").get();
  for (const like of likes.docs) batch.delete(like.ref);
  const comments = await postRef.collection("comments").get();
  for (const comment of comments.docs) batch.delete(comment.ref);

  batch.delete(postRef);
  batch.set(db.collection("deletePostRequests").doc(`${uid}_${postId}_${Date.now()}`), {
    uid,
    postId,
    orphanBlockIds: orphanBlocks.map((b) => b.blockId),
    at: FieldValue.serverTimestamp(),
  });
  await batch.commit();
  return { postId, deleted: true, orphanBlocks };
});
