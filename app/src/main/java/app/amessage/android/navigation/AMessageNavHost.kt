package app.amessage.android.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.amessage.android.features.compose.ComposeScreen
import app.amessage.android.features.conversation.ConversationScreen
import app.amessage.android.features.creator.AboutAppScreen
import app.amessage.android.features.creator.AboutCreatorScreen
import app.amessage.android.features.inbox.InboxScreen
import app.amessage.android.features.settings.SettingsScreen
import app.amessage.android.features.shitty.ShittyOnesScreen

object Routes {
    const val INBOX = "inbox"
    const val SHITTY_ONES = "shitty_ones"
    const val SETTINGS = "settings"
    const val ABOUT_CREATOR = "about_creator"
    const val ABOUT_APP = "about_app"
    const val CONVERSATION = "conversation/{conversationId}"
    const val COMPOSE = "compose?recipient={recipient}&body={body}"

    fun conversation(id: String): String = "conversation/${Uri.encode(id)}"
    fun compose(recipient: String = "", body: String = ""): String =
        "compose?recipient=${Uri.encode(recipient)}&body=${Uri.encode(body)}"
}

/**
 * Pure, minimal iOS-style push navigation with smooth horizontal slide transitions.
 * Zero bulky bottom-navigation bar, zero Email routes — pure SMS perfection.
 */
@Composable
fun AMessageNavHost(
    deepLinkConversationId: String? = null,
    deepLinkRecipient: String? = null,
    deepLinkBody: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()

    LaunchedEffect(deepLinkConversationId, deepLinkRecipient, deepLinkBody) {
        when {
            !deepLinkConversationId.isNullOrBlank() -> {
                navController.navigate(Routes.conversation(deepLinkConversationId))
                onDeepLinkConsumed()
            }
            !deepLinkRecipient.isNullOrBlank() || !deepLinkBody.isNullOrBlank() -> {
                navController.navigate(Routes.compose(deepLinkRecipient.orEmpty(), deepLinkBody.orEmpty()))
                onDeepLinkConsumed()
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.INBOX,
        enterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, animationSpec = tween(240))
        },
        exitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Start, animationSpec = tween(240)) { it / 4 }
        },
        popEnterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.End, animationSpec = tween(240)) { it / 4 }
        },
        popExitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, animationSpec = tween(240))
        }
    ) {
        composable(Routes.INBOX) {
            InboxScreen(
                onOpenConversation = { id -> navController.navigate(Routes.conversation(id)) },
                onOpenCompose = { navController.navigate(Routes.compose()) },
                onOpenShittyOnes = { navController.navigate(Routes.SHITTY_ONES) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) }
            )
        }
        composable(Routes.SHITTY_ONES) {
            ShittyOnesScreen(
                onBack = { navController.popBackStack() },
                onOpenConversation = { id -> navController.navigate(Routes.conversation(id)) }
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenAboutCreator = { navController.navigate(Routes.ABOUT_CREATOR) },
                onOpenAboutApp = { navController.navigate(Routes.ABOUT_APP) }
            )
        }
        composable(Routes.ABOUT_CREATOR) {
            AboutCreatorScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.ABOUT_APP) {
            AboutAppScreen(onBack = { navController.popBackStack() })
        }
        composable(
            route = Routes.CONVERSATION,
            arguments = listOf(navArgument("conversationId") { type = NavType.StringType })
        ) {
            ConversationScreen(
                onBack = { navController.popBackStack() },
                onForwardText = { body -> navController.navigate(Routes.compose(body = body)) }
            )
        }
        composable(
            route = Routes.COMPOSE,
            arguments = listOf(
                navArgument("recipient") { type = NavType.StringType; defaultValue = "" },
                navArgument("body") { type = NavType.StringType; defaultValue = "" }
            )
        ) { entry ->
            ComposeScreen(
                initialRecipient = entry.arguments?.getString("recipient"),
                initialBody = entry.arguments?.getString("body"),
                onBack = { navController.popBackStack() },
                onSentNavigate = { convId ->
                    navController.popBackStack()
                    navController.navigate(Routes.conversation(convId))
                }
            )
        }
    }
}
