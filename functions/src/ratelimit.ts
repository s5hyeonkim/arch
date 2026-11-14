import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { fail } from "./common.js";

/**
 * 사람별 횟수 제한(2026-11-12). 앱 밖에서 함수를 마구 부르거나 한꺼번에 많이 쓰는 걸 막는다.
 * `rateLimits/{uid}` 문서 하나에 동작마다 창(초)별로 {start, count}를 둔다. 앱은 이 문서를 읽거나 쓰지 못한다(규칙에 없음).
 * 창은 고정 창: 창이 지나면 처음부터 센다. 막힌 호출은 세지 않는다.
 */
export type Limit = { max: number; windowSec: number };
export type WindowState = { start: number; count: number };

export const perMinute = (max: number): Limit => ({ max, windowSec: 60 });
export const perDay = (max: number): Limit => ({ max, windowSec: 86_400 });

/** 이번 호출을 더한 다음 상태와 통과 여부. 하나라도 넘으면 통과하지 못하고 상태를 바꾸지 않는다. */
export function checkLimits(
  stored: Record<string, WindowState> | undefined,
  now: number,
  limits: Limit[],
  weight = 1,
): { ok: boolean; next: Record<string, WindowState> } {
  const next: Record<string, WindowState> = { ...(stored ?? {}) };
  for (const limit of limits) {
    const key = String(limit.windowSec);
    const cur = stored?.[key];
    const fresh = !cur || typeof cur.start !== "number" || now - cur.start >= limit.windowSec * 1000;
    const state = fresh ? { start: now, count: weight } : { start: cur.start, count: (cur.count ?? 0) + weight };
    if (state.count > limit.max) return { ok: false, next: stored ?? {} };
    next[key] = state;
  }
  return { ok: true, next };
}

/** 통과하면 센다. 넘으면 false. weight는 이번 호출을 몇 번으로 셀지(가져오기 줄 수, 2026-11-13). */
export async function allowRate(uid: string, action: string, limits: Limit[], now = Date.now(), weight = 1): Promise<boolean> {
  const db = getFirestore();
  const ref = db.collection("rateLimits").doc(uid);
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const stored = snap.get(action) as Record<string, WindowState> | undefined;
    const result = checkLimits(stored, now, limits, weight);
    if (result.ok) tx.set(ref, { [action]: result.next, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    return result.ok;
  });
}

/** 넘으면 resource-exhausted / rate_limited (api.md). */
export async function rateLimit(uid: string, action: string, limits: Limit[], now = Date.now(), weight = 1): Promise<void> {
  if (!(await allowRate(uid, action, limits, now, weight))) throw fail("resource-exhausted", "rate_limited");
}
