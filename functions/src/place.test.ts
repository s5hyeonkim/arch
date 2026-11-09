import { test } from "node:test";
import assert from "node:assert/strict";
import { allowCall, cacheKey, parsePlaceRequest, toPlaces } from "./place.js";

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
