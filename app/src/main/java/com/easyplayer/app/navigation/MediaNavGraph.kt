package com.easyplayer.app.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.navigation
import com.easyplayer.app.feature.player.PlayerActivity
import com.easyplayer.app.feature.player.utils.PlayerApi
import com.easyplayer.app.feature.videopicker.navigation.MediaPickerRoute
import com.easyplayer.app.feature.videopicker.navigation.historyScreen
import com.easyplayer.app.feature.videopicker.navigation.mediaPickerScreen
import com.easyplayer.app.feature.videopicker.navigation.navigateToHistory
import com.easyplayer.app.feature.videopicker.navigation.navigateToMediaPickerScreen
import com.easyplayer.app.feature.videopicker.navigation.navigateToSearch
import com.easyplayer.app.feature.videopicker.navigation.searchScreen
import com.easyplayer.app.settings.navigation.navigateToSettings
import kotlinx.serialization.Serializable

@Serializable
data object MediaRootRoute

fun NavGraphBuilder.mediaNavGraph(
    context: Context,
    navController: NavHostController,
) {
    val playVideos: (List<Uri>) -> Unit = { uris ->
        val intent = Intent(context, PlayerActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = uris.first()
            putParcelableArrayListExtra(PlayerApi.API_PLAYLIST, ArrayList(uris))
        }
        context.startActivity(intent)
    }

    navigation<MediaRootRoute>(startDestination = MediaPickerRoute()) {
        mediaPickerScreen(
            onNavigateUp = navController::navigateUp,
            onPlayVideo = { uri ->
                val intent = Intent(context, PlayerActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = uri
                }
                context.startActivity(intent)
            },
            onPlayVideos = playVideos,
            onFolderClick = navController::navigateToMediaPickerScreen,
            onSettingsClick = navController::navigateToSettings,
            onSearchClick = navController::navigateToSearch,
            onHistoryClick = navController::navigateToHistory,
        )

        searchScreen(
            onNavigateUp = navController::navigateUp,
            onPlayVideo = { uri ->
                val intent = Intent(context, PlayerActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = uri
                }
                context.startActivity(intent)
            },
            onFolderClick = navController::navigateToMediaPickerScreen,
        )

        historyScreen(
            onNavigateUp = navController::navigateUp,
            onPlayVideos = { uris, startUri, positionMs ->
                val intent = Intent(context, PlayerActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    // Start from the clicked video; the playlist keeps the original order
                    // so "next" continues with the following video in that list.
                    data = startUri
                    putParcelableArrayListExtra(PlayerApi.API_PLAYLIST, ArrayList(uris))
                    if (positionMs != null && positionMs > 0L) {
                        putExtra(PlayerApi.API_POSITION, positionMs.toInt())
                    }
                }
                context.startActivity(intent)
            },
        )
    }
}
