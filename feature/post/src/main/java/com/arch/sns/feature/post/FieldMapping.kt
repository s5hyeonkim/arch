package com.arch.sns.feature.post

import com.arch.sns.core.ui.placeValue
import com.arch.sns.core.ui.blockRefValue
import com.arch.sns.core.domain.model.Field
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.rules.Values
import com.arch.sns.core.domain.rules.ValueResult
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.NoteBlock

fun NoteBlock.toDomainFields(): List<Field> = fields.map { it.toDomainField() }

fun FilledField.toDomainField(): Field {
    val type = FieldType.parse(form.typeLabel) ?: FieldType.Text
    val parsed = Values.parse(type, value)
    val fieldValue = when (parsed) {
        is ValueResult.Ok -> parsed.value
        is ValueResult.Error -> if (value.isBlank()) FieldValue.Empty else FieldValue.Text(value)
    }
    // 장소는 고른 장소(주소·동네·카카오 id)를 붙인다.
    val withPlace = when (fieldValue) {
        is FieldValue.Place -> placeValue() ?: fieldValue
        // 블록 자료형은 가리킨 블록(id)을 붙인다.
        is FieldValue.BlockRef -> blockRefValue() ?: fieldValue
        else -> fieldValue
    }
    return Field(key = form.key, type = type, value = withPlace)
}
