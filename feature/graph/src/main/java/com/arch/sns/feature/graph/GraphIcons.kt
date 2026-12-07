package com.arch.sns.feature.graph

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** 연결 화면 아이콘(24 격자 경로). material-icons-core에 없는 것들. */
object GraphIcons {
    private fun icon(name: String, d: String, evenOdd: Boolean = false): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(
                PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black),
                pathFillType = if (evenOdd) androidx.compose.ui.graphics.PathFillType.EvenOdd else androidx.compose.ui.graphics.PathFillType.NonZero,
            )
            .build()

    val Back = icon("back", "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20z")
    /** 나가기(2026-11-15, 원자 보기 카드의 ×를 바꿈). */
    val Exit = icon("exit", "M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5-5zM4 5h8V3H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h8v-2H4V5z")
    val Close = icon("close", "M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z")
    val Edit = icon("edit", "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z")
    /** 사람 둘(공유 묶음, 2026-11-13). Material "group". */
    val People = icon("people", "M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z")
    /** 설정(꾹 메뉴, 2026-11-18): 슬라이더. */
    val Tune = icon("tune", "M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z")
    /** 끌어서 순서 바꾸기 손잡이. */
    val Drag = icon("drag", "M9 5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zm6 0a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zM9 10.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zm6 0a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zM9 16a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zm6 0a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3z")
    val Trash = icon("trash", "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM8 9h8v10H8V9zm7.5-5l-1-1h-5l-1 1H5v2h14V4h-3.5z")
    val Calendar = icon("calendar", "M17 12h-5v5h5v-5zM16 1v2H8V1H6v2H5c-1.11 0-1.99.9-1.99 2L3 19c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2h-1V1h-2zm3 18H5V8h14v11z")
    val Locate = icon("locate", "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zm8.94 3A8.99 8.99 0 0 0 13 3.06V1h-2v2.06A8.99 8.99 0 0 0 3.06 11H1v2h2.06A8.99 8.99 0 0 0 11 20.94V23h2v-2.06A8.99 8.99 0 0 0 20.94 13H23v-2h-2.06zM12 19a7 7 0 1 1 0-14 7 7 0 0 1 0 14z")
    val Pause = icon("pause", "M6 5h4v14H6zM14 5h4v14h-4z")
    val Play = icon("play", "M8 5v14l11-7z")
    val Info = icon("info", "M11 7h2v2h-2zm0 4h2v6h-2zm1-9C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z")
    /** 열 숨기기(2026-11-19). */
    val EyeOff = icon("eye_off", "M12 7a5 5 0 0 1 5 5c0 .65-.13 1.26-.36 1.83l2.92 2.92A11.8 11.8 0 0 0 23 12c-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46A11.8 11.8 0 0 0 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55A2.8 2.8 0 0 0 9 12a3 3 0 0 0 3 3c.22 0 .44-.03.65-.08l1.55 1.55A5 5 0 0 1 7 12c0-.79.2-1.53.53-2.2zm4.31-.78l3.15 3.15.02-.16a3 3 0 0 0-3-3l-.17.01z")
    val Eye = icon("eye", "M12 4.5C7 4.5 2.7 7.6 1 12c1.7 4.4 6 7.5 11 7.5s9.3-3.1 11-7.5c-1.7-4.4-6-7.5-11-7.5zM12 17a5 5 0 1 1 0-10 5 5 0 0 1 0 10zm0-8a3 3 0 1 0 0 6 3 3 0 0 0 0-6z")
    val Shrink = icon("shrink", "M5 16h3v3h2v-5H5v2zm3-8H5v2h5V5H8v3zm6 11h2v-3h3v-2h-5v5zm2-11V5h-2v5h5V8h-3z")
    val Fit = icon("fit", "M3 5v4h2V5h4V3H5c-1.1 0-2 .9-2 2zm2 10H3v4c0 1.1.9 2 2 2h4v-2H5v-4zm14 4h-4v2h4c1.1 0 2-.9 2-2v-4h-2v4zm0-16h-4v2h4v4h2V5c0-1.1-.9-2-2-2z")
    /** 옮기기(2026-12-07, 다른 기록 아래로). Material "drive_file_move". */
    /** 폴더(옮길 곳 고르기, 12-07). 하위가 있는 기록. */
    val Folder = icon("folder", "M10 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2h-8l-2-2z")
    /** 파일(옮길 곳 고르기, 12-07). 하위가 없는 기록. */
    val File = icon("file", "M14 2H6c-1.1 0-1.99.9-1.99 2L4 20c0 1.1.89 2 1.99 2H18c1.1 0 2-.9 2-2V8l-6-6zm-1 7V3.5L18.5 9H13z")
    val Move = icon("move", "M20 6h-8l-2-2H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2zm-6 12v-3h-4v-4h4V8l5 5-5 5z")
    /** 정렬(2026-12-07, 궤도). Material "sort". */
    val Sort = icon("sort", "M3 18h6v-2H3v2zM3 6v2h18V6H3zm0 7h12v-2H3v2z")
    /** 목록 보기(2026-11-16). */
    val List = icon("list", "M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z")
    /** 최근 검색어 시계(2026-11-15). */
    val Time = icon("time", "M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zm0 2a6 6 0 1 1 0 12 6 6 0 0 1 0-12zm-1 2v5l4 2.4.8-1.3-3.3-2V8z")
    val Search = icon("search", "M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z")
    /** 통계(2026-11-11): 막대 그래프. */
    val Chart = icon("chart", "M5 9.2h3V19H5zM10.6 5h2.8v14h-2.8zm5.6 8H19v6h-2.8z")
    val Plus = icon("plus", "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")
    /** 같은 기록 바로 추가(2026-11-16, 길 찾기 오른쪽 위 통계 왼쪽). Material "bolt". */
    val Bolt = icon("bolt", "M11 21h-1l1-7H7.5c-.88 0-.33-.75-.31-.78C8.48 10.94 10.42 7.54 13.01 3h1l-1 7h3.51c.4 0 .62.19.4.66C12.97 17.55 11 21 11 21z")
    /** CSV 가져오기와 내보내기(2026-11-16, + 메뉴). Material "file_upload", "file_download". */
    val Upload = icon("upload", "M9 16h6v-6h4l-7-7-7 7h4v6zm-4 2h14v2H5v-2z")
    val Download = icon("download", "M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z")
    /** 궤도로 보기(2026-11-17, 표를 켠 동안 전환 버튼): 가운데 원자, 둘레 궤도, 궤도 위 작은 원자. */
    val Orbit = icon("orbit", "M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm0 1.8a7.2 7.2 0 1 1 0 14.4 7.2 7.2 0 0 1 0-14.4zM18.36 3.44a2.2 2.2 0 1 0 0 4.4 2.2 2.2 0 0 0 0-4.4z")
    /**
     * 버튼 줄 기호의 그릴 크기(dp, 2026-11-17). 경로마다 24 격자 안에서 차지하는 폭이 달라(표 20, 지도 18, 통계 14),
     * 같은 틀 크기로 그리면 크기가 달라 보인다. 눈에 보이는 크기가 약 16dp로 같도록 맞춘다.
     */
    fun toolSize(icon: ImageVector): Int = when (icon.name) {
        "table" -> 19
        "timeline" -> 20
        "chart", "shrink", "play", "pause" -> 26
        "eye" -> 18
        else -> 21
    }
    /** 다른 SNS로 공유(2026-11-18, 기록 이미지 카드). Material "share". 사람 기호(People)는 멤버 초대. */
    val ShareOut = icon("share_out", "M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92 1.61 0 2.92-1.31 2.92-2.92s-1.31-2.92-2.92-2.92z")
    /** 표 펼치기·접기(2026-11-18, 표 안 전체보기 버튼). Material "unfold_more" / "unfold_less". */
    val Unfold = icon("unfold", "M12 5.83L15.17 9l1.41-1.41L12 3 7.41 7.59 8.83 9 12 5.83zm0 12.34L8.83 15l-1.41 1.41L12 21l4.59-4.59L15.17 15 12 18.17z")
    val Fold = icon("fold", "M7.41 18.59L8.83 20 12 16.83 15.17 20l1.41-1.41L12 14l-4.59 4.59zm9.18-13.18L15.17 4 12 7.17 8.83 4 7.41 5.41 12 10l4.59-4.59z")
    /** 여러 표 중 하나를 전체로 열기(2026-11-18). Material "open_in_full". */
    val OpenFull = icon("open_full", "M21 11V3h-8l3.29 3.29-10 10L3 13v8h8l-3.29-3.29 10-10z")
    /** 더 보기(2026-11-18, 폰 도구 줄 묶음). Material "more_horiz". */
    /** 더 보기: 세로 점 셋(2026-11-19, 가로 ⋯에서). */
    val More = icon("more", "M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z")
    /** 표 접기(2026-11-18, 펼치기 OpenFull과 같은 자리). Material "close_fullscreen". */
    val CloseFull = icon("close_full", "M22 3.41L16.71 8.7 20 12h-8V4l3.29 3.29L20.59 2 22 3.41zM3.41 22l5.29-5.29L12 20v-8H4l3.29 3.29L2 20.59 3.41 22z")
    /** 장소 보기(2026-11-18). Material "place". */
    val Pin = icon("pin", "M12 2C8.13 2 5 5.13 5 9c0 5.25 7 13 7 13s7-7.75 7-13c0-3.87-3.13-7-7-7zm0 9.5c-1.38 0-2.5-1.12-2.5-2.5s1.12-2.5 2.5-2.5 2.5 1.12 2.5 2.5-1.12 2.5-2.5 2.5z")
    /** 처음 화면으로(2026-11-17, crumbs 맨 왼쪽). Material "home". */
    val Home = icon("home", "M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z")
    /** 링크(2026-11-17, 표·타임라인의 링크 칸). Material "link". */
    val Link = icon("link", "M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7c-1.71 0-3.1-1.39-3.1-3.1zM8 13h8v-2H8v2zm9-6h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5s-2.24-5-5-5z")
    /** URL 호스트 아이콘(2026-11-20): Instagram · YouTube · 그 밖은 [Link]. */
    val Instagram = icon(
        "instagram",
        "M7 2h10a5 5 0 0 1 5 5v10a5 5 0 0 1-5 5H7a5 5 0 0 1-5-5V7a5 5 0 0 1 5-5zm5 4.2A4.8 4.8 0 1 0 12 16.8 4.8 4.8 0 0 0 12 6.2zm0 1.8a3 3 0 1 1 0 6 3 3 0 0 1 0-6zm5.35-2.55a1.15 1.15 0 1 0 0 2.3 1.15 1.15 0 0 0 0-2.3z",
    )
    val YouTube = icon(
        "youtube",
        "M23 12.2c0-1.7-.2-3-.4-3.7-.2-.8-.8-1.4-1.6-1.6C19.4 6.5 12 6.5 12 6.5s-7.4 0-9 .4c-.8.2-1.4.8-1.6 1.6C1.2 9.2 1 10.5 1 12.2s.2 3 .4 3.7c.2.8.8 1.4 1.6 1.6 1.6.4 9 .4 9 .4s7.4 0 9-.4c.8-.2 1.4-.8 1.6-1.6.2-.7.4-2 .4-3.7zM10 15.5v-6.6l5.7 3.3-5.7 3.3z",
        // 한 색으로 칠해도 재생 삼각형이 뚫려 보이게(2026-11-22). 같은 방향 경로라 NonZero면 꽉 찬 네모가 됐다.
        evenOdd = true,
    )
    /** 타임라인으로 보기(2026-11-17): 세로 선 위 점 셋과 옆 줄. */
    val Timeline = icon("timeline", "M6 3a2 2 0 1 0 0 4 2 2 0 0 0 0-4zm0 7a2 2 0 1 0 0 4 2 2 0 0 0 0-4zm0 7a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM5.25 6h1.5v12h-1.5zM10 4h10v2H10zm0 7h10v2H10zm0 7h10v2H10z")
    /** 표로 보기(2026-11-17, 길 찾기). Material "grid_on". */
    val Table = icon("table", "M20 2H4c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zM8 20H4v-4h4v4zm0-6H4v-4h4v4zm0-6H4V4h4v4zm6 12h-4v-4h4v4zm0-6h-4v-4h4v4zm0-6h-4V4h4v4zm6 12h-4v-4h4v4zm0-6h-4v-4h4v4zm0-6h-4V4h4v4z")
    /** 전체 지도(2026-11-16, 길 찾기 오른쪽 위). Material "map". */
    val Map = icon("map", "M20.5 3l-.16.03L15 5.1 9 3 3.36 4.9c-.21.07-.36.25-.36.48V20.5c0 .28.22.5.5.5l.16-.03L9 18.9l6 2.1 5.64-1.9c.21-.07.36-.25.36-.48V3.5c0-.28-.22-.5-.5-.5zM15 19l-6-2.11V5l6 2.11V19z")
    /** 꾹 위·아래 힌트(2026-11-17). Material "keyboard_arrow_up" / "keyboard_arrow_down". */
    /** 열 왼쪽·오른쪽으로(2026-11-19). */
    /** 스킨 설정(2026-11-30, 팔레트). */
    val Palette = icon("palette", "M12 3a9 9 0 0 0 0 18c.83 0 1.5-.67 1.5-1.5 0-.39-.15-.74-.39-1.01-.23-.26-.38-.61-.38-.99 0-.83.67-1.5 1.5-1.5H16c2.76 0 5-2.24 5-5 0-4.42-4.03-8-9-8zm-5.5 9c-.83 0-1.5-.67-1.5-1.5S5.67 9 6.5 9 8 9.67 8 10.5 7.33 12 6.5 12zm3-4C8.67 8 8 7.33 8 6.5S8.67 5 9.5 5s1.5.67 1.5 1.5S10.33 8 9.5 8zm5 0c-.83 0-1.5-.67-1.5-1.5S13.67 5 14.5 5s1.5.67 1.5 1.5S15.33 8 14.5 8zm3 4c-.83 0-1.5-.67-1.5-1.5S16.67 9 17.5 9s1.5.67 1.5 1.5-.67 1.5-1.5 1.5z")
    /** 거르기(2026-11-19). */
    /** 신고 깃발(2026-11-30). */
    val Flag = icon("flag", "M14.4 6L14 4H5v17h2v-7h5.6l.4 2h7V6z")
    /** 본문(줄글) 배지(2026-11-30). */
    val Notes = icon("notes", "M3 18h12v-2H3v2zM3 6v2h18V6H3zm0 7h18v-2H3v2z")
    val Filter = icon("filter", "M10 18h4v-2h-4v2zM3 6v2h18V6H3zm3 7h12v-2H6v2z")
    val ChevronLeft = icon("chevron_left", "M15.41 7.41L14 6l-6 6 6 6 1.41-1.41L10.83 12z")
    val ChevronRight = icon("chevron_right", "M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z")
    val ArrowUp = icon("arrow_up", "M7.41 15.41L12 10.83l4.59 4.58L18 14l-6-6-6 6z")
    val ArrowDown = icon("arrow_down", "M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z")
    /** 기록 복사·붙여넣기(2026-11-24). Material content_copy / content_paste. */
    val Copy = icon("copy", "M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z")
    val Paste = icon("paste", "M19 2h-4.18C14.4.84 13.3 0 12 0c-1.3 0-2.4.84-2.82 2H5c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-7 0c.55 0 1 .45 1 1s-.45 1-1 1-1-.45-1-1 .45-1 1-1zm7 18H5V4h2v3h10V4h2v16z")
}
