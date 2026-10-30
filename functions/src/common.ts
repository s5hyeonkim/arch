import { HttpsError, type FunctionsErrorCode } from "firebase-functions/v2/https";

/** 모든 함수의 리전. 서울. */
export const REGION = "asia-northeast3";

/**
 * api.md의 오류 모양.
 * - code: Firebase 오류 코드(api.md "오류 이유" 표)
 * - details.reason: 이유. 앱은 이 값으로 갈래를 나눈다
 * - details.items: 문제가 난 곳 목록(있을 때만)
 * - message: 예전 앱이 읽던 문자열. 앱이 details.reason으로 옮겨 가는 동안 그대로 둔다(없으면 reason)
 */
export function fail(
  code: FunctionsErrorCode,
  reason: string,
  options: { items?: Record<string, unknown>[]; message?: string } = {},
): HttpsError {
  const details = options.items ? { reason, items: options.items } : { reason };
  return new HttpsError(code, options.message ?? reason, details);
}

/** 로그인한 사람의 uid. 없으면 unauthenticated. */
export function requireUid(auth: { uid?: string } | undefined): string {
  const uid = auth?.uid;
  if (!uid) throw fail("unauthenticated", "unauthenticated");
  return uid;
}
