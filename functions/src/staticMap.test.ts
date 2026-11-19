import { test } from "node:test";
import assert from "node:assert/strict";
import { parseStaticMapRequest, staticMapKey, staticMapUrl } from "./staticMap.js";

test("정적 지도 요청: 핀 1–5개, 한국 좌표만, 크기 범위", () => {
  const r = parseStaticMapRequest({ markers: [{ x: 126.9996, y: 37.57 }, { x: 0, y: 0 }, ...Array(6).fill({ x: 127, y: 37.5 })] });
  assert.equal(r.markers.length, 4); // 앞 5개 중 한국 밖 하나 뺌
  assert.equal(r.width, 640);
  assert.throws(() => parseStaticMapRequest({ markers: [] }));
  assert.throws(() => parseStaticMapRequest({ markers: [{ x: 127, y: 37 }], width: 5000 }));
});

test("정적 지도 열쇠는 좌표·크기로 정해지고 주소는 핀마다 markers", () => {
  const a = parseStaticMapRequest({ markers: [{ x: 127.1, y: 37.5 }], width: 640, height: 280 });
  const b = parseStaticMapRequest({ markers: [{ x: 127.100001, y: 37.5 }], width: 640, height: 280 });
  assert.equal(staticMapKey(a), staticMapKey(b));
  const url = staticMapUrl(parseStaticMapRequest({ markers: [{ x: 127.1, y: 37.5 }, { x: 127.2, y: 37.6 }] }));
  assert.equal((url.match(/markers=/g) ?? []).length, 2);
  assert.ok(url.startsWith("https://dapi.kakao.com/v2/maps/staticmap?size=640x280&scale=2"));
});
