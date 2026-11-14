package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.rules.BlockCheck
import com.arch.sns.core.domain.rules.BlockDraft
import com.arch.sns.core.domain.rules.BlockProblem
import com.arch.sns.core.domain.rules.BlockRules
import com.arch.sns.core.domain.rules.NameError
import com.arch.sns.core.domain.rules.RawField
import com.arch.sns.core.domain.rules.ValueError

/**
 * 연결 화면 편집 초안 → [BlockRules] / [Names].
 * 이름·타이틀·상위 개수·값 모양은 도메인과 같고, 화면용 오류 키·문구만 여기서 붙인다.
 */
internal object GraphDraftRules {

    /** 칸 이름(errorKey)과 오류 문장. 없으면 null. */
    fun problemOf(d: EditDraft): Pair<String?, String>? {
        // 내용 있는 줄에 키가 비면 BlockRules가 그 줄을 건너뛰므로 먼저 막는다.
        for (r in d.rows) {
            if (r.key.isBlank() && r.hasContent()) return "" to "키 이름을 입력해주세요"
        }
        val fields = d.rows.mapNotNull { it.toRawFieldOrNull() }
        return when (val check = BlockRules.check(BlockDraft(d.keyword, d.title, fields), emptyList())) {
            is BlockCheck.Ok -> null
            is BlockCheck.Invalid -> check.problems.first().toUi(d)
        }
    }

    private fun EditRow.hasContent(): Boolean = when (kind) {
        "parent", "block" -> targets.isNotEmpty() || text.isNotBlank()
        "table" -> pairs.any { it.first.isNotBlank() || it.second.isNotBlank() }
        "place" -> text.isNotBlank() || place != null
        else -> text.isNotBlank()
    }

    /** 키가 있는 줄. 확인된 상위·링크는 값 없이(Empty), 비운 상위·링크 자리는 빼 둔다. */
    private fun EditRow.toRawFieldOrNull(): RawField? {
        val key = key.trim()
        if (key.isEmpty()) return null
        // 상위·링크를 비운 자리는 save 전에 이미 빠진다.
        if ((kind == "parent" || kind == "block") && targets.isEmpty() && text.isBlank()) return null
        if (isEmptyPlaceSlot) return null
        val label = when (kind) {
            "text" -> "텍스트"
            "url" -> "URL"
            "items" -> "리스트"
            "number" -> "숫자"
            "percent" -> "백분율"
            "score" -> "점수($max)"
            "money" -> "통화(${GraphWire.moneyCodes.firstOrNull { it.first == code }?.second ?: "원"})"
            "table" -> "테이블($rows*$cols)"
            "place" -> "장소"
            "date" -> "기간"
            // 체크(2026-11-13): 값은 늘 맞으니 키 이름만 확인하도록 글자로 넘긴다.
            "check" -> "텍스트"
            "block" -> "기록"
            "parent" -> "상위"
            else -> "텍스트"
        }
        val raw = when (kind) {
            "items" -> {
                val parts = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.isEmpty()) "" else "[${parts.joinToString(", ")}]"
            }
            "table" -> pairs
                .filter { it.first.isNotBlank() || it.second.isNotBlank() }
                .joinToString(", ") { (k, v) -> "${k.trim()}=(${v})" }
            "percent" -> text.trim().let { t ->
                when {
                    t.isEmpty() -> ""
                    t.endsWith("%") -> t
                    else -> "$t%"
                }
            }
            "parent", "block" -> if (targets.isNotEmpty()) "" else text
            else -> text
        }
        return RawField(key, label, raw)
    }

    private fun BlockProblem.toUi(d: EditDraft): Pair<String?, String> = when (this) {
        is BlockProblem.Keyword -> "@" to when (error) {
            NameError.Empty -> "분류를 입력해주세요"
            NameError.BadStart -> "분류는 글자로 시작해요"
            NameError.BadChar -> "분류에는 띄어쓰기와 기호를 쓸 수 없어요"
            NameError.TooLong -> "분류는 20자까지예요"
            NameError.OnlyDigits -> "분류는 글자로 시작해요"
        }
        BlockProblem.TitleMissing -> "title" to "타이틀을 입력해주세요"
        BlockProblem.TitleTooLong -> "title" to "타이틀은 40자까지예요"
        BlockProblem.TitleTaken -> "title" to "같은 이름의 기록이 있어요. 타이틀을 바꿔 주세요"
        is BlockProblem.Key -> key to when (error) {
            NameError.Empty -> "키 이름을 입력해주세요"
            NameError.OnlyDigits -> "키 이름은 숫자만으로 쓸 수 없어요"
            NameError.TooLong -> "키 이름은 20자까지예요"
            NameError.BadChar -> "키 이름에는 띄어쓰기와 기호(@ # : / [ ] = ,)를 쓸 수 없어요"
            NameError.BadStart -> "키 이름은 숫자만으로 쓸 수 없어요"
        }
        is BlockProblem.UnknownType -> key to "'$label'은 없는 자료형입니다"
        is BlockProblem.Value -> key to valueMessage(key, error, d)
        BlockProblem.TooManyKeys -> null to "칸은 30개까지입니다"
        BlockProblem.TooManyParents -> null to "상위 칸은 하나만 둘 수 있어요"
    }

    private fun valueMessage(key: String, error: ValueError, d: EditDraft): String {
        val row = d.rows.firstOrNull { it.key.trim() == key }
        return when (error) {
            ValueError.NotANumber -> "숫자를 적어 주세요"
            ValueError.OutOfRange -> when (row?.kind) {
                "score" -> "0~${row.max} 사이의 숫자를 적어 주세요"
                "percent" -> "백분율은 0~100이에요"
                else -> "범위를 벗어났어요"
            }
            ValueError.TooManyDecimals ->
                if (row?.code == "KRW" || row?.code == "JPY") "금액을 정수로 적어 주세요"
                else "금액을 소수 둘째 자리까지 적어 주세요"
            ValueError.NotADate -> "기간을 2025/04/03 또는 2025/04/03~04/05처럼 적어 주세요"
            ValueError.BadPair -> "표의 키를 적어 주세요"
            ValueError.PairCount -> "표 칸 수에 맞게 적어 주세요"
            ValueError.BadList, ValueError.Unclosed -> "리스트를 [항목, 항목]처럼 적어 주세요"
            ValueError.TooMany -> "리스트 항목이 너무 많아요"
            ValueError.NotAUrl -> "URL을 적어 주세요"
            ValueError.Multiline -> "한 줄로 적어 주세요"
        }
    }
}
