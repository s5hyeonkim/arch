package com.arch.sns.feature.main

import androidx.compose.runtime.LaunchedEffect
import com.arch.sns.core.data.toTemplateFields
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.designsystem.ProvideEditorialImages
import com.arch.sns.feature.feed.FeedRoute
import com.arch.sns.feature.notifications.NotificationsRoute
import com.arch.sns.feature.post.ComposePostRoute
import com.arch.sns.feature.post.PostDetailRoute
import com.arch.sns.feature.profile.BlockEditRoute
import com.arch.sns.feature.profile.BlockListRoute
import com.arch.sns.feature.profile.FollowListRoute
import com.arch.sns.feature.profile.FollowListTab
import com.arch.sns.feature.profile.MyBlocksRoute
import com.arch.sns.feature.profile.MyProfileRoute
import com.arch.sns.feature.profile.MyTemplatesScreen
import com.arch.sns.feature.profile.ProfileRoute
import com.arch.sns.feature.profile.DeleteAccountRoute
import com.arch.sns.feature.profile.EditProfileRoute
import com.arch.sns.feature.profile.SettingsScreen
import com.arch.sns.feature.search.SearchRoute

/** 1.0은 기록 앱만(2026-12-03): 피드·검색·프로필 탭을 숨기고 상단 바에 알림·설정. 소셜을 내면 true. */
object AppFeatures {
    const val SOCIAL = false
}

private object Destinations {
    /** 기록 앱 알림함·설정(2026-12-03). */
    const val RecordNotices = "notices"
    const val AppSettings = "app-settings"
    /** 새 블록 만들기(연결 화면 +, 하위 블록 추가, 내 블록 +). parent가 있으면 하위 블록. */
    const val NewBlock = "block/new?parent={parent}&same={same}&title={title}&keyword={keyword}&at={at}"
    fun newBlock(parent: String? = null, title: String? = null, keyword: String? = null, at: Long? = null) = buildList {
        parent?.let { add("parent=$it") }
        at?.let { add("at=$it") }
        title?.let { add("title=" + android.net.Uri.encode(it)) }
        keyword?.let { add("keyword=" + android.net.Uri.encode(it)) }
    }.let { if (it.isEmpty()) "block/new" else "block/new?" + it.joinToString("&") }
    /** 입력줄에서(2026-11-15): [same]이면 그 기록의 같은 기록 추가, [title]이면 타이틀을 적어 둔 새 기록. */
    fun newRecord(same: String?, title: String?, keyword: String? = null) = buildList {
        same?.let { add("same=" + android.net.Uri.encode(it)) }
        title?.let { add("title=" + android.net.Uri.encode(it)) }
        keyword?.let { add("keyword=" + android.net.Uri.encode(it)) }
    }.let { if (it.isEmpty()) "block/new" else "block/new?" + it.joinToString("&") }
    /** 연결 화면. 앱의 첫 화면(2026-11-09). 하단 바 없음, 상단 바는 화면이 직접(블록 만들기 · 워드마크 · 피드). */
    const val Graph = "graph"
    /** CSV로 기록 한꺼번에 추가(연결 화면 + 메뉴, 2026-11-13). */
    const val CsvImport = "block/import"
    const val Post = "post/{postId}?frame={frame}&saveBlock={saveBlock}"
    const val Profile = "profile/{userId}"
    const val Compose = "compose"
    const val ComposeEdit = "compose/{postId}"
    const val Settings = "settings"
    const val EditProfile = "me/edit"
    const val DeleteAccount = "settings/delete"
    const val Blocked = "settings/blocked"
    const val MyTemplates = "settings/templates"
    const val MyBlocks = "me/blocks"
    const val BlockEdit = "me/blocks/{blockId}"
    const val Followers = "me/followers"
    const val Following = "me/following"
    const val Notifications = "notifications"

    fun post(postId: String, frame: Int = 0, saveBlock: Boolean = false) = "post/$postId?frame=$frame&saveBlock=$saveBlock"

    fun profile(userId: String) = "profile/$userId"

    fun composeEdit(postId: String) = "compose/$postId"

    fun blockEdit(blockId: String) = "me/blocks/$blockId"
}

@Composable
fun MainScreen(
    graph: SocialGraph,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    /** 설정의 계정 칸(2026-12-03). */
    account: AccountInfo? = null,
    /** 폰 알림을 눌러 열었으면 "notices". */
    startRoute: String? = null,
) {
    val navController = rememberNavController()
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val mainScope = androidx.compose.runtime.rememberCoroutineScope()
    // 폰 푸시(2026-12-03): 이 기기 토큰을 계정에 남기고 알림 채널을 만든다. 로그아웃 때는 토큰을 지운다.
    LaunchedEffect(Unit) {
        com.arch.sns.core.data.RecordNotices.ensureChannel(appContext)
        com.arch.sns.core.data.RecordNotices.registerThisDevice()
    }
    // 로그아웃·계정 삭제(2026-12-04): 푸시 토큰을 지우고, 이 폰에 남은 그 사람의 데이터를 정리한 뒤 나간다.
    fun signOutAll(deleted: Boolean) {
        mainScope.launch {
            com.arch.sns.core.data.RecordNotices.unregisterThisDevice()
            com.arch.sns.core.data.AccountCleanup.clear(appContext, deleted)
            onSignOut()
        }
    }
    val noticeUnread by remember {
        com.arch.sns.core.data.RecordNotices.observe().map { list -> list.any { !it.read } }.distinctUntilChanged().catch { emit(false) }
    }.collectAsState(initial = false)
    LaunchedEffect(startRoute) {
        if (startRoute == "notices") navController.navigate(Destinations.RecordNotices) { launchSingleTop = true }
    }
    // 다른 앱에서 공유 받으면(2026-11-18) 새 기록 화면을 연다. 채우기는 새 기록 화면이 IncomingShare에서 꺼내 한다.
    val incoming by com.arch.sns.feature.graph.IncomingShare.pending.collectAsState()
    LaunchedEffect(incoming) { if (incoming != null) navController.navigate(Destinations.newBlock()) }
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val tab = AppTab.entries.find { it.route == route }
    val screenInsets = Modifier.statusBarsPadding().navigationBarsPadding()
    // 안 읽은 알림이 하나라도 있으면 상단바 종에 점. 읽기에 실패하면 점 없이.
    val hasUnread by remember(graph) {
        graph.observeNotifications()
            .map { list -> list.any { !it.read } }
            .distinctUntilChanged()
            .catch { emit(false) }
    }.collectAsState(initial = false)
    fun openTab(next: AppTab) {
        navController.navigate(next.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    // 멤버 창의 `알림 받기`(기록마다 멤버 알림, 2026-12-03).
    val shareMute = remember {
        if (!com.arch.sns.core.data.RecordNotices.available()) null else object : com.arch.sns.feature.graph.ShareNoticeMute {
            override fun muted() = com.arch.sns.core.data.RecordNotices.observeSettings().map { it.mutedShares }
            override suspend fun setMuted(shareId: String, muted: Boolean) = com.arch.sns.core.data.RecordNotices.setShareMuted(shareId, muted)
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(com.arch.sns.feature.graph.LocalShareNoticeMute provides shareMute) {
    ProvideEditorialImages {
        // 바로 뜨는 알림(발행 완료!·실패)은 모든 화면 위에(2026-11-17).
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = modifier,
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                if (tab != null && tab != AppTab.Search) {
                    AppTopBar(
                        onCompose = { navController.navigate(Destinations.Compose) },
                        onNotifications = { navController.navigate(Destinations.Notifications) },
                        hasUnread = hasUnread,
                        // 피드에서 연결 화면(첫 화면)으로 돌아가는 버튼(알림 왼쪽, 2026-11-09).
                        onGraph = if (tab == AppTab.Feed) {
                            {
                                if (!navController.popBackStack(Destinations.Graph, inclusive = false)) {
                                    navController.navigate(Destinations.Graph) { launchSingleTop = true }
                                }
                            }
                        } else null,
                    )
                }
            },
            bottomBar = {
                if (tab != null) {
                    AppBottomBar(
                        selected = tab,
                        onSelect = ::openTab,
                    )
                }
            },
        ) { padding ->
            // 블록 자료형 칩을 누르면 가리킨 블록을 시트로(명세 "블록 자료형", 2026-11-06). 모든 화면이 같이 쓴다.
            com.arch.sns.core.ui.BlockRefSheetHost(
                load = { blockId ->
                    val id = com.arch.sns.core.domain.model.BlockId(blockId)
                    graph.blocks.getForCopy(id)?.let { detail ->
                        com.arch.sns.core.ui.BlockRefSheetData(
                            blockId = blockId,
                            keyword = detail.keyword,
                            title = detail.title,
                            fields = detail.fields.map { f ->
                                com.arch.sns.core.domain.model.Field(
                                    f.key,
                                    f.type,
                                    f.value as? com.arch.sns.core.domain.model.FieldValue
                                        ?: com.arch.sns.core.domain.model.FieldValue.Empty,
                                )
                            },
                            archive = detail.archiveNo?.let { "ARCHIVE - No.%03d".format(it) },
                            author = detail.ownerHandle,
                            postId = runCatching { graph.blocks.findPostWithBlock(id) }.getOrNull(),
                        )
                    }
                },
                onOpenPost = { postId -> navController.navigate(Destinations.post(postId)) },
                // 양식 저장: 키와 자료형을 내 양식으로. 같은 키워드 양식이 있으면 한 번 더 물은 뒤 바꾼다.
                onSaveTemplate = { data, overwrite ->
                    val store = com.arch.sns.core.data.CuratorFormStore.get(graph.currentUserId)
                    if (!overwrite && store.all().any { it.keyword == data.keyword }) {
                        com.arch.sns.core.ui.TemplateSaveResult.Exists
                    } else {
                        val detail = graph.blocks.getForCopy(com.arch.sns.core.domain.model.BlockId(data.blockId))
                        if (detail != null) store.save(data.keyword, detail.toTemplateFields())
                        com.arch.sns.core.ui.TemplateSaveResult.Saved
                    }
                },
            ) {
            NavHost(
                navController = navController,
                startDestination = Destinations.Graph,
                modifier = Modifier.padding(padding),
            ) {
                composable(Destinations.Graph) { entry ->
                    val me by remember(graph) { graph.observeProfileRead(graph.currentUserId) }.collectAsState(initial = null)
                    val focusBlock by entry.savedStateHandle.getStateFlow<String?>("focusBlock", null).collectAsState()
                    val focusGroup by entry.savedStateHandle.getStateFlow<String?>("focusGroup", null).collectAsState()
                    com.arch.sns.feature.graph.GraphRoute(
                        repository = graph.graph,
                        placeSearch = graph.placeSearch,
                        author = me?.user?.handle.orEmpty(),
                        onNewBlock = { parent -> navController.navigate(Destinations.newBlock(parent)) },
                        onNewRecord = { same, title -> navController.navigate(Destinations.newRecord(same, title)) },
                        onNewChild = { parent, title, keyword -> navController.navigate(Destinations.newBlock(parent, title, keyword)) },
                        onNewAt = { parent, at -> navController.navigate(Destinations.newBlock(parent, at = at)) },
                        focusRequest = focusBlock,
                        onFocusConsumed = { entry.savedStateHandle["focusBlock"] = null },
                        onImportCsv = { navController.navigate(Destinations.CsvImport) },
                        groupRequest = focusGroup,
                        onGroupConsumed = { entry.savedStateHandle["focusGroup"] = null },
                        topBar = { onNewBlock ->
                            if (AppFeatures.SOCIAL) {
                                AppTopBar(
                                    onCompose = onNewBlock,
                                    onNotifications = {},
                                    onFeed = { openTab(AppTab.Feed) },
                                    composeLabel = "기록 만들기",
                                )
                            } else {
                                // 1.0(2026-12-03): 피드 버튼 대신 알림 종(안 읽으면 점)과 설정 톱니.
                                AppTopBar(
                                    onCompose = onNewBlock,
                                    onNotifications = { navController.navigate(Destinations.RecordNotices) { launchSingleTop = true } },
                                    hasUnread = noticeUnread,
                                    composeLabel = "기록 만들기",
                                    onSettings = { navController.navigate(Destinations.AppSettings) { launchSingleTop = true } },
                                )
                            }
                        },
                    )
                }
                composable(
                    Destinations.NewBlock,
                    arguments = listOf(
                        androidx.navigation.navArgument("parent") {
                            type = androidx.navigation.NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        androidx.navigation.navArgument("same") {
                            type = androidx.navigation.NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        androidx.navigation.navArgument("title") {
                            type = androidx.navigation.NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        androidx.navigation.navArgument("keyword") {
                            type = androidx.navigation.NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        androidx.navigation.navArgument("at") {
                            type = androidx.navigation.NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    com.arch.sns.feature.graph.NewBlockRoute(
                        repository = graph.graph,
                        placeSearch = graph.placeSearch,
                        parentId = entry.arguments?.getString("parent"),
                        sameAs = entry.arguments?.getString("same"),
                        title = entry.arguments?.getString("title"),
                        keyword = entry.arguments?.getString("keyword"),
                        at = entry.arguments?.getString("at")?.toLongOrNull(),
                        onBack = { navController.popBackStack() },
                        onCreated = { id ->
                            // 연결 화면에서 열었으면 돌아가 그 블록을 원자 보기로.
                            navController.previousBackStackEntry?.savedStateHandle?.set("focusBlock", id)
                            navController.popBackStack()
                        },
                    )
                }
                composable(Destinations.CsvImport) {
                    com.arch.sns.feature.graph.CsvImportRoute(
                        repository = graph.graph,
                        onBack = { navController.popBackStack() },
                        onDone = { rootId ->
                            // 연결 화면으로 돌아가 가져온 묶음 탭을 연다.
                            if (rootId != null) navController.previousBackStackEntry?.savedStateHandle?.set("focusGroup", rootId)
                            navController.popBackStack()
                        },
                    )
                }
                composable(AppTab.Feed.route) {
                    FeedRoute(
                        graph = graph,
                        onCompose = { navController.navigate(Destinations.Compose) },
                        onOpenPost = { navController.navigate(Destinations.post(it)) },
                        onOpenProfile = { navController.navigate(Destinations.profile(it)) },
                        onSaveTemplate = { id, frame -> navController.navigate(Destinations.post(id, frame, saveBlock = true)) },
                        // 공유 묶음 기록 카드: 연결 화면으로 돌아가 그 기록의 원자 보기(2026-11-14).
                        onOpenRecord = { id ->
                            runCatching { navController.getBackStackEntry(Destinations.Graph).savedStateHandle["focusBlock"] = id }
                            if (!navController.popBackStack(Destinations.Graph, inclusive = false)) {
                                navController.navigate(Destinations.Graph) { launchSingleTop = true }
                                runCatching { navController.getBackStackEntry(Destinations.Graph).savedStateHandle["focusBlock"] = id }
                            }
                        },
                    )
                }
                composable(Destinations.RecordNotices) {
                    RecordNoticesScreen(
                        onBack = { navController.popBackStack() },
                        onOpenBlock = { id ->
                            runCatching { navController.getBackStackEntry(Destinations.Graph).savedStateHandle["focusBlock"] = id }
                            if (!navController.popBackStack(Destinations.Graph, inclusive = false)) navController.navigate(Destinations.Graph)
                        },
                        onOpenGraph = {
                            if (!navController.popBackStack(Destinations.Graph, inclusive = false)) navController.navigate(Destinations.Graph)
                        },
                        modifier = screenInsets,
                    )
                }
                composable(Destinations.AppSettings) {
                    AppSettingsScreen(
                        account = account,
                        onBack = { navController.popBackStack() },
                        onSignOut = { signOutAll(deleted = false) },
                        onDeleteAccount = { navController.navigate(Destinations.DeleteAccount) },
                        modifier = screenInsets,
                        screenLines = if (com.arch.sns.feature.graph.GraphSettings.skinsEnabled) {
                            { com.arch.sns.feature.graph.SkinSettingLine(graph.graph) }
                        } else {
                            null
                        },
                    )
                }
                composable(Destinations.Notifications) {
                    NotificationsRoute(
                        graph = graph,
                        onBack = { navController.popBackStack() },
                        onOpenPost = { navController.navigate(Destinations.post(it)) },
                        onOpenProfile = { navController.navigate(Destinations.profile(it)) },
                        modifier = screenInsets,
                    )
                }
                composable(AppTab.Me.route) {
                    MyProfileRoute(
                        graph = graph,
                        onOpenSettings = { navController.navigate(Destinations.Settings) },
                        onOpenEdit = { navController.navigate(Destinations.EditProfile) },
                        onOpenBlocks = { navController.navigate(Destinations.MyBlocks) },
                        onOpenPost = { id, frame -> navController.navigate(Destinations.post(id, frame)) },
                        onOpenBlock = { navController.navigate(Destinations.blockEdit(it)) },
                        onOpenFollowers = { navController.navigate(Destinations.Followers) },
                        onOpenFollowing = { navController.navigate(Destinations.Following) },
                    )
                }
                composable(Destinations.Followers) {
                    FollowListRoute(
                        graph = graph,
                        initialTab = FollowListTab.Followers,
                        onBack = { navController.popBackStack() },
                        onOpenProfile = { navController.navigate(Destinations.profile(it)) },
                        modifier = screenInsets,
                    )
                }
                composable(Destinations.Following) {
                    FollowListRoute(
                        graph = graph,
                        initialTab = FollowListTab.Following,
                        onBack = { navController.popBackStack() },
                        onOpenProfile = { navController.navigate(Destinations.profile(it)) },
                        modifier = screenInsets,
                    )
                }
                composable(Destinations.Settings) {
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenTemplates = { navController.navigate(Destinations.MyTemplates) },
                        onOpenBlocked = { navController.navigate(Destinations.Blocked) },
                        onDeleteAccount = { navController.navigate(Destinations.DeleteAccount) },
                        onSignOut = onSignOut,
                        modifier = screenInsets,
                    )
                }
                composable(Destinations.EditProfile) {
                    EditProfileRoute(
                        graph = graph,
                        onBack = { navController.popBackStack() },
                        modifier = screenInsets,
                    )
                }
                composable(Destinations.DeleteAccount) {
                    DeleteAccountRoute(
                        graph = graph,
                        onBack = { navController.popBackStack() },
                        onSignedOut = { signOutAll(deleted = true) },
                        modifier = screenInsets,
                    )
                }
                composable(Destinations.Blocked) {
                    BlockListRoute(
                        graph = graph,
                        onBack = { navController.popBackStack() },
                        modifier = screenInsets,
                    )
                }
                composable(Destinations.MyTemplates) {
                    MyTemplatesScreen(
                        ownerId = graph.currentUserId,
                        onBack = { navController.popBackStack() },
                        modifier = screenInsets,
                    )
                }
                composable(Destinations.MyBlocks) {
                    MyBlocksRoute(
                        graph = graph,
                        onBack = { navController.popBackStack() },
                        onOpenBlock = { navController.navigate(Destinations.blockEdit(it)) },
                        modifier = screenInsets,
                        onNewBlock = { navController.navigate(Destinations.newBlock()) },
                    )
                }
                composable(
                    route = Destinations.BlockEdit,
                    arguments = listOf(navArgument("blockId") { type = NavType.StringType }),
                ) { entry ->
                    BlockEditRoute(
                        blockId = entry.arguments?.getString("blockId").orEmpty(),
                        graph = graph,
                        onBack = { navController.popBackStack() },
                        onOpenPost = { navController.navigate(Destinations.post(it)) },
                        modifier = screenInsets,
                    )
                }
                composable(
                    route = Destinations.Profile,
                    arguments = listOf(navArgument("userId") { type = NavType.StringType }),
                ) { entry ->
                    ProfileRoute(
                        userId = entry.arguments?.getString("userId").orEmpty(),
                        showBack = true,
                        graph = graph,
                        onBack = { navController.popBackStack() },
                        onOpenPost = { id, frame -> navController.navigate(Destinations.post(id, frame)) },
                        onOpenProfile = { navController.navigate(Destinations.profile(it)) },
                        modifier = screenInsets,
                    )
                }
                composable(
                    route = Destinations.Post,
                    arguments = listOf(
                        navArgument("postId") { type = NavType.StringType },
                        navArgument("frame") {
                            type = NavType.IntType
                            defaultValue = 0
                        },
                        navArgument("saveBlock") {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                    ),
                ) { entry ->
                    PostDetailRoute(
                        postId = entry.arguments?.getString("postId").orEmpty(),
                        graph = graph,
                        onBack = { navController.popBackStack() },
                        onOpenProfile = { navController.navigate(Destinations.profile(it)) },
                        onEdit = { navController.navigate(Destinations.composeEdit(it)) },
                        initialFrame = entry.arguments?.getInt("frame") ?: 0,
                        openSaveTemplate = entry.arguments?.getBoolean("saveBlock") ?: false,
                        modifier = screenInsets,
                    )
                }
                composable(AppTab.Search.route) {
                    SearchRoute(
                        graph = graph,
                        onOpenPost = { id, frame -> navController.navigate(Destinations.post(id, frame)) },
                        onOpenProfile = { navController.navigate(Destinations.profile(it)) },
                        modifier = Modifier.statusBarsPadding(),
                    )
                }
                composable(Destinations.Compose) {
                    ComposePostRoute(
                        graph = graph,
                        onBack = { navController.popBackStack() },
                        modifier = screenInsets,
                    )
                }
                composable(
                    route = Destinations.ComposeEdit,
                    arguments = listOf(navArgument("postId") { type = NavType.StringType }),
                ) { entry ->
                    ComposePostRoute(
                        graph = graph,
                        editPostId = entry.arguments?.getString("postId"),
                        onBack = { navController.popBackStack() },
                        modifier = screenInsets,
                    )
                }
            }
            }
        }
        com.arch.sns.feature.graph.ServerNoticeHost(Modifier.align(androidx.compose.ui.Alignment.TopCenter))
        com.arch.sns.CrashReport()
        }
    }
    }
}
