package com.arch.sns.core.testing

import java.io.File

/**
 * 저장소 루트의 spec-cases/ 를 읽는다. 서버 함수 테스트도 같은 파일을 쓴다.
 * 테스트 작업 폴더(모듈 폴더)에서 위로 올라가며 찾는다.
 */
object SpecCases {
    private val root: File by lazy {
        generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
            .map { File(it, "spec-cases") }
            .firstOrNull { it.isDirectory }
            ?: error("spec-cases 폴더를 찾지 못했습니다")
    }

    /** 파일의 "cases" 배열. 각 사례는 Map<String, Any?> */
    @Suppress("UNCHECKED_CAST")
    fun load(path: String): List<Map<String, Any?>> {
        val doc = Json.parse(File(root, path).readText()) as Map<String, Any?>
        return doc["cases"] as List<Map<String, Any?>>
    }
}

/** 테스트용 작은 JSON 읽개. 객체→Map, 배열→List, 수→Double. */
object Json {
    fun parse(text: String): Any? = Reader(text).run { value().also { skip(); check(i == s.length) { "JSON 끝에 남은 글자" } } }

    private class Reader(val s: String) {
        var i = 0

        fun skip() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        fun value(): Any? {
            skip()
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) num() else error("JSON 오류: $i 위치의 '$c'")
            }
        }

        fun obj(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            i++
            skip()
            if (s[i] == '}') return map.also { i++ }
            while (true) {
                skip()
                val key = str()
                skip()
                check(s[i++] == ':')
                map[key] = value()
                skip()
                if (s[i++] == '}') return map
            }
        }

        fun arr(): List<Any?> {
            val list = mutableListOf<Any?>()
            i++
            skip()
            if (s[i] == ']') return list.also { i++ }
            while (true) {
                list += value()
                skip()
                if (s[i++] == ']') return list
            }
        }

        fun str(): String {
            check(s[i++] == '"')
            val out = StringBuilder()
            while (true) {
                val c = s[i++]
                when (c) {
                    '"' -> return out.toString()
                    '\\' -> when (val e = s[i++]) {
                        'n' -> out.append('\n')
                        't' -> out.append('\t')
                        'u' -> out.append(s.substring(i, i + 4).toInt(16).toChar()).also { i += 4 }
                        else -> out.append(e)
                    }
                    else -> out.append(c)
                }
            }
        }

        fun num(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "-+.eE")) i++
            return s.substring(start, i).toDouble()
        }

        fun lit(word: String, v: Any?): Any? {
            check(s.startsWith(word, i))
            i += word.length
            return v
        }
    }
}
