import assert from "node:assert/strict";
import test from "node:test";
import { nextNoticeActors } from "./notify.js";

test("like notice keeps the latest three actors and the full count", () => {
  const first = nextNoticeActors([], 0, "a", true);
  assert.deepEqual(first, { actorIds: ["a"], actorCount: 1 });
  const second = nextNoticeActors(first!.actorIds, first!.actorCount, "b", true);
  const third = nextNoticeActors(second!.actorIds, second!.actorCount, "c", true);
  const fourth = nextNoticeActors(third!.actorIds, third!.actorCount, "d", true);
  assert.deepEqual(fourth, { actorIds: ["b", "c", "d"], actorCount: 4 });
});

test("unliking someone outside the window only lowers the count", () => {
  const next = nextNoticeActors(["b", "c", "d"], 4, "a", false);
  assert.deepEqual(next, { actorIds: ["b", "c", "d"], actorCount: 3 });
});

test("unliking the last person removes the notice", () => {
  assert.equal(nextNoticeActors(["a"], 1, "a", false), null);
});
