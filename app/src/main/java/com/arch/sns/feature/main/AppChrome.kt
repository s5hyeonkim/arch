package com.arch.sns.feature.main

import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arch.sns.R
import com.arch.sns.core.designsystem.AssetIcon
import com.arch.sns.core.designsystem.LocalArchSpacing

enum class AppTab(val route: String, val label: String) {
    Feed("feed", "피드"),
    Search("search", "검색"),
    Me("me", "마이"),
}

@Composable
fun AppTopBar(
    onCompose: () -> Unit,
    onNotifications: () -> Unit,
    hasUnread: Boolean = false,
    /** 연결 화면: 오른쪽이 알림 대신 피드 버튼(2026-11-09). 왼쪽 +는 블록 만들기. */
    onFeed: (() -> Unit)? = null,
    composeLabel: String = "새 글",
    /** 피드: 알림 왼쪽에 연결 화면으로 가는 버튼(2026-11-09). */
    onGraph: (() -> Unit)? = null,
    /** 1.0 기록 앱(소셜 없음, 2026-12-03): 오른쪽에 알림 종 + 설정. 있으면 피드 버튼 대신. */
    onSettings: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val space = LocalArchSpacing.current
    // 연결 화면(어두운 캔버스 위)에서는 반투명이면 탁해 보여서 불투명 바탕(2026-11-10).
    Column(Modifier.fillMaxWidth().background(if (onFeed != null || onSettings != null) colors.background else colors.background.copy(alpha = 0.8f))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
                .padding(horizontal = space.margin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // 워드마크 정중앙(12-04): 왼쪽 칸을 오른쪽 칸과 같은 폭으로. 오른쪽이 버튼 둘이면 88dp.
            // (Row의 SpaceBetween은 자식 사이를 똑같이 나눠서, 빈칸을 따로 끼우면 워드마크가 한쪽으로 밀렸다.)
            val rightTwo = onSettings != null || (onFeed == null && onGraph != null)
            Box(Modifier.width(if (rightTwo) 88.dp else 44.dp), contentAlignment = Alignment.CenterStart) {
            // 만들기(2026-11-16): 채우지 않고 글자색 테두리 둥근 네모 안에 +(깔끔하게).
            ChromeButton(onClick = onCompose, description = composeLabel) {
                Box(
                    Modifier.size(32.dp).border(1.4.dp, colors.onSurface.copy(alpha = 0.55f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val ink = colors.onSurface
                    androidx.compose.foundation.Canvas(Modifier.size(14.dp)) {
                        val w = 2.dp.toPx()
                        val c = size.width / 2
                        drawLine(ink, androidx.compose.ui.geometry.Offset(c, 0f), androidx.compose.ui.geometry.Offset(c, size.height), w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(ink, androidx.compose.ui.geometry.Offset(0f, c), androidx.compose.ui.geometry.Offset(size.width, c), w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
            }
            }
            // arch 워드마크(명조 arc + 아치 모양 h, 2026-11-05). 글자색으로 칠해 어두운 테마에서도 보이게.
            Image(
                painter = painterResource(R.drawable.logo_arch),
                contentDescription = "arch",
                modifier = Modifier.size(width = 56.dp, height = 26.dp),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(colors.onSurface),
            )
            if (onSettings != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BellButton(onNotifications, hasUnread, large = true)
                    ChromeButton(onClick = onSettings, description = "설정") {
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Outlined.Settings,
                            contentDescription = null,
                            tint = colors.onSurface,
                            // 24dp: 그림 약 20dp로 종(20dp)과 높이가 같고, 왼쪽 + 상자(32dp)와 무게가 맞는다(12-03).
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            } else if (onFeed == null && onGraph != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChromeButton(onClick = onGraph, description = "연결 화면") {
                        androidx.compose.material3.Icon(
                            OrbitIcon,
                            contentDescription = null,
                            tint = colors.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    BellButton(onNotifications, hasUnread && !com.arch.sns.feature.notifications.COMING_SOON)
                }
            } else if (onFeed != null) {
                ChromeButton(onClick = onFeed, description = "피드") {
                    AssetIcon("ic_nav_feed.svg", 15.75.dp, 14.dp, contentDescription = null, tint = colors.onSurface)
                }
            } else BellButton(onNotifications, hasUnread && !com.arch.sns.feature.notifications.COMING_SOON)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.surfaceContainerHigh.copy(alpha = 0.7f)))
    }
}

@Composable
fun AppBottomBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val space = LocalArchSpacing.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.background.copy(alpha = 0.8f))
            .navigationBarsPadding(),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.surfaceContainerHigh.copy(alpha = 0.8f)))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = space.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            TabItem(AppTab.Feed, selected, "ic_nav_feed.svg", 15.75.dp, 14.dp, onSelect)
            TabItem(AppTab.Search, selected, "ic_nav_explore.svg", 17.5.dp, 17.5.dp, onSelect)
            TabItem(AppTab.Me, selected, "ic_nav_profile.svg", 14.dp, 14.dp, onSelect)
        }
    }
}

@Composable
private fun ChromeButton(
    onClick: () -> Unit,
    description: String,
    icon: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .semantics { contentDescription = description }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

@Composable
private fun TabItem(
    tab: AppTab,
    selected: AppTab,
    icon: String,
    width: Dp,
    height: Dp,
    onSelect: (AppTab) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val active = tab == selected
    val tint = if (active) colors.onSurface else colors.onSurfaceVariant
    Column(
        modifier = Modifier
            .width(50.dp)
            .semantics {
                contentDescription = tab.label
                this.selected = active
            }
            .clickable { onSelect(tab) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AssetIcon(
            name = icon,
            width = width,
            height = height,
            contentDescription = null,
            tint = tint,
        )
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(if (active) colors.onSurface else Color.Transparent),
        )
    }
}

@Composable
private fun BellButton(onNotifications: () -> Unit, hasUnread: Boolean, large: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    ChromeButton(onClick = onNotifications, description = if (hasUnread) "알림, 새 알림 있음" else "알림") {
                Box {
                    // large: 1.0 상단 바(종 + 톱니)에서 왼쪽 + 상자와 무게를 맞춰 1.2배(12-03).
                    if (large) AssetIcon("ic_bell.svg", 16.dp, 20.dp, contentDescription = null, tint = colors.onSurface)
                    else AssetIcon("ic_bell.svg", 13.333.dp, 16.667.dp, contentDescription = null, tint = colors.onSurface)
                    // 안 읽은 알림 점: 종 오른쪽 위, 좋아요와 같은 빨강. 바탕색 테두리로 종과 떼어 보이게.
                    if (hasUnread) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 4.dp, y = (-3).dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(colors.background)
                                .padding(1.5.dp)
                                .clip(CircleShape)
                                .background(com.arch.sns.core.designsystem.Powder.liked),
                        )
                    }
                }
            }
}

/** 연결 화면 아이콘: 가운데 핵과 기울어진 궤도. */
private val OrbitIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder("orbit", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            androidx.compose.ui.graphics.vector.PathParser().parsePathString("M12 9.6a2.4 2.4 0 1 0 0 4.8 2.4 2.4 0 0 0 0-4.8z").toNodes(),
            fill = androidx.compose.ui.graphics.SolidColor(Color.Black),
        )
        .addPath(
            androidx.compose.ui.graphics.vector.PathParser().parsePathString("M3 12a9 4.2 0 1 0 18 0a9 4.2 0 1 0 -18 0").toNodes(),
            stroke = androidx.compose.ui.graphics.SolidColor(Color.Black),
            strokeLineWidth = 1.6f,
        )
        .addPath(
            androidx.compose.ui.graphics.vector.PathParser().parsePathString("M19.4 7.2a1.3 1.3 0 1 0 0 2.6 1.3 1.3 0 0 0 0-2.6z").toNodes(),
            fill = androidx.compose.ui.graphics.SolidColor(Color.Black),
        )
        .build()
}
