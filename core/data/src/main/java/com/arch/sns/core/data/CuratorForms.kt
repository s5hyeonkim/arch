package com.arch.sns.core.data

import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.FieldForm

class CuratorForms(
    private val ownerId: String,
    seed: List<CuratorForm>,
) {
    private val forms = seed.toMutableList()

    /** 바뀔 때마다 부른다(저장용). [CuratorFormStore.bind]가 단다. */
    var onChange: ((List<CuratorForm>) -> Unit)? = null

    private fun changed() {
        onChange?.invoke(all())
    }

    fun all(): List<CuratorForm> = synchronized(forms) { forms.toList() }

    /** 저장소에서 읽어 온 목록으로 통째로 바꾼다. 저장은 다시 하지 않는다. */
    fun replaceAll(next: List<CuratorForm>) {
        synchronized(forms) {
            forms.clear()
            forms += next
        }
    }

    fun save(keyword: String, fields: List<FieldForm>) {
        val form = CuratorForm(ownerId, keyword, fields)
        synchronized(forms) {
            val index = forms.indexOfFirst { it.keyword == keyword }
            if (index >= 0) forms[index] = form else forms += form
        }
        changed()
    }

    fun absorb(keyword: String, fields: List<FieldForm>) {
        val current = forms.find { it.keyword == keyword }
        if (current == null) {
            save(keyword, fields)
            return
        }
        val extra = fields.filter { field -> current.fields.none { it.key == field.key } }
        // 이미 있는 테이블 칸은 가장 최근 블록의 표 키로 바꾼다.
        val updated = current.fields.map { old ->
            val latest = fields.find { it.key == old.key && it.tableKeys.isNotEmpty() }
            if (latest != null && latest.tableKeys != old.tableKeys) old.copy(tableKeys = latest.tableKeys) else old
        }
        if (extra.isNotEmpty() || updated != current.fields) save(keyword, updated + extra)
    }

    fun remove(keyword: String) {
        val removed = synchronized(forms) { forms.removeAll { it.keyword == keyword } }
        if (removed) changed()
    }

    fun rename(from: String, to: String): Boolean {
        val next = to.trim()
        if (next.isEmpty() || from == next) return false
        if (forms.any { it.keyword == next }) return false
        val index = forms.indexOfFirst { it.keyword == from }
        if (index < 0) return false
        forms[index] = forms[index].copy(keyword = next)
        changed()
        return true
    }
}

object CuratorFormStore {
    private val byOwner = mutableMapOf<String, CuratorForms>()

    /** 로그인한 사람의 양식. 양식은 늘 "내 것"이라, 묶인 뒤에는 누가 묻든 이것을 준다. */
    @Volatile
    private var bound: CuratorForms? = null

    fun get(ownerId: String): CuratorForms =
        bound ?: synchronized(byOwner) {
            byOwner.getOrPut(ownerId) { CuratorForms(ownerId, LocalCatalog.forms(ownerId)) }
        }

    /**
     * 앱을 켤 때 한 번. [saved]가 있으면(껐다 켬) 그것으로, 없으면(처음) 예시 양식으로 시작하고,
     * 바뀔 때마다 [onChange]로 저장한다(2026-11-05, 명세: 양식은 내 것이라 남아야 한다).
     */
    fun bind(ownerId: String, saved: List<CuratorForm>?, onChange: (List<CuratorForm>) -> Unit): CuratorForms {
        val forms = CuratorForms(ownerId, saved ?: LocalCatalog.forms(ownerId))
        forms.onChange = onChange
        synchronized(byOwner) { byOwner[ownerId] = forms }
        bound = forms
        return forms
    }
}
