package com.arch.sns.feature.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
    composeLabel: String = "새 기록",
) {
    val colors = MaterialTheme.colorScheme
    val space = LocalArchSpacing.current
    Column(Modifier.fillMaxWidth().background(colors.background.copy(alpha = 0.8f))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
                .padding(horizontal = space.margin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ChromeButton(onClick = onCompose, description = composeLabel) {
                AssetIcon("ic_add.svg", 12.833.dp, 12.833.dp, contentDescription = null)
            }
            // arch 워드마크(명조 arc + 아치 모양 h, 2026-11-05). 글자색으로 칠해 어두운 테마에서도 보이게.
            Image(
                painter = painterResource(R.drawable.logo_arch),
                contentDescription = "arch",
                modifier = Modifier.size(width = 56.dp, height = 26.dp),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(colors.onSurface),
            )
            if (onFeed != null) {
                ChromeButton(onClick = onFeed, description = "피드") {
                    AssetIcon("ic_nav_feed.svg", 15.75.dp, 14.dp, contentDescription = null)
                }
            } else ChromeButton(onClick = onNotifications, description = if (hasUnread) "알림, 새 알림 있음" else "알림") {
                Box {
                    AssetIcon("ic_bell.svg", 13.333.dp, 16.667.dp, contentDescription = null)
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
