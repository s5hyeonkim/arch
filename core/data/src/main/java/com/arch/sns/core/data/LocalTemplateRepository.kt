package com.arch.sns.core.data

import com.arch.sns.core.domain.composer.TemplateRepository
import com.arch.sns.core.domain.model.Template
import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.model.UserId
import com.arch.sns.core.model.CuratorForm
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [CuratorForms]를 [TemplateRepository]로 감싼다.
 * Firestore `users/{uid}/templates`가 들어오면 관찰만 바꾸면 된다.
 */
class LocalTemplateRepository(
    private val ownerId: String,
    private val forms: CuratorForms,
) : TemplateRepository {
    private val state = MutableStateFlow(forms.all().map { it.toDomainTemplate(ownerId) })

    override fun observeMine(): Flow<List<Template>> = state.asStateFlow()

    fun refresh() {
        state.value = forms.all().map { it.toDomainTemplate(ownerId) }
    }
}

fun CuratorForm.toDomainTemplate(ownerId: String = this.ownerId): Template = Template(
    ownerId = UserId(ownerId),
    keyword = keyword,
    fields = fields.map { field ->
        TemplateField(key = field.key, type = field.toFieldType(), tableKeys = field.tableKeys)
    },
)
