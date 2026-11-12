// Storage 보안 규칙 테스트(2026-11-12). 에뮬레이터 안에서 돈다: npm run emulate (rules-test 폴더에서)
import { readFileSync } from "node:fs";
import { after, before, beforeEach, describe, test } from "node:test";
import { assertFails, assertSucceeds, initializeTestEnvironment } from "@firebase/rules-unit-testing";
import { ref, uploadBytes } from "firebase/storage";

let env;
const JPEG = { contentType: "image/jpeg" };
const small = () => new Uint8Array(1024);

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-arch",
    storage: { rules: readFileSync(new URL("../storage.rules", import.meta.url), "utf8") },
  });
});

after(async () => {
  await env.cleanup();
});

beforeEach(async () => {
  await env.clearStorage();
});

describe("사진 올리기", () => {
  test("내 폴더에 JPEG, 정해진 이름이면 올린다", async () => {
    const st = env.authenticatedContext("alice").storage();
    await assertSucceeds(uploadBytes(ref(st, "users/alice/blocks/b1/a1b2c3d4e5f6a7b8.jpg"), small(), JPEG));
    await assertSucceeds(uploadBytes(ref(st, "users/alice/blocks/b1/a1b2c3d4e5f6a7b8_t.jpg"), small(), JPEG));
    await assertSucceeds(uploadBytes(ref(st, "users/alice/posts/p1/2f1c-9a0e_local.jpg"), small(), JPEG));
  });

  test("남의 폴더, 로그인 안 함은 막는다", async () => {
    await assertFails(uploadBytes(ref(env.authenticatedContext("bob").storage(), "users/alice/blocks/b1/x.jpg"), small(), JPEG));
    await assertFails(uploadBytes(ref(env.unauthenticatedContext().storage(), "users/alice/blocks/b1/x.jpg"), small(), JPEG));
  });

  test("JPEG가 아니거나 이름 형식이 다르면 막는다", async () => {
    const st = env.authenticatedContext("alice").storage();
    await assertFails(uploadBytes(ref(st, "users/alice/blocks/b1/x.png"), small(), { contentType: "image/png" }));
    await assertFails(uploadBytes(ref(st, "users/alice/blocks/b1/x.jpg"), small(), { contentType: "image/png" }));
    await assertFails(uploadBytes(ref(st, "users/alice/blocks/b1/x.exe.jpg"), small(), JPEG));
    await assertFails(uploadBytes(ref(st, "users/alice/blocks/b1/" + "a".repeat(65) + ".jpg"), small(), JPEG));
    await assertFails(uploadBytes(ref(st, "users/alice/other/x.jpg"), small(), JPEG));
  });

  test("5MB 이상은 막는다", async () => {
    const st = env.authenticatedContext("alice").storage();
    await assertFails(uploadBytes(ref(st, "users/alice/blocks/b1/big.jpg"), new Uint8Array(5 * 1024 * 1024), JPEG));
    await assertSucceeds(uploadBytes(ref(st, "users/alice/blocks/b1/ok.jpg"), new Uint8Array(5 * 1024 * 1024 - 1), JPEG));
  });
});
