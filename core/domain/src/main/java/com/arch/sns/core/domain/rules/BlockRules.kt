package com.arch.sns.core.domain.rules

import com.arch.sns.core.domain.model.Field
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.TemplateField

/**
 * 블록 하나를 발행할 수 있는지 본다.
 * - 키워드와 키 이름은 Names 규칙
 * - 타이틀은 필수, 40자 이하
 * - 키는 30개까지, 같은 키는 마지막 줄이 이긴다
 * - 키 이름이 빈 줄은 버리고, 자료형을 생략하면 양식의 자료형, 양식에 없으면 텍스트
 * - 값은 자료형에 맞아야 한다
 */
object BlockRules {

    fun check(draft: BlockDraft, template: List<TemplateField>): BlockCheck {
        val problems = mutableListOf<BlockProblem>()
        Names.check(draft.keyword)?.let { problems += BlockProblem.Keyword(it) }
        val title = draft.title.trim()
        when {
            title.isEmpty() -> problems += BlockProblem.TitleMissing
            title.codePointCount(0, title.length) > Limits.BLOCK_TITLE -> problems += BlockProblem.TitleTooLong
        }

        val byKey = LinkedHashMap<String, Field>()
        for (raw in draft.fields) {
            if (raw.key.isBlank()) continue
            Names.checkKey(raw.key)?.let {
                problems += BlockProblem.Key(raw.key, it)
                continue
            }
            val key = Names.normalize(raw.key)
            val type = when (val label = raw.typeLabel?.trim()) {
                null, "" -> template.firstOrNull { it.key == key }?.type ?: FieldType.Text
                else -> FieldType.parse(label) ?: run {
                    problems += BlockProblem.UnknownType(key, label)
                    continue
                }
            }
            when (val parsed = Values.parse(type, raw.raw)) {
                is ValueResult.Ok -> {
                    byKey.remove(key)
                    byKey[key] = Field(key, type, parsed.value)
                }
                is ValueResult.Error -> problems += BlockProblem.Value(key, parsed.error)
            }
        }
        if (byKey.size > Limits.KEYS_PER_BLOCK) problems += BlockProblem.TooManyKeys
        // 상위 자료형 칸은 블록마다 하나(서버 parent_many와 같음, 2026-11-10).
        if (byKey.values.count { it.type == FieldType.Parent } > 1) {
            problems += BlockProblem.TooManyParents
        }

        return if (problems.isEmpty()) {
            BlockCheck.Ok(Names.normalize(draft.keyword), title, byKey.values.toList())
        } else {
            BlockCheck.Invalid(problems)
        }
    }
}

sealed interface BlockCheck {
    data class Ok(val keyword: String, val title: String, val fields: List<Field>) : BlockCheck
    data class Invalid(val problems: List<BlockProblem>) : BlockCheck
}

sealed interface BlockProblem {
    val code: String

    data class Keyword(val error: NameError) : BlockProblem {
        override val code get() = "keyword_${error.code}"
    }
    data object TitleMissing : BlockProblem {
        override val code = "title_missing"
    }
    data object TitleTooLong : BlockProblem {
        override val code = "title_too_long"
    }
    /** 내 블록에 같은 키워드·타이틀이 있어 "타이틀 바꾸기"를 고름. 작성 화면만 쓴다. */
    data object TitleTaken : BlockProblem {
        override val code = "title_taken"
    }
    data class Key(val key: String, val error: NameError) : BlockProblem {
        override val code get() = "key_${error.code}"
    }
    data class UnknownType(val key: String, val label: String) : BlockProblem {
        override val code = "unknown_type"
    }
    data class Value(val key: String, val error: ValueError) : BlockProblem {
        override val code get() = error.code
    }
    data object TooManyKeys : BlockProblem {
        override val code = "too_many_keys"
    }

    /** 상위 자료형 칸이 둘 이상. */
    data object TooManyParents : BlockProblem {
        override val code = "parent_many"
    }
}
