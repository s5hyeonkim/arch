import { createHash } from "node:crypto";
import { defineSecret } from "firebase-functions/params";
import { getStorage } from "firebase-admin/storage";
import { fail, requireUid, callable } from "./common.js";

/**
 * 장소 보기 동네 카드의 지도 썸네일(2026-11-18, api.md "staticMap").
 * 카카오 "정적 지도"(REST, 핀 5개까지, 이름표 없음)를 서버가 대신 받아 Storage `staticmaps/`에 저장해 두고,
 * 같은 핀 조합이면 저장한 것을 돌려준다(하루 무료 1,000번을 아끼려고). 앱은 PNG를 base64로 받는다.
 */
const KAKAO_REST_KEY = defineSecret("KAKAO_REST_KEY");

export type StaticMapRequest = { markers: { x: number; y: number }[]; width: number; height: number };

/** 핀 1–5개(한국 좌표 범위), 크기 160–1024 x 120–512. */
export function parseStaticMapRequest(data: unknown): StaticMapRequest {
  const raw = (data ?? {}) as Record<string, unknown>;
  const list = Array.isArray(raw.markers) ? raw.markers : [];
  const markers = list.slice(0, 5).flatMap((m) => {
    const v = (m ?? {}) as Record<string, unknown>;
    const x = Number(v.x);
    const y = Number(v.y);
    return Number.isFinite(x) && Number.isFinite(y) && x > 120 && x < 135 && y > 30 && y < 45 ? [{ x, y }] : [];
  });
  if (markers.length === 0) throw fail("invalid-argument", "static_map_invalid");
  const width = Math.round(Number(raw.width ?? 640));
  const height = Math.round(Number(raw.height ?? 280));
  if (!(width >= 160 && width <= 1024 && height >= 120 && height <= 512)) throw fail("invalid-argument", "static_map_invalid");
  return { markers, width, height };
}

/** 저장 열쇠: 좌표(소수 5자리, 약 1m) 순서대로와 크기. */
export function staticMapKey(req: StaticMapRequest): string {
  const raw = req.markers.map((m) => `${m.x.toFixed(5)},${m.y.toFixed(5)}`).join(";") + `|${req.width}x${req.height}`;
  return createHash("sha256").update(raw).digest("hex").slice(0, 32);
}

/** 카카오 요청 주소. 핀은 `markers=location:x,y`를 `&`로 잇는다(카카오 문서). 배율 2(선명하게). */
export function staticMapUrl(req: StaticMapRequest): string {
  const params = [`size=${req.width}x${req.height}`, "scale=2", "format=png"];
  for (const m of req.markers) params.push(`markers=${encodeURIComponent(`location:${m.x},${m.y}`)}`);
  return `https://dapi.kakao.com/v2/maps/staticmap?${params.join("&")}`;
}

/** 한 사람 1분 20번(새로 받는 것만 센다). */
const calls = new Map<string, number[]>();
function allow(uid: string, now: number): boolean {
  const recent = (calls.get(uid) ?? []).filter((at) => now - at < 60_000);
  if (recent.length >= 20) return false;
  recent.push(now);
  calls.set(uid, recent);
  return true;
}

export const staticMap = callable({ secrets: [KAKAO_REST_KEY] }, async (request) => {
  const uid = requireUid(request.auth);
  const req = parseStaticMapRequest(request.data);
  const key = staticMapKey(req);
  const file = getStorage().bucket().file(`staticmaps/${key}.png`);
  const [exists] = await file.exists().catch(() => [false]);
  if (exists) {
    const [buf] = await file.download();
    return { key, png: buf.toString("base64") };
  }
  if (!allow(uid, Date.now())) throw fail("resource-exhausted", "static_map_rate_limited");
  let response: Response;
  try {
    response = await fetch(staticMapUrl(req), { headers: { Authorization: `KakaoAK ${KAKAO_REST_KEY.value()}` } });
  } catch {
    throw fail("unavailable", "static_map_unavailable");
  }
  if (response.status === 400 || response.status === 429) throw fail("resource-exhausted", "static_map_quota");
  if (!response.ok) throw fail("unavailable", "static_map_unavailable");
  const buf = Buffer.from(await response.arrayBuffer());
  await file.save(buf, { contentType: "image/png", resumable: false }).catch(() => undefined);
  return { key, png: buf.toString("base64") };
});
