import { defineSecret } from "firebase-functions/params";
import { fail, REGION, requireUid, callable } from "./common.js";

/**
 * 장소 자료형의 검색(api.md "searchPlace", 2026-11-05).
 * 앱이 카카오 키를 갖지 않도록 서버가 카카오 "키워드로 장소 검색"을 대신 부른다.
 */
const KAKAO_REST_KEY = defineSecret("KAKAO_REST_KEY");
/** 카카오에 없을 때(해외 등) 구글 Places "Text Search (New)"로 한 번 더(2026-11-22). */
const GOOGLE_MAPS_KEY = defineSecret("GOOGLE_MAPS_KEY");
/** 구글 장소 id 앞머리. 저장 칸은 그대로 `kakaoId`(db.md): `g:` + 구글 id면 구글 장소. */
export const GOOGLE_PREFIX = "g:";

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

/** 구글 Places (New) 응답 → 앱에 주는 모양. id는 `g:` + 구글 id, 좌표는 x=경도·y=위도. 다음 쪽은 없다. */
export function toGooglePlaces(json: unknown): { places: Place[]; hasMore: boolean } {
  const body = (json ?? {}) as { places?: unknown[] };
  const places = (body.places ?? []).flatMap((entry) => {
    const p = entry as Record<string, any>;
    const id = typeof p.id === "string" ? p.id : "";
    const name = typeof p.displayName?.text === "string" ? p.displayName.text : "";
    const x = Number(p.location?.longitude);
    const y = Number(p.location?.latitude);
    if (!id || !name || !Number.isFinite(x) || !Number.isFinite(y)) return [];
    const address = typeof p.formattedAddress === "string" ? p.formattedAddress : "";
    const short = typeof p.shortFormattedAddress === "string" ? p.shortFormattedAddress : "";
    return [{
      id: GOOGLE_PREFIX + id,
      name,
      category: typeof p.primaryTypeDisplayName?.text === "string" ? p.primaryTypeDisplayName.text : "",
      address: address || short,
      area: googleArea(p.addressComponents) || short,
      x,
      y,
      url: typeof p.googleMapsUri === "string" ? p.googleMapsUri : googleMapsUrl(name, id),
    }];
  });
  return { places, hasMore: false };
}

/**
 * 카카오 `region_1depth_name`과 같은 짧은 시도 이름(2026-11-30). 구글은 `서울특별시`·`경기도`처럼 길게 줘서
 * 장소 보기에서 카카오 장소와 다른 동네로 갈라졌다.
 */
export const KR_SIDO: Record<string, string> = {
  "서울특별시": "서울", "부산광역시": "부산", "대구광역시": "대구", "인천광역시": "인천", "광주광역시": "광주",
  "대전광역시": "대전", "울산광역시": "울산", "경기도": "경기", "충청북도": "충북", "충청남도": "충남",
  "전라남도": "전남", "경상북도": "경북", "경상남도": "경남", "전라북도": "전북특별자치도", "강원도": "강원특별자치도",
  "제주도": "제주특별자치도",
};

/**
 * 구글 주소 조각에서 동네. 한국이면 카카오 모양으로(2026-11-30): `서울 종로구 예지동`, `경기 성남시 분당구 정자동`
 * (짧은 시도, 시, 구, 동·읍·면). 그 밖은 큰 것부터 나라 빼고 시·도, 시, 구·동(3개까지). 예: "도쿄도 시부야구 진구마에".
 */
export function googleArea(components: unknown): string {
  const list = Array.isArray(components) ? (components as Record<string, any>[]) : [];
  const pick = (type: string) => list.find((c) => Array.isArray(c.types) && c.types.includes(type))?.longText as string | undefined;
  const country = list.find((c) => Array.isArray(c.types) && c.types.includes("country"))?.shortText as string | undefined;
  if (country === "KR") {
    const sido = pick("administrative_area_level_1");
    const kr = [
      sido ? (KR_SIDO[sido] ?? sido) : undefined,
      pick("locality"),
      pick("sublocality_level_1"),
      pick("sublocality_level_2") ?? pick("sublocality_level_3"),
    ].filter((v): v is string => typeof v === "string" && v.length > 0 && v !== sido);
    return [...new Set(kr)].join(" ");
  }
  const parts = [
    pick("administrative_area_level_1"),
    pick("locality"),
    pick("sublocality_level_1") ?? pick("sublocality") ?? pick("neighborhood"),
  ].filter((v): v is string => typeof v === "string" && v.length > 0);
  return [...new Set(parts)].join(" ");
}

/** 구글 지도 열기 주소(이름 + 장소 id). */
export function googleMapsUrl(name: string, placeId: string): string {
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(name)}&query_place_id=${encodeURIComponent(placeId)}`;
}

/** 구글 Text Search 요청 몸통. 좌표가 있으면 50km 원 안을 먼저(bias). 한국어 이름. */
export function googleSearchBody(req: PlaceRequest): Record<string, unknown> {
  const body: Record<string, unknown> = { textQuery: req.query, languageCode: "ko", pageSize: 15 };
  if (req.x !== undefined && req.y !== undefined) {
    body.locationBias = { circle: { center: { latitude: req.y, longitude: req.x }, radius: 50000 } };
  }
  return body;
}

const GOOGLE_FIELDS = [
  "places.id", "places.displayName", "places.formattedAddress", "places.shortFormattedAddress",
  "places.location", "places.googleMapsUri", "places.primaryTypeDisplayName", "places.addressComponents",
].join(",");

/** 구글로 찾기. 키가 없거나 실패하면 null(카카오 결과를 그대로 쓴다). */
async function searchGoogle(req: PlaceRequest): Promise<{ places: Place[]; hasMore: boolean } | null> {
  let key = "";
  try { key = GOOGLE_MAPS_KEY.value(); } catch { return null; }
  if (!key) return null;
  try {
    const response = await fetch("https://places.googleapis.com/v1/places:searchText", {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Goog-Api-Key": key, "X-Goog-FieldMask": GOOGLE_FIELDS },
      body: JSON.stringify(googleSearchBody(req)),
    });
    if (!response.ok) return null;
    return toGooglePlaces(await response.json());
  } catch {
    return null;
  }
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

export const searchPlace = callable({ secrets: [KAKAO_REST_KEY, GOOGLE_MAPS_KEY] }, async (request) => {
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
  // 카카오 먼저. 첫 쪽에 하나도 없거나 카카오가 실패하면 구글로 한 번 더(2026-11-22).
  let kakao: { places: Place[]; hasMore: boolean } | null = null;
  let kakaoError: Error | null = null;
  try {
    const response = await fetch(`https://dapi.kakao.com/v2/local/search/keyword.json?${params}`, {
      headers: { Authorization: `KakaoAK ${KAKAO_REST_KEY.value()}` },
    });
    if (response.status === 429) kakaoError = fail("resource-exhausted", "place_quota");
    else if (!response.ok) kakaoError = fail("unavailable", "place_unavailable");
    else kakao = toPlaces(await response.json());
  } catch {
    kakaoError = fail("unavailable", "place_unavailable");
  }
  let value = kakao;
  if (req.page === 1 && (value === null || value.places.length === 0)) {
    const google = await searchGoogle(req);
    if (google && (google.places.length > 0 || value === null)) value = google;
  }
  if (value === null) throw kakaoError ?? fail("unavailable", "place_unavailable");
  cache.set(key, { at: now, value });
  if (cache.size > 2000) {
    for (const [k, v] of cache) if (now - v.at >= CACHE_MS) cache.delete(k);
  }
  return value;
});
