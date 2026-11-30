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
/** 한국 밖 핀이 있으면 구글 Static Maps(2026-11-22). */
const GOOGLE_MAPS_KEY = defineSecret("GOOGLE_MAPS_KEY");

/** [numbered]면 지도만 받고(핀 없이) 핀 자리를 계산해 돌려준다. 앱이 그 자리에 `1`~`5` 핀을 그린다(2026-11-30). */
export type StaticMapRequest = { markers: { x: number; y: number }[]; width: number; height: number; numbered?: boolean };

/** 한국 좌표 범위(카카오 정적 지도가 그리는 곳). */
export function inKorea(m: { x: number; y: number }): boolean {
  return m.x > 124 && m.x < 132 && m.y > 33 && m.y < 39.5;
}

/** 핀 1–5개(세계 어디든, 2026-11-22), 크기 160–1024 x 120–512. */
export function parseStaticMapRequest(data: unknown): StaticMapRequest {
  const raw = (data ?? {}) as Record<string, unknown>;
  const list = Array.isArray(raw.markers) ? raw.markers : [];
  const markers = list.slice(0, 5).flatMap((m) => {
    const v = (m ?? {}) as Record<string, unknown>;
    const x = Number(v.x);
    const y = Number(v.y);
    return Number.isFinite(x) && Number.isFinite(y) && x >= -180 && x <= 180 && y >= -85 && y <= 85 && !(x === 0 && y === 0) ? [{ x, y }] : [];
  });
  if (markers.length === 0) throw fail("invalid-argument", "static_map_invalid");
  const width = Math.round(Number(raw.width ?? 640));
  const height = Math.round(Number(raw.height ?? 280));
  if (!(width >= 160 && width <= 1024 && height >= 120 && height <= 512)) throw fail("invalid-argument", "static_map_invalid");
  return { markers, width, height, numbered: raw.numbered === true };
}

/** 저장 열쇠: 좌표(소수 5자리, 약 1m) 순서대로와 크기. */
export function staticMapKey(req: StaticMapRequest): string {
  const raw = req.markers.map((m) => `${m.x.toFixed(5)},${m.y.toFixed(5)}`).join(";") + `|${req.width}x${req.height}` + (req.numbered ? "|n" : "");
  return createHash("sha256").update(raw).digest("hex").slice(0, 32);
}

/** 카카오 요청 주소. 핀은 `markers=location:x,y`를 `&`로 잇는다(카카오 문서). 배율 2(선명하게). */
export function staticMapUrl(req: StaticMapRequest): string {
  const params = [`size=${req.width}x${req.height}`, "scale=2", "format=png"];
  for (const m of req.markers) params.push(`markers=${encodeURIComponent(`location:${m.x},${m.y}`)}`);
  return `https://dapi.kakao.com/v2/maps/staticmap?${params.join("&")}`;
}

/** 구글 Static Maps 주소. 크기는 640까지(무료 한도), 배율 2, 핀은 `|`로 잇는다. 키는 서버에서만 붙인다. */
export function googleStaticMapUrl(req: StaticMapRequest, key: string): string {
  const w = Math.min(req.width, 640);
  const h = Math.min(req.height, 640);
  const pins = req.markers.map((m) => `${m.y.toFixed(6)},${m.x.toFixed(6)}`).join("|");
  return `https://maps.googleapis.com/maps/api/staticmap?size=${w}x${h}&scale=2&format=png&markers=${encodeURIComponent(pins)}&key=${encodeURIComponent(key)}`;
}

// ── 숫자 핀(2026-11-30): 가운데·축척을 서버가 정하고, 핀 자리(이미지 논리 px, 왼쪽 위 0)를 계산한다.

/** 핀이 가장자리에 붙지 않게 둘 여백(px). 핀 머리(약 22px)가 위로 솟으므로 위는 더. */
const PAD_X = 28;
const PAD_TOP = 34;
const PAD_BOTTOM = 14;

export type MapView = { provider: "kakao" | "google"; cx: number; cy: number; zoom: number; pins: { x: number; y: number }[] };

/** 구글: 웹 메르카토르(줌 z에서 세계 256·2^z px). */
function mercX(lng: number, z: number): number { return (256 * 2 ** z * (lng + 180)) / 360; }
function mercY(lat: number, z: number): number {
  const s = Math.sin((lat * Math.PI) / 180);
  return 256 * 2 ** z * (0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI));
}
function unMercY(y: number, z: number): number {
  const n = Math.PI - (2 * Math.PI * y) / (256 * 2 ** z);
  return (180 / Math.PI) * Math.atan(Math.sinh(n));
}

/**
 * 카카오 레벨 L의 픽셀당 미터. 레벨 3이 약 1m/px, 한 단계마다 두 배(웹 지도 기본 레벨 3의 축척 막대와 맞춤).
 * 실제 기기에서 핀이 어긋나면 이 값만 고친다.
 */
export const KAKAO_M_PER_PX_L3 = 1;
function kakaoRes(level: number): number { return KAKAO_M_PER_PX_L3 * 2 ** (level - 3); }

export function fitView(req: StaticMapRequest): MapView {
  const w = req.width;
  const h = req.height;
  const room = { x: w - PAD_X * 2, y: h - PAD_TOP - PAD_BOTTOM };
  const google = !req.markers.every(inKorea);
  if (google) {
    const gw = Math.min(w, 640);
    const gh = Math.min(h, 640);
    const fits = (z: number) => {
      const xs = req.markers.map((m) => mercX(m.x, z));
      const ys = req.markers.map((m) => mercY(m.y, z));
      return Math.max(...xs) - Math.min(...xs) <= gw - PAD_X * 2 && Math.max(...ys) - Math.min(...ys) <= gh - PAD_TOP - PAD_BOTTOM;
    };
    let z = req.markers.length === 1 ? 15 : 17;
    while (z > 1 && !fits(z)) z--;
    const xs = req.markers.map((m) => mercX(m.x, z));
    const ys = req.markers.map((m) => mercY(m.y, z));
    const cxw = (Math.max(...xs) + Math.min(...xs)) / 2;
    // 핀 머리가 위로 솟으니 가운데를 살짝 위로(위 여백이 더 크게).
    const cyw = (Math.max(...ys) + Math.min(...ys)) / 2 - (PAD_TOP - PAD_BOTTOM) / 2;
    const cx = (cxw / (256 * 2 ** z)) * 360 - 180;
    const cy = unMercY(cyw, z);
    return { provider: "google", cx, cy, zoom: z, pins: req.markers.map((m) => ({ x: mercX(m.x, z) - cxw + gw / 2, y: mercY(m.y, z) - cyw + gh / 2 })) };
  }
  const lat0 = req.markers.reduce((a, m) => a + m.y, 0) / req.markers.length;
  const kx = Math.cos((lat0 * Math.PI) / 180) * 111320;
  const ky = 110574;
  const minX = Math.min(...req.markers.map((m) => m.x));
  const maxX = Math.max(...req.markers.map((m) => m.x));
  const minY = Math.min(...req.markers.map((m) => m.y));
  const maxY = Math.max(...req.markers.map((m) => m.y));
  const spanX = (maxX - minX) * kx;
  const spanY = (maxY - minY) * ky;
  let level = req.markers.length === 1 ? 3 : 2;
  while (level < 14 && (spanX / kakaoRes(level) > room.x || spanY / kakaoRes(level) > room.y)) level++;
  const res = kakaoRes(level);
  const shift = ((PAD_TOP - PAD_BOTTOM) / 2) * res; // 미터, 가운데를 위로
  const cx = (minX + maxX) / 2;
  const cy = (minY + maxY) / 2 + shift / ky;
  return {
    provider: "kakao", cx, cy, zoom: level,
    pins: req.markers.map((m) => ({ x: w / 2 + ((m.x - cx) * kx) / res, y: h / 2 - ((m.y - cy) * ky) / res })),
  };
}

/** 숫자 핀용 지도 주소(핀 없이 가운데와 축척만). */
export function plainMapUrl(req: StaticMapRequest, view: MapView, googleKey = ""): string {
  if (view.provider === "google") {
    const w = Math.min(req.width, 640);
    const h = Math.min(req.height, 640);
    return `https://maps.googleapis.com/maps/api/staticmap?size=${w}x${h}&scale=2&format=png&center=${view.cy.toFixed(6)},${view.cx.toFixed(6)}&zoom=${view.zoom}&key=${encodeURIComponent(googleKey)}`;
  }
  return `https://dapi.kakao.com/v2/maps/staticmap?size=${req.width}x${req.height}&scale=2&format=png&center=${view.cx.toFixed(6)},${view.cy.toFixed(6)}&level=${view.zoom}`;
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

export const staticMap = callable({ secrets: [KAKAO_REST_KEY, GOOGLE_MAPS_KEY] }, async (request) => {
  const uid = requireUid(request.auth);
  const req = parseStaticMapRequest(request.data);
  const key = staticMapKey(req);
  const view = req.numbered ? fitView(req) : null;
  const pins = view?.pins.map((p) => ({ x: Math.round(p.x * 10) / 10, y: Math.round(p.y * 10) / 10 }));
  const file = getStorage().bucket().file(`staticmaps/${key}.png`);
  const [exists] = await file.exists().catch(() => [false]);
  if (exists) {
    const [buf] = await file.download();
    return { key, png: buf.toString("base64"), ...(pins ? { pins } : {}) };
  }
  if (!allow(uid, Date.now())) throw fail("resource-exhausted", "static_map_rate_limited");
  const google = !req.markers.every(inKorea);
  let response: Response;
  try {
    if (view) {
      response = view.provider === "google"
        ? await fetch(plainMapUrl(req, view, GOOGLE_MAPS_KEY.value()))
        : await fetch(plainMapUrl(req, view), { headers: { Authorization: `KakaoAK ${KAKAO_REST_KEY.value()}` } });
    } else {
      response = google
        ? await fetch(googleStaticMapUrl(req, GOOGLE_MAPS_KEY.value()))
        : await fetch(staticMapUrl(req), { headers: { Authorization: `KakaoAK ${KAKAO_REST_KEY.value()}` } });
    }
  } catch {
    throw fail("unavailable", "static_map_unavailable");
  }
  if (response.status === 400 || response.status === 429) throw fail("resource-exhausted", "static_map_quota");
  if (!response.ok) throw fail("unavailable", "static_map_unavailable");
  const buf = Buffer.from(await response.arrayBuffer());
  await file.save(buf, { contentType: "image/png", resumable: false }).catch(() => undefined);
  return { key, png: buf.toString("base64"), ...(pins ? { pins } : {}) };
});
