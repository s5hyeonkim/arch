import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { callable, fail, requireUid } from "./common.js";

/** 쉼표로 구분한 운영자 uid. 비우면 승인 불가. */
function opsUids(): Set<string> {
  return new Set(
    String(process.env.SHOP_OPS_UIDS ?? "")
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean),
  );
}

function requireOps(uid: string) {
  if (!opsUids().has(uid)) throw fail("permission-denied", "not_ops");
}

type ReviewBody = { id?: string; approve?: boolean; rejectReason?: string | null };
type ReportBody = { listingId?: string; reason?: string; note?: string | null };

/**
 * 토큰 신청 승인/거절(2026-11-23). 운영자만.
 * 승인 시 shopListings 만들고 Storage를 shop/public 으로 복사.
 */
export const reviewShopSubmission = callable<ReviewBody, { ok: true; listingId?: string }>(
  {},
  async (request) => {
    const uid = requireUid(request.auth);
    requireOps(uid);
    const id = String(request.data?.id ?? "").trim();
    if (!id) throw fail("invalid-argument", "id_missing");
    const approve = request.data?.approve === true;
    const db = getFirestore();
    const ref = db.collection("shopSubmissions").doc(id);
    const snap = await ref.get();
    if (!snap.exists) throw fail("not-found", "missing");
    const data = snap.data() ?? {};
    if (String(data.status) !== "pending") throw fail("failed-precondition", "not_pending");
    if (!approve) {
      const reason = String(request.data?.rejectReason ?? "").trim().slice(0, 200);
      await ref.set(
        {
          status: "rejected",
          rejectReason: reason || null,
          reviewerId: uid,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true },
      );
      return { ok: true };
    }
    const kind = String(data.kind);
    if (kind !== "stamp" && kind !== "sticker") throw fail("failed-precondition", "kind_bad");
    const title = String(data.title ?? "").trim().slice(0, 20);
    const previewPath = String(data.previewPath ?? "").trim();
    const creatorUid = String(data.uid ?? "").trim();
    const priceWon = Math.max(0, Number(data.priceWon ?? 0) | 0);
    if (!title || !previewPath || !creatorUid) throw fail("failed-precondition", "fields_bad");
    const listingRef = db.collection("shopListings").doc();
    const listingId = listingRef.id;
    const publicPath = `shop/public/${listingId}.jpg`;
    try {
      const bucket = getStorage().bucket();
      await bucket.file(previewPath).copy(bucket.file(publicPath));
    } catch {
      // 복사 실패해도 경로만 공개 규약으로 적어둠(로컬/에뮬).
    }
    const itemId = `ugc-${id}`;
    await listingRef.set({
      itemId,
      slot: kind,
      skinScope: "diary",
      title,
      priceWon,
      previewPath: publicPath,
      creatorUid,
      submissionId: id,
      approvedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    await ref.set(
      {
        status: "approved",
        reviewerId: uid,
        listingId,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true },
    );
    return { ok: true, listingId };
  },
);

/** 샵 리스팅 신고 → listing·submission removed. */
export const reportShopListing = callable<ReportBody, { ok: true }>({}, async (request) => {
  const reporter = requireUid(request.auth);
  const listingId = String(request.data?.listingId ?? "").trim();
  if (!listingId) throw fail("invalid-argument", "listing_missing");
  const reason = String(request.data?.reason ?? "other").trim() || "other";
  const note = String(request.data?.note ?? "").trim().slice(0, 500);
  const db = getFirestore();
  const listingRef = db.collection("shopListings").doc(listingId);
  const listing = await listingRef.get();
  if (!listing.exists) throw fail("not-found", "missing");
  const creatorUid = String(listing.get("creatorUid") ?? "");
  if (creatorUid === reporter) throw fail("failed-precondition", "self");
  const submissionId = String(listing.get("submissionId") ?? "");
  await db.collection("reports").doc(`${reporter}_shoplisting_${listingId}`).create({
    reporterId: reporter,
    target: { kind: "shopListing", id: listingId, ownerId: creatorUid },
    reason,
    note: note || null,
    createdAt: FieldValue.serverTimestamp(),
    status: "queued",
  });
  await listingRef.delete();
  if (submissionId) {
    await db.collection("shopSubmissions").doc(submissionId).set(
      { status: "removed", updatedAt: FieldValue.serverTimestamp() },
      { merge: true },
    );
  }
  return { ok: true };
});
