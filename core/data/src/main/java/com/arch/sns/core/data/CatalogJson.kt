package com.arch.sns.core.data

import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.LinkBlock
import com.arch.sns.core.model.Note
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteFrame
import com.arch.sns.core.model.User
import com.arch.sns.core.model.Visibility
import java.time.Instant
import java.time.temporal.ChronoUnit

internal data class CatalogFile(
    val curators: List<User>,
    val forms: List<CatalogForm>,
    val links: List<LinkBlock>,
    val opening: List<CatalogDraft>,
    val notes: List<CatalogNote>,
    val people: List<User>,
    val posts: List<CatalogPost>,
    val comments: List<CatalogComment>,
    val likes: Set<Pair<String, String>>,
    val follows: Set<Pair<String, String>>,
)

internal data class CatalogForm(
    val keyword: String,
    val fields: List<FieldForm>,
)

internal sealed interface CatalogDraft {
    data class Photo(val id: String, val photoKey: String) : CatalogDraft

    data class Block(val id: String, val keyword: String) : CatalogDraft
}

internal data class CatalogNote(
    val id: String,
    val authorId: String,
    val title: String,
    val body: String,
    val visibility: Visibility,
    val rank: Int,
    val ago: String,
    val frames: List<NoteFrame>,
    val blocks: List<NoteBlock>,
) {
    fun at(now: Instant) = Note(
        id = id,
        authorId = authorId,
        title = title,
        body = body,
        visibility = visibility,
        rank = rank,
        createdAt = ago.from(now),
        frames = frames,
        blocks = blocks,
    )
}

internal data class CatalogPost(
    val id: String,
    val authorId: String,
    val body: String,
    val ago: String,
    val tags: List<String>,
) {
    fun at(now: Instant) = StoredPost(
        id = id,
        authorId = authorId,
        body = body,
        createdAt = ago.from(now),
        tags = tags,
    )
}

internal data class CatalogComment(
    val id: String,
    val postId: String,
    val authorId: String,
    val body: String,
    val ago: String,
) {
    fun at(now: Instant) = StoredComment(
        id = id,
        postId = postId,
        authorId = authorId,
        body = body,
        createdAt = ago.from(now),
    )
}

internal object CatalogJson {
    private val parsed: CatalogFile by lazy { decode(read()) }

    fun file(): CatalogFile = parsed

    private fun read(): String =
        checkNotNull(CatalogJson::class.java.classLoader?.getResourceAsStream("catalog/local.json")) {
            "catalog/local.json"
        }.bufferedReader().use { it.readText() }

    private fun decode(text: String): CatalogFile {
        val root = Json.parse(text).asObj()
        return CatalogFile(
            curators = root.objects("curators").map { it.user() },
            forms = root.objects("forms").map { form ->
                CatalogForm(form.str("keyword"), form.objects("fields").map { it.fieldForm() })
            },
            links = root.objects("links").map { link ->
                LinkBlock(link.str("id"), link.str("keyword"), link.str("name"))
            },
            opening = root.objects("openingDraft").map { frame ->
                when (frame.str("type")) {
                    "photo" -> CatalogDraft.Photo(frame.str("id"), frame.str("photoKey"))
                    else -> CatalogDraft.Block(frame.str("id"), frame.str("keyword"))
                }
            },
            notes = root.objects("notes").map { note ->
                CatalogNote(
                    id = note.str("id"),
                    authorId = note.str("authorId"),
                    title = note.str("title"),
                    body = note.str("body"),
                    visibility = note.visibility(),
                    rank = note.int("rank"),
                    ago = note.str("ago"),
                    frames = note.objects("frames").map { frame ->
                        NoteFrame(
                            id = frame.str("id"),
                            photoKey = frame.optStr("photoKey"),
                            blockId = frame.optStr("blockId"),
                        )
                    },
                    blocks = note.objects("blocks").map { it.block() },
                )
            },
            people = root.objects("people").map { it.user() },
            posts = root.objects("posts").map { post ->
                CatalogPost(
                    id = post.str("id"),
                    authorId = post.str("authorId"),
                    body = post.str("body"),
                    ago = post.str("ago"),
                    tags = post.strings("tags"),
                )
            },
            comments = root.objects("comments").map { comment ->
                CatalogComment(
                    id = comment.str("id"),
                    postId = comment.str("postId"),
                    authorId = comment.str("authorId"),
                    body = comment.str("body"),
                    ago = comment.str("ago"),
                )
            },
            likes = root.objects("likes").map { it.str("userId") to it.str("postId") }.toSet(),
            follows = root.objects("follows").map { it.str("userId") to it.str("targetId") }.toSet(),
        )
    }
}

private fun Obj.user() = User(str("id"), str("handle"), str("name"), str("bio"))

private fun Obj.block() = NoteBlock(
    id = str("id"),
    keyword = str("keyword"),
    fields = objects("fields").map { field ->
        FilledField(field.fieldForm(), field.optStr("value").orEmpty())
    },
    visibility = visibility(),
    title = optStr("title").orEmpty(),
)

private fun Obj.fieldForm() = FieldForm(
    key = str("key"),
    kind = FieldKind.valueOf(str("kind")),
    scoreMax = optInt("scoreMax"),
    rows = optInt("rows"),
    cols = optInt("cols"),
    unit = optStr("unit"),
    tableKeys = if (this["tableKeys"] is List<*>) strings("tableKeys") else emptyList(),
)

private fun Obj.visibility(): Visibility =
    Visibility.entries.find { it.name.equals(optStr("visibility"), ignoreCase = true) } ?: Visibility.Public

private fun String.from(now: Instant): Instant {
    val amount = dropLast(1).toLong()
    val unit = when (last()) {
        'm' -> ChronoUnit.MINUTES
        'h' -> ChronoUnit.HOURS
        'd' -> ChronoUnit.DAYS
        else -> error(this)
    }
    return now.minus(amount, unit)
}

private typealias Obj = Map<String, Any?>

private fun Any?.asObj(): Obj = this as Obj

private fun Obj.str(key: String): String = this[key] as String

private fun Obj.optStr(key: String): String? = this[key] as String?

private fun Obj.int(key: String): Int = (this[key] as Number).toInt()

private fun Obj.optInt(key: String): Int? = (this[key] as Number?)?.toInt()

private fun Obj.objects(key: String): List<Obj> = (this[key] as List<*>).map { it as Obj }

private fun Obj.strings(key: String): List<String> =
    (this[key] as List<*>?)?.map { it as String } ?: emptyList()

internal object Json {
    fun parse(text: String): Any? = Reader(text).parse()

    private class Reader(private val text: String) {
        private var index = 0

        fun parse(): Any? {
            val value = value()
            skip()
            check(index == text.length)
            return value
        }

        private fun value(): Any? {
            skip()
            return when (val char = text[index]) {
                '{' -> objectValue()
                '[' -> arrayValue()
                '"' -> stringValue()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> number(char)
            }
        }

        private fun objectValue(): Obj {
            index++
            val fields = linkedMapOf<String, Any?>()
            skip()
            if (text[index] == '}') {
                index++
                return fields
            }
            while (true) {
                skip()
                val key = stringValue()
                skip()
                check(text[index] == ':')
                index++
                fields[key] = value()
                skip()
                when (text[index]) {
                    ',' -> index++
                    '}' -> {
                        index++
                        return fields
                    }
                    else -> error("object")
                }
            }
        }

        private fun arrayValue(): List<Any?> {
            index++
            val items = mutableListOf<Any?>()
            skip()
            if (text[index] == ']') {
                index++
                return items
            }
            while (true) {
                items += value()
                skip()
                when (text[index]) {
                    ',' -> index++
                    ']' -> {
                        index++
                        return items
                    }
                    else -> error("array")
                }
            }
        }

        private fun stringValue(): String {
            check(text[index] == '"')
            index++
            val out = StringBuilder()
            while (true) {
                val char = text[index++]
                when (char) {
                    '"' -> return out.toString()
                    '\\' -> out.append(
                        when (val escaped = text[index++]) {
                            '"' -> '"'
                            '\\' -> '\\'
                            '/' -> '/'
                            'n' -> '\n'
                            't' -> '\t'
                            'r' -> '\r'
                            else -> escaped
                        },
                    )
                    else -> out.append(char)
                }
            }
        }

        private fun literal(token: String, value: Any?): Any? {
            check(text.startsWith(token, index))
            index += token.length
            return value
        }

        private fun number(first: Char): Long {
            val start = index
            if (first == '-') index++
            while (index < text.length && text[index].isDigit()) index++
            return text.substring(start, index).toLong()
        }

        private fun skip() {
            while (index < text.length && text[index].isWhitespace()) index++
        }
    }
}
