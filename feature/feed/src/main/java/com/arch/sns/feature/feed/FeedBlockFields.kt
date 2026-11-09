package com.arch.sns.feature.feed

import com.arch.sns.core.domain.model.Field
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue

fun WineCopy.toBlockFields(): List<Field> = buildList {
    rows.forEach { row ->
        add(Field(row.label, FieldType.Text, FieldValue.Text(row.value)))
    }
    val scoreValue = score.filter { it.isDigit() || it == '.' }.toDoubleOrNull()
    if (scoreValue != null) {
        add(Field("점수", FieldType.Score(5), FieldValue.Score(scoreValue)))
    }
    senses.forEach { sense ->
        add(Field(sense.label, FieldType.Items, FieldValue.Items(sense.tags)))
    }
}

fun ObjectCopy.toBlockFields(): List<Field> = buildList {
    cards.forEach { card ->
        add(Field(card.label, FieldType.Text, FieldValue.Text("${card.value} · ${card.detail}")))
    }
    if (tags.isNotEmpty()) {
        add(Field(materialLabel, FieldType.Items, FieldValue.Items(tags)))
    }
}

fun RitualCopy.toBlockFields(): List<Field> = buildList {
    if (tags.isNotEmpty()) {
        add(Field(sensesLabel, FieldType.Items, FieldValue.Items(tags)))
    }
    metrics.forEach { metric ->
        add(Field(metric.label, FieldType.Text, FieldValue.Text(metric.value)))
    }
}

fun String.asKeyword(): String = trim().removePrefix("@")
