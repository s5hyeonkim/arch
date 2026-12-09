package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.GraphDepth
import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.GraphWriteResult
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.message
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/** 기록 편집·시간 바꾸기. [GraphViewModel]이 상태·repo를 넘긴다. */
internal class GraphEditSession(
    private val repo: GraphRepository,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<GraphUiState>,
    /** 저장을 기다리지 않고 닫을 때 고친 타이틀·칸을 먼저 보이기(2026-11-17). */
    private val preview: (String, String, List<Map<String, Any?>>) -> Unit = { _, _, _ -> },
    private val unpreview: (String) -> Unit = {},
) {
    /**
     * 기록 편집 시작(2026-11-19).
     * [blockId]가 없으면 focus → sheet 순. 상세에서 열면 **시트를 유지**해 취소·저장 뒤 상세로 돌아온다.
     */
    fun startEdit(
        upFirst: Boolean = false,
        full: Boolean = false,
        row: Int? = null,
        part: String? = null,
        blockId: String? = null,
    ) = state.update { s ->
        val id = blockId ?: s.focus ?: s.sheet ?: return@update s
        val b = s.graph.byId[id] ?: return@update s
        if (!s.canEdit(b)) return@update s.copy(
            toast = "편집 권한이 없어요",
        )
        var rows = rowsOf(b)
        if (rows.none { it.kind == "parent" }) rows = listOf(EditRow("", "parent")) + rows
        rows = withPlaceSlot(rows)
        val active = row ?: if (upFirst) rows.indexOfFirst { it.kind == "parent" } else null
        val status = PlanStatus.of(b)
        val sub = b.subtitle.orEmpty()
        val body = b.body.orEmpty()
        // 상세 시트에서 연 편집이면 시트를 남겨 둔다(같은 기록 회차 포함).
        val keepSheet = s.sheet != null && (
            s.sheet == id || s.graph.sameRecords(b).any { it.id == s.sheet }
        )
        s.copy(
            focus = id,
            sheet = if (keepSheet) s.sheet else null,
            sheetPage = if (keepSheet) s.sheetPage else false,
            sheetFromPeek = if (keepSheet) s.sheetFromPeek else false,
            edit = EditDraft(
                b.id, false, b.keyword, b.title, rows, active = active, part = part, full = full, openedAsFull = full,
                initial = b.title to rows,
                photos = b.photos.map { PhotoSlot(id = it, path = it) }, initialPhotos = b.photos,
                planStatus = status, subtitle = sub, initialPlanStatus = status, initialSubtitle = sub,
                body = body, initialBody = body,
            ),
        )
    }

    fun startNew(parentId: String? = null) = state.update { s ->
        if (s.edit != null) return@update s
        val parent = parentId?.let { s.graph.byId[it] }
        val keyword = parent?.let { p -> s.graph.children[p.id]?.firstOrNull()?.keyword ?: p.keyword }.orEmpty()
        val rows = if (parent != null) listOf(EditRow(parent.keyword, "parent", targets = listOf(parent.id))) else listOf(EditRow("", "parent"))
        val id = repo.newBlockId()
        val hist = if (s.focus != null) s.history + s.focus else s.history
        s.copy(focus = id, history = hist, sheet = null, edit = EditDraft(id, true, keyword, "", rows, planStatus = PlanStatus.Done))
    }

    fun setPlanStatus(status: PlanStatus) = updateEdit { it.copy(planStatus = status, error = null) }
    fun setBody(body: String) = updateEdit {
        it.copy(body = com.arch.sns.core.domain.graph.RecordBody.limit(body), error = null)
    }
    fun setSubtitle(subtitle: String) = updateEdit {
        it.copy(subtitle = subtitle.replace('\n', ' ').take(com.arch.sns.core.domain.graph.RecordSubtitle.MAX), error = null)
    }

    fun editKeyword(v: String) = updateEdit { it.copy(keyword = v.removePrefix("@"), error = null) }
    fun editTitle(v: String) = updateEdit { it.copy(title = v, error = null) }
    fun editKey(i: Int, v: String) = updateRow(i) { it.copy(key = v) }
    fun editText(i: Int, v: String) = updateRow(i) { it.copy(text = v) }
    fun editRow(i: Int, v: EditRow) = updateRow(i) { v }
    fun editKind(i: Int, kind: String) = updateEdit { d ->
        val row = d.rows.getOrNull(i) ?: return@updateEdit d
        if (row.isLink) return@updateEdit d
        val next = row.copy(kind = kind, original = null)
        val withKey = if (kind == "url" && row.kind != "url") {
            val used = d.rows.mapIndexedNotNull { j, r -> if (j == i) null else r.key }
            next.copy(key = com.arch.sns.core.domain.graph.FieldDefs.nextUrlKey(used))
        } else next
        d.copy(rows = d.rows.mapIndexed { j, r -> if (j == i) withKey else r }, error = null, errorKey = null)
    }

    /** 같은 기록이 여럿이면 자료형 바꾸기 확인(2026-11-18). */
    private fun askOrSetKind(i: Int, kind: String) {
        val s = state.value
        val d = s.edit ?: return
        val row = d.rows.getOrNull(i) ?: return
        if (row.isLink || row.kind == kind) return
        val key = row.key.trim()
        if (!d.isNew && key.isNotBlank()) {
            val b = s.graph.byId[d.blockId]
            val n = b?.let { s.graph.recordCount(it) } ?: 0
            if (n > 1) {
                updateEdit { it.copy(askRetypeKind = FormRetypeAsk(i, key, row.kind, kind, n)) }
                return
            }
        }
        editKind(i, kind)
    }

    fun setKeywordColor(keyword: String, index: Int) {
        GraphColors.assigned = GraphColors.assigned + (keyword to index)
        scope.launch { repo.setKeywordColor(keyword, index) }
    }

    fun askTime(id: String) = state.update { it.copy(editTime = id) }
    fun cancelTime() = state.update { it.copy(editTime = null) }
    fun saveTime(id: String, at: Long) {
        state.update { it.copy(editTime = null) }
        scope.launch {
            when (val r = repo.setRecordedAt(id, at)) {
                is GraphWriteResult.Ok -> state.update { it.copy(toast = "언제를 바꿨어요") }
                is GraphWriteResult.Err -> state.update { it.copy(alert = r.message()) }
            }
        }
    }

    val form: RecordForm = object : RecordForm {
        override fun setTitle(v: String) = editTitle(v)
        override fun setKeyword(v: String) = updateEdit { it.copy(keyword = v.trim().removePrefix("@"), error = null, errorKey = null) }
        override fun setRecordColor(keyword: String, title: String, index: Int?) = saveRecordColor(repo, scope, keyword, title, index)
        override fun setKey(i: Int, v: String) = editKey(i, v)
        override fun setText(i: Int, v: String) = editText(i, v)
        override fun setRow(i: Int, value: EditRow) = editRow(i, value)
        override fun setKind(i: Int, kind: String) = askOrSetKind(i, kind)
        override fun confirmRetypeKind() {
            val a = state.value.edit?.askRetypeKind ?: return
            updateEdit { it.copy(askRetypeKind = null) }
            editKind(a.index, a.toKind)
        }
        override fun dismissRetypeKind() = updateEdit { it.copy(askRetypeKind = null) }
        override fun setCode(i: Int, code: String) = updateRow(i) { it.copy(code = code) }
        override fun focus(i: Int?, part: String?) = focusRow(i, part)
        override fun addRow() = this@GraphEditSession.addRow("text")
        override fun appendRow(row: EditRow) = updateEdit { it.copy(rows = it.rows + row) }
        override fun addLink() = this@GraphEditSession.addRow("block")
        override fun removeRow(i: Int) = this@GraphEditSession.removeRow(i)
        override fun moveRow(from: Int, to: Int) = updateEdit { d ->
            d.copy(rows = com.arch.sns.core.domain.graph.ReorderDrop.move(d.rows, from, to), active = null)
        }
        override fun pick(i: Int, id: String) = pickTarget(i, id)
        override fun unpick(i: Int, id: String) = removeTarget(i, id)
        override fun setPlace(i: Int, value: EditRow) = updateEdit { it.copy(rows = fillFromPlace(it.rows, i, value), error = null, errorKey = null) }
        override fun addPhotos(locals: List<String>) {
            val d = state.value.edit ?: return
            val added = newPhotoSlots(d.photos, locals)
            if (added.isEmpty()) return
            updateEdit { it.copy(photos = it.photos + added, error = null, errorKey = null) }
            for (slot in added) scope.launch {
                val path = repo.uploadPhoto(d.blockId, slot.local!!)
                updateEdit { e -> e.copy(photos = e.photos.map { if (it.id == slot.id) it.copy(path = path, failed = path == null) else it }) }
            }
        }
        override fun removePhoto(id: String) = updateEdit { it.copy(photos = it.photos.filterNot { p -> p.id == id }, error = null, errorKey = null) }
        override fun makeCover(id: String) = updateEdit { it.copy(photos = coverFirst(it.photos, id)) }
        override fun openColor() = updateEdit { it.copy(colorOpen = !it.colorOpen) }
        override fun setNewColor(i: Int) {
            val d = state.value.edit ?: return
            setKeywordColor(d.keyword, i)
            updateEdit { it.copy(colorOpen = false) }
        }
    }

    fun focusRow(i: Int?, part: String? = null) = updateEdit { it.copy(active = i, part = part) }
    fun addRow(kind: String) = updateEdit { d ->
        if (kind == "parent" && d.rows.any { it.kind == "parent" }) return@updateEdit d.copy(active = d.rows.indexOfFirst { it.kind == "parent" })
        val rows = if (kind == "parent") listOf(EditRow("", "parent")) + d.rows else d.rows + EditRow("", kind)
        d.copy(rows = rows, active = if (kind == "parent") 0 else rows.lastIndex)
    }
    fun removeRow(i: Int) = updateEdit { d ->
        if (d.rows.getOrNull(i)?.let { it.kind == "parent" || it.isPlaceSlot } == true) d
        else d.copy(rows = d.rows.filterIndexed { j, _ -> j != i }, active = null)
    }
    fun pickTarget(i: Int, blockId: String) = updateRow(i) { r ->
        val target = state.value.graph.byId[blockId]
        val key = if (r.key.isBlank() && r.kind == "parent") target?.keyword.orEmpty() else r.key
        when {
            r.kind == "parent" -> r.copy(key = key, targets = listOf(blockId), text = "")
            r.targets.size >= 10 || blockId in r.targets -> r
            else -> r.copy(targets = r.targets + blockId, text = "")
        }
    }
    fun removeTarget(i: Int, blockId: String) = updateRow(i) { it.copy(targets = it.targets - blockId) }
    fun setFull(full: Boolean) = updateEdit { it.copy(full = full) }

    fun requestCloseEdit() = state.update { s ->
        val d = s.edit ?: return@update s
        if (d.dirty && (!d.isNew || d.title.isNotBlank() || d.rows.any { it.kind != "parent" && !it.isEmptyPlaceSlot })) {
            s.copy(edit = d.copy(confirmDiscard = true))
        } else discard(s)
    }
    fun keepEditing() = updateEdit { it.copy(confirmDiscard = false) }
    fun discardEdit() = state.update { discard(it) }

    private fun discard(s: GraphUiState): GraphUiState {
        val d = s.edit ?: return s
        // 길 찾기에서는 편집을 닫으면 보던 자리 그대로(2026-11-17). focus가 남으면 그 기록으로 들어가 버린다.
        if (!s.mapOpen) return s.copy(edit = null, focus = null)
        return if (d.isNew) {
            val prev = s.history.lastOrNull()
            s.copy(edit = null, focus = prev, history = s.history.dropLast(1))
        } else s.copy(edit = null)
    }

    fun save() {
        val s = state.value
        val raw = s.edit ?: return
        val prep = when (val p = prepareSave(raw, s.graph, dropEmptyPlace = true)) {
            is DraftSavePrep.Err -> {
                updateEdit { it.copy(error = p.message, errorKey = p.key ?: PARENT_SLOT) }
                return
            }
            is DraftSavePrep.Ready -> p
        }
        val d = prep.draft
        val fields = prep.fields
        val newParent = prep.parentId
        val oldParent = if (d.isNew) null else s.graph.byId[d.blockId]?.parentId
        if ((d.isNew || newParent != oldParent) && GraphDepth.tooDeep(s.graph, d.blockId, newParent)) {
            val max = GraphDepth.MAX
            val withKids = !d.isNew && GraphDepth.heightOf(s.graph, d.blockId) > 1
            updateEdit {
                it.copy(
                    error = if (withKids) "하위 기록까지 옮기면 ${max}단계를 넘어요" else "더 아래로는 만들 수 없어요(${max}단계까지)",
                    errorKey = PARENT_SLOT,
                )
            }
            return
        }
        val orig = if (d.isNew) null else s.graph.byId[d.blockId]
        val renamed = orig != null && (d.keyword.trim() != orig.keyword || d.title.trim() != orig.title)
        val sameCount = if (orig == null) 0 else s.graph.recordCount(orig)
        val moved = orig != null && newParent != oldParent
        if ((renamed || moved) && sameCount > 1 && d.sameAll == null) {
            updateEdit { it.copy(sameAsk = sameCount) }
            return
        }
        val all = sameCount > 1 && d.sameAll == true
        val moveAll = moved && all
        val renameAll = all
        // 서버를 기다리지 않고 편집을 닫는다(2026-11-17). 고친 것을 먼저 보이고, 결과는 알림으로.
        val title = d.title.trim()
        // 같은 기록 다른 회차에 자료형 일괄(이 기록은 아래 republish, 2026-11-18).
        val retypes = if (!d.isNew) {
            pendingSameRetypes(s.graph, d.keyword.trim(), title, newParent, fields).filter { it.first != d.blockId }
        } else emptyList()
        state.update { st ->
            st.copy(
                edit = null,
                // 길 찾기에서는 저장하면 보던 자리(전 화면) 그대로(2026-11-17). 전체 지도에서는 그 기록을 연다.
                focus = if (st.mapOpen) d.blockId else null,
                pending = if (d.isNew) {
                    GraphWire.block(d.blockId, mapOf("keyword" to d.keyword.trim(), "title" to title, "fields" to fields), System.currentTimeMillis(), System.currentTimeMillis())
                } else st.pending,
            )
        }
        val shownTitle = if (renamed && d.keyword.trim() == orig.keyword) title else orig?.title ?: title
        fun attempt() {
        if (!d.isNew) preview(d.blockId, shownTitle, fields)
        // 저장 중 표시(12-08): 상세가 끝날 때까지 진행 막대로 가린다. 성공·실패 어느 쪽이든 끝에 푼다.
        if (!d.isNew) ServerTasks.beginSave(d.blockId)
        ServerTasks.run {
        try {
            for ((id, wire) in retypes) {
                val b = s.graph.byId[id] ?: continue
                when (val u = repo.republish(id, b.title, wire)) {
                    is GraphWriteResult.Err -> {
                        if (!d.isNew) unpreview(d.blockId)
                        ServerTasks.failure(if (d.isNew) "발행 실패하였습니다." else "저장 실패하였습니다.", retry = ::attempt)
                        return@run
                    }
                    else -> Unit
                }
            }
            var result = if (d.isNew) {
                repo.create(d.blockId, d.keyword.trim(), title, fields, photos = d.photoPaths)
            } else if (orig != null && (renamed || moveAll)) {
                var r = repo.republish(d.blockId, orig.title, fields, d.photoPaths.takeIf { it != d.initialPhotos })
                if (r is GraphWriteResult.Ok && moveAll) r = repo.moveSame(d.blockId, oldParent)
                if (r is GraphWriteResult.Ok && renamed) r = repo.rename(d.blockId, d.keyword.trim(), title, all = renameAll)
                r
            } else {
                repo.republish(d.blockId, title, fields, d.photoPaths.takeIf { it != d.initialPhotos })
            }
            // 상태·요약(완료 상태도 적어 미래 언제→예정 짐작을 막음). 둘은 함께 보낸다.
            val saved = result
            if (saved is GraphWriteResult.Ok) {
                val needStatus = d.isNew || d.planStatus != d.initialPlanStatus
                val needSub = d.isNew || d.subtitle != d.initialSubtitle
                // 본문(2026-11-30): 새 기록은 적었을 때만.
                val needBody = if (d.isNew) d.body.isNotBlank() else d.body != d.initialBody
                if (needStatus || needSub || needBody) {
                    val errs = kotlinx.coroutines.coroutineScope {
                        listOfNotNull(
                            if (needStatus) async { repo.setPlanStatus(saved.blockId, d.planStatus) } else null,
                            if (needSub) async { repo.setSubtitle(saved.blockId, d.subtitle) } else null,
                            if (needBody) async { repo.setBody(saved.blockId, d.body) } else null,
                        ).map { it.await() }
                    }
                    errs.firstOrNull { it is GraphWriteResult.Err }?.let { result = it }
                }
            }
            when (val r = result) {
                is GraphWriteResult.Ok -> ServerTasks.success(if (d.isNew) "발행 완료!" else "저장 완료!")
                is GraphWriteResult.Err -> {
                    if (!d.isNew) unpreview(d.blockId)
                    android.util.Log.w("ArchGraph", "저장 실패: ${r.message()}")
                    ServerTasks.failure(if (d.isNew) "발행 실패하였습니다." else "저장 실패하였습니다.", retry = ::attempt)
                }
            }
        } finally {
            if (!d.isNew) ServerTasks.endSave(d.blockId)
        }
        }
        }
        attempt()
    }

    fun saveSame(all: Boolean) {
        updateEdit { it.copy(sameAsk = null, sameAll = all) }
        save()
        updateEdit { it.copy(sameAll = null) }
    }

    fun cancelSame() = updateEdit { it.copy(sameAsk = null) }

    private fun updateEdit(f: (EditDraft) -> EditDraft) = state.update { s -> s.edit?.let { s.copy(edit = f(it)) } ?: s }
    private fun updateRow(i: Int, f: (EditRow) -> EditRow) = updateEdit { d ->
        d.copy(rows = d.rows.mapIndexed { j, r -> if (j == i) f(r) else r }, error = null)
    }
}
