import assert from "node:assert/strict";
import test from "node:test";
import { readPublishRequest } from "./publishPost.js";

test("publish request uses photo and block frames plus a blocks array", () => {
  const req = readPublishRequest({
    postId: "Xk2pQ9abcdefghijKLMN",
    title: "비 오는 저녁",
    body: "첫 잔은 물 없이",
    visibility: "public",
    frames: [
      { photo: "users/u_julie/posts/Xk2pQ9abcdefghijKLMN/0.jpg" },
      { block: "Bn81aZabcdefghijKLMN" },
      { block: "Hq3mW0abcdefghijKLMN" },
    ],
    blocks: [
      {
        id: "Bn81aZabcdefghijKLMN",
        keyword: "시음",
        title: "글렌그란트 15년",
        fields: [{ key: "노즈", type: { kind: "items" }, value: ["복숭아"] }],
      },
    ],
  });

  assert.equal(req.postId, "Xk2pQ9abcdefghijKLMN");
  assert.deepEqual(req.frames[0], {
    kind: "photo",
    path: "users/u_julie/posts/Xk2pQ9abcdefghijKLMN/0.jpg",
  });
  assert.equal(req.frames[1].kind, "newBlock");
  assert.equal(req.frames[2].kind, "link");
  if (req.frames[2].kind === "link") {
    assert.equal(req.frames[2].blockId, "Hq3mW0abcdefghijKLMN");
  }
});

test("a block that is not on the frame line is rejected", () => {
  assert.throws(
    () => readPublishRequest({
      postId: "Xk2pQ9abcdefghijKLMN",
      title: "",
      body: "본문",
      visibility: "private",
      frames: [],
      blocks: [{ id: "Bn81aZabcdefghijKLMN", keyword: "시음", title: "이름", fields: [] }],
    }),
    (error: { details?: { reason?: string } }) => error.details?.reason === "post_invalid",
  );
});
