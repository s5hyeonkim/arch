import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { onCall } from "firebase-functions/v2/https";
import { fail, REGION } from "./common.js";
import { hasParentCycle, nextTemplates, parentFieldCount, parentIdOf, sameTemplate } from "./publishPost.js";

type PublishField = { key: string; type: unknown; value: unknown };

function previewFields(fields: PublishField[]) {
  return fields.slice(0, 3).map((f) => ({
    key: f.key,
    value: f.value == null ? null : String(Array.isArray(f.value) ? f.value.join(", ") : f.value),
  }));
}

async function requireOwnedBlock(uid: string, blockId: string) {
  if (typeof blockId !== "string" || !blockId) {
    throw fail("invalid-argument", "block_invalid");
  }
  const db = getFirestore();
  const ref = db.collection("blocks").doc(blockId);
  const snap = await ref.get();
  if (!snap.exists) {
    throw fail("not-found", "block_missing", { message: "block_invalid" });
  }
  if (snap.get("ownerId") !== uid) {
    throw fail("permission-denied", "not_owner");
  }
  return { db, ref, snap };
}

type Db = ReturnType<typeof getFirestore>;

async function foreignLinkCount(db: Db, blockId: string, ownerId: string) {
  const links = await db.collection("links").where("blockId", "==", blockId).get();
  return links.docs.filter((d) => d.get("postAuthorId") !== ownerId).length;
}

/** 링크한 글의 frames[].summary를 블록 문서에 맞춘다. */
async function syncLinkedSummaries(
  db: Db,
  blockId: string,
  summary: Record<string, unknown>,
) {
  const links = await db.collection("links").where("blockId", "==", blockId).get();
  for (const link of links.docs) {
    const postId = link.get("postId") as string;
    const postRef = db.collection("posts").doc(postId);
    const post = await postRef.get();
    if (!post.exists) continue;
    const frames = ((post.get("frames") as Record<string, unknown>[]) ?? []).map((frame) => {
      if (frame.kind !== "block" || frame.blockId !== blockId) return frame;
      return { ...frame, summary };
    });
    await postRef.update({ frames, updatedAt: FieldValue.serverTimestamp() });
  }
}

/** 링크한 글의 frames에서 해당 블록 장을 뺀다. */
async function stripBlockFromPosts(db: Db, blockId: string) {
  const links = await db.collection("links").where("blockId", "==", blockId).get();
  for (const link of links.docs) {
    const postId = link.get("postId") as string;
    const postRef = db.collection("posts").doc(postId);
    const post = await postRef.get();
    if (post.exists) {
      const frames = ((post.get("frames") as Record<string, unknown>[]) ?? []).filter(
        (frame) => !(frame.kind === "block" && frame.blockId === blockId),
      );
      const keywords = [
        ...new Set(
          frames
            .filter((f) => f.kind === "block")
            .map((f) => ((f.summary as Record<string, unknown> | undefined)?.keyword as string) ?? "")
            .filter(Boolean),
        ),
      ];
      await postRef.update({ frames, keywords, updatedAt: FieldValue.serverTimestamp() });
    }
    await link.ref.delete();
  }
}

/**
 * 마이 프로필에서 블록 다시 발행. version +1, versions 보관, 링크한 글 요약 갱신.
 */
export const republishBlock = onCall({ region: REGION }, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  const uid = request.auth.uid;
  const data = (request.data ?? {}) as {
    blockId?: string;
    title?: string;
    fields?: PublishField[];
  };
  const { db, ref, snap } = await requireOwnedBlock(uid, data.blockId ?? "");
  const title = typeof data.title === "string" ? data.title.trim() : (snap.get("title") as string);
  if (!title) {
    throw fail("invalid-argument", "invalid_block");
  }
  const fields = Array.isArray(data.fields) ? data.fields : ((snap.get("fields") as PublishField[]) ?? []);
  if (parentFieldCount(fields as never) > 1) {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId: ref.id, reason: "parent_many" }] });
  }
  const parentOf = async (id: string) => {
    const s = await db.collection("blocks").doc(id).get();
    return s.exists ? parentIdOf((s.get("fields") as never) ?? []) : null;
  };
  if (await hasParentCycle(ref.id, parentIdOf(fields as never), parentOf)) {
    throw fail("failed-precondition", "parent_cycle", { items: [{ blockId: ref.id }] });
  }
  const prevVersion = (snap.get("version") as number) ?? 1;
  const version = prevVersion + 1;
  const keyword = snap.get("keyword") as string;
  const oldTitle = snap.get("title") as string;

  const batch = db.batch();
  batch.set(ref.collection("versions").doc(String(prevVersion)), {
    title: oldTitle,
    fields: snap.get("fields"),
    savedAt: FieldValue.serverTimestamp(),
  });
  // 최근 5판만 유지
  const versions = await ref.collection("versions").get();
  const stale = versions.docs
    .map((d) => Number(d.id))
    .filter((n) => !Number.isNaN(n) && n <= version - 6);
  for (const n of stale) {
    batch.delete(ref.collection("versions").doc(String(n)));
  }

  if (oldTitle !== title) {
    batch.delete(db.collection("blockNames").doc(`${uid}_${keyword}_${oldTitle}`));
    const nameKey = `${uid}_${keyword}_${title}`;
    const nameSnap = await db.collection("blockNames").doc(nameKey).get();
    if (nameSnap.exists && nameSnap.get("blockId") !== ref.id) {
      throw fail("already-exists", "name_taken", { items: [{ existingBlockId: nameSnap.get("blockId") }] });
    }
    batch.set(db.collection("blockNames").doc(nameKey), {
      blockId: ref.id,
      ownerId: uid,
      keyword,
      title,
    });
  }

  // 다시 발행한 블록의 칸 구성이 그 키워드의 양식이 된다. 뺀 칸은 양식에서도 지운다(2026-11-09).
  if (Array.isArray(data.fields) && keyword) {
    const next = nextTemplates([
      { kind: "newBlock", localId: ref.id, blockId: ref.id, keyword, title, fields: fields as never },
    ]).get(keyword) ?? [];
    const templateRef = db.collection("users").doc(uid).collection("templates").doc(keyword);
    const templateSnap = await templateRef.get();
    const stored = (templateSnap.get("fields") as never[]) ?? [];
    if (!templateSnap.exists) {
      batch.set(templateRef, { keyword, fields: next, updatedAt: FieldValue.serverTimestamp() });
    } else if (!sameTemplate(stored, next)) {
      batch.set(templateRef, { fields: next, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    }
  }

  batch.set(
    ref,
    {
      title,
      titleKey: title,
      fields,
      version,
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true },
  );
  await batch.commit();

  const summary = {
    keyword,
    title,
    ownerId: uid,
    preview: previewFields(fields),
    visibility: snap.get("visibility"),
    moderation: snap.get("moderation") ?? "normal",
    version,
  };
  await syncLinkedSummaries(db, ref.id, summary);
  return { blockId: ref.id, version, title };
});

/**
 * 공개/비공개. preview면 남의 글 링크 수만 돌려준다.
 */
export const setBlockVisibility = onCall({ region: REGION }, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  const uid = request.auth.uid;
  const data = (request.data ?? {}) as {
    blockId?: string;
    visibility?: string;
    preview?: boolean;
  };
  if (data.visibility !== "public" && data.visibility !== "private") {
    throw fail("invalid-argument", "block_invalid");
  }
  const { db, ref, snap } = await requireOwnedBlock(uid, data.blockId ?? "");
  const foreign = await foreignLinkCount(db, ref.id, uid);
  if (data.preview) {
    return { blockId: ref.id, foreignLinkCount: foreign, applied: false };
  }

  const listable = data.visibility === "public" && (snap.get("moderation") ?? "normal") === "normal";
  await ref.set(
    {
      visibility: data.visibility,
      listable,
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true },
  );

  const fields = (snap.get("fields") as PublishField[]) ?? [];
  const summary = {
    keyword: snap.get("keyword"),
    title: snap.get("title"),
    ownerId: uid,
    preview: previewFields(fields),
    visibility: data.visibility,
    moderation: snap.get("moderation") ?? "normal",
    version: snap.get("version") ?? 1,
  };
  await syncLinkedSummaries(db, ref.id, summary);
  return { blockId: ref.id, visibility: data.visibility, foreignLinkCount: foreign, applied: true };
});

/**
 * 블록 삭제. preview면 남의 글 링크 수만.
 */
export const deleteBlock = onCall({ region: REGION }, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  const uid = request.auth.uid;
  const data = (request.data ?? {}) as { blockId?: string; preview?: boolean };
  const { db, ref, snap } = await requireOwnedBlock(uid, data.blockId ?? "");
  const foreign = await foreignLinkCount(db, ref.id, uid);
  if (data.preview) {
    return { blockId: ref.id, foreignLinkCount: foreign, applied: false };
  }

  const keyword = snap.get("keyword") as string | undefined;
  const title = snap.get("title") as string | undefined;
  await stripBlockFromPosts(db, ref.id);

  const batch = db.batch();
  if (keyword && title) {
    batch.delete(db.collection("blockNames").doc(`${uid}_${keyword}_${title}`));
  }
  const versions = await ref.collection("versions").get();
  for (const v of versions.docs) batch.delete(v.ref);
  batch.delete(ref);
  batch.set(db.collection("deleteBlockRequests").doc(`${uid}_${ref.id}_${Date.now()}`), {
    uid,
    blockId: ref.id,
    foreignLinkCount: foreign,
    at: FieldValue.serverTimestamp(),
  });
  await batch.commit();
  return { blockId: ref.id, deleted: true, foreignLinkCount: foreign };
});
