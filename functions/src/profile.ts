import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { type FunctionsErrorCode } from "firebase-functions/v2/https";
import { seedSampleBlocks } from "./sample.js";
import { fail, REGION, requireUid, callable } from "./common.js";
import { perDay, perMinute, rateLimit } from "./ratelimit.js";


/** 아이디: 영문 소문자, 숫자, 밑줄 3–20자. 명세 "큐레이터와 게시물"과 api.md의 createProfile. */
export const HANDLE = /^[a-z0-9_]{3,20}$/;
export const NAME_MAX = 30;

/** 다른 사람이 쓰면 운영자나 앱으로 오해할 아이디. 쓰려 하면 이미 쓰인 아이디처럼 거부한다. */
export const RESERVED_HANDLES = new Set([
  "admin", "administrator", "arch", "arch_official", "official", "support", "help",
  "staff", "moderator", "mod", "root", "system", "api", "www", "settings", "me",
  "null", "undefined", "anonymous",
]);

/** 알림 종류. 앱의 NotificationKind와 같은 이름. 처음에는 모두 켠다. */
export const NOTIFY_KINDS = ["Follow", "Like", "Comment", "BlockLink", "LinkedBlockChanged", "Report"] as const;

export type ProfileProblem = "name_empty" | "name_too_long" | "handle_shape" | "handle_taken";
export type ProfileCheck =
  | { ok: true; name: string; handle: string }
  | { ok: false; problem: ProfileProblem };

/** 앞뒤 공백을 지우고, 앞에 붙은 @나 ~를 떼고, 소문자로. */
export function normalizeHandle(raw: unknown): string {
  return String(raw ?? "").trim().replace(/^[@~]/, "").toLowerCase();
}

export function normalizeName(raw: unknown): string {
  return String(raw ?? "").trim().normalize("NFC");
}

/** 이름은 글자(코드 포인트) 수로 센다. 한글 한 자가 한 글자. */
export function checkProfile(input: { name?: unknown; handle?: unknown }): ProfileCheck {
  const name = normalizeName(input.name);
  const handle = normalizeHandle(input.handle);
  if (name.length === 0) return { ok: false, problem: "name_empty" };
  if ([...name].length > NAME_MAX) return { ok: false, problem: "name_too_long" };
  if (!HANDLE.test(handle)) return { ok: false, problem: "handle_shape" };
  if (RESERVED_HANDLES.has(handle)) return { ok: false, problem: "handle_taken" };
  return { ok: true, name, handle };
}

const PROBLEM_CODE: Record<ProfileProblem, FunctionsErrorCode> = {
  name_empty: "invalid-argument",
  name_too_long: "invalid-argument",
  handle_shape: "invalid-argument",
  handle_taken: "already-exists",
};

/**
 * 첫 로그인 뒤 이름과 아이디. users/{uid}, users/{uid}/private/meta, handles/{handle}를 한 트랜잭션으로 만든다.
 * 보안 규칙이 앱의 이 세 곳 쓰기를 막아 두었으므로 이 함수가 유일한 생성 경로다.
 */
/**
 * 이메일·비밀번호 가입은 메일을 확인해야 프로필을 만든다(2026-11-12). Google 등은 이미 확인된 이메일.
 * 에뮬레이터는 확인 메일을 실제로 보내지 않으므로 건너뛴다.
 */
export function needsVerifiedEmail(token: { email_verified?: boolean; firebase?: { sign_in_provider?: string } } | undefined): boolean {
  return token?.firebase?.sign_in_provider === "password" && token.email_verified !== true;
}

export const createProfile = callable({}, async (request) => {
  const uid = requireUid(request.auth);
  if (!process.env.FUNCTIONS_EMULATOR && needsVerifiedEmail(request.auth?.token)) {
    throw fail("failed-precondition", "email_unverified");
  }
  await rateLimit(uid, "createProfile", [perMinute(5), perDay(20)]);

  const checked = checkProfile((request.data ?? {}) as Record<string, unknown>);
  if (!checked.ok) throw fail(PROBLEM_CODE[checked.problem], checked.problem);
  const { name, handle } = checked;

  const db = getFirestore();
  const userRef = db.collection("users").doc(uid);
  const metaRef = userRef.collection("private").doc("meta");
  const handleRef = db.collection("handles").doc(handle);

  let created = false;
  const result = await db.runTransaction(async (tx) => {
    const user = await tx.get(userRef);
    const taken = await tx.get(handleRef);

    if (user.exists) {
      // 네트워크가 끊겨 같은 요청을 다시 보낸 경우는 처음과 같은 응답.
      if (user.get("handle") === handle) return { uid, handle };
      throw fail("failed-precondition", "profile_exists");
    }
    if (taken.exists && taken.get("uid") !== uid) throw fail("already-exists", "handle_taken");

    const now = FieldValue.serverTimestamp();
    tx.set(handleRef, { uid, reservedAt: now });
    tx.set(userRef, {
      name,
      displayName: name, // 앱의 User.displayName이 읽는 칸. name과 같은 값을 둔다.
      handle,
      photoPath: null,
      bio: "",
      followerCount: 0,
      followingCount: 0,
      publicPostCount: 0,
      state: "active",
      createdAt: now,
    });
    tx.set(metaRef, {
      allPostCount: 0,
      recentSearches: [],
      notify: Object.fromEntries(NOTIFY_KINDS.map((kind) => [kind, true])),
      handleChangedAt: null, // 가입 직후에도 아이디를 한 번 바꿀 수 있게. 30일은 첫 변경부터 센다.
      deleteRequestedAt: null,
    });
    created = true;
    return { uid, handle };
  });
  // 처음 가입이면 여행 예시 블록을 넣어 준다(2026-11-10). 실패해도 가입은 그대로.
  if (created) {
    try {
      await seedSampleBlocks(db, uid);
    } catch (e) {
      console.error("seedSampleBlocks", uid, e);
    }
  }
  return result;
});
