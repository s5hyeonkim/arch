package com.arch.sns.core.data

import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.FieldForm

class CuratorForms(
    private val ownerId: String,
    seed: List<CuratorForm>,
) {
    private val forms = seed.toMutableList()

    fun all(): List<CuratorForm> = forms.toList()

    fun save(keyword: String, fields: List<FieldForm>) {
        val form = CuratorForm(ownerId, keyword, fields)
        val index = forms.indexOfFirst { it.keyword == keyword }
        if (index >= 0) forms[index] = form else forms += form
    }

    fun absorb(keyword: String, fields: List<FieldForm>) {
        val current = forms.find { it.keyword == keyword }
        if (current == null) {
            save(keyword, fields)
            return
        }
        val extra = fields.filter { field -> current.fields.none { it.key == field.key } }
        if (extra.isNotEmpty()) save(keyword, current.fields + extra)
    }
}

object CuratorFormStore {
    private val byOwner = mutableMapOf<String, CuratorForms>()

    fun get(ownerId: String): CuratorForms =
        byOwner.getOrPut(ownerId) { CuratorForms(ownerId, LocalCatalog.forms(ownerId)) }
}
