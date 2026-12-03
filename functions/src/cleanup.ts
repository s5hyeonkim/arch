import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore, Timestamp, type DocumentReference, type Query } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { REGION } from "./common.js";

const DAY_MS = 24 * 60 * 60 * 1000;
const ACCOUNT_MS = 30 * DAY_MS;
const SEARCH_MS = 30 * DAY_MS;
const NOTIFICATION_MS = 90 * DAY_MS;
/** 앱 오류 보고 보관(2026-12-03, 개인정보처리방침 3). */
const CRASH_MS = 365 * DAY_MS;

/**
 * 하루 한 번. 30일이 지난 삭제 요청 계정을 지우고,
 * 30일이 지난 최근 검색과 90일이 지난 알림을 지운다.
 */
export const dailyCleanup = onSchedule(
  { schedule: "0 3 * * *", timeZone: "Asia/Seoul", region: REGION },
  async () => {
    await purgeDueAccounts();
    await trimRecentSearches();
    await deleteOldNotifications();
    await deleteOldCrashReports();
  },
);

async function purgeDueAccounts() {
  const db = getFirestore();
  const cutoff = Timestamp.fromMillis(Date.now() - ACCOUNT_MS);
  const due = await db.collectionGroup("private").where("deleteRequestedAt", "<=", cutoff).get();
  for (const meta of due.docs) {
    const uid = meta.ref.parent.parent?.id;
    if (!uid || meta.id !== "meta") continue;
    try {
      await purgeUser(uid);
    } catch (error) {
      console.error("purge failed", uid, error);
    }
  }
}

/** 1년이 지난 앱 오류 보고를 지운다. */
async function deleteOldCrashReports() {
  const cutoff = Timestamp.fromMillis(Date.now() - CRASH_MS);
  await deleteQuery(getFirestore().collection("crashReports").where("createdAt", "<=", cutoff).limit(2000));
}

async function purgeUser(uid: string) {
  // 링크 공개 토큰과 앱 오류 보고도 지운다(2026-12-03).
  await deleteQuery(getFirestore().collection("publicLinks").where("ownerId", "==", uid));
  await deleteQuery(getFirestore().collection("crashReports").where("uid", "==", uid));
  const db = getFirestore();
  const userRef = db.collection("users").doc(uid);
  const user = await userRef.get();
  if (!user.exists) return;
  const handle = String(user.get("handle") ?? "");

  const blocks = await db.collection("blocks").where("ownerId", "==", uid).get();
  for (const block of blocks.docs) {
    await stripBlock(block.id);
    const keyword = block.get("keyword") as string | undefined;
    const title = block.get("title") as string | undefined;
    if (keyword && title) {
      await db.collection("blockNames").doc(`${uid}_${keyword}_${title}`).delete();
    }
    await deleteQuery(block.ref.collection("versions"));
    await block.ref.delete();
  }

  const posts = await db.collection("posts").where("authorId", "==", uid).get();
  for (const post of posts.docs) {
    await deleteQuery(post.ref.collection("likes"));
    await deleteQuery(post.ref.collection("comments"));
    await deleteQuery(db.collection("links").where("postId", "==", post.id));
    await post.ref.delete();
  }

  const comments = await db.collectionGroup("comments").where("authorId", "==", uid).get();
  await deleteDocs(comments.docs.map((doc) => doc.ref));

  const likes = await db.collectionGroup("likes").where("uid", "==", uid).get();
  await deleteDocs(likes.docs.map((doc) => doc.ref));

  const savedByOthers = await db.collectionGroup("bookmarks").where("postAuthorId", "==", uid).get();
  await deleteDocs(savedByOthers.docs.map((doc) => doc.ref));

  const savedByMe = await userRef.collection("bookmarks").get();
  await deleteDocs(savedByMe.docs.map((doc) => doc.ref));

  await dropEdges("follows", "followerId", uid);
  await dropEdges("follows", "followeeId", uid);
  await dropEdges("blockings", "blockerId", uid);
  await dropEdges("blockings", "blockedId", uid);

  const reports = await db.collection("reports").where("reporterId", "==", uid).get();
  for (const report of reports.docs) {
    await report.ref.set({ reporterId: "deleted" }, { merge: true });
  }
  const targeted = await db.collection("reports").where("target.ownerId", "==", uid).get();
  for (const report of targeted.docs) {
    await report.ref.set({ "target.ownerId": "deleted" }, { merge: true });
  }

  if (handle) await db.collection("handles").doc(handle).delete();
  await db.recursiveDelete(userRef);
  await db.collection("rateLimits").doc(uid).delete();

  try {
    await getStorage().bucket().deleteFiles({ prefix: `users/${uid}/` });
  } catch (error) {
    console.error("storage cleanup failed", uid, error);
  }
  try {
    await getAuth().deleteUser(uid);
  } catch (error) {
    console.error("auth cleanup failed", uid, error);
  }
}

async function stripBlock(blockId: string) {
  const db = getFirestore();
  const links = await db.collection("links").where("blockId", "==", blockId).get();
  for (const link of links.docs) {
    const postRef = db.collection("posts").doc(String(link.get("postId")));
    const post = await postRef.get();
    if (post.exists) {
      const frames = ((post.get("frames") as Record<string, unknown>[]) ?? []).filter(
        (frame) => !(frame.kind === "block" && frame.blockId === blockId),
      );
      const keywords = [
        ...new Set(
          frames
            .filter((frame) => frame.kind === "block")
            .map((frame) => ((frame.summary as Record<string, unknown> | undefined)?.keyword as string) ?? "")
            .filter(Boolean),
        ),
      ];
      await postRef.update({ frames, keywords, updatedAt: FieldValue.serverTimestamp() });
    }
    await link.ref.delete();
  }
}

async function dropEdges(collection: string, mine: string, uid: string) {
  const db = getFirestore();
  const edges = await db.collection(collection).where(mine, "==", uid).get();
  await deleteDocs(edges.docs.map((doc) => doc.ref));
}

async function trimRecentSearches() {
  const db = getFirestore();
  const cutoff = Date.now() - SEARCH_MS;
  const metas = await db.collectionGroup("private").get();
  for (const meta of metas.docs) {
    if (meta.id !== "meta") continue;
    const searches = (meta.get("recentSearches") as { at?: Timestamp }[]) ?? [];
    const next = searches
      .filter((entry) => entry.at instanceof Timestamp && entry.at.toMillis() >= cutoff)
      .slice(0, 20);
    if (next.length !== searches.length) await meta.ref.update({ recentSearches: next });
  }
}

async function deleteOldNotifications() {
  const db = getFirestore();
  const cutoff = Timestamp.fromMillis(Date.now() - NOTIFICATION_MS);
  const old = await db.collectionGroup("notifications").where("createdAt", "<", cutoff).get();
  await deleteDocs(old.docs.map((doc) => doc.ref));
}

async function deleteQuery(query: Query) {
  const snap = await query.get();
  await deleteDocs(snap.docs.map((doc) => doc.ref));
}

async function deleteDocs(refs: DocumentReference[]) {
  const db = getFirestore();
  for (let index = 0; index < refs.length; index += 400) {
    const batch = db.batch();
    refs.slice(index, index + 400).forEach((ref) => batch.delete(ref));
    await batch.commit();
  }
}
