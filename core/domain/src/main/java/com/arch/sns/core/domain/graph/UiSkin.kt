package com.arch.sns.core.domain.graph

/**
 * 계정 스킨(2026-11-23). 동작·API는 같고 겉·기본 보기만 다름.
 * - **토큰/슬롯** 값은 [com.arch.sns.core.designsystem.ArchSkin]이 id로 풀다.
 * - **보기**: [homeView]는 이 스킨의 기본 화면(궤도·달력…). weekly는 후보.
 * 저장: `users/{uid}/settings/ui` 문서의 `skin` (`default`·`diary`).
 */
enum class UiSkinId(val wire: String, val label: String) {
    Default("default", "우주"),
    Diary("diary", "다이어리");

    companion object {
        fun fromWire(raw: String?): UiSkinId {
            val n = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.wire == n } ?: Default
        }
    }
}

/**
 * 스킨이 처음 열어 주는 길 찾기 보기.
 * [Weekly]는 아직 보기 없음 → 당분간 [Calendar]로 연다.
 */
enum class SkinHomeView {
    Orbit,
    Calendar,
    Timeline,
    /** 후보(2026-11-23). 구현 전엔 달력으로. */
    Weekly,
}

data class UiSkin(
    val id: UiSkinId,
    val homeView: SkinHomeView,
) {
    companion object {
        val Default = of(UiSkinId.Default)

        fun of(id: UiSkinId): UiSkin = when (id) {
            UiSkinId.Default -> UiSkin(UiSkinId.Default, SkinHomeView.Orbit)
            // 다이어리 홈은 weekly 후보. 지금은 달력(2026-11-23).
            UiSkinId.Diary -> UiSkin(UiSkinId.Diary, SkinHomeView.Calendar)
        }

        fun fromWire(raw: String?): UiSkin = of(UiSkinId.fromWire(raw))
    }
}
