import { logger } from "firebase-functions";
import { HttpsError, onCall, type CallableOptions, type CallableRequest, type FunctionsErrorCode } from "firebase-functions/v2/https";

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

/**
 * App Check(2026-11-12). 처음엔 **지켜보기**: 토큰이 없는 호출도 받고 로그(app_check_missing)만 남긴다.
 * 정상 앱 요청이 다 토큰을 갖고 오는 걸 로그로 확인한 뒤 true로 바꿔 다시 배포한다(release.md).
 */
export const ENFORCE_APP_CHECK = false;

/** 모든 호출 함수의 입구. 지역·App Check를 한곳에서 정한다. */
// eslint-disable-next-line @typescript-eslint/no-explicit-any
export function callable<T = any, R = unknown>(
  options: CallableOptions,
  handler: (request: CallableRequest<T>) => R | Promise<R>,
) {
  return onCall<T>({ region: REGION, enforceAppCheck: ENFORCE_APP_CHECK, ...options }, (request) => {
    if (!request.app && !process.env.FUNCTIONS_EMULATOR) logger.warn("app_check_missing", { uid: request.auth?.uid ?? null });
    return handler(request);
  });
}
