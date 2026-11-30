import { test } from "node:test";
import assert from "node:assert/strict";
import { allowCall, cacheKey, googleArea, googleSearchBody, parsePlaceRequest, toGooglePlaces, toPlaces } from "./place.js";

test("place: request needs a 2–40 char query and a page in 1–45", () => {
  assert.deepEqual(parsePlaceRequest({ query: " 을지면옥 " }), { query: "을지면옥", page: 1 });
  assert.deepEqual(parsePlaceRequest({ query: "성수 카페", x: 127.05, y: 37.54, page: 2 }), {
    query: "성수 카페", x: 127.05, y: 37.54, page: 2,
  });
  // 좌표가 하나뿐이면 버린다
  assert.deepEqual(parsePlaceRequest({ query: "성수", x: 127 }), { query: "성수", page: 1 });
  assert.throws(() => parsePlaceRequest({ query: "a" }));
  assert.throws(() => parsePlaceRequest({ query: "a".repeat(41) }));
  assert.throws(() => parsePlaceRequest({ query: "성수", page: 46 }));
});

test("place: kakao documents map to places, road address first", () => {
  const out = toPlaces({
    documents: [
      { id: "1", place_name: "을지면옥", category_name: "음식점 > 냉면", road_address_name: "서울 중구 충무로14길 2-1", address_name: "서울 중구 입정동 177", x: "126.99", y: "37.56", place_url: "http://place.map.kakao.com/1" },
      { id: "2", place_name: "지번만", address_name: "서울 성동구 성수동1가 1", x: "127.04", y: "37.54" },
      { id: "", place_name: "버림", x: "1", y: "1" },
    ],
    meta: { is_end: false },
  });
  assert.equal(out.places.length, 2);
  assert.equal(out.places[0].address, "서울 중구 충무로14길 2-1");
  assert.equal(out.places[1].address, "서울 성동구 성수동1가 1");
  assert.equal(out.places[1].url, "https://place.map.kakao.com/2");
  assert.equal(out.places[0].area, "서울 중구 입정동");
  assert.equal(out.places[1].area, "서울 성동구 성수동1가");
  assert.equal(out.hasMore, true);
});

test("place: 30 calls per minute per person", () => {
  const store = new Map<string, number[]>();
  for (let i = 0; i < 30; i++) assert.equal(allowCall("u", 1000 + i, store), true);
  assert.equal(allowCall("u", 2000, store), false);
  assert.equal(allowCall("other", 2000, store), true);
  assert.equal(allowCall("u", 1000 + 61_000, store), true);
});

test("place: nearby coordinates share a cache entry", () => {
  assert.equal(
    cacheKey({ query: "카페", x: 127.0412, y: 37.5441, page: 1 }),
    cacheKey({ query: "카페", x: 127.0398, y: 37.5449, page: 1 }),
  );
});

import { blockIndexDoc } from "./searchSync.js";
import { placeValue } from "./publishPost.js";

test("place: index has name+address for words and area for the neighborhood filter", () => {
  const doc = blockIndexDoc(
    {
      id: "b1", ownerId: "u", keyword: "맛집", title: "냉면", listable: true,
      fields: [{ key: "가게", type: { kind: "place" }, value: { name: "을지면옥", address: "서울 중구 충무로14길 2-1", area: "서울 중구 입정동", kakaoId: "1" } }],
    },
    [],
    1,
  );
  assert.equal(doc.v["가게"].place, "을지면옥 서울 중구 충무로14길 2-1");
  assert.deepEqual(doc.v["가게"].area, ["서울", "중구", "입정동"]);
});

test("place: stored value keeps only known fields; a bare name is an unverified place", () => {
  assert.deepEqual(placeValue("을지면옥"), { name: "을지면옥" });
  assert.equal(placeValue("  "), null);
  assert.deepEqual(
    placeValue({ name: "을지면옥", kakaoId: "123", x: 126.9, y: 37.5, phone: "02", evil: 1 }),
    { name: "을지면옥", kakaoId: "123", x: 126.9, y: 37.5 },
  );
  assert.deepEqual(placeValue({ name: "가짜", kakaoId: "abc" }), { name: "가짜" });
});

// 2026-11-22: 카카오에 없을 때 구글.

test("toGooglePlaces maps Places (New) response", () => {
  const out = toGooglePlaces({
    places: [{
      id: "ChIJabc",
      displayName: { text: "이치란 시부야" },
      formattedAddress: "일본 도쿄도 시부야구 진난 1-22-7",
      shortFormattedAddress: "시부야구 진난 1-22-7",
      location: { latitude: 35.661, longitude: 139.700 },
      googleMapsUri: "https://maps.google.com/?cid=1",
      primaryTypeDisplayName: { text: "라멘 전문점" },
      addressComponents: [
        { longText: "도쿄도", types: ["administrative_area_level_1"] },
        { longText: "시부야구", types: ["locality"] },
        { longText: "진난", types: ["sublocality_level_1"] },
      ],
    }, { id: "x" }],
  });
  assert.equal(out.places.length, 1);
  assert.deepEqual(out.places[0], {
    id: "g:ChIJabc", name: "이치란 시부야", category: "라멘 전문점",
    address: "일본 도쿄도 시부야구 진난 1-22-7", area: "도쿄도 시부야구 진난",
    x: 139.700, y: 35.661, url: "https://maps.google.com/?cid=1",
  });
  assert.equal(out.hasMore, false);
});

test("googleArea: 한국은 카카오처럼 짧은 시도, 시, 구, 동", () => {
  const c = (longText: string, type: string) => ({ longText, shortText: longText, types: [type, "political"] });
  const kr = { longText: "대한민국", shortText: "KR", types: ["country", "political"] };
  assert.equal(googleArea([kr, c("서울특별시", "administrative_area_level_1"), c("종로구", "sublocality_level_1"), c("예지동", "sublocality_level_2")]), "서울 종로구 예지동");
  assert.equal(googleArea([kr, c("경기도", "administrative_area_level_1"), c("성남시", "locality"), c("분당구", "sublocality_level_1"), c("정자동", "sublocality_level_2")]), "경기 성남시 분당구 정자동");
  assert.equal(googleArea([kr, c("서울특별시", "administrative_area_level_1"), c("서울특별시", "locality"), c("중구", "sublocality_level_1")]), "서울 중구");
});

test("googleArea skips missing and duplicate parts", () => {
  assert.equal(googleArea([{ longText: "Paris", types: ["locality"] }, { longText: "Paris", types: ["administrative_area_level_1"] }]), "Paris");
  assert.equal(googleArea(undefined), "");
});

test("googleSearchBody biases to coordinates", () => {
  assert.deepEqual(googleSearchBody({ query: "라멘", page: 1 }), { textQuery: "라멘", languageCode: "ko", pageSize: 15 });
  const b = googleSearchBody({ query: "라멘", page: 1, x: 139.7, y: 35.6 }) as any;
  assert.equal(b.locationBias.circle.center.latitude, 35.6);
});

test("placeValue keeps google ids", () => {
  assert.equal(placeValue({ name: "이치란", kakaoId: "g:ChIJabc-_1" })?.kakaoId, "g:ChIJabc-_1");
  assert.equal(placeValue({ name: "이치란", kakaoId: "g:bad id" })?.kakaoId, undefined);
});
