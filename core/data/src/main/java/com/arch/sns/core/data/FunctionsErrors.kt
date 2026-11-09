package com.arch.sns.core.data

import com.google.firebase.functions.FirebaseFunctionsException

/**
 * 함수 오류의 이유. docs/api.md "오류 이유" 표의 값.
 * 서버는 `details.reason`에 이유를 넣고, message에도 같은 값을 둔다(예전 앱 호환).
 */
internal fun FirebaseFunctionsException.reason(): String? =
    ((details as? Map<*, *>)?.get("reason") as? String)?.takeIf { it.isNotBlank() }
        ?: message?.takeIf { it.isNotBlank() }

/** `details.items`의 첫 항목에서 값 하나. */
internal fun FirebaseFunctionsException.firstItem(key: String): String? =
    (((details as? Map<*, *>)?.get("items") as? List<*>)?.firstOrNull() as? Map<*, *>)?.get(key) as? String
