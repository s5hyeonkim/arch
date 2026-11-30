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

test("staticMap: outside Korea uses Google, key only on server url", async () => {
  const { inKorea, googleStaticMapUrl } = await import("./staticMap.js");
  const req = parseStaticMapRequest({ markers: [{ x: 139.7, y: 35.66 }], width: 1024, height: 280 });
  assert.equal(inKorea(req.markers[0]), false);
  assert.equal(inKorea({ x: 127, y: 37.5 }), true);
  const url = googleStaticMapUrl(req, "K");
  assert.ok(url.startsWith("https://maps.googleapis.com/maps/api/staticmap?size=640x280&scale=2"));
  assert.ok(url.includes(encodeURIComponent("35.660000,139.700000")));
});

test("staticMap 숫자 핀: 핀 자리는 이미지 안, 가운데·축척은 주소에", async () => {
  const { fitView, plainMapUrl } = await import("./staticMap.js");
  const req = parseStaticMapRequest({ markers: [{ x: 126.999, y: 37.570 }, { x: 127.002, y: 37.571 }, { x: 127.000, y: 37.568 }], width: 640, height: 240, numbered: true });
  assert.equal(req.numbered, true);
  const v = fitView(req);
  assert.equal(v.provider, "kakao");
  for (const p of v.pins) {
    assert.ok(p.x >= 20 && p.x <= 620, `x ${p.x}`);
    assert.ok(p.y >= 20 && p.y <= 230, `y ${p.y}`);
  }
  // 동쪽 핀이 오른쪽, 북쪽 핀이 위.
  assert.ok(v.pins[1].x > v.pins[0].x);
  assert.ok(v.pins[1].y < v.pins[2].y);
  const url = plainMapUrl(req, v);
  assert.match(url, /center=127\.0005\d*,37\.5/);
  assert.match(url, /level=\d+/);
  assert.doesNotMatch(url, /markers=/);
  const g = fitView(parseStaticMapRequest({ markers: [{ x: 139.70, y: 35.67 }, { x: 139.71, y: 35.66 }], numbered: true }));
  assert.equal(g.provider, "google");
  assert.ok(g.pins.every((p) => p.x > 0 && p.x < 640 && p.y > 0 && p.y < 280));
  assert.notEqual(staticMapKey(req), staticMapKey({ ...req, numbered: false }));
});
