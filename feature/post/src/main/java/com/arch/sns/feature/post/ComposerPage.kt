package com.arch.sns.feature.post

import android.content.res.AssetManager
import org.json.JSONArray
import org.json.JSONObject

data class ComposerPage(
    val title: String,
    val body: String,
    val block: ComposerBlock,
    val inline: ComposerInline,
    val archive: List<ComposerArchive>,
)

data class ComposerBlock(
    val keyword: String,
    val name: String,
    val draftLabel: String,
    val draftValue: String,
    val fields: List<ComposerField>,
)

sealed interface ComposerField {
    data class Text(
        val label: String,
        val type: String,
        val value: String,
        val large: Boolean,
        val emphasized: Boolean,
    ) : ComposerField

    data class Affix(
        val label: String,
        val type: String,
        val value: String,
        val prefix: String?,
        val suffix: String?,
    ) : ComposerField

    data class Items(
        val label: String,
        val type: String,
        val items: List<ComposerChip>,
    ) : ComposerField

    data class Table(
        val label: String,
        val type: String,
        val cells: List<ComposerCell>,
    ) : ComposerField
}

data class ComposerChip(
    val label: String,
    val strong: Boolean,
)

data class ComposerCell(
    val label: String,
    val value: String,
)

data class ComposerInline(
    val keyword: String,
    val title: String,
    val rows: List<ComposerInlineRow>,
    val searchKeyword: String,
    val searchQuery: String,
)

data class ComposerInlineRow(
    val key: String,
    val kind: String,
    val value: String,
)

data class ComposerArchive(
    val mark: String,
    val tag: String,
    val title: String,
    val caption: String,
    val whenLabel: String,
    val selected: Boolean,
)

object ComposerJson {
    fun load(assets: AssetManager): ComposerPage =
        decode(assets.open("composer/opening.json").bufferedReader().use { it.readText() })

    fun decode(text: String): ComposerPage {
        val root = JSONObject(text)
        val block = root.getJSONObject("block")
        val inline = root.getJSONObject("inline")
        return ComposerPage(
            title = root.getString("title"),
            body = root.getString("body"),
            block = ComposerBlock(
                keyword = block.getString("keyword"),
                name = block.getString("name"),
                draftLabel = block.getString("draftLabel"),
                draftValue = block.getString("draftValue"),
                fields = block.getJSONArray("fields").objects { field ->
                    when (field.getString("kind")) {
                        "affix" -> ComposerField.Affix(
                            label = field.getString("label"),
                            type = field.getString("type"),
                            value = field.getString("value"),
                            prefix = field.optionalString("prefix"),
                            suffix = field.optionalString("suffix"),
                        )
                        "items" -> ComposerField.Items(
                            label = field.getString("label"),
                            type = field.getString("type"),
                            items = field.getJSONArray("items").objects { chip ->
                                ComposerChip(chip.getString("label"), chip.optBoolean("strong"))
                            },
                        )
                        "table" -> ComposerField.Table(
                            label = field.getString("label"),
                            type = field.getString("type"),
                            cells = field.getJSONArray("cells").objects { cell ->
                                ComposerCell(cell.getString("label"), cell.getString("value"))
                            },
                        )
                        else -> ComposerField.Text(
                            label = field.getString("label"),
                            type = field.getString("type"),
                            value = field.getString("value"),
                            large = field.optBoolean("large"),
                            emphasized = field.optBoolean("emphasized"),
                        )
                    }
                },
            ),
            inline = ComposerInline(
                keyword = inline.getString("keyword"),
                title = inline.getString("title"),
                rows = inline.getJSONArray("rows").objects { row ->
                    ComposerInlineRow(row.getString("key"), row.getString("kind"), row.getString("value"))
                },
                searchKeyword = inline.getString("searchKeyword"),
                searchQuery = inline.getString("searchQuery"),
            ),
            archive = root.getJSONArray("archive").objects { item ->
                ComposerArchive(
                    mark = item.getString("mark"),
                    tag = item.getString("tag"),
                    title = item.getString("title"),
                    caption = item.getString("caption"),
                    whenLabel = item.getString("when"),
                    selected = item.optBoolean("selected"),
                )
            },
        )
    }
}

private inline fun <T> JSONArray.objects(read: (JSONObject) -> T): List<T> =
    List(length()) { index -> read(getJSONObject(index)) }

private fun JSONObject.optionalString(name: String): String? =
    if (!has(name) || isNull(name)) null else getString(name)
