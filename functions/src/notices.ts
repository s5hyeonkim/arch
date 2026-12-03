import { FieldValue, getFirestore, type Firestore } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { onDocumentCreated, onDocumentUpdated } from "firebase-functions/v2/firestore";
import { logger } from "firebase-functions";
import { REGION } from "./common.js";

/**
 * 기록 앱 알림(2026-12-03, 1.0). 알림함 `users/{uid}/notifications/{id}`에 한 줄을 쓰고, 켜 두었으면 폰 푸시(FCM)도 보낸다.
 * 종류: ShareInvite(공유 초대), ShareRecord(공유 묶음에 새 기록, 하루 한 줄로 묶음), ShareJoined(묶음에 멤버가 들어옴),
 * Report(내 기록이 신고로 가려짐, report.ts가 부른다).
 * 설정 `users/{uid}/settings/notifications`: { push, shareInvite, shareRecord, shareJoined, recordHidden } (없으면 모두 켬).
 * 기기 토큰 `users/{uid}/pushTokens/{token}`: 앱이 로그인할 때 쓴다. 보내다 무효가 된 토큰은 지운다.
 */

export type NoticeKind = "ShareInvite" | "ShareRecord" | "ShareJoined" | "Report";

const SETTING_KEY: Record<NoticeKind, string> = {
  ShareInvite: "shareInvite",
  ShareRecord: "shareRecord",
  ShareJoined: "shareJoined",
  Report: "recordHidden",
};

/** 같은 알림 줄(ShareRecord)의 푸시는 이 간격 안에서는 한 번만. */
export const PUSH_GAP_MS = 10 * 60 * 1000;

export type NoticeInput = { kind: NoticeKind; title: string; body: string; shareId?: string | null; blockId?: string | null };

/** 서울 날짜 `20261203`(묶음 알림 열쇠). */
export function kstDay(ms: number): string {
  const d = new Date(ms + 9 * 3600_000);
  return `${d.getUTCFullYear()}${String(d.getUTCMonth() + 1).padStart(2, "0")}${String(d.getUTCDate()).padStart(2, "0")}`;
}

/** 이 사람이 이 종류(와 푸시)를 받는지. 설정이 없으면 켬. */
export function allows(settings: Record<string, unknown> | undefined, kind: NoticeKind): { inbox: boolean; push: boolean } {
  const s = settings ?? {};
  const on = s[SETTING_KEY[kind]] !== false;
  return { inbox: on, push: on && s.push !== false };
}

async function settingsOf(db: Firestore, uid: string) {
  const snap = await db.collection("users").doc(uid).collection("settings").doc("notifications").get();
  return snap.exists ? (snap.data() as Record<string, unknown>) : undefined;
}

/** 알림함에 쓰고(같은 id면 덮어씀) 푸시. [pushNow]가 false면 알림함만. */
export async function notice(uid: string, id: string, n: NoticeInput, extra: Record<string, unknown> = {}, pushNow = true) {
  const db = getFirestore();
  const ok = allows(await settingsOf(db, uid), n.kind);
  if (!ok.inbox) return;
  await db.collection("users").doc(uid).collection("notifications").doc(id).set({
    kind: n.kind,
    title: n.title,
    body: n.body,
    shareId: n.shareId ?? null,
    targetBlockId: n.blockId ?? null,
    actorIds: [],
    actorCount: 0,
    targetPostId: null,
    read: false,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
    ...extra,
  }, { merge: true });
  if (ok.push && pushNow) await push(uid, id, n);
}

async function push(uid: string, id: string, n: NoticeInput) {
  const db = getFirestore();
  const tokens = await db.collection("users").doc(uid).collection("pushTokens").limit(10).get();
  if (tokens.empty) return;
  const list = tokens.docs.map((d) => d.id);
  try {
    const res = await getMessaging().sendEachForMulticast({
      tokens: list,
      notification: { title: n.title, body: n.body },
      data: { route: "notices", kind: n.kind, shareId: n.shareId ?? "", blockId: n.blockId ?? "" },
      android: { priority: "normal", notification: { tag: id, channelId: "arch_default" } },
    });
    const dead: string[] = [];
    res.responses.forEach((r, i) => {
      const code = r.error?.code ?? "";
      if (code === "messaging/registration-token-not-registered" || code === "messaging/invalid-registration-token") dead.push(list[i]);
    });
    await Promise.all(dead.map((t) => db.collection("users").doc(uid).collection("pushTokens").doc(t).delete()));
  } catch (e) {
    logger.warn("push_failed", { uid, error: String(e) });
  }
}

async function handleOf(db: Firestore, uid: string): Promise<string> {
  const u = await db.collection("users").doc(uid).get();
  return String(u.get("handle") ?? u.get("name") ?? "") || "누군가";
}

/** 공유 초대를 받으면. */
export const noticeShareInvite = onDocumentCreated(
  { document: "users/{uid}/shareInvites/{rootId}", region: REGION },
  async (event) => {
    const d = event.data;
    if (!d) return;
    const owner = String(d.get("ownerHandle") ?? "") || "누군가";
    const name = String(d.get("name") ?? "") || "기록 묶음";
    await notice(event.params.uid, `shareInvite_${event.params.rootId}`, {
      kind: "ShareInvite",
      title: "공유 초대",
      body: `${owner}님이 '${name}'에 초대했어요`,
      shareId: event.params.rootId,
    });
  },
);

/** 공유 묶음에 새 기록: 쓴 사람 말고 멤버에게, 묶음·날마다 한 줄(개수가 늘어남), 푸시는 10분에 한 번. */
export const noticeShareRecord = onDocumentCreated(
  { document: "blocks/{blockId}", region: REGION },
  async (event) => {
    const d = event.data;
    if (!d) return;
    const shareId = String(d.get("shareId") ?? "");
    if (!shareId) return;
    const author = String(d.get("ownerId") ?? "");
    const title = String(d.get("title") ?? "");
    const db = getFirestore();
    const share = await db.collection("shares").doc(shareId).get();
    if (!share.exists || share.get("ended")) return;
    const members = ((share.get("memberIds") as string[]) ?? []).filter((m) => m && m !== author);
    if (!members.length) return;
    const name = String(share.get("name") ?? "") || "기록 묶음";
    const who = await handleOf(db, author);
    const now = Date.now();
    const id = `shareRecord_${shareId}_${kstDay(now)}`;
    for (const uid of members) {
      const ref = db.collection("users").doc(uid).collection("notifications").doc(id);
      const { count, lastPush } = await db.runTransaction(async (tx) => {
        const cur = await tx.get(ref);
        const c = (cur.exists ? Number(cur.get("count") ?? 0) : 0) + 1;
        const lp = cur.exists ? Number(cur.get("lastPushAt") ?? 0) : 0;
        return { count: c, lastPush: lp };
      });
      const pushNow = now - lastPush > PUSH_GAP_MS;
      await notice(uid, id, {
        kind: "ShareRecord",
        title: name,
        body: count <= 1 ? `${who}님이 '${title}'을 남겼어요` : `오늘 새 기록 ${count}개, 마지막은 ${who}님의 '${title}'`,
        shareId,
        blockId: event.params.blockId,
      }, { count, ...(pushNow ? { lastPushAt: now } : {}), read: false }, pushNow);
    }
  },
);

/** 공유 묶음에 멤버가 새로 들어오면 주인에게. */
export const noticeShareJoined = onDocumentUpdated(
  { document: "shares/{shareId}", region: REGION },
  async (event) => {
    const before = new Set(((event.data?.before.get("memberIds") as string[]) ?? []));
    const after = ((event.data?.after.get("memberIds") as string[]) ?? []);
    const owner = String(event.data?.after.get("ownerUid") ?? "");
    const added = after.filter((m) => !before.has(m) && m !== owner);
    if (!owner || !added.length) return;
    const db = getFirestore();
    const name = String(event.data?.after.get("name") ?? "") || "기록 묶음";
    for (const uid of added) {
      const who = await handleOf(db, uid);
      await notice(owner, `shareJoined_${event.params.shareId}_${uid}`, {
        kind: "ShareJoined",
        title: name,
        body: `${who}님이 함께하기 시작했어요`,
        shareId: event.params.shareId,
      });
    }
  },
);
