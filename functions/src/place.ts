import { defineSecret } from "firebase-functions/params";
import { onCall } from "firebase-functions/v2/https";
import { fail, REGION, requireUid } from "./common.js";

/**
 * 장소 자료형의 검색(api.md "searchPlace", 2026-11-05).
 * 앱이 카카오 키를 갖지 않도록 서버가 카카오 "키워드로 장소 검색"을 대신 부른다.
 */
const KAKAO_REST_KEY = defineSecret("KAKAO_REST_KEY");

export type Place = {
  id: string;
  name: string;
  category: string;
  address: string;
  /** 동네: 지번 주소의 시·구·동(번지 뺌). 예: "서울 성동구 성수동1가". 동네 필터·표시에 쓴다. */
  area: string;
  x: number;
  y: number;
  url: string;
};

export type PlaceRequest = { query: string; x?: number; y?: number; page: number };

/** 요청 모양 검사. 검색어 2–40자, page 1–45, 좌표는 둘 다 있을 때만. */
export function parsePlaceRequest(data: unknown): PlaceRequest {
  const raw = (data ?? {}) as Record<string, unknown>;
  const query = typeof raw.query === "string" ? raw.query.trim() : "";
  if ([...query].length < 2 || [...query].length > 40) throw fail("invalid-argument", "place_query_invalid");
  const page = raw.page === undefined ? 1 : Number(raw.page);
  if (!Number.isInteger(page) || page < 1 || page > 45) throw fail("invalid-argument", "place_query_invalid");
  const x = typeof raw.x === "number" && Number.isFinite(raw.x) ? raw.x : undefined;
  const y = typeof raw.y === "number" && Number.isFinite(raw.y) ? raw.y : undefined;
  return x !== undefined && y !== undefined ? { query, x, y, page } : { query, page };
}

/** 카카오 응답 → 앱에 주는 모양. 도로명 주소가 없으면 지번 주소. */
export function toPlaces(json: unknown): { places: Place[]; hasMore: boolean } {
  const body = (json ?? {}) as { documents?: unknown[]; meta?: { is_end?: boolean } };
  const places = (body.documents ?? []).flatMap((entry) => {
    const doc = entry as Record<string, unknown>;
    const id = String(doc.id ?? "");
    const name = String(doc.place_name ?? "");
    const x = Number(doc.x);
    const y = Number(doc.y);
    if (!id || !name || !Number.isFinite(x) || !Number.isFinite(y)) return [];
    const road = String(doc.road_address_name ?? "");
    const jibun = String(doc.address_name ?? "");
    return [{
      id,
      name,
      category: String(doc.category_name ?? ""),
      address: road || jibun,
      area: areaOf(jibun || road),
      x,
      y,
      url: String(doc.place_url ?? `https://place.map.kakao.com/${id}`),
    }];
  });
  return { places, hasMore: body.meta?.is_end === false };
}

/** 주소에서 번지·건물번호를 뺀 시·구·동. "서울 중구 입정동 177" → "서울 중구 입정동". */
export function areaOf(address: string): string {
  return address.split(/\s+/).filter((part) => part && !/^(산)?\d/.test(part)).slice(0, 4).join(" ");
}

/** 같은 검색은 10분 동안 다시 쓴다(인스턴스 메모리). 좌표는 약 1km로 반올림해 묶는다. */
const CACHE_MS = 10 * 60 * 1000;
const cache = new Map<string, { at: number; value: { places: Place[]; hasMore: boolean } }>();

export function cacheKey(req: PlaceRequest): string {
  const r = (v?: number) => (v === undefined ? "" : v.toFixed(2));
  return `${req.query.toLowerCase()}|${r(req.x)}|${r(req.y)}|${req.page}`;
}

/** 한 사람 1분 30번. */
const WINDOW_MS = 60 * 1000;
const LIMIT = 30;
const calls = new Map<string, number[]>();

export function allowCall(uid: string, now: number, store: Map<string, number[]> = calls): boolean {
  const recent = (store.get(uid) ?? []).filter((at) => now - at < WINDOW_MS);
  if (recent.length >= LIMIT) {
    store.set(uid, recent);
    return false;
  }
  recent.push(now);
  store.set(uid, recent);
  return true;
}

export const searchPlace = onCall({ region: REGION, secrets: [KAKAO_REST_KEY] }, async (request) => {
  const uid = requireUid(request.auth);
  const req = parsePlaceRequest(request.data);
  const now = Date.now();
  const key = cacheKey(req);
  const hit = cache.get(key);
  if (hit && now - hit.at < CACHE_MS) return hit.value;
  if (!allowCall(uid, now)) throw fail("resource-exhausted", "place_rate_limited");

  const params = new URLSearchParams({ query: req.query, page: String(req.page), size: "15" });
  if (req.x !== undefined && req.y !== undefined) {
    params.set("x", String(req.x));
    params.set("y", String(req.y));
    params.set("sort", "distance");
  }
  let response: Response;
  try {
    response = await fetch(`https://dapi.kakao.com/v2/local/search/keyword.json?${params}`, {
      headers: { Authorization: `KakaoAK ${KAKAO_REST_KEY.value()}` },
    });
  } catch {
    throw fail("unavailable", "place_unavailable");
  }
  if (response.status === 429) throw fail("resource-exhausted", "place_quota");
  if (!response.ok) throw fail("unavailable", "place_unavailable");
  const value = toPlaces(await response.json());
  cache.set(key, { at: now, value });
  if (cache.size > 2000) {
    for (const [k, v] of cache) if (now - v.at >= CACHE_MS) cache.delete(k);
  }
  return value;
});
