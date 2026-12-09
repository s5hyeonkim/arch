import { getFirestore, FieldValue, Timestamp, type DocumentSnapshot } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { fail, REGION, callable } from "./common.js";
import { perDay, perMinute, rateLimit } from "./ratelimit.js";
import { canAdd, canEditBlock, readShare } from "./share.js";
import {
  allocateArchiveNos,
  hasParentCycle,
  depthUnder,
  heightOf,
  MAX_DEPTH,
  keywordProblem,
  linkFieldProblem,
  parentIdOf,
  previewText,
  resolveBlockRefs,
  storedFields,
  writeTemplate,
  type PublishField as StoredField,
} from "./publishPost.js";

type PublishField = { key: string; type: unknown; value: unknown };

function previewFields(fields: PublishField[]) {
  return fields.slice(0, 3).map((f) => ({
    key: f.key,
    value: previewText(f.value),
  }));
}

/** 상위 칸이 가리키던 블록이 지워지면 글자만 남긴다(확인 안 됨). */
export function detachParent(fields: PublishField[], parentId: string): PublishField[] {
  return fields.map((f) => {
    const kind = (f.type as { kind?: string } | undefined)?.kind;
    const v = (f.value ?? null) as Record<string, unknown> | null;
    if (kind !== "parent" || !v || v.blockId !== parentId) return f;
    return { ...f, value: { label: typeof v.label === "string" ? v.label : "" } };
  });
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

/**
 * 고치거나 지울 수 있는 블록(2026-11-13): 내 블록, 또는 공유 묶음 주인이면 묶음의 모든 블록.
 * 공유 묶음에서 보기로 바뀐 사람은 자기 블록도 못 고친다. [author]는 블록을 쓴 사람(이름 표·사진 폴더의 주인).
 */
async function requireEditableBlock(uid: string, blockId: string) {
  if (typeof blockId !== "string" || !blockId) {
    throw fail("invalid-argument", "block_invalid");
  }
  const db = getFirestore();
  const ref = db.collection("blocks").doc(blockId);
  const snap = await ref.get();
  if (!snap.exists) {
    throw fail("not-found", "block_missing", { message: "block_invalid" });
  }
  const author = snap.get("ownerId") as string;
  const share = await readShare(db, snap.get("shareId") as string | undefined);
  if (!canEditBlock(share, uid, author)) {
    throw fail("permission-denied", share && author === uid ? "share_viewer" : "not_owner");
  }
  return { db, ref, snap, author, share };
}

/** 공유 묶음 블록을 상위로 둘 수 있나(주인·편집). */
function parentOkFor(db: Db, uid: string) {
  return async (data: Record<string, unknown>) => canAdd(await readShare(db, data.shareId as string | undefined), uid);
}

/** 상위 블록을 따라 정하는 공유 묶음 id. 상위가 공유 묶음이면 그 id, 이 블록이 공유의 맨 위면 자기 id. */
async function shareIdUnder(db: Db, blockId: string, parentId: string | null, current?: string | null): Promise<string | null> {
  if (current && current === blockId) return blockId;
  if (!parentId) return null;
  const p = await db.collection("blocks").doc(parentId).get();
  const sid = p.get("shareId");
  return typeof sid === "string" && sid ? sid : null;
}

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
export const republishBlock = callable({}, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  await rateLimit(request.auth.uid, "republishBlock", [perMinute(30), perDay(1000)]);
  const uid = request.auth.uid;
  const data = (request.data ?? {}) as {
    blockId?: string;
    title?: string;
    fields?: PublishField[];
    photos?: unknown;
  };
  const { db, ref, snap, author } = await requireEditableBlock(uid, data.blockId ?? "");
  // 사진(2026-11-10): 보냈으면 확인해 바꾸고, 안 보냈으면 그대로. 뺀 사진 파일은 저장 뒤 지운다.
  // 공유 묶음 주인이 남의 기록을 고칠 때는 사진을 바꾸지 않는다(사진은 쓴 사람 폴더).
  const oldPhotos = (snap.get("photos") as string[] | undefined) ?? [];
  const photos = data.photos === undefined || author !== uid ? oldPhotos : photosValue(uid, ref.id, data.photos);
  const title = typeof data.title === "string" ? data.title.trim() : (snap.get("title") as string);
  if (!title) {
    throw fail("invalid-argument", "invalid_block");
  }
  const db0 = getFirestore();
  const reader = async (id: string) => {
    const s = await db0.collection("blocks").doc(id).get();
    return { exists: s.exists, data: s.data() };
  };
  const sent = Array.isArray(data.fields);
  if (sent) {
    const problem = linkFieldProblem(data.fields as StoredField[]);
    if (problem) {
      throw fail("invalid-argument", "invalid_block", { items: [{ blockId: data.blockId, key: problem.key, problem: problem.reason }] });
    }
  }
  // 앱이 보낸 칸은 발행과 같이 정리한다: 링크 칸은 가리킨 블록을 확인해 채우고, 못 읽으면 확인 안 됨(2026-11-09).
  const fields: PublishField[] = sent
    ? (storedFields(await resolveBlockRefs(reader, uid, data.fields as StoredField[], parentOkFor(db0, uid))) as PublishField[])
    : ((snap.get("fields") as PublishField[]) ?? []);
  const parentOf = async (id: string) => {
    const s = await db.collection("blocks").doc(id).get();
    return s.exists ? parentIdOf((s.get("fields") as never) ?? []) : null;
  };
  if (await hasParentCycle(ref.id, parentIdOf(fields as never), parentOf)) {
    throw fail("failed-precondition", "parent_cycle", { items: [{ blockId: ref.id }] });
  }
  // 단계 한도(2026-11-14): 상위를 바꾸면 이 기록 아래 하위까지 함께 내려간다.
  const newParent = parentIdOf(fields as never);
  if (newParent && newParent !== (snap.get("parentId") as string | null)) {
    const childrenOf = async (id: string) => (await db.collection("blocks").where("parentId", "==", id).select().get()).docs.map((d) => d.id);
    if (await depthUnder(newParent, parentOf) + await heightOf(ref.id, childrenOf) - 1 > MAX_DEPTH) {
      throw fail("failed-precondition", "too_deep", { items: [{ blockId: ref.id }] });
    }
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
    await releaseName(db, batch, author, keyword, oldTitle, ref.id);
    const nameKey = `${author}_${keyword}_${title}`;
    const nameSnap = await db.collection("blockNames").doc(nameKey).get();
    if (nameSnap.exists && nameSnap.get("blockId") !== ref.id) {
      throw fail("already-exists", "name_taken", { items: [{ existingBlockId: nameSnap.get("blockId") }] });
    }
    batch.set(db.collection("blockNames").doc(nameKey), {
      blockId: ref.id,
      ownerId: author,
      keyword,
      title,
    });
  }

  // 다시 발행한 블록의 칸 구성이 그 키워드의 양식이 된다. 뺀 칸은 양식에서도 지운다(2026-11-09). 양식은 쓴 사람 것만.
  if (sent && keyword && author === uid) await writeTemplate(db, batch, uid, keyword, fields as StoredField[]);

  // 상위를 바꾸면 공유 묶음 안팎이 바뀐다(2026-11-13). 묶음 밖으로 나가면 "멤버만"은 비공개.
  const oldShareId = (snap.get("shareId") as string | undefined) ?? null;
  const newParentId = parentIdOf(fields as StoredField[]);
  const newShareId = await shareIdUnder(db, ref.id, newParentId, oldShareId);
  if (newShareId && newShareId !== oldShareId && !canAdd(await readShare(db, newShareId), uid)) {
    throw fail("permission-denied", "share_viewer");
  }
  const shareChange: Record<string, unknown> = {};
  if (newShareId !== oldShareId) {
    shareChange.shareId = newShareId ?? FieldValue.delete();
    if (newShareId) shareChange.visibility = "members";
    else if (snap.get("visibility") === "members") shareChange.visibility = "private";
  }

  batch.set(
    ref,
    {
      title,
      titleKey: title,
      fields,
      parentId: newParentId,
      photos,
      version,
      ...shareChange,
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true },
  );
  await batch.commit();
  await deletePhotoFiles(oldPhotos.filter((p) => !photos.includes(p)));

  const summary = {
    keyword,
    title,
    ownerId: author,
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
export const setBlockVisibility = callable({}, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  await rateLimit(request.auth.uid, "setBlockVisibility", [perMinute(30), perDay(1000)]);
  const uid = request.auth.uid;
  const data = (request.data ?? {}) as {
    blockId?: string;
    visibility?: string;
    preview?: boolean;
  };
  if (data.visibility !== "public" && data.visibility !== "private" && data.visibility !== "members") {
    throw fail("invalid-argument", "block_invalid");
  }
  const { db, ref, snap } = await requireOwnedBlock(uid, data.blockId ?? "");
  // 멤버만(2026-11-13)은 공유 묶음 기록에만.
  if (data.visibility === "members" && !snap.get("shareId")) throw fail("invalid-argument", "block_invalid");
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
export const deleteBlock = callable({}, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  await rateLimit(request.auth.uid, "deleteBlock", [perMinute(30), perDay(500)]);
  const uid = request.auth.uid;
  const data = (request.data ?? {}) as { blockId?: string; preview?: boolean };
  const { db, ref, snap, author } = await requireEditableBlock(uid, data.blockId ?? "");
  const foreign = await foreignLinkCount(db, ref.id, author);
  if (data.preview) {
    return { blockId: ref.id, foreignLinkCount: foreign, applied: false };
  }

  const keyword = snap.get("keyword") as string | undefined;
  const title = snap.get("title") as string | undefined;
  await stripBlockFromPosts(db, ref.id);

  const batch = db.batch();
  if (keyword && title) {
    await releaseName(db, batch, author, keyword, title, ref.id);
  }
  const versions = await ref.collection("versions").get();
  for (const v of versions.docs) batch.delete(v.ref);
  batch.delete(ref);
  batch.set(db.collection("deleteBlockRequests").doc(`${author}_${ref.id}_${Date.now()}`), {
    uid: author,
    by: uid,
    blockId: ref.id,
    foreignLinkCount: foreign,
    at: FieldValue.serverTimestamp(),
  });
  // 이 블록을 상위로 둔 블록들: 상위 칸을 확인 안 됨(글자만)으로 바꾸고 parentId를 비운다(2026-11-09).
  // 공유 묶음이면 다른 멤버의 하위도 뗀다(2026-11-13). 묶음에서 빠지므로 shareId도 지우고 "멤버만"은 비공개.
  const children = await db.collection("blocks").where("parentId", "==", ref.id).get();
  for (const child of children.docs) {
    const childShared = typeof child.get("shareId") === "string" && child.get("shareId") !== child.id;
    if (child.get("ownerId") !== author && !childShared) continue;
    if (childShared) {
      batch.set(child.ref, {
        shareId: FieldValue.delete(),
        ...(child.get("visibility") === "members" ? { visibility: "private" } : {}),
      }, { merge: true });
    }
    batch.set(child.ref, {
      fields: detachParent((child.get("fields") as PublishField[]) ?? [], ref.id),
      parentId: null,
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
  }
  await batch.commit();
  // 기록 사진도 지운다(2026-11-10). 실패해도 기록 삭제는 끝난 것으로 둔다(정리 작업이 다시 지울 수 있음).
  await getStorage().bucket().deleteFiles({ prefix: `users/${author}/blocks/${ref.id}/` }).catch(() => undefined);
  return { blockId: ref.id, deleted: true, foreignLinkCount: foreign, detachedChildren: children.size };
});

/** 묶음 한 번에 지울 수 있는 기록 수(2026-11-12). 넘으면 too_many(앱이 나눠 지우거나 알린다). */
export const MAX_GROUP_DELETE = 500;

/**
 * 묶음(상위·하위로 추가한 기록)의 기록 id들을 아래부터(깊은 것 먼저) 늘어놓는다. [rootId]에서 parentId를 따라 내려간다.
 * 순환이 있어도 한 번씩만. [blocks]는 내 기록의 id·parentId.
 */
export function groupOrder(rootId: string, blocks: { id: string; parentId?: string | null }[]): string[] {
  const kids = new Map<string, string[]>();
  for (const b of blocks) {
    if (!b.parentId || b.parentId === b.id) continue;
    const list = kids.get(b.parentId) ?? [];
    list.push(b.id);
    kids.set(b.parentId, list);
  }
  const depth = new Map<string, number>([[rootId, 0]]);
  const queue = [rootId];
  while (queue.length) {
    const id = queue.shift()!;
    for (const c of kids.get(id) ?? []) {
      if (depth.has(c)) continue;
      depth.set(c, depth.get(id)! + 1);
      queue.push(c);
    }
  }
  return [...depth.entries()].sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0])).map(([id]) => id);
}

/**
 * 묶음 지우기(2026-11-12): 상위·하위로 추가한 기록 묶음 하나의 내 기록을 모두 지운다. [coreId]가 묶음 안의 어느 기록이든 맨 위까지 올라가 그 묶음 전체.
 * 기록마다 deleteBlock과 같은 정리(글에서 빼기, 이름 표 풀기, 버전·사진 지우기, 삭제 요청 기록)를 한다. 묶음 안끼리는 상위를 떼지 않는다(모두 지우므로).
 * 묶음 밖에서 이 기록들을 상위로 둔 기록은 없다(묶음의 정의). 다른 묶음의 링크는 글자로 남는다(정리 작업).
 * 여러 batch로 나눠 쓰므로 중간에 멈추면 남은 것만 다시 부르면 된다(이미 지운 것은 건너뜀). 묶음 이름도 지운다.
 * preview면 지울 기록 수와 남의 글에 링크된 수만.
 */
export const deleteGroup = callable({ timeoutSeconds: 300 }, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  await rateLimit(uid, "deleteGroup", [perMinute(3), perDay(20)]);
  const data = (request.data ?? {}) as { coreId?: string; preview?: boolean; subtree?: boolean };
  const { db, snap } = await requireOwnedBlock(uid, data.coreId ?? "");
  // subtree(2026-11-16, 길 찾기 꾹 누르기 휴지통의 "하위까지 모두"): 맨 위로 올라가지 않고 이 기록과 그 아래만.
  const subtree = data.subtree === true;
  // 맨 위로(순환 방지 50단계)
  let rootId = snap.id;
  let parentId = subtree ? null : snap.get("parentId") as string | null | undefined;
  for (let i = 0; parentId && i < 50; i++) {
    const p = await db.collection("blocks").doc(parentId).get();
    if (!p.exists || p.get("ownerId") !== uid) break;
    rootId = p.id;
    parentId = p.get("parentId") as string | null | undefined;
  }
  const mine = await db.collection("blocks").where("ownerId", "==", uid).select("parentId").get();
  // 공유 묶음의 주인이면 멤버가 쓴 기록까지 모두 지우고 공유도 없앤다(2026-11-13).
  // 공유 묶음은 맨 위 기록이 열쇠. 아래 일부만 지울 때도 그 묶음 주인이면 멤버가 쓴 기록까지(공유 자체는 맨 위를 지울 때만 없앤다).
  const shareRoot = subtree ? ((snap.get("shareId") as string | undefined) ?? rootId) : rootId;
  const share = await readShare(db, shareRoot);
  const ownsShare = share?.ownerUid === uid;
  const others = ownsShare
    ? (await db.collection("blocks").where("shareId", "==", shareRoot).select("parentId", "ownerId").get()).docs.filter((d) => d.get("ownerId") !== uid)
    : [];
  const endsShare = ownsShare && rootId === shareRoot;
  const ids = groupOrder(rootId, [...mine.docs, ...others].map((d) => ({ id: d.id, parentId: d.get("parentId") as string | null })));
  if (ids.length > MAX_GROUP_DELETE) throw fail("failed-precondition", "too_many");
  let foreign = 0;
  const authorOf = new Map<string, string>(others.map((d) => [d.id, d.get("ownerId") as string]));
  for (const id of ids) foreign += await foreignLinkCount(db, id, authorOf.get(id) ?? uid);
  if (data.preview) return { coreId: rootId, count: ids.length, foreignLinkCount: foreign, applied: false };

  let deleted = 0;
  for (let i = 0; i < ids.length; i += 50) {
    const chunk = ids.slice(i, i + 50);
    const batch = db.batch();
    for (const id of chunk) {
      const ref = db.collection("blocks").doc(id);
      const doc = await ref.get();
      const author = doc.get("ownerId") as string | undefined;
      if (!doc.exists || !author || (author !== uid && !(ownsShare && doc.get("shareId") === shareRoot))) continue;
      await stripBlockFromPosts(db, id);
      const keyword = doc.get("keyword") as string | undefined;
      const title = doc.get("title") as string | undefined;
      if (keyword && title) await releaseName(db, batch, author, keyword, title, id);
      const versions = await ref.collection("versions").get();
      for (const v of versions.docs) batch.delete(v.ref);
      batch.delete(ref);
      batch.set(db.collection("deleteBlockRequests").doc(`${author}_${id}_${Date.now()}`), {
        uid: author, by: uid, blockId: id, group: rootId, at: FieldValue.serverTimestamp(),
      });
      deleted++;
    }
    await batch.commit();
    await Promise.all(chunk.map((id) => getStorage().bucket().deleteFiles({ prefix: `users/${authorOf.get(id) ?? uid}/blocks/${id}/` }).catch(() => undefined)));
  }
  if (endsShare && share) {
    const batch = db.batch();
    for (const invitee of Object.keys(share.pending ?? {})) batch.delete(db.doc(`users/${invitee}/shareInvites/${rootId}`));
    batch.delete(db.collection("shares").doc(rootId));
    await batch.commit();
  }
  // 묶음 이름(정했으면) 지우기
  await db.doc(`users/${uid}/settings/groupNames`).set(
    { names: { [rootId]: FieldValue.delete() }, updatedAt: FieldValue.serverTimestamp() },
    { merge: true },
  ).catch(() => undefined);
  return { coreId: rootId, deleted, foreignLinkCount: foreign, applied: true };
});

/**
 * 글 없이 블록 하나를 만든다(연결 화면의 블록 만들기, 하위 블록 추가, 2026-11-09).
 * 발행과 같은 규칙: 키워드·타이틀 검사, 같은 이름 막기, 링크 칸 확인, 상위 순환 검사, 아카이브 번호, 양식 갱신.
 * 글에 들어가지 않았으므로 listable은 false(검색 결과에는 없고 기존 블록 후보에는 있음).
 */
export const createBlock = callable({}, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  const uid = request.auth.uid;
  const input = readCreateBlock(request.data);
  // 언제·상태·요약도 같이 받아 한 번에 적는다(2026-11-17, 앱이 함수를 네 번 부르던 것을 한 번으로).
  const meta = createMeta(input.blockId, request.data);
  const db = getFirestore();
  const ref = db.collection("blocks").doc(input.blockId);
  const nameRef = db.collection("blockNames").doc(`${uid}_${input.keyword}_${input.title}`);
  // 서로 기다릴 필요 없는 읽기는 함께(2026-11-17).
  const [, snap, nameSnap] = await Promise.all([
    rateLimit(uid, "createBlock", [perMinute(20), perDay(500)]),
    ref.get(),
    nameRef.get(),
  ]);
  if (snap.exists) {
    throw fail("already-exists", "block_exists", { items: [{ blockId: input.blockId }] });
  }
  // 같은 기록으로 추가(2026-11-10): 이름이 같아도 새 블록을 만들고, 이름 표는 가장 최근 블록을 가리킨다.
  if (nameSnap.exists && !input.asRecord) {
    throw fail("already-exists", "name_taken", { items: [{ blockId: input.blockId, existingBlockId: nameSnap.get("blockId") }] });
  }
  // 같은 블록 문서를 여러 번 읽지 않게(링크 확인, 공유 묶음, 순환·단계 검사가 같은 상위를 본다, 2026-11-17).
  const docs = new Map<string, Promise<DocumentSnapshot>>();
  const blockDoc = (id: string) => {
    let p = docs.get(id);
    if (!p) { p = db.collection("blocks").doc(id).get(); docs.set(id, p); }
    return p;
  };
  const reader = async (id: string) => {
    const s = await blockDoc(id);
    return { exists: s.exists, data: s.data() };
  };
  const fields = storedFields(await resolveBlockRefs(reader, uid, input.fields, parentOkFor(db, uid)));
  const photos = photosValue(uid, input.blockId, input.photos);
  // 공유 묶음 안에 만들면(2026-11-13) 묶음 id를 물려받고 처음 공개 범위는 멤버만.
  const parentId = parentIdOf(fields);
  const sid = parentId ? (await blockDoc(parentId)).get("shareId") : null;
  const shareId = typeof sid === "string" && sid ? sid : null;
  if (shareId && !canAdd(await readShare(db, shareId), uid)) throw fail("permission-denied", "share_viewer");
  const parentOf = async (id: string) => {
    const s = await blockDoc(id);
    return s.exists ? parentIdOf((s.get("fields") as StoredField[]) ?? []) : null;
  };
  if (await hasParentCycle(input.blockId, parentIdOf(fields), parentOf)) {
    throw fail("failed-precondition", "parent_cycle", { items: [{ blockId: input.blockId }] });
  }
  if (await depthUnder(parentIdOf(fields), parentOf) > MAX_DEPTH) {
    throw fail("failed-precondition", "too_deep", { items: [{ blockId: input.blockId }] });
  }
  const archiveNo = await allocateArchiveNos(db, uid, input.keyword, 1);
  const batch = db.batch();
  batch.set(ref, {
    ownerId: uid,
    keyword: input.keyword,
    title: input.title,
    titleKey: input.title,
    fields,
    parentId: parentIdOf(fields),
    photos,
    visibility: shareId ? "members" : input.visibility,
    ...(shareId ? { shareId } : {}),
    moderation: "normal",
    listable: false,
    originPostId: null,
    version: 1,
    archiveNo,
    ownerViewLinkCount: 0,
    foreignLinkCount: 0,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
    ...(meta.recordedAt !== undefined ? { recordedAt: Timestamp.fromMillis(meta.recordedAt) } : {}),
    ...(meta.planStatus !== undefined ? { planStatus: meta.planStatus } : {}),
    ...(meta.subtitle ? { subtitle: meta.subtitle } : {}),
  });
  batch.set(nameRef, { blockId: input.blockId, ownerId: uid, keyword: input.keyword, title: input.title });
  await writeTemplate(db, batch, uid, input.keyword, fields);
  await batch.commit();
  // meta: true면 언제·상태·요약을 이미 적었다(앱은 따로 부르지 않는다).
  return { blockId: input.blockId, archiveNo, meta: true };
});

/**
 * createBlock에 같이 온 언제·상태·요약(2026-11-17). 없는 것은 비운다. 맞지 않으면 setRecordedAt 등과 같은 오류.
 */
export function createMeta(blockId: string, data: unknown, now = Date.now()): { recordedAt?: number; planStatus?: string; subtitle?: string } {
  const d = (data ?? {}) as Record<string, unknown>;
  const out: { recordedAt?: number; planStatus?: string; subtitle?: string } = {};
  if (d.recordedAt !== undefined && d.recordedAt !== null) out.recordedAt = recordedAtValue(blockId, d.recordedAt, now);
  if (d.planStatus !== undefined && d.planStatus !== null) out.planStatus = planStatusValue(blockId, d.planStatus);
  const sub = subtitleValue(blockId, d.subtitle);
  if (sub) out.subtitle = sub;
  return out;
}

/** 같은 기록 판정용 타이틀(앱 연결 화면과 같이: 띄어쓰기 빼고 소문자, NFC). */
export function sameRecordTitle(title: string): string {
  return title.normalize("NFC").replace(/\s+/g, "").toLowerCase();
}

/** 같은 기록인가(2026-11-16): 분류, 타이틀(띄어쓰기·대소문자 무시), 상위가 모두 같다. 상위가 없으면 없는 것끼리. */
export function isSameRecord(
  a: { keyword: string; title: string; parentId: string | null | undefined },
  b: { keyword: string; title: string; parentId: string | null | undefined },
): boolean {
  return a.keyword === b.keyword && sameRecordTitle(a.title) === sameRecordTitle(b.title) && (a.parentId ?? null) === (b.parentId ?? null);
}

/** 상위 칸 값만 바꾼다. [parent]가 null이면 상위 칸을 비운다. 상위 칸이 없고 [parent]가 있으면 [template]의 상위 칸을 붙인다. */
export function withParentValue(fields: PublishField[], parent: Record<string, unknown> | null, template?: PublishField): PublishField[] {
  let found = false;
  const out = fields.map((f) => {
    if ((f.type as { kind?: string } | undefined)?.kind !== "parent") return f;
    found = true;
    return { ...f, value: parent };
  });
  if (!found && parent && template) out.push({ ...template, value: parent });
  return out;
}

/**
 * 종류·타이틀 바꾸기(2026-11-14). 기록 편집에서 종류나 타이틀을 바꾸면 앱이 "같은 기록도 바꿀까요?"를 묻고 부른다.
 * 입력 { blockId, keyword, title, all }. all이면 이 기록과 같은 기록(쓴 사람·종류·타이틀·상위가 같은 것) 모두.
 * 종류가 바뀌면 새 종류의 아카이브 번호를 다시 매긴다. 바꾼 이름이 이미 있으면 같은 기록으로 합쳐진다(이름 표는 가장 최근).
 * 링크한 글의 요약도 고친다. 돌려줌 { changed, keyword, title }.
 */
export const renameRecord = callable({ timeoutSeconds: 120 }, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  await rateLimit(uid, "renameRecord", [perMinute(20), perDay(300)]);
  const data = (request.data ?? {}) as { blockId?: string; keyword?: unknown; title?: unknown; all?: unknown };
  const { db, snap, author } = await requireEditableBlock(uid, data.blockId ?? "");
  const keyword = typeof data.keyword === "string" ? data.keyword.trim() : "";
  const kp = keywordProblem(keyword);
  if (kp) throw fail("invalid-argument", "invalid_block", { items: [{ blockId: snap.id, key: "@", problem: kp }] });
  const title = typeof data.title === "string" ? data.title.trim() : "";
  if (!title || [...title].length > 40) {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId: snap.id, key: "title", problem: title ? "title_long" : "title_empty" }] });
  }
  const oldKeyword = snap.get("keyword") as string;
  const oldTitle = snap.get("title") as string;
  let targets = [snap];
  if (data.all === true) {
    const same = await db.collection("blocks").where("ownerId", "==", author).where("keyword", "==", oldKeyword).get();
    // 같은 기록은 상위까지 같아야 한다(2026-11-16). 이름만 같고 상위가 다른 기록은 바꾸지 않는다.
    const me = { keyword: oldKeyword, title: oldTitle, parentId: snap.get("parentId") as string | null };
    targets = same.docs.filter((d) => isSameRecord(me, { keyword: d.get("keyword") as string, title: d.get("title") as string, parentId: d.get("parentId") as string | null }));
    if (!targets.some((d) => d.id === snap.id)) targets.push(snap);
  }
  if (targets.length > 500) throw fail("failed-precondition", "too_many");
  const keywordChanged = keyword !== oldKeyword;
  let nextNo = keywordChanged ? await allocateArchiveNos(db, author, keyword, targets.length) : 0;
  // 오래된 것부터 번호를 매기고, 이름 표는 가장 최근 것을 가리키게 한다.
  const ms = (d: FirebaseFirestore.DocumentSnapshot) => (d.get("createdAt") as Timestamp | undefined)?.toMillis?.() ?? 0;
  const ordered = [...targets].sort((a, b) => ms(a) - ms(b));
  for (let i = 0; i < ordered.length; i += 200) {
    const batch = db.batch();
    for (const d of ordered.slice(i, i + 200)) {
      await releaseName(db, batch, author, d.get("keyword") as string, d.get("title") as string, d.id);
      batch.set(d.ref, {
        keyword,
        title,
        titleKey: title,
        ...(keywordChanged ? { archiveNo: nextNo++ } : {}),
        version: ((d.get("version") as number) ?? 1) + 1,
        updatedAt: FieldValue.serverTimestamp(),
      }, { merge: true });
    }
    await batch.commit();
  }
  const newest = ordered[ordered.length - 1];
  await db.collection("blockNames").doc(`${author}_${keyword}_${title}`).set({ blockId: newest.id, ownerId: author, keyword, title });
  for (const d of ordered) {
    await syncLinkedSummaries(db, d.id, {
      keyword,
      title,
      ownerId: author,
      preview: previewFields((d.get("fields") as PublishField[]) ?? []),
      visibility: d.get("visibility"),
      moderation: d.get("moderation") ?? "normal",
      version: ((d.get("version") as number) ?? 1) + 1,
    });
  }
  return { changed: ordered.length, keyword, title };
});

/**
 * 같은 기록 모두 옮기기(2026-11-16). 같은 기록 중 하나의 상위를 republishBlock으로 바꾼 뒤, 앱이 "같은 기록 N개를 모두 옮길까요?"에
 * [모두 옮기기]를 고르면 부른다. 입력 { blockId, fromParentId }: blockId는 이미 옮긴 기록, fromParentId는 옮기기 전 상위(없었으면 null).
 * 쓴 사람·분류·타이틀이 같고 상위가 fromParentId인 다른 기록들의 상위 칸을 blockId의 상위 칸과 같게 바꾼다.
 * 순환이나 단계 한도에 걸리는 기록은 건너뛴다. 돌려줌 { moved, skipped }.
 */
export const moveSameRecords = callable({ timeoutSeconds: 120 }, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  await rateLimit(uid, "moveSameRecords", [perMinute(20), perDay(300)]);
  const data = (request.data ?? {}) as { blockId?: string; fromParentId?: unknown };
  const { db, snap, author } = await requireEditableBlock(uid, data.blockId ?? "");
  const fromParentId = typeof data.fromParentId === "string" && data.fromParentId ? data.fromParentId : null;
  const keyword = snap.get("keyword") as string;
  const title = snap.get("title") as string;
  const fields = (snap.get("fields") as PublishField[]) ?? [];
  const newParentId = (snap.get("parentId") as string | null | undefined) ?? null;
  if (newParentId === fromParentId) return { moved: 0, skipped: 0 };
  const parentField = fields.find((f) => (f.type as { kind?: string } | undefined)?.kind === "parent");
  const parentValue = (parentField?.value ?? null) as Record<string, unknown> | null;
  const from = { keyword, title, parentId: fromParentId };
  const same = (await db.collection("blocks").where("ownerId", "==", author).where("keyword", "==", keyword).get())
    .docs.filter((d) => d.id !== snap.id && isSameRecord(from, { keyword, title: d.get("title") as string, parentId: d.get("parentId") as string | null }));
  if (same.length > 500) throw fail("failed-precondition", "too_many");
  const parentOf = async (id: string) => {
    const s = await db.collection("blocks").doc(id).get();
    return s.exists ? parentIdOf((s.get("fields") as never) ?? []) : null;
  };
  const childrenOf = async (id: string) => (await db.collection("blocks").where("parentId", "==", id).select().get()).docs.map((d) => d.id);
  const shareId = (snap.get("shareId") as string | undefined) ?? null;
  let moved = 0;
  let skipped = 0;
  for (let i = 0; i < same.length; i += 200) {
    const batch = db.batch();
    for (const d of same.slice(i, i + 200)) {
      if (newParentId && (await hasParentCycle(d.id, newParentId, parentOf)
        || await depthUnder(newParentId, parentOf) + await heightOf(d.id, childrenOf) - 1 > MAX_DEPTH)) {
        skipped++;
        continue;
      }
      const next = withParentValue((d.get("fields") as PublishField[]) ?? [], newParentId ? parentValue : null, parentField);
      const oldShare = (d.get("shareId") as string | undefined) ?? null;
      const shareChange: Record<string, unknown> = {};
      if (shareId !== oldShare) {
        shareChange.shareId = shareId ?? FieldValue.delete();
        if (shareId) shareChange.visibility = "members";
        else if (d.get("visibility") === "members") shareChange.visibility = "private";
      }
      batch.set(d.ref, {
        fields: next,
        parentId: newParentId,
        ...shareChange,
        version: ((d.get("version") as number) ?? 1) + 1,
        updatedAt: FieldValue.serverTimestamp(),
      }, { merge: true });
      moved++;
    }
    await batch.commit();
  }
  return { moved, skipped };
});

/** 기록 사진은 3장까지(2026-11-10). 첫 장이 대표 사진. */
export const MAX_BLOCK_PHOTOS = 3;

/**
 * 기록 사진 값 읽기. 내 폴더의 이 기록 사진(`users/{uid}/blocks/{blockId}/{이름}.jpg`)만, 3장까지, 겹치지 않게.
 * 맞지 않으면 photo_bad. 값이 없으면 빈 목록.
 */
export function photosValue(uid: string, blockId: string, value: unknown): string[] {
  if (value == null) return [];
  const prefix = `users/${uid}/blocks/${blockId}/`;
  const ok = (p: unknown): p is string =>
    typeof p === "string" && p.startsWith(prefix) && /^[A-Za-z0-9_-]{1,64}\.jpg$/.test(p.slice(prefix.length));
  if (!Array.isArray(value) || value.length > MAX_BLOCK_PHOTOS || !value.every(ok) || new Set(value).size !== value.length) {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: "photos", problem: "photo_bad" }] });
  }
  return value as string[];
}

/** 뺀 사진 파일(원본과 작은 사진)을 지운다. 없거나 실패해도 넘어간다. */
async function deletePhotoFiles(paths: string[]): Promise<void> {
  const bucket = getStorage().bucket();
  await Promise.all(paths.flatMap((p) => [p, thumbOf(p)]).map((p) => bucket.file(p).delete().catch(() => undefined)));
}

/** 작은 사진(원 표시용) 경로: `a.jpg` → `a_t.jpg`. 앱이 원본과 함께 올린다. */
export function thumbOf(path: string): string {
  return path.replace(/\.jpg$/, "_t.jpg");
}

export type CreateBlockInput = {
  blockId: string;
  keyword: string;
  title: string;
  fields: StoredField[];
  visibility: "public" | "private";
  /** 이름이 같은 내 블록이 있어도 같은 기록으로 추가한다. */
  asRecord?: boolean;
  /** 사진 경로(확인 전 값). createBlock이 uid를 알고 나서 [photosValue]로 확인한다. */
  photos?: unknown;
};

/**
 * 이름 표(blockNames)는 그 이름의 가장 최근 블록을 가리킨다. 블록을 지우거나 이름을 바꿀 때
 * 표가 바로 이 블록을 가리킬 때만 지운다(같은 기록의 다른 블록이 남아 있을 수 있음, 2026-11-10).
 */
export async function releaseName(
  db: FirebaseFirestore.Firestore,
  batch: FirebaseFirestore.WriteBatch,
  uid: string,
  keyword: string,
  title: string,
  blockId: string,
): Promise<void> {
  const ref = db.collection("blockNames").doc(`${uid}_${keyword}_${title}`);
  const snap = await ref.get();
  if (snap.exists && snap.get("blockId") === blockId) batch.delete(ref);
}

/** createBlock 요청 읽기. 처음 공개 값은 공개(명세 2026-11-09). */
export function readCreateBlock(data: unknown): CreateBlockInput {
  const d = (data ?? {}) as Record<string, unknown>;
  const blockId = d.blockId;
  if (typeof blockId !== "string" || !blockId || blockId.includes("/") || blockId.length > 64) {
    throw fail("invalid-argument", "bad_id", { items: [{ id: String(blockId ?? "") }] });
  }
  const keyword = typeof d.keyword === "string" ? d.keyword.trim() : "";
  const kp = keywordProblem(keyword);
  if (kp) throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: "@", problem: kp }] });
  const title = typeof d.title === "string" ? d.title.trim() : "";
  if (!title || [...title].length > 40) {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: "title", problem: title ? "title_long" : "title_empty" }] });
  }
  if (!Array.isArray(d.fields) || d.fields.length > 30) {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: "fields", problem: "fields_shape" }] });
  }
  const fields = d.fields as StoredField[];
  for (const f of fields) {
    if (!f || typeof f.key !== "string" || !f.key.trim() || !f.type || typeof (f.type as { kind?: unknown }).kind !== "string") {
      throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: String(f?.key ?? ""), problem: "field_shape" }] });
    }
  }
  const keys = fields.map((f) => f.key);
  const dup = keys.find((k, i) => keys.indexOf(k) !== i);
  if (dup) throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: dup, problem: "key_duplicate" }] });
  const lp = linkFieldProblem(fields);
  if (lp) throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: lp.key, problem: lp.reason }] });
  const visibility = d.visibility === "private" ? "private" : "public";
  return { blockId, keyword, title, fields, visibility, asRecord: d.asRecord === true, photos: d.photos };
}

/** 언제 상한: 지금 + 1년(2026-11-16). 예전은 +1일. */
const RECORDED_AT_AHEAD_MS = 365 * 86_400_000;

/**
 * 언제 읽기(2026-11-11). 밀리초 수, 2000-01-01부터 지금 + 1년까지. 맞지 않으면 time_bad.
 */
export function recordedAtValue(blockId: string, value: unknown, now = Date.now()): number {
  const min = Date.UTC(2000, 0, 1);
  if (typeof value !== "number" || !Number.isFinite(value) || value < min || value > now + RECORDED_AT_AHEAD_MS) {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: "recordedAt", problem: "time_bad" }] });
  }
  return Math.floor(value);
}

/** 기간 끝 한도: 시작 + 1년(2026-11-30). */
export const RECORDED_SPAN_MAX_MS = 366 * 86_400_000;

/**
 * 기간 끝(2026-11-30, 화면 말 `기간`). null이면 한때(끝 없음). 시작보다 앞서거나 1년을 넘으면 time_bad.
 */
export function recordedEndValue(blockId: string, at: number, value: unknown): number | null {
  if (value === undefined || value === null || value === 0) return null;
  if (typeof value !== "number" || !Number.isFinite(value) || value < at || value - at > RECORDED_SPAN_MAX_MS) {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: "recordedEnd", problem: "time_bad" }] });
  }
  return Math.floor(value);
}

/**
 * 언제 바꾸기(2026-11-11). 회차 줄 점을 꾹 눌러 고친다.
 * 기간(2026-11-30): `end`가 오면 끝도 적는다(null·0이면 지움). `end`가 없으면 끝은 그대로(예전 앱).
 * `recordedAt`(Timestamp)을 적고, 앱은 이 값이 있으면 만든 시각 대신 쓴다(회차 줄 순서, 통계).
 */
export const setRecordedAt = callable({}, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  await rateLimit(request.auth.uid, "setRecordedAt", [perMinute(30), perDay(1000)]);
  const uid = request.auth.uid;
  const data = (request.data ?? {}) as { blockId?: string; at?: unknown; end?: unknown };
  const { ref } = await requireOwnedBlock(uid, data.blockId ?? "");
  const at = recordedAtValue(ref.id, data.at);
  const hasEnd = Object.prototype.hasOwnProperty.call(data, "end");
  const end = hasEnd ? recordedEndValue(ref.id, at, data.end) : undefined;
  await ref.set(
    {
      recordedAt: Timestamp.fromMillis(at),
      ...(hasEnd ? { recordedEnd: end === null || end === undefined ? FieldValue.delete() : Timestamp.fromMillis(end) } : {}),
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true },
  );
  return { blockId: ref.id, recordedAt: at, ...(hasEnd ? { recordedEnd: end ?? null } : {}) };
});

const PLAN_STATUSES = new Set(["planned", "held", "done"]);
export const SUBTITLE_MAX = 40;
/** 본문(2026-11-30) 글자 수 한도. 글자와 줄바꿈만. */
export const BODY_MAX = 5000;

/** 계획 상태 읽기(2026-11-16). planned|held|done. */
export function planStatusValue(blockId: string, value: unknown): string {
  if (typeof value !== "string" || !PLAN_STATUSES.has(value)) {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: "planStatus", problem: "status_bad" }] });
  }
  return value;
}

/**
 * 요약(화면 말, 2026-11-17). 타이틀 아래 짧은 정보, 상태와 무관. 빈 글이면 null(지움).
 * 저장 칸 `subtitle`. 글자면 앞뒤 공백 지우고 40자까지. 아니면 subtitle_bad / subtitle_long.
 */
export function subtitleValue(blockId: string, value: unknown): string | null {
  if (value === undefined || value === null) return null;
  if (typeof value !== "string") {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: "subtitle", problem: "subtitle_bad" }] });
  }
  const t = value.replace(/\n/g, " ").trim();
  if (!t) return null;
  if ([...t].length > SUBTITLE_MAX) {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: "subtitle", problem: "subtitle_long" }] });
  }
  return t;
}

/**
 * 본문(2026-11-30). 기록마다 긴 글 하나, 글자와 줄바꿈만(서식 없음). 빈 글이면 null(지움).
 * 저장 칸 `body`. 줄바꿈을 \n으로 맞추고, 앞뒤 공백을 지우고, 빈 줄 셋 이상은 둘로 줄인다. 5000자까지.
 * 아니면 body_bad / body_long.
 */
export function bodyValue(blockId: string, value: unknown): string | null {
  if (value === undefined || value === null) return null;
  if (typeof value !== "string") {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: "body", problem: "body_bad" }] });
  }
  const t = value.replace(/\r\n?/g, "\n").replace(/\n{3,}/g, "\n\n").trim();
  if (!t) return null;
  if ([...t].length > BODY_MAX) {
    throw fail("invalid-argument", "invalid_block", { items: [{ blockId, key: "body", problem: "body_long" }] });
  }
  return t;
}

/** @deprecated 예전 이름. [subtitleValue]와 같음. */
export function planNoteValue(blockId: string, _status: string, value: unknown): string | null {
  return subtitleValue(blockId, value);
}

/**
 * 계획 상태만 바꾸기(2026-11-16). 요약은 [setSubtitle].
 */
export const setPlanStatus = callable({}, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  await rateLimit(request.auth.uid, "setPlanStatus", [perMinute(60), perDay(2000)]);
  const uid = request.auth.uid;
  const data = (request.data ?? {}) as { blockId?: string; status?: unknown };
  const { ref } = await requireOwnedBlock(uid, data.blockId ?? "");
  const status = planStatusValue(ref.id, data.status);
  await ref.set({ planStatus: status, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
  return { blockId: ref.id, planStatus: status };
});

/**
 * 요약 바꾸기(2026-11-16, 화면 말 2026-11-17). 타이틀 아래 짧은 정보. 빈 값이면 지움. 예전 planNote도 함께 지움.
 */
export const setSubtitle = callable({}, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  await rateLimit(request.auth.uid, "setSubtitle", [perMinute(60), perDay(2000)]);
  const uid = request.auth.uid;
  const data = (request.data ?? {}) as { blockId?: string; subtitle?: unknown; note?: unknown };
  const { ref } = await requireOwnedBlock(uid, data.blockId ?? "");
  const subtitle = subtitleValue(ref.id, data.subtitle ?? data.note);
  await ref.set(
    {
      subtitle: subtitle === null ? FieldValue.delete() : subtitle,
      planNote: FieldValue.delete(),
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true },
  );
  return { blockId: ref.id, subtitle };
});

/**
 * 본문 바꾸기(2026-11-30). 빈 값이면 지움.
 */
export const setBody = callable({}, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  await rateLimit(request.auth.uid, "setBody", [perMinute(60), perDay(2000)]);
  const uid = request.auth.uid;
  const data = (request.data ?? {}) as { blockId?: string; body?: unknown };
  const { ref } = await requireOwnedBlock(uid, data.blockId ?? "");
  const body = bodyValue(ref.id, data.body);
  await ref.set(
    { body: body === null ? FieldValue.delete() : body, updatedAt: FieldValue.serverTimestamp() },
    { merge: true },
  );
  return { blockId: ref.id, body };
});
