import { getFirestore, FieldValue, type Firestore } from "firebase-admin/firestore";
import { callable, fail } from "./common.js";
import { perDay, perMinute, rateLimit } from "./ratelimit.js";
import { groupOrder } from "./blockOps.js";

/**
 * 공유 묶음(명세 "공유 묶음", 2026-11-13). 묶음 하나(맨 위 기록과 그 아래 추가한 기록)를 여럿이 같이 기록한다.
 *
 * `shares/{rootId}`: { rootId, ownerUid, name, members: {uid: "owner"|"editor"|"viewer"}, memberIds: [uid…],
 *   pending: {uid: "editor"|"viewer"}, ended?, createdAt, updatedAt }
 * `users/{uid}/shareInvites/{rootId}`: 받은 초대 { rootId, ownerUid, ownerHandle, name, role, createdAt }
 * 묶음 안 블록에는 `shareId`(= rootId). 공유 묶음에서 새로 쓴 기록은 공개 범위 `members`.
 */

export type ShareRole = "owner" | "editor" | "viewer";
export type InviteRole = "editor" | "viewer";
export type ShareDoc = {
  rootId: string;
  ownerUid: string;
  name?: string;
  members: Record<string, ShareRole>;
  memberIds: string[];
  pending?: Record<string, InviteRole>;
  ended?: boolean;
};

/** 묶음당 사람 수(주인·대기 중 초대 포함). */
export const MAX_SHARE_PEOPLE = 20;
/** 한 사람이 들어간 공유 묶음 수(주인인 것 포함). */
export const MAX_SHARES_PER_USER = 50;
/** 초대는 14일 지나면 없어진다. */
export const INVITE_DAYS = 14;

/** 이 사람의 역할. 주인은 끝난 공유에서도 주인(남은 기록을 본다). 없으면 null. */
export function roleOf(share: ShareDoc | undefined | null, uid: string): ShareRole | null {
  if (!share) return null;
  if (share.ownerUid === uid) return "owner";
  if (share.ended) return null;
  const r = share.members?.[uid];
  return r === "editor" || r === "viewer" ? r : null;
}

/** 묶음에 기록을 더할 수 있나(주인·편집). 끝난 공유에는 주인만. */
export function canAdd(share: ShareDoc | undefined | null, uid: string): boolean {
  const r = roleOf(share, uid);
  return r === "owner" || r === "editor";
}

/**
 * 이 기록을 고치거나 지울 수 있나. 주인은 묶음의 모든 기록, 편집은 자기 기록만.
 * 보기로 바뀐 사람은 자기 기록도 못 고친다. 나간 사람(역할 없음)은 자기 기록만 고친다.
 */
export function canEditBlock(share: ShareDoc | undefined | null, uid: string, blockOwner: string): boolean {
  if (!share) return blockOwner === uid;
  const r = roleOf(share, uid);
  if (r === "owner") return true;
  if (blockOwner !== uid) return false;
  return r !== "viewer";
}

export function readRole(v: unknown): InviteRole {
  if (v === "editor" || v === "viewer") return v;
  throw fail("invalid-argument", "role_invalid");
}

export function handleOf(raw: unknown): string {
  const h = typeof raw === "string" ? raw.trim().replace(/^@/, "").toLowerCase() : "";
  if (!h || h.length > 30 || h.includes("/")) throw fail("invalid-argument", "user_missing");
  return h;
}

export function inviteExpired(createdAtMs: number | undefined, now = Date.now()): boolean {
  return createdAtMs == null || now - createdAtMs > INVITE_DAYS * 86_400_000;
}

/** 사람 수(주인·멤버·대기 초대). */
export function peopleCount(share: ShareDoc | undefined | null): number {
  if (!share) return 1;
  return new Set([share.ownerUid, ...Object.keys(share.members ?? {}), ...Object.keys(share.pending ?? {})]).size;
}

export async function readShare(db: Firestore, shareId: string | null | undefined): Promise<ShareDoc | null> {
  if (typeof shareId !== "string" || !shareId) return null;
  const s = await db.collection("shares").doc(shareId).get();
  return s.exists ? (s.data() as ShareDoc) : null;
}

function rootIdOf(data: unknown): string {
  const id = (data as { rootId?: unknown } | null)?.rootId;
  if (typeof id !== "string" || !id || id.includes("/")) throw fail("invalid-argument", "block_invalid");
  return id;
}

async function requireShareOwner(db: Firestore, uid: string, rootId: string) {
  const share = await readShare(db, rootId);
  if (!share) throw fail("not-found", "share_missing");
  if (share.ownerUid !== uid) throw fail("permission-denied", "not_owner");
  return share;
}

/** 내가 들어간 공유 묶음 수. */
async function membershipCount(db: Firestore, uid: string): Promise<number> {
  const agg = await db.collection("shares").where("memberIds", "array-contains", uid).count().get();
  return agg.data().count;
}

/** 묶음의 주인 기록에 shareId를 적는다(공유를 시작할 때). */
async function markTree(db: Firestore, ownerUid: string, rootId: string): Promise<number> {
  const mine = await db.collection("blocks").where("ownerId", "==", ownerUid).select("parentId").get();
  const ids = groupOrder(rootId, mine.docs.map((d) => ({ id: d.id, parentId: d.get("parentId") as string | null })));
  for (let i = 0; i < ids.length; i += 400) {
    const batch = db.batch();
    for (const id of ids.slice(i, i + 400)) batch.set(db.collection("blocks").doc(id), { shareId: rootId }, { merge: true });
    await batch.commit();
  }
  return ids.length;
}

/** 공유에서 빠질 때: 그 사람(또는 모두)이 쓴 "멤버만" 기록을 비공개로. 묶음에는 남는다. */
async function privatizeMembersOnly(db: Firestore, rootId: string, uid: string | null): Promise<void> {
  let q = db.collection("blocks").where("shareId", "==", rootId).where("visibility", "==", "members");
  if (uid) q = q.where("ownerId", "==", uid);
  const snap = await q.get();
  for (let i = 0; i < snap.docs.length; i += 400) {
    const batch = db.batch();
    for (const d of snap.docs.slice(i, i + 400)) batch.set(d.ref, { visibility: "private", updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    await batch.commit();
  }
}

/**
 * 닉네임으로 초대(주인만). 처음 초대하면 공유를 만든다(묶음 묶음의 내 기록에 shareId).
 * 입력 { rootId, handle, role }. 이미 대기 중이면 역할만 바꾼다.
 */
export const inviteToShare = callable({ timeoutSeconds: 120 }, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  await rateLimit(uid, "inviteToShare", [perMinute(10), perDay(50)]);
  const data = (request.data ?? {}) as { rootId?: unknown; handle?: unknown; role?: unknown };
  const rootId = rootIdOf(data);
  const role = readRole(data.role);
  const handle = handleOf(data.handle);
  const db = getFirestore();

  const root = await db.collection("blocks").doc(rootId).get();
  if (!root.exists) throw fail("not-found", "block_missing");
  if (root.get("ownerId") !== uid) throw fail("permission-denied", "not_owner");
  if (root.get("parentId")) throw fail("failed-precondition", "not_root");
  const kids = await db.collection("blocks").where("parentId", "==", rootId).limit(1).get();
  if (kids.empty) throw fail("failed-precondition", "group_single");

  const handleSnap = await db.collection("handles").doc(handle).get();
  const invitee = handleSnap.get("uid") as string | undefined;
  if (!handleSnap.exists || !invitee) throw fail("not-found", "user_missing");
  if (invitee === uid) throw fail("invalid-argument", "self");
  const blocked = (await db.collection("blockings").doc(`${uid}_${invitee}`).get()).exists
    || (await db.collection("blockings").doc(`${invitee}_${uid}`).get()).exists;
  if (blocked) throw fail("not-found", "user_missing");

  const existing = await readShare(db, rootId);
  if (existing && existing.ownerUid !== uid) throw fail("permission-denied", "not_owner");
  const live = existing && !existing.ended ? existing : null;
  if (live?.members?.[invitee]) throw fail("already-exists", "already_member");
  if (!live?.pending?.[invitee] && peopleCount(live) >= MAX_SHARE_PEOPLE) throw fail("failed-precondition", "share_full");
  if (!live?.pending?.[invitee] && (await membershipCount(db, invitee)) >= MAX_SHARES_PER_USER) {
    throw fail("failed-precondition", "share_limit");
  }
  if (!existing && (await membershipCount(db, uid)) >= MAX_SHARES_PER_USER) throw fail("failed-precondition", "share_limit");

  const names = await db.doc(`users/${uid}/settings/groupNames`).get();
  const name = ((names.get("names") as Record<string, string> | undefined)?.[rootId] ?? (root.get("title") as string) ?? "").slice(0, 40);
  const me = await db.collection("users").doc(uid).get();
  const shareRef = db.collection("shares").doc(rootId);
  if (!live) {
    await shareRef.set({
      rootId,
      ownerUid: uid,
      name,
      members: { [uid]: "owner" },
      memberIds: [uid],
      pending: {},
      ended: false,
      createdAt: existing ? (existing as Record<string, unknown>).createdAt ?? FieldValue.serverTimestamp() : FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    await markTree(db, uid, rootId);
  }
  const batch = db.batch();
  batch.set(shareRef, { name, pending: { [invitee]: role }, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
  batch.set(db.collection("users").doc(invitee).collection("shareInvites").doc(rootId), {
    rootId,
    ownerUid: uid,
    ownerHandle: (me.get("handle") as string) ?? "",
    name,
    role,
    createdAt: FieldValue.serverTimestamp(),
  });
  await batch.commit();
  return { rootId, invitee, role };
});

/** 받은 초대에 답하기. 입력 { rootId, accept }. 수락하면 멤버가 된다. */
export const respondShare = callable({}, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  await rateLimit(uid, "respondShare", [perMinute(20), perDay(200)]);
  const data = (request.data ?? {}) as { rootId?: unknown; accept?: unknown };
  const rootId = rootIdOf(data);
  const accept = data.accept === true;
  const db = getFirestore();
  const inviteRef = db.collection("users").doc(uid).collection("shareInvites").doc(rootId);
  const shareRef = db.collection("shares").doc(rootId);
  if (accept && (await membershipCount(db, uid)) >= MAX_SHARES_PER_USER) throw fail("failed-precondition", "share_limit");
  const result = await db.runTransaction(async (tx) => {
    const invite = await tx.get(inviteRef);
    const shareSnap = await tx.get(shareRef);
    const share = shareSnap.exists ? (shareSnap.data() as ShareDoc) : null;
    const role = share?.pending?.[uid];
    const created = invite.get("createdAt")?.toMillis?.() as number | undefined;
    tx.delete(inviteRef);
    if (!invite.exists || !share || share.ended || !role || inviteExpired(created)) {
      // 낡은 초대는 지우고 없다고 알린다(트랜잭션은 끝까지 쓴다).
      if (share?.pending?.[uid]) tx.update(shareRef, { [`pending.${uid}`]: FieldValue.delete() });
      return null;
    }
    const update: Record<string, unknown> = { [`pending.${uid}`]: FieldValue.delete(), updatedAt: FieldValue.serverTimestamp() };
    if (accept) {
      update[`members.${uid}`] = role;
      update.memberIds = FieldValue.arrayUnion(uid);
    }
    tx.update(shareRef, update);
    return { rootId, accepted: accept, role: accept ? role : null };
  });
  if (!result) throw fail("not-found", "invite_missing");
  return result;
});

/** 대기 중인 초대 취소(주인). 입력 { rootId, uid }. */
export const cancelShareInvite = callable({}, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  await rateLimit(uid, "shareManage", [perMinute(20), perDay(300)]);
  const data = (request.data ?? {}) as { rootId?: unknown; uid?: unknown };
  const rootId = rootIdOf(data);
  const target = typeof data.uid === "string" ? data.uid : "";
  const db = getFirestore();
  await requireShareOwner(db, uid, rootId);
  const batch = db.batch();
  batch.update(db.collection("shares").doc(rootId), { [`pending.${target}`]: FieldValue.delete(), updatedAt: FieldValue.serverTimestamp() });
  if (target) batch.delete(db.collection("users").doc(target).collection("shareInvites").doc(rootId));
  await batch.commit();
  return { rootId, cancelled: target };
});

/** 멤버 역할 바꾸기(주인). 입력 { rootId, uid, role }. */
export const setShareRole = callable({}, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  await rateLimit(uid, "shareManage", [perMinute(20), perDay(300)]);
  const data = (request.data ?? {}) as { rootId?: unknown; uid?: unknown; role?: unknown };
  const rootId = rootIdOf(data);
  const role = readRole(data.role);
  const target = typeof data.uid === "string" ? data.uid : "";
  const db = getFirestore();
  const share = await requireShareOwner(db, uid, rootId);
  if (share.ended || !target || target === uid || !share.members?.[target]) throw fail("not-found", "member_missing");
  await db.collection("shares").doc(rootId).update({ [`members.${target}`]: role, updatedAt: FieldValue.serverTimestamp() });
  return { rootId, uid: target, role };
});

async function dropMember(db: Firestore, rootId: string, target: string) {
  await db.collection("shares").doc(rootId).update({
    [`members.${target}`]: FieldValue.delete(),
    memberIds: FieldValue.arrayRemove(target),
    updatedAt: FieldValue.serverTimestamp(),
  });
  await privatizeMembersOnly(db, rootId, target);
}

/** 멤버 내보내기(주인). 그 사람이 쓴 기록은 묶음에 남고, "멤버만"은 비공개가 된다. 입력 { rootId, uid }. */
export const removeShareMember = callable({}, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  await rateLimit(uid, "shareManage", [perMinute(20), perDay(300)]);
  const data = (request.data ?? {}) as { rootId?: unknown; uid?: unknown };
  const rootId = rootIdOf(data);
  const target = typeof data.uid === "string" ? data.uid : "";
  const db = getFirestore();
  const share = await requireShareOwner(db, uid, rootId);
  if (!target || target === uid || !share.members?.[target]) throw fail("not-found", "member_missing");
  await dropMember(db, rootId, target);
  return { rootId, removed: target };
});

/** 공유 묶음 나가기(멤버). 주인은 나갈 수 없고 endShare. 입력 { rootId }. */
export const leaveShare = callable({}, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  await rateLimit(uid, "shareManage", [perMinute(20), perDay(300)]);
  const rootId = rootIdOf(request.data);
  const db = getFirestore();
  const share = await readShare(db, rootId);
  if (!share) throw fail("not-found", "share_missing");
  if (share.ownerUid === uid) throw fail("failed-precondition", "owner_cannot_leave");
  if (!share.members?.[uid]) throw fail("not-found", "member_missing");
  await dropMember(db, rootId, uid);
  return { rootId, left: true };
});

/**
 * 공유 끝내기(주인). 멤버 화면에서 탭이 사라진다. 멤버가 쓴 기록은 주인 묶음에 남고(주인만 본다),
 * "멤버만" 기록은 비공개가 된다. 대기 중인 초대도 지운다. 다시 초대하면 다시 시작한다. 입력 { rootId }.
 */
export const endShare = callable({ timeoutSeconds: 120 }, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  await rateLimit(uid, "shareManage", [perMinute(20), perDay(300)]);
  const rootId = rootIdOf(request.data);
  const db = getFirestore();
  const share = await requireShareOwner(db, uid, rootId);
  const batch = db.batch();
  for (const invitee of Object.keys(share.pending ?? {})) {
    batch.delete(db.collection("users").doc(invitee).collection("shareInvites").doc(rootId));
  }
  batch.update(db.collection("shares").doc(rootId), {
    ended: true,
    members: { [uid]: "owner" },
    memberIds: [uid],
    pending: {},
    updatedAt: FieldValue.serverTimestamp(),
  });
  await batch.commit();
  await privatizeMembersOnly(db, rootId, null);
  return { rootId, ended: true };
});
