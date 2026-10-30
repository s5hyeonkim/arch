import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";

const REGION = "asia-northeast3";
const SEVERE = ["성착취", "살인", "협박", "강간"];

type Severity = "High" | "Medium" | "Low";

/** firestore.rules가 받는 값. 앱이 쓰는 신고 문서도 이 값만 쓴다. */
export const TARGET_KINDS = ["post", "block", "comment", "user"] as const;
export const REASONS = ["spam", "hate", "sexual", "violence", "impersonation", "other"] as const;
export type TargetKind = (typeof TARGET_KINDS)[number];

/**
 * 신고 대상. 댓글은 글 아래에 있으므로 id를 "{postId}/{commentId}"로 쓴다.
 * 규칙이 신고 문서에 postId 칸을 허용하지 않기 때문이다.
 */
export function parseTarget(kind: string, id: string): { kind: TargetKind; id: string; postId: string } | null {
  if (!(TARGET_KINDS as readonly string[]).includes(kind) || !id) return null;
  if (kind === "comment") {
    const [postId, commentId, extra] = id.split("/");
    if (!postId || !commentId || extra !== undefined) return null;
    return { kind, id: commentId, postId };
  }
  if (id.includes("/")) return null;
  return { kind: kind as TargetKind, id, postId: kind === "post" ? id : "" };
}

/** 글의 텍스트와 사유만 본다. 사진은 넣지 않는다. */
export function judge(reason: string, text: string): { type: string; severity: Severity; evidence: string } {
  const evidence = text.split("\n").map((line) => line.trim()).find((line) => line.length > 0)?.slice(0, 80) ?? "";
  const hit = SEVERE.find((word) => text.includes(word));
  if (hit) return { type: reason, severity: "High", evidence: hit };
  if (reason === "sexual" || reason === "violence") return { type: reason, severity: "High", evidence };
  if (reason === "hate" || reason === "impersonation") return { type: reason, severity: "Medium", evidence };
  if (reason === "spam") return { type: reason, severity: "Low", evidence };
  if (text.trim().length >= 12) return { type: reason, severity: "Medium", evidence };
  return { type: reason, severity: "Low", evidence };
}

function reviewCopy(kind: TargetKind): string {
  if (kind === "block") return "회원님의 블록이 검토 중입니다";
  if (kind === "comment") return "회원님의 댓글이 검토 중입니다";
  if (kind === "user") return "회원님의 프로필이 검토 중입니다";
  return "회원님의 글이 검토 중입니다";
}

/** 신고 문서가 생기면 심각도를 정하고, 높으면 작성자 외에는 숨긴다. */
export const judgeReport = onDocumentCreated(
  { document: "reports/{reportId}", region: REGION },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data();
    // 처리 상태는 이 함수만 정한다. 이미 정해졌으면 다시 처리하지 않는다.
    if (data.status) return;
    const reason = (REASONS as readonly string[]).includes(String(data.reason)) ? String(data.reason) : "other";
    const note = String(data.note ?? "");
    const raw = (data.target ?? {}) as { kind?: string; id?: string; ownerId?: string };
    const target = parseTarget(String(raw.kind ?? ""), String(raw.id ?? ""));
    const ownerId = String(raw.ownerId ?? "");
    const reporterId = String(data.reporterId ?? "");
    const db = getFirestore();
    if (!target || !ownerId || reporterId === ownerId) {
      await snap.ref.set({ status: "dismissed" }, { merge: true });
      return;
    }
    const { kind, id: targetId, postId } = target;
    const loaded = await targetText(kind, targetId, postId);
    if (loaded.privateContent) {
      await snap.ref.set({ status: "dismissed" }, { merge: true });
      return;
    }
    const judgment = judge(reason, [loaded.text, note].filter((part) => part.trim()).join("\n"));
    const same = await db.collection("reports")
      .where("target.kind", "==", String(raw.kind))
      .where("target.id", "==", String(raw.id))
      .get();
    const reporters = new Set(same.docs.map((doc) => String(doc.get("reporterId") ?? "")));
    reporters.add(reporterId);
    const alreadyHidden = same.docs.some((doc) => doc.get("status") === "hidden");
    let status = judgment.severity === "High" ? "hidden" : judgment.severity === "Medium" ? "queued" : "dismissed";
    if (status !== "hidden" && reporters.size >= 3) status = "queued";
    await snap.ref.set({
      status,
      ai: {
        type: judgment.type,
        severity: judgment.severity,
        evidence: judgment.evidence,
        model: "rules",
        at: FieldValue.serverTimestamp(),
      },
    }, { merge: true });
    if (status !== "hidden" || alreadyHidden) return;
    await hideTarget(kind, targetId, ownerId, postId);
    await db.collection("users").doc(ownerId).collection("notifications").doc(`report_${kind}_${targetId}`).set({
      kind: "Report",
      title: "신고",
      body: reviewCopy(kind),
      actorIds: [],
      postId: postId || null,
      userId: kind === "user" ? ownerId : null,
      read: false,
      createdAt: FieldValue.serverTimestamp(),
    });
  },
);

/** 숨겨진 내 글·블록·댓글·프로필에 이의를 한 번 제기한다. kind와 targetId는 신고 문서의 target과 같은 모양. */
export const appealReport = onCall({ region: REGION }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "unauthenticated", { reason: "unauthenticated" });
  const kind = String(request.data?.kind ?? "");
  const targetId = String(request.data?.targetId ?? "").trim();
  const text = String(request.data?.text ?? "").trim().slice(0, 200);
  const target = parseTarget(kind, targetId);
  if (!target || !text) throw new HttpsError("invalid-argument", "note_required", { reason: "note_required" });
  const db = getFirestore();
  const found = await db.collection("reports")
    .where("target.kind", "==", kind)
    .where("target.id", "==", targetId)
    .get();
  const hidden = found.docs.filter((doc) => doc.get("status") === "hidden");
  if (hidden.length === 0) throw new HttpsError("failed-precondition", "not_hidden", { reason: "not_hidden" });
  const ownerId = String((hidden[0].get("target") as { ownerId?: string } | undefined)?.ownerId ?? "");
  if (ownerId !== uid) throw new HttpsError("permission-denied", "not_owner", { reason: "not_owner" });
  if (hidden.some((doc) => doc.get("appeal"))) {
    throw new HttpsError("already-exists", "already_appealed", { reason: "already_appealed" });
  }
  const batch = db.batch();
  hidden.forEach((doc) => batch.update(doc.ref, { appeal: { text, at: FieldValue.serverTimestamp(), result: null } }));
  if (target.kind === "post") batch.set(db.collection("posts").doc(target.id), { appeal: text }, { merge: true });
  if (target.kind === "user") batch.set(db.collection("users").doc(uid), { appeal: text }, { merge: true });
  await batch.commit();
  return { ok: true };
});

async function targetText(kind: TargetKind, targetId: string, postId: string): Promise<{ text: string; privateContent: boolean }> {
  const db = getFirestore();
  if (kind === "post") {
    const post = await db.collection("posts").doc(targetId).get();
    return {
      text: [post.get("title"), post.get("body")].map((part) => String(part ?? "")).join("\n"),
      privateContent: post.get("visibility") === "private",
    };
  }
  if (kind === "comment") {
    const post = await db.collection("posts").doc(postId).get();
    const comment = await post.ref.collection("comments").doc(targetId).get();
    return { text: String(comment.get("body") ?? ""), privateContent: post.get("visibility") === "private" };
  }
  if (kind === "block") {
    const block = await db.collection("blocks").doc(targetId).get();
    const fields = (block.get("fields") ?? []) as { key?: string; value?: unknown }[];
    return {
      text: [block.get("keyword"), block.get("title"), ...fields.map((f) => `${f.key ?? ""} ${JSON.stringify(f.value ?? "")}`)]
        .map((part) => String(part ?? "")).join("\n"),
      privateContent: block.get("visibility") === "private",
    };
  }
  if (kind === "user") {
    const user = await db.collection("users").doc(targetId).get();
    return {
      text: [user.get("displayName"), user.get("handle"), user.get("bio")].map((part) => String(part ?? "")).join(" "),
      privateContent: false,
    };
  }
  return { text: "", privateContent: false };
}

async function hideTarget(kind: TargetKind, targetId: string, ownerId: string, postId: string) {
  const db = getFirestore();
  if (kind === "post") {
    await db.collection("posts").doc(targetId).set({ listable: false, moderation: "review" }, { merge: true });
  } else if (kind === "comment") {
    await db.collection("posts").doc(postId).collection("comments").doc(targetId)
      .set({ moderation: "review" }, { merge: true });
  } else if (kind === "user") {
    await db.collection("users").doc(ownerId).set({ moderation: "review" }, { merge: true });
    const posts = await db.collection("posts").where("authorId", "==", ownerId).limit(100).get();
    for (const post of posts.docs) {
      await post.ref.set({ listable: false, moderation: "review" }, { merge: true });
    }
  } else if (kind === "block") {
    await db.collection("blocks").doc(targetId).set({ moderation: "review", listable: false }, { merge: true });
  }
}
