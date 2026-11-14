// Firestore 보안 규칙 테스트. 에뮬레이터 안에서 돈다: npm run emulate (rules-test 폴더에서)
import { readFileSync } from "node:fs";
import { after, before, beforeEach, describe, test } from "node:test";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
} from "firebase/firestore";

const ALICE = "alice"; // 글쓴이
const BOB = "bob"; // 다른 큐레이터
const CAROL = "carol"; // alice를 차단한 사람

let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-arch",
    firestore: { rules: readFileSync(new URL("../firestore.rules", import.meta.url), "utf8") },
  });
});

after(async () => {
  await env.cleanup();
});

// 매 테스트 전에 규칙을 끄고 예시 데이터를 넣는다. 서버 함수가 쓴 것과 같은 상태.
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, "users/alice"), { name: "Alice", handle: "alice" });
    await setDoc(doc(db, "posts/public1"), { authorId: ALICE, listable: true, title: "공개 글" });
    await setDoc(doc(db, "posts/private1"), { authorId: ALICE, listable: false, title: "비공개 글" });
    await setDoc(doc(db, "blocks/b1"), { ownerId: ALICE, keyword: "시음", listable: true });
    await setDoc(doc(db, "blocks/b2"), { ownerId: ALICE, keyword: "시음", listable: false });
    await setDoc(doc(db, "blocks/b2/versions/1"), { title: "예전 판" });
    await setDoc(doc(db, "links/public1_b1"), {
      postId: "public1", blockId: "b1", postAuthorId: ALICE, blockOwnerId: ALICE, postListable: true,
    });
    await setDoc(doc(db, "blockNames/alice_시음_글렌"), { blockId: "b1" });
    await setDoc(doc(db, "blockings/carol_alice"), { blockerId: CAROL, blockedId: ALICE });
    await setDoc(doc(db, "posts/public1/comments/c1"), { authorId: BOB, body: "좋아요", createdAt: new Date() });
    await setDoc(doc(db, "users/alice/notifications/n1"), { kind: "like", read: false });
    await setDoc(doc(db, "users/alice/private/meta"), { allPostCount: 2, recentSearches: [] });
    // 공유 묶음(2026-11-13): alice가 주인, bob이 멤버. ended1은 끝난 공유.
    await setDoc(doc(db, "shares/s1"), { rootId: "s1", ownerUid: ALICE, members: { alice: "owner", bob: "editor" }, memberIds: [ALICE, BOB], pending: {} });
    await setDoc(doc(db, "blocks/s1"), { ownerId: ALICE, keyword: "여행", listable: false, visibility: "private", shareId: "s1" });
    await setDoc(doc(db, "blocks/sb"), { ownerId: BOB, keyword: "식사", listable: false, visibility: "members", shareId: "s1", parentId: "s1" });
    await setDoc(doc(db, "shares/ended1"), { rootId: "ended1", ownerUid: ALICE, members: { alice: "owner" }, memberIds: [ALICE], ended: true });
    await setDoc(doc(db, "blocks/eb"), { ownerId: CAROL, keyword: "식사", listable: false, visibility: "private", shareId: "ended1" });
    await setDoc(doc(db, "users/bob/shareInvites/s9"), { rootId: "s9", ownerUid: ALICE, role: "viewer" });
  });
});

const as = (uid) => env.authenticatedContext(uid).firestore();
const guest = () => env.unauthenticatedContext().firestore();

describe("글", () => {
  test("공개 글은 누구나, 비공개 글은 작성자만 읽는다", async () => {
    await assertSucceeds(getDoc(doc(guest(), "posts/public1")));
    await assertFails(getDoc(doc(as(BOB), "posts/private1")));
    await assertSucceeds(getDoc(doc(as(ALICE), "posts/private1")));
  });

  test("앱은 글을 직접 쓰지 못한다(함수만)", async () => {
    await assertFails(setDoc(doc(as(ALICE), "posts/new"), { authorId: ALICE, listable: true }));
    await assertFails(updateDoc(doc(as(ALICE), "posts/public1"), { title: "고침" }));
  });

  test("피드 쿼리는 listable == true 조건이 있어야 통과한다", async () => {
    await assertSucceeds(getDocs(query(collection(as(BOB), "posts"), where("listable", "==", true))));
    await assertFails(getDocs(collection(as(BOB), "posts")));
  });

  test("내 글 목록은 비공개까지 읽는다", async () => {
    await assertSucceeds(getDocs(query(collection(as(ALICE), "posts"), where("authorId", "==", ALICE))));
  });
});

describe("좋아요와 댓글", () => {
  test("공개 글에 내 이름으로만 좋아요를 누른다", async () => {
    const db = as(BOB);
    await assertSucceeds(setDoc(doc(db, "posts/public1/likes/bob"), { uid: BOB, createdAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, "posts/public1/likes/alice"), { uid: ALICE, createdAt: serverTimestamp() }));
  });

  test("내 좋아요는 지운다", async () => {
    const db = as(BOB);
    await assertSucceeds(setDoc(doc(db, "posts/public1/likes/bob"), { uid: BOB, createdAt: serverTimestamp() }));
    await assertFails(deleteDoc(doc(as(ALICE), "posts/public1/likes/bob")));
    await assertSucceeds(deleteDoc(doc(db, "posts/public1/likes/bob")));
  });

  test("남의 비공개 글에는 좋아요를 못 누른다", async () => {
    await assertFails(setDoc(doc(as(BOB), "posts/private1/likes/bob"), { uid: BOB, createdAt: serverTimestamp() }));
  });

  test("차단 관계면 좋아요·댓글을 못 단다", async () => {
    const db = as(CAROL);
    await assertFails(setDoc(doc(db, "posts/public1/likes/carol"), { uid: CAROL, createdAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, "posts/public1/comments/x"), { authorId: CAROL, body: "안녕", createdAt: serverTimestamp() }));
  });

  test("댓글은 500자까지, 정해진 칸만", async () => {
    const db = as(BOB);
    await assertSucceeds(setDoc(doc(db, "posts/public1/comments/ok"), { authorId: BOB, body: "멋져요", createdAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, "posts/public1/comments/long"), { authorId: BOB, body: "가".repeat(501), createdAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, "posts/public1/comments/extra"), { authorId: BOB, body: "안녕", createdAt: serverTimestamp(), moderation: "normal" }));
  });

  test("댓글은 쓴 사람만 고치고 지운다", async () => {
    await assertSucceeds(updateDoc(doc(as(BOB), "posts/public1/comments/c1"), { body: "고침", updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(doc(as(ALICE), "posts/public1/comments/c1")));
    await assertSucceeds(deleteDoc(doc(as(BOB), "posts/public1/comments/c1")));
  });
});

describe("블록과 링크", () => {
  test("비공개 블록은 주인만 읽는다", async () => {
    await assertSucceeds(getDoc(doc(as(BOB), "blocks/b1")));
    await assertFails(getDoc(doc(as(BOB), "blocks/b2")));
    await assertSucceeds(getDoc(doc(as(ALICE), "blocks/b2")));
  });

  test("이전 판은 주인만 읽는다", async () => {
    await assertFails(getDoc(doc(as(BOB), "blocks/b2/versions/1")));
    await assertSucceeds(getDoc(doc(as(ALICE), "blocks/b2/versions/1")));
  });

  test("앱은 블록·링크·이름 예약을 쓰지 못한다", async () => {
    const db = as(ALICE);
    await assertFails(setDoc(doc(db, "blocks/b9"), { ownerId: ALICE, listable: true }));
    await assertFails(setDoc(doc(db, "links/x_b1"), { postListable: true }));
    await assertFails(setDoc(doc(db, "blockNames/alice_시음_새"), { blockId: "b9" }));
  });

  test("이름 예약은 내 것만 읽는다", async () => {
    await assertSucceeds(getDoc(doc(as(ALICE), "blockNames/alice_시음_글렌")));
    await assertFails(getDoc(doc(as(BOB), "blockNames/alice_시음_글렌")));
  });

  test("이 블록을 링크한 공개 글 쿼리", async () => {
    const q = query(collection(as(BOB), "links"), where("blockId", "==", "b1"), where("postListable", "==", true));
    await assertSucceeds(getDocs(q));
  });
});

describe("내 데이터", () => {
  test("양식은 내 것만, 30칸까지", async () => {
    const mine = doc(as(ALICE), "users/alice/templates/시음");
    await assertSucceeds(setDoc(mine, { keyword: "시음", fields: [{ key: "노즈", type: { kind: "items" } }], updatedAt: serverTimestamp() }));
    await assertFails(setDoc(doc(as(BOB), "users/alice/templates/시음"), { keyword: "시음", fields: [], updatedAt: serverTimestamp() }));
    await assertFails(setDoc(mine, { keyword: "시음", fields: Array(31).fill({}), updatedAt: serverTimestamp() }));
  });

  test("아카이브 번호 카운터는 함수만 쓴다(앱은 내 것 읽기만)", async () => {
    const mine = doc(as(ALICE), "users/alice/archive/시음");
    await assertFails(setDoc(mine, { keyword: "시음", lastArchiveNo: 1, updatedAt: serverTimestamp() }));
    await assertSucceeds(getDoc(mine));
    await assertFails(getDoc(doc(as(BOB), "users/alice/archive/시음")));
  });

  test("담기는 볼 수 있는 글만, 작성자 id가 맞아야 한다", async () => {
    const db = as(BOB);
    await assertSucceeds(setDoc(doc(db, "users/bob/bookmarks/public1"), { postId: "public1", postAuthorId: ALICE, savedAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, "users/bob/bookmarks/private1"), { postId: "private1", postAuthorId: ALICE, savedAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, "users/bob/bookmarks/public1"), { postId: "public1", postAuthorId: BOB, savedAt: serverTimestamp() }));
  });

  test("알림은 읽음 표시만 바꾼다", async () => {
    const n = doc(as(ALICE), "users/alice/notifications/n1");
    await assertSucceeds(updateDoc(n, { read: true }));
    await assertFails(updateDoc(n, { kind: "follow" }));
    await assertFails(getDoc(doc(as(BOB), "users/alice/notifications/n1")));
  });

  test("설정 문서는 최근 검색과 알림 설정만 바꾼다", async () => {
    const meta = doc(as(ALICE), "users/alice/private/meta");
    await assertSucceeds(updateDoc(meta, { recentSearches: [{ query: "@시음" }] }));
    await assertFails(updateDoc(meta, { allPostCount: 99 }));
  });

  test("종류 색은 내 것만, colors 지도와 updatedAt만", async () => {
    const mine = doc(as(ALICE), "users/alice/settings/keywordColors");
    await assertSucceeds(setDoc(mine, { colors: { 시음: 3 }, updatedAt: serverTimestamp() }));
    await assertSucceeds(setDoc(mine, { colors: { 영화: 5 }, updatedAt: serverTimestamp() }, { merge: true }));
    await assertSucceeds(getDoc(mine));
    await assertFails(getDoc(doc(as(BOB), "users/alice/settings/keywordColors")));
    await assertFails(setDoc(doc(as(BOB), "users/alice/settings/keywordColors"), { colors: {}, updatedAt: serverTimestamp() }));
    await assertFails(setDoc(mine, { colors: { 시음: 3 }, updatedAt: serverTimestamp(), extra: 1 }));
    await assertFails(setDoc(mine, { colors: "빨강", updatedAt: serverTimestamp() }));
    await assertFails(setDoc(doc(as(ALICE), "users/alice/settings/other"), { colors: {}, updatedAt: serverTimestamp() }));
  });

  test("통계 설정은 본인만, roles·methods·hidden·updatedAt만(2026-11-14)", async () => {
    const mine = doc(as(ALICE), "users/alice/settings/statsPrefs");
    await assertSucceeds(setDoc(mine, { roles: { "위스키\n숙성년수\n": "Sum" }, methods: {}, hidden: ["1박 숙박비"], updatedAt: serverTimestamp() }));
    await assertSucceeds(getDoc(mine));
    await assertFails(getDoc(doc(as(BOB), "users/alice/settings/statsPrefs")));
    await assertFails(setDoc(doc(as(BOB), "users/alice/settings/statsPrefs"), { roles: {}, methods: {}, hidden: [], updatedAt: serverTimestamp() }));
    await assertFails(setDoc(mine, { roles: {}, methods: {}, updatedAt: serverTimestamp() }));
    await assertFails(setDoc(mine, { roles: "x", methods: {}, hidden: [], updatedAt: serverTimestamp() }));
    await assertFails(setDoc(mine, { roles: {}, methods: {}, hidden: "x", updatedAt: serverTimestamp() }));
    await assertFails(setDoc(mine, { roles: {}, methods: {}, hidden: [], updatedAt: serverTimestamp(), extra: 1 }));
  });

  test("묶음 이름은 본인만, names·updatedAt만(2026-11-11)", async () => {
    const mine = doc(as(ALICE), "users/alice/settings/groupNames");
    await assertSucceeds(setDoc(mine, { names: { b1: "서울 여행" }, updatedAt: serverTimestamp() }));
    await assertSucceeds(setDoc(mine, { names: { b2: "위스키" }, updatedAt: serverTimestamp() }, { merge: true }));
    await assertSucceeds(getDoc(mine));
    await assertFails(getDoc(doc(as(BOB), "users/alice/settings/groupNames")));
    await assertFails(setDoc(mine, { names: { b1: "x" }, updatedAt: serverTimestamp(), extra: 1 }));
    await assertFails(setDoc(mine, { names: "서울", updatedAt: serverTimestamp() }));
  });

  test("프로필은 앱이 직접 고치지 못한다(함수만)", async () => {
    await assertFails(updateDoc(doc(as(ALICE), "users/alice"), { name: "새 이름" }));
  });
});

describe("지금 뜨는 글", () => {
  test("로그인한 사람만 읽고 앱은 쓰지 못한다", async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), "explore/hot"), { items: [], updatedAt: new Date() });
    });
    await assertSucceeds(getDoc(doc(as(BOB), "explore/hot")));
    await assertFails(getDoc(doc(guest(), "explore/hot")));
    await assertFails(setDoc(doc(as(BOB), "explore/hot"), { items: [{ postId: "x" }] }));
  });
});

describe("가입과 검색 첫 화면", () => {
  test("앱은 프로필·설정·아이디 예약을 만들지 못한다(createProfile 함수만)", async () => {
    const db = as(BOB);
    await assertFails(setDoc(doc(db, "users/bob"), { name: "Bob", handle: "bob" }));
    await assertFails(setDoc(doc(db, "users/bob/private/meta"), { allPostCount: 0 }));
    await assertFails(setDoc(doc(db, "handles/bob"), { uid: BOB }));
  });

  test("아이디 예약은 로그인한 사람이 읽어서 쓸 수 있는지 미리 본다", async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), "handles/alice"), { uid: ALICE });
    });
    await assertSucceeds(getDoc(doc(as(BOB), "handles/alice")));
    await assertSucceeds(getDoc(doc(as(BOB), "handles/nobody")));
    await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), "handles/alice")));
  });

  test("지금 뜨는 글은 로그인한 사람이 읽기만 한다", async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), "explore/hot"), { items: [], updatedAt: new Date() });
    });
    await assertSucceeds(getDoc(doc(as(BOB), "explore/hot")));
    await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), "explore/hot")));
    await assertFails(setDoc(doc(as(BOB), "explore/hot"), { items: [] }));
  });
});

describe("팔로우, 차단, 신고", () => {
  test("팔로우는 내 이름으로, 문서 id 규칙대로", async () => {
    const db = as(BOB);
    await assertSucceeds(setDoc(doc(db, "follows/bob_alice"), { followerId: BOB, followeeId: ALICE, createdAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, "follows/x"), { followerId: BOB, followeeId: ALICE, createdAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, "follows/bob_bob"), { followerId: BOB, followeeId: BOB, createdAt: serverTimestamp() }));
  });

  test("차단 관계면 팔로우할 수 없다", async () => {
    await assertFails(setDoc(doc(as(ALICE), "follows/alice_carol"), { followerId: ALICE, followeeId: CAROL, createdAt: serverTimestamp() }));
  });

  test("차단은 차단한 사람만 보고, 차단당한 사람은 모른다", async () => {
    await assertSucceeds(getDoc(doc(as(CAROL), "blockings/carol_alice")));
    await assertFails(getDoc(doc(as(ALICE), "blockings/carol_alice")));
  });

  test("신고는 만들기만, 정해진 사유만", async () => {
    const db = as(BOB);
    const ok = { reporterId: BOB, target: { kind: "post", id: "public1", ownerId: ALICE }, reason: "spam", createdAt: serverTimestamp() };
    await assertSucceeds(setDoc(doc(db, "reports/r1"), ok));
    await assertFails(setDoc(doc(db, "reports/r2"), { ...ok, reason: "그냥" }));
    await assertFails(setDoc(doc(db, "reports/r3"), { ...ok, status: "removed" }));
    await assertFails(getDoc(doc(db, "reports/r1")));
  });
});

describe("횟수 제한(2026-11-12)", () => {
  test("rateLimits는 앱이 읽지도 쓰지도 못한다(함수만)", async () => {
    const db = env.authenticatedContext(ALICE).firestore();
    await assertFails(getDoc(doc(db, "rateLimits/alice")));
    await assertFails(setDoc(doc(db, "rateLimits/alice"), { createBlock: {} }));
  });
});

describe("공유 묶음(2026-11-13)", () => {
  test("멤버는 묶음 기록을 읽고, 멤버가 아니면 못 읽는다", async () => {
    await assertSucceeds(getDoc(doc(as(BOB), "blocks/s1")));
    await assertSucceeds(getDoc(doc(as(ALICE), "blocks/sb")));
    await assertFails(getDoc(doc(as(CAROL), "blocks/s1")));
    await assertFails(getDoc(doc(as(CAROL), "blocks/sb")));
  });

  test("멤버는 묶음 기록을 shareId로 모아 읽는다", async () => {
    await assertSucceeds(getDocs(query(collection(as(BOB), "blocks"), where("shareId", "==", "s1"))));
    await assertFails(getDocs(query(collection(as(CAROL), "blocks"), where("shareId", "==", "s1"))));
  });

  test("끝난 공유: 주인은 남은 기록을 보고, 예전 멤버는 자기 것만", async () => {
    await assertSucceeds(getDoc(doc(as(ALICE), "blocks/eb")));
    await assertSucceeds(getDoc(doc(as(CAROL), "blocks/eb")));
    await assertFails(getDoc(doc(as(BOB), "blocks/eb")));
  });

  test("공유 문서는 멤버만 읽고, 내가 든 공유를 모아 읽는다. 쓰기는 못 한다", async () => {
    await assertSucceeds(getDoc(doc(as(BOB), "shares/s1")));
    await assertFails(getDoc(doc(as(CAROL), "shares/s1")));
    await assertSucceeds(getDocs(query(collection(as(BOB), "shares"), where("memberIds", "array-contains", BOB))));
    await assertFails(updateDoc(doc(as(ALICE), "shares/s1"), { [`members.${CAROL}`]: "editor" }));
  });

  test("받은 초대는 나만 읽고 직접 지우거나 쓰지 못한다", async () => {
    await assertSucceeds(getDoc(doc(as(BOB), "users/bob/shareInvites/s9")));
    await assertFails(getDoc(doc(as(CAROL), "users/bob/shareInvites/s9")));
    await assertFails(deleteDoc(doc(as(BOB), "users/bob/shareInvites/s9")));
    await assertFails(setDoc(doc(as(BOB), "users/bob/shareInvites/s8"), { rootId: "s8" }));
  });
});
