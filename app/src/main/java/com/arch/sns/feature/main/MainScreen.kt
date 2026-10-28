package com.arch.sns.feature.main

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.arch.sns.core.designsystem.EditorialPaper
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.feature.post.ComposePostRoute
import com.arch.sns.feature.feed.EditorialFeedScreen
import com.arch.sns.feature.feed.FeedRoute
import com.arch.sns.feature.post.PostDetailRoute
import com.arch.sns.feature.profile.EditorialProfileScreen
import com.arch.sns.feature.profile.ProfileRoute
import com.arch.sns.feature.search.SearchRoute

private object Destinations {
    const val Feed = "feed"
    const val Me = "me"
    const val Compose = "compose"
    const val Search = "search"
    const val Timeline = "timeline"
    const val Post = "post/{postId}"
    const val Profile = "profile/{userId}"

    fun post(postId: String) = "post/$postId"

    fun profile(userId: String) = "profile/$userId"
}

@Composable
fun MainScreen(
    graph: SocialGraph,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val screenInsets = Modifier.statusBarsPadding().navigationBarsPadding()

    Scaffold(
        modifier = modifier,
        containerColor = EditorialPaper,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Destinations.Feed,
            modifier = Modifier.padding(padding),
        ) {
            composable(Destinations.Feed) {
                EditorialFeedScreen(
                    onCompose = { navController.navigate(Destinations.Compose) },
                    onSearch = { navController.navigate(Destinations.Search) },
                    onProfile = { navController.navigate(Destinations.Me) },
                    onOpenTimeline = { navController.navigate(Destinations.Timeline) },
                )
            }
            composable(Destinations.Timeline) {
                FeedRoute(
                    graph = graph,
                    onBack = { navController.popBackStack() },
                    onOpenPost = { navController.navigate(Destinations.post(it)) },
                    onOpenProfile = { navController.navigate(Destinations.profile(it)) },
                    onCompose = { navController.navigate(Destinations.Compose) },
                    modifier = screenInsets,
                )
            }
            composable(Destinations.Me) {
                EditorialProfileScreen(
                    onCompose = { navController.navigate(Destinations.Compose) },
                    onFeed = { navController.popBackStack() },
                    onExplore = { navController.navigate(Destinations.Search) },
                    onNotifications = { navController.navigate(Destinations.Timeline) },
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
                    onOpenPost = { navController.navigate(Destinations.post(it)) },
                    onOpenProfile = { navController.navigate(Destinations.profile(it)) },
                    modifier = screenInsets,
                )
            }
            composable(
                route = Destinations.Post,
                arguments = listOf(navArgument("postId") { type = NavType.StringType }),
            ) { entry ->
                PostDetailRoute(
                    postId = entry.arguments?.getString("postId").orEmpty(),
                    graph = graph,
                    onBack = { navController.popBackStack() },
                    onOpenProfile = { navController.navigate(Destinations.profile(it)) },
                    modifier = screenInsets,
                )
            }
            composable(Destinations.Search) {
                SearchRoute(
                    graph = graph,
                    onBack = { navController.popBackStack() },
                    onOpenPost = { navController.navigate(Destinations.post(it)) },
                    onOpenProfile = { navController.navigate(Destinations.profile(it)) },
                    modifier = screenInsets,
                )
            }
            composable(Destinations.Compose) {
                ComposePostRoute(
                    graph = graph,
                    onBack = { navController.popBackStack() },
                    modifier = screenInsets,
                )
            }
        }
    }
}
