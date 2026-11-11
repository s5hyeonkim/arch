package com.arch.sns.core.domain.model

/** 통화. minorDigits는 소수 자리 수(원·엔은 정수). */
enum class CurrencyCode(val label: String, val minorDigits: Int) {
    KRW("원", 0),
    JPY("엔", 0),
    USD("달러", 2),
    EUR("유로", 2),
    CNY("위안", 2);

    companion object {
        fun fromLabel(label: String): CurrencyCode? = entries.firstOrNull { it.label == label }
    }
}

/** 칸의 자료형. 괄호 안의 크기까지 타입에 담는다. `#키:URL`은 주소다. */
sealed interface FieldType {
    /** 화면과 문법에 쓰는 이름. 예: 점수(5), 통화(원), 테이블(2*4) */
    val label: String

    /** 검색 문서의 필드 꼬리표. 예: v.도수.pct, v.가격.money_KRW */
    val indexTag: String

    data object Text : FieldType {
        override val label = "텍스트"
        override val indexTag = "text"
    }

    data object Link : FieldType {
        override val label = "URL"
        override val indexTag = "url"
    }

    data object Items : FieldType {
        override val label = "리스트"
        override val indexTag = "items"
    }

    data object Percent : FieldType {
        override val label = "백분율"
        override val indexTag = "pct"
    }

    data object Number : FieldType {
        override val label = "숫자"
        override val indexTag = "num"
    }

    data class Score(val max: Int) : FieldType {
        init {
            require(max > 0) { "만점은 1 이상이어야 합니다" }
        }
        override val label get() = "점수($max)"
        override val indexTag get() = "score$max"
    }

    data class Currency(val code: CurrencyCode) : FieldType {
        override val label get() = "통화(${code.label})"
        override val indexTag get() = "money_${code.name}"
    }

    /** rows 또는 cols 중 하나는 2. 2×n은 가로(위 키, 아래 값), n×2는 세로(왼쪽 키, 오른쪽 값). */
    data class Table(val rows: Int, val cols: Int) : FieldType {
        init {
            require(rows >= 2 && cols >= 2 && (rows == 2 || cols == 2)) { "테이블은 행이나 열 중 하나가 2여야 합니다" }
        }
        val pairCount: Int get() = rows * cols / 2
        override val label get() = "테이블($rows*$cols)"
        override val indexTag = "pairs"
    }

    /** 지도 위의 한 곳. 카카오 장소 검색에서 고르면 확인된 장소(명세 "장소 자료형", 2026-11-05). */
    data object Place : FieldType {
        override val label = "장소"
        override val indexTag = "place"
    }

    /** 기간(2026-11-11, 예전 이름 날짜). 값은 `YYYY/MM/DD`(하루) 또는 `YYYY/MM/DD~YYYY/MM/DD`. 문법에서는 `기간`, 예전 `날짜`도 읽는다. */
    data object Date : FieldType {
        override val label = "기간"
        override val indexTag = "date"
    }

    /** 다른 블록 하나를 가리킴(명세 "블록 자료형", 2026-11-06). */
    data object BlockRef : FieldType {
        override val label = "기록"
        override val indexTag = "block"
    }

    /**
     * 이 블록이 속한 부모 블록 하나(명세 "상위", 2026-11-09).
     * 값은 [FieldValue.BlockRef]와 같고, 한 블록에 이 자료형 칸은 하나만.
     * 인라인: `#여행:상위 @여행 스코틀랜드`(2026-11-10).
     */
    data object Parent : FieldType {
        override val label = "상위"
        override val indexTag = "parent"
    }

    companion object {
        private val sized = Regex("""^(점수|통화|테이블)\((.+)\)$""")
        private val grid = Regex("""^(\d+)\s*\*\s*(\d+)$""")

        /** 문법의 자료형 이름을 읽는다. 모르는 이름이거나 크기가 틀리면 null. */
        fun parse(label: String): FieldType? {
            val name = label.trim()
            if (name.equals("URL", ignoreCase = true) || name == "링크") return Link
            when (name) {
                "텍스트" -> return Text
                "리스트" -> return Items
                "백분율" -> return Percent
                "숫자" -> return Number
                "장소" -> return Place
                "기간", "날짜" -> return Date
                "기록", "블록" -> return BlockRef
                "상위" -> return Parent
            }
            val match = sized.matchEntire(label.trim()) ?: return null
            val (kind, size) = match.destructured
            return when (kind) {
                "점수" -> size.trim().toIntOrNull()?.takeIf { it > 0 }?.let { Score(it) }
                "통화" -> CurrencyCode.fromLabel(size.trim())?.let { Currency(it) }
                "테이블" -> grid.matchEntire(size.trim())?.let {
                    val rows = it.groupValues[1].toInt()
                    val cols = it.groupValues[2].toInt()
                    if (rows >= 2 && cols >= 2 && (rows == 2 || cols == 2)) Table(rows, cols) else null
                }
                else -> null
            }
        }
    }
}
