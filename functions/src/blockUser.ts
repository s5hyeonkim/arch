import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { fail, REGION, callable } from "./common.js";
import { perDay, perMinute, rateLimit } from "./ratelimit.js";


function requireUid(uid: string | undefined): string {
  if (!uid) throw fail("unauthenticated", "unauthenticated");
  return uid;
}

function otherId(data: unknown): string {
  const id = String((data as { userId?: unknown } | undefined)?.userId ?? "").trim();
  if (!id) throw fail("invalid-argument", "user_invalid");
  return id;
}

/** 차단. 양쪽 팔로우를 끊고, 상대에게는 알리지 않는다. */
export const blockUser = callable({}, async (request) => {
  const uid = requireUid(request.auth?.uid);
  await rateLimit(uid, "blockUser", [perMinute(20), perDay(200)]);
  const other = otherId(request.data);
  if (other === uid) throw fail("invalid-argument", "user_invalid");

  const db = getFirestore();
  const user = await db.collection("users").doc(other).get();
  if (!user.exists) throw fail("not-found", "user_missing", { message: "user_invalid" });

  await db.collection("blockings").doc(`${uid}_${other}`).set({
    blockerId: uid,
    blockedId: other,
    createdAt: FieldValue.serverTimestamp(),
  });
  await dropFollow(uid, other);
  await dropFollow(other, uid);
  return { userId: other, blocked: true };
});

/** 내가 건 차단만 해제한다. */
export const unblockUser = callable({}, async (request) => {
  const uid = requireUid(request.auth?.uid);
  await rateLimit(uid, "unblockUser", [perMinute(20), perDay(200)]);
  const other = otherId(request.data);
  await getFirestore().collection("blockings").doc(`${uid}_${other}`).delete();
  return { userId: other, blocked: false };
});

async function dropFollow(followerId: string, followeeId: string) {
  const db = getFirestore();
  const ref = db.collection("follows").doc(`${followerId}_${followeeId}`);
  const snap = await ref.get();
  if (!snap.exists) return;
  await ref.delete();
}
