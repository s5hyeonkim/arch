package com.arch.sns.feature.post

import com.arch.sns.core.model.FieldKind

/** 기록 모드 자료형 칩의 묶음(글자·숫자·화폐·리스트). */
internal enum class TypeGroup { List, Money, Number, Text }

internal fun FieldKind.toTypeGroup(): TypeGroup = when (this) {
    FieldKind.List, FieldKind.Table -> TypeGroup.List
    FieldKind.Currency -> TypeGroup.Money
    FieldKind.Number, FieldKind.Percent, FieldKind.Score -> TypeGroup.Number
    FieldKind.Text, FieldKind.Link, FieldKind.Place, FieldKind.BlockRef, FieldKind.Parent, FieldKind.Date -> TypeGroup.Text
}
