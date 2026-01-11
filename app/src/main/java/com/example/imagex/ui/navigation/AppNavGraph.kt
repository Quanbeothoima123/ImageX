package com.example.imagex.ui.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.imagex.ui.screens.*
import kotlinx.coroutines.flow.StateFlow

@Composable
fun AppNavGraph(
    navController: NavHostController,
    innerPadding: PaddingValues
) {
    NavHost(
        navController = navController,
        startDestination = Routes.PHOTOS,
        modifier = Modifier.padding(innerPadding)
    ) {

        composable(Routes.PHOTOS) {
            PhotosScreen(
                onOpenSecureSpace = { navController.navigate(Routes.VAULT_LOGIN) },
                onOpenFolder = { bucketId, folderName ->
                    navController.navigate(Routes.folderRoute(bucketId, folderName))
                }
            )
        }

        composable(Routes.FOR_YOU) { ForYouScreen() }

        // ----------------- VAULT -----------------

        composable(Routes.VAULT_LOGIN) {
            VaultLoginScreen(
                onConfirm = { navController.navigate(Routes.VAULT_HOME) }
            )
        }

        composable(Routes.VAULT_HOME) {
            VaultHomeScreen(
                onOpenVaultFolder = { folderName ->
                    navController.navigate(Routes.vaultFolderRoute(folderName))
                }
            )
        }

        composable(
            route = "${Routes.VAULT_FOLDER}/{folderName}",
            arguments = listOf(
                navArgument("folderName") { type = NavType.StringType }
            )
        ) { backStack ->
            val folderName = backStack.arguments?.getString("folderName").orEmpty()

            // ✅ IMPORTANT: default -1 (NOT 0) so it won't force-scroll to top
            val lastViewedIndexFlow: StateFlow<Int> =
                backStack.savedStateHandle.getStateFlowCompat("lastViewedIndex", -1)
            val lastViewedIndex by lastViewedIndexFlow.collectAsState()

            VaultFolderPhotosScreen(
                folderName = folderName,
                lastViewedIndex = lastViewedIndex,
                onBack = { navController.popBackStack() },
                onOpenViewer = { startIndex ->
                    navController.navigate(Routes.vaultViewerRoute(folderName, startIndex))
                }
            )
        }

        composable(
            route = "${Routes.VAULT_VIEWER}/{folderName}/{startIndex}",
            arguments = listOf(
                navArgument("folderName") { type = NavType.StringType },
                navArgument("startIndex") { type = NavType.IntType }
            )
        ) { backStack ->
            val folderName = backStack.arguments?.getString("folderName").orEmpty()
            val startIndex = backStack.arguments?.getInt("startIndex") ?: 0

            VaultViewerScreen(
                folderName = folderName,
                startIndex = startIndex,
                onBack = { lastIndex ->
                    // ✅ Save last viewed index back to VaultFolderPhotosScreen
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set("lastViewedIndex", lastIndex)

                    navController.popBackStack()
                }
            )
        }

        // ----------------- DEVICE FOLDERS (PUBLIC) -----------------

        composable(
            route = "${Routes.FOLDER}/{bucketId}/{folderName}",
            arguments = listOf(
                navArgument("bucketId") { type = NavType.LongType },
                navArgument("folderName") { type = NavType.StringType }
            )
        ) { backStack ->
            val bucketId = backStack.arguments?.getLong("bucketId") ?: -1L
            val folderName = backStack.arguments?.getString("folderName").orEmpty()

            // ✅ IMPORTANT: default -1
            val lastViewedIndexFlow: StateFlow<Int> =
                backStack.savedStateHandle.getStateFlowCompat("lastViewedIndex", -1)
            val lastViewedIndex by lastViewedIndexFlow.collectAsState()

            FolderPhotosScreen(
                bucketId = bucketId,
                folderName = folderName,
                lastViewedIndex = lastViewedIndex,
                onBack = { navController.popBackStack() },
                onOpenViewer = { startIndex ->
                    navController.navigate(Routes.viewerRoute(bucketId, folderName, startIndex))
                }
            )
        }

        composable(
            route = "${Routes.VIEWER}/{bucketId}/{folderName}/{startIndex}",
            arguments = listOf(
                navArgument("bucketId") { type = NavType.LongType },
                navArgument("folderName") { type = NavType.StringType },
                navArgument("startIndex") { type = NavType.IntType }
            )
        ) { backStack ->
            val bucketId = backStack.arguments?.getLong("bucketId") ?: -1L
            val folderName = backStack.arguments?.getString("folderName").orEmpty()
            val startIndex = backStack.arguments?.getInt("startIndex") ?: 0

            PhotoViewerScreen(
                bucketId = bucketId,
                folderName = folderName,
                startIndex = startIndex,
                onBack = { lastIndex ->
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set("lastViewedIndex", lastIndex)

                    navController.popBackStack()
                },
                onEdit = { index ->
                    navController.navigate(Routes.editorRoute(bucketId, folderName, index))
                }
            )
        }

        // Editor giữ nguyên
        composable(
            route = "${Routes.EDITOR}/{bucketId}/{folderName}/{index}",
            arguments = listOf(
                navArgument("bucketId") { type = NavType.LongType },
                navArgument("folderName") { type = NavType.StringType },
                navArgument("index") { type = NavType.IntType }
            )
        ) { backStack ->
            val folderName = backStack.arguments?.getString("folderName").orEmpty()
            val index = backStack.arguments?.getInt("index") ?: 0

            EditorScreen(
                folderName = folderName,
                index = index,
                onBack = { navController.popBackStack() }
            )
        }

        // ✅ Bạn có thể giữ SelectionScreen route hoặc bỏ, nhưng không dùng nữa vẫn ok.
        // Nếu muốn bỏ hẳn route SELECTION thì mình sẽ dọn sau.
    }
}

private fun <T> SavedStateHandle.getStateFlowCompat(key: String, initial: T): StateFlow<T> {
    return this.getStateFlow(key, initial)
}
