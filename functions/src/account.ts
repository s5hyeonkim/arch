import { FieldValue, getFirestore, Timestamp } from "firebase-admin/firestore";
import { fail, REGION, requireUid, callable } from "./common.js";
import { perDay, perMinute, rateLimit } from "./ratelimit.js";

const HANDLE = /^[a-z0-9_]{3,20}$/;
const COOLDOWN_MS = 30 * 24 * 60 * 60 * 1000;


function normalizeHandle(raw: unknown): string {
  return String(raw ?? "").trim().replace(/^@/, "").toLowerCase();
}

/** 이름, 아이디, 소개. 아이디는 30일에 한 번, handles 예약과 함께 바뀐다. */
export const updateProfile = callable({}, async (request) => {
  const uid = requireUid(request.auth);
  await rateLimit(uid, "updateProfile", [perMinute(10), perDay(100)]);
  const data = (request.data ?? {}) as Record<string, unknown>;
  const name = String(data.name ?? "").trim();
  const handle = normalizeHandle(data.handle);
  const bio = String(data.bio ?? "");
  const hasPhoto = Object.prototype.hasOwnProperty.call(data, "photoPath");
  const photoPath = String(data.photoPath ?? "").trim();
  if (!name) throw fail("invalid-argument", "name_empty", { message: "NameEmpty" });
  if (name.length > 30) throw fail("invalid-argument", "name_too_long", { message: "NameTooLong" });
  if (bio.length > 150) throw fail("invalid-argument", "bio_too_long", { message: "BioTooLong" });
  if (!HANDLE.test(handle)) throw fail("invalid-argument", "handle_shape", { message: "HandleShape" });

  const db = getFirestore();
  const userRef = db.collection("users").doc(uid);
  const metaRef = userRef.collection("private").doc("meta");

  await db.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    const metaSnap = await tx.get(metaRef);
    const current = normalizeHandle(userSnap.get("handle"));
    if (handle !== current) {
      const changedAt = metaSnap.get("handleChangedAt") as Timestamp | undefined;
      if (changedAt && Date.now() < changedAt.toMillis() + COOLDOWN_MS) {
        throw fail("failed-precondition", "handle_too_soon", { message: "HandleTooSoon" });
      }
      const handleRef = db.collection("handles").doc(handle);
      const taken = await tx.get(handleRef);
      if (taken.exists && taken.get("uid") !== uid) {
        throw fail("already-exists", "handle_taken", { message: "HandleTaken" });
      }
      if (current) tx.delete(db.collection("handles").doc(current));
      tx.set(handleRef, { uid, reservedAt: FieldValue.serverTimestamp() });
      tx.set(metaRef, { handleChangedAt: FieldValue.serverTimestamp() }, { merge: true });
    }
    tx.set(
      userRef,
      {
        name,
        displayName: name,
        handle,
        bio,
        ...(hasPhoto ? { photoPath: photoPath || FieldValue.delete() } : {}),
        state: userSnap.get("state") ?? "active",
      },
      { merge: true },
    );
  });

  const posts = await db.collection("posts").where("authorId", "==", uid).get();
  let batch = db.batch();
  let writes = 0;
  for (const post of posts.docs) {
    batch.update(post.ref, {
      authorName: name,
      authorHandle: handle,
      authorBio: bio,
      "author.name": name,
      "author.handle": handle,
      ...(hasPhoto
        ? {
            authorPhotoPath: photoPath || FieldValue.delete(),
            "author.photoPath": photoPath || FieldValue.delete(),
          }
        : {}),
    });
    writes += 1;
    if (writes === 400) {
      await batch.commit();
      batch = db.batch();
      writes = 0;
    }
  }
  if (writes > 0) await batch.commit();
  return { name, handle, bio };
});

async function foreignLinks(uid: string) {
  const db = getFirestore();
  const blocks = await db.collection("blocks").where("ownerId", "==", uid).get();
  const postIds = new Set<string>();
  const blockIds = new Set<string>();
  for (const block of blocks.docs) {
    const links = await db.collection("links").where("blockId", "==", block.id).get();
    const foreign = links.docs.filter((link) => link.get("postAuthorId") !== uid);
    if (foreign.length === 0) continue;
    blockIds.add(block.id);
    foreign.forEach((link) => postIds.add(String(link.get("postId"))));
  }
  return { foreignPostCount: postIds.size, foreignBlockCount: blockIds.size, blocks };
}

/** preview면 남의 글에 링크된 내 블록 수만. 아니면 계정을 삭제 유예로 숨긴다. */
export const requestAccountDeletion = callable({}, async (request) => {
  const uid = requireUid(request.auth);
  await rateLimit(uid, "requestAccountDeletion", [perMinute(5), perDay(20)]);
  const data = (request.data ?? {}) as Record<string, unknown>;
  const impact = await foreignLinks(uid);
  if (data.preview === true) {
    return {
      foreignPostCount: impact.foreignPostCount,
      foreignBlockCount: impact.foreignBlockCount,
    };
  }

  const db = getFirestore();
  const userRef = db.collection("users").doc(uid);
  const authTime = Number(request.auth?.token.auth_time ?? 0);
  if (!authTime || Date.now() / 1000 - authTime > 5 * 60) {
    throw fail("failed-precondition", "reauth_required");
  }

  const posts = await db.collection("posts").where("authorId", "==", uid).get();
  const batch = db.batch();
  batch.set(userRef, { state: "deleting" }, { merge: true });
  batch.set(
    userRef.collection("private").doc("meta"),
    { deleteRequestedAt: FieldValue.serverTimestamp() },
    { merge: true },
  );
  posts.docs.forEach((post) => batch.update(post.ref, { listable: false }));
  impact.blocks.docs.forEach((block) => batch.update(block.ref, { listable: false }));
  await batch.commit();
  return { state: "deleting", ...impact };
});

/** 30일 안에 다시 로그인하면 숨김을 되돌린다. */
export const restoreAccount = callable({}, async (request) => {
  const uid = requireUid(request.auth);
  await rateLimit(uid, "restoreAccount", [perMinute(5), perDay(20)]);
  const db = getFirestore();
  const userRef = db.collection("users").doc(uid);
  const meta = await userRef.collection("private").doc("meta").get();
  const requested = meta.get("deleteRequestedAt") as Timestamp | undefined;
  if (!requested) throw fail("failed-precondition", "not_deleting");
  if (Date.now() >= requested.toMillis() + COOLDOWN_MS) {
    throw fail("failed-precondition", "deletion_expired");
  }

  const posts = await db.collection("posts").where("authorId", "==", uid).get();
  const blocks = await db.collection("blocks").where("ownerId", "==", uid).get();
  const batch = db.batch();
  batch.set(userRef, { state: "active" }, { merge: true });
  batch.set(userRef.collection("private").doc("meta"), { deleteRequestedAt: null }, { merge: true });
  posts.docs.forEach((post) => {
    const visible = post.get("visibility") === "public" && (post.get("moderation") ?? "normal") === "normal";
    batch.update(post.ref, { listable: visible });
  });
  blocks.docs.forEach((block) => {
    const visible = block.get("visibility") === "public" && (block.get("moderation") ?? "normal") === "normal";
    batch.update(block.ref, { listable: visible });
  });
  await batch.commit();
  return { state: "active" };
});
