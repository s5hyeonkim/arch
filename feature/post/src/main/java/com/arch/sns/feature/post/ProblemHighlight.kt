package com.arch.sns.feature.post

import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.grammar.Segment
import com.arch.sns.core.domain.rules.BlockProblem

/** 틀린 칸의 키 이름. 블록 편집기 하이라이트용. */
fun problemKeys(problems: List<BlockProblem>): Set<String> = buildSet {
    for (p in problems) {
        when (p) {
            is BlockProblem.Key -> add(p.key)
            is BlockProblem.UnknownType -> add(p.key)
            is BlockProblem.Value -> add(p.key)
            else -> Unit
        }
    }
}

/** 키 이름이나 자료형이 문제인 칸(키 쪽만 빨갛게). */
fun keyNameProblemKeys(problems: List<BlockProblem>): Set<String> = buildSet {
    for (p in problems) {
        when (p) {
            is BlockProblem.Key -> add(p.key)
            is BlockProblem.UnknownType -> add(p.key)
            else -> Unit
        }
    }
}

/** 값이 문제인 칸(값 칸만 빨갛게). */
fun valueProblemKeys(problems: List<BlockProblem>): Set<String> =
    problems.filterIsInstance<BlockProblem.Value>().mapTo(HashSet()) { it.key }

fun hasTitleProblem(problems: List<BlockProblem>): Boolean =
    problems.any {
        it is BlockProblem.TitleMissing || it is BlockProblem.TitleTooLong || it is BlockProblem.TitleTaken
    }

/** 본문에서 문제가 난 줄(0-based). 인라인 편집기용. */
fun problemLineIndexes(body: String, problems: List<BlockProblem>): Set<Int> {
    if (problems.isEmpty() || body.isEmpty()) return emptySet()
    val keys = problemKeys(problems)
    val titleBad = hasTitleProblem(problems) || problems.any { it is BlockProblem.Keyword }
    val lines = body.split('\n')
    val hit = linkedSetOf<Int>()
    for (seg in Grammar.parse(body)) {
        if (seg !is Segment.Block) continue
        if (titleBad) hit += seg.startLine
        for (line in (seg.startLine + 1) until seg.endLine.coerceAtMost(lines.size)) {
            val trimmed = lines[line].trimStart()
            if (!trimmed.startsWith("#")) continue
            val key = trimmed.drop(1).takeWhile { it != ':' && !it.isWhitespace() }
            if (key in keys) hit += line
        }
    }
    if (hit.isEmpty() && keys.isNotEmpty()) {
        lines.forEachIndexed { i, line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("#")) {
                val key = trimmed.drop(1).takeWhile { it != ':' && !it.isWhitespace() }
                if (key in keys) hit += i
            }
        }
    }
    return hit
}
