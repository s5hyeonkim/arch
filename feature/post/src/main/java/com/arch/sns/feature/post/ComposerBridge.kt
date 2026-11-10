package com.arch.sns.feature.post

import com.arch.sns.core.domain.composer.ComposerSource
import com.arch.sns.core.domain.composer.ComposerState
import com.arch.sns.core.domain.composer.DraftFrame as DomainFrame
import com.arch.sns.core.domain.composer.EditingBlock
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.Template
import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.model.UserId
import com.arch.sns.core.domain.model.Visibility as DomainVisibility
import com.arch.sns.core.domain.rules.RawField
import com.arch.sns.core.model.ClosedInlineBlock
import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Visibility

fun NoteDraft.toComposerState(
    links: List<Pair<String, String>> = emptyList(),
    forms: List<CuratorForm> = emptyList(),
    source: ComposerSource = ComposerSource.New,
): ComposerState = ComposerState(
    source = source,
    title = title,
    body = body,
    visibility = if (visibility == Visibility.Public) DomainVisibility.Public else DomainVisibility.Private,
    frames = frames.map { it.toDomain(links) },
    templates = forms.map { it.toTemplate() },
    places = places.associate { ref ->
        ref.name to com.arch.sns.core.domain.model.FieldValue.Place(
            ref.name, ref.kakaoId, ref.address.ifBlank { null }, ref.area.ifBlank { null }, ref.x, ref.y, ref.category.ifBlank { null },
        )
    },
)

fun ComposerState.toNoteDraft(): NoteDraft = NoteDraft(
    title = title,
    body = body,
    visibility = if (visibility == DomainVisibility.Public) Visibility.Public else Visibility.Private,
    frames = frames.map { it.toModel() },
    places = places.values.mapNotNull { p ->
        p.kakaoId?.let {
            com.arch.sns.core.model.PlaceRef(p.name, it, p.address.orEmpty(), p.area.orEmpty(), p.x, p.y, p.category.orEmpty())
        }
    },
)

fun EditingBlock.toClosed(body: String): ClosedInlineBlock = ClosedInlineBlock(
    keyword = keyword,
    title = title,
    fields = fields.map { it.toFilled() },
    body = body,
)

fun CuratorForm.toTemplate(): Template = Template(
    ownerId = UserId(ownerId),
    keyword = keyword,
    fields = fields.map { TemplateField(it.key, it.toFieldType(), it.tableKeys) },
)

fun List<DomainFrame>.toModelFrames(): List<DraftFrame> = map { it.toModel() }

fun ComposerState.publishedLinkPairs(): List<Pair<String, String>> =
    bodyLinks.map { it.id to it.keyword }

private fun DraftFrame.toDomain(links: List<Pair<String, String>>): DomainFrame = when (this) {
    is DraftFrame.Photo -> DomainFrame.Photo(id, photoKey, caption = caption)
    is DraftFrame.Block -> {
        if (linked) {
            DomainFrame.LinkedBlock(id, keyword, title, fields.map { it.toRaw() }, blockId = id)
        } else {
            DomainFrame.PublishedBlock(id, keyword, title, fields.map { it.toRaw() })
        }
    }
}

private fun DomainFrame.toModel(): DraftFrame = when (this) {
    is DomainFrame.Photo -> DraftFrame.Photo(id, storagePath, caption)
    is DomainFrame.PublishedBlock -> DraftFrame.Block(
        id = id,
        keyword = keyword,
        fields = fields.map { it.toFilled() },
        title = title,
        linked = false,
    )
    is DomainFrame.LinkedBlock -> DraftFrame.Block(
        id = id,
        keyword = keyword,
        fields = fields.map { it.toFilled() },
        title = title,
        linked = true,
    )
}

private fun FilledField.toRaw(): RawField = RawField(form.key, form.typeLabel, value)

fun RawField.toFilled(): FilledField {
    val type = FieldType.parse(typeLabel.orEmpty()) ?: FieldType.Text
    return FilledField(type.toFieldForm(key), raw)
}

private fun FieldForm.toFieldType(): FieldType = when (kind) {
    FieldKind.Text -> FieldType.Text
    FieldKind.List -> FieldType.Items
    FieldKind.Percent -> FieldType.Percent
    FieldKind.Number -> FieldType.Number
    FieldKind.Score -> FieldType.Score(scoreMax ?: 5)
    FieldKind.Currency -> FieldType.Currency(
        com.arch.sns.core.domain.model.CurrencyCode.fromLabel(unit.orEmpty())
            ?: com.arch.sns.core.domain.model.CurrencyCode.KRW,
    )
    FieldKind.Table -> FieldType.Table(rows ?: 2, cols ?: 4)
    FieldKind.Place -> FieldType.Place
    FieldKind.BlockRef -> FieldType.BlockRef
    FieldKind.Date -> FieldType.Date
    FieldKind.Link -> FieldType.Link
}

private fun FieldType.toFieldForm(key: String): FieldForm = when (this) {
    FieldType.Text -> FieldForm(key, FieldKind.Text)
    FieldType.Link -> FieldForm(key, FieldKind.Link)
    FieldType.Items -> FieldForm(key, FieldKind.List)
    FieldType.Percent -> FieldForm(key, FieldKind.Percent)
    FieldType.Number -> FieldForm(key, FieldKind.Number)
    is FieldType.Score -> FieldForm(key, FieldKind.Score, scoreMax = max)
    is FieldType.Currency -> FieldForm(key, FieldKind.Currency, unit = code.label)
    is FieldType.Table -> FieldForm(key, FieldKind.Table, rows = rows, cols = cols)
    FieldType.Place -> FieldForm(key, FieldKind.Place)
    FieldType.BlockRef -> FieldForm(key, FieldKind.BlockRef)
    FieldType.Date -> FieldForm(key, FieldKind.Date)
}
