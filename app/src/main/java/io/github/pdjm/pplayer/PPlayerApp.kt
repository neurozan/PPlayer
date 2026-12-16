package io.github.pdjm.pplayer

import android.app.Application
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Log as Media3Log
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import io.github.pdjm.pplayer.data.ChannelRepository
import io.github.pdjm.pplayer.data.SyncCoordinator
import io.github.pdjm.pplayer.data.Settings
import io.github.pdjm.pplayer.data.db.AppDatabase
import io.github.pdjm.pplayer.data.epg.GuideRepository
import io.github.pdjm.pplayer.data.Http
import io.github.pdjm.pplayer.data.xtream.XtreamClient
import io.github.pdjm.pplayer.player.LivePlayer
import io.github.pdjm.pplayer.player.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

class PPlayerApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        // Media3 writes some failures with the stream address (an HLS playlist, for one), which
        // holds the username and password: nothing from it in release builds (PPlayerDiag stays)
        if (!BuildConfig.DEBUG) Media3Log.setLogLevel(Media3Log.LOG_LEVEL_OFF)
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.http })) }
            .build()
}

/** Objects shared by the whole app, created once. */
class AppContainer(context: Context) {
    /** Work that belongs to the app, not to a screen (main thread). */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val http = Http.client()
    val settings = Settings(context)
    val database = AppDatabase.open(context)
    val guide = GuideRepository(database, http)
    val channels = ChannelRepository(
        db = database,
        loader = XtreamClient(http),
        settings = settings,
    )
    /** Refresh, guide downloads, connect and erase: one at a time */
    val sync = SyncCoordinator(scope, channels, guide, settings)
    /** The player for the life of the app. The engine itself is only built at the first playback. */
    val player = LivePlayer(context)
    /**
     * App on screen (between onStart and onStop; the picture-in-picture window counts as on
     * screen). Set by the activity only; playback and the periodic work follow it.
     */
    val foreground = MutableStateFlow(false)
    /** What plays, how, and its recovery: one place for the whole app. */
    val playback = PlaybackController(player, channels, settings, foreground, scope)
}

val Context.container: AppContainer get() = (applicationContext as PPlayerApp).container
