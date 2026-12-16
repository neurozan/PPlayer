package io.github.pdjm.pplayer.ui

import android.app.Application
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.container
import io.github.pdjm.pplayer.data.LoadError
import io.github.pdjm.pplayer.data.SyncCoordinator
import io.github.pdjm.pplayer.data.db.ChannelEntity
import io.github.pdjm.pplayer.data.xtream.AccountInput
import io.github.pdjm.pplayer.data.xtream.XtreamAccount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The active screen. */
sealed interface Screen {
    data object Loading : Screen
    data class Setup(val mode: SetupMode) : Screen
    /**
     * Channels page, with the search in place of its top bar while [AppViewModel.searching], and
     * the channel playing shown above the list.
     */
    data object Home : Screen
    data object Settings : Screen
    /** The channel playing in full screen. */
    data object Player : Screen
}

/** FIRST: no source yet (Back leaves the app). EDIT: from the settings (cancel goes back to them). */
enum class SetupMode { FIRST, EDIT }

/**
 * Navigation, the account (start-up, setup, erase) and the periodic upkeep. What plays is the
 * PlaybackController's; this only tells it whether the video is on screen.
 */
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.container
    private val repository = app.channels
    private val playback = app.playback
    private val sync = app.sync

    private val _screen = MutableStateFlow<Screen>(Screen.Loading)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    data class SetupState(
        val busy: Boolean = false,
        val error: LoadError? = null,
        val inputError: AccountInput.Problem? = null,
    )

    private val _setup = MutableStateFlow(SetupState())
    val setup: StateFlow<SetupState> = _setup.asStateFlow()

    /** Search shown in place of the channels page top bar. */
    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    /** Connection to a new source, cancelled by Back */
    private var setupJob: Job? = null

    init {
        // The video plays on the channels page and in full screen; elsewhere it is set aside
        viewModelScope.launch {
            _screen.collect { playback.setShown(it == Screen.Home || it == Screen.Player) }
        }
        viewModelScope.launch { restore() }
        // On screen: the checks now, then every hour; out of sight, downloads stop
        viewModelScope.launch {
            app.foreground.collectLatest { onScreen ->
                if (!onScreen) {
                    sync.stopForBackground()
                    return@collectLatest
                }
                while (true) {
                    maintain()
                    delay(SyncCoordinator.HOUR_MS)
                }
            }
        }
    }

    /** Startup: the saved source, or the setup when there is none (or it cannot be read). */
    private suspend fun restore() {
        // A new start of the screens: nothing of an earlier one plays on
        playback.reset()
        if (repository.restore()) {
            _screen.value = Screen.Home
            openLastChannel()
            sync.maintain()
        } else {
            _screen.value = Screen.Setup(SetupMode.FIRST)
        }
    }

    // ---- Navigation -------------------------------------------------------------

    fun setSearching(on: Boolean) {
        _searching.value = on
    }

    fun openSettings() {
        _screen.value = Screen.Settings
    }

    /** False when there is nothing to go back to (the activity then finishes). */
    fun back(): Boolean {
        // Connecting: Back stops it (the current source stays); a second Back leaves the screen
        if (_setup.value.busy) {
            setupJob?.cancel()
            return true
        }
        when (val current = _screen.value) {
            // Full screen: back to the picture above the list, still playing
            Screen.Player -> _screen.value = Screen.Home
            is Screen.Setup -> when (current.mode) {
                SetupMode.FIRST -> return false
                SetupMode.EDIT -> _screen.value = Screen.Settings
            }
            Screen.Settings -> _screen.value = Screen.Home
            Screen.Home -> when {
                _searching.value -> _searching.value = false
                // The picture above the list closes before the app does
                playback.chosen.value != null -> stopWatching()
                else -> return false
            }
            Screen.Loading -> return false
        }
        return true
    }

    /**
     * Plays [channel] in the picture above the list (or in full screen, when there).
     * The channel already playing, chosen again in the list, opens in full screen.
     */
    fun play(channel: ChannelEntity) {
        if (_screen.value == Screen.Home && playback.chosen.value?.id == channel.id) {
            _screen.value = Screen.Player
            return
        }
        playback.choose(channel)
    }

    /** Full screen on or off for the channel playing (its buttons, or the phone turned). */
    fun fullScreen(on: Boolean) {
        when {
            on && _screen.value == Screen.Home && playback.chosen.value != null -> _screen.value = Screen.Player
            !on && _screen.value == Screen.Player -> _screen.value = Screen.Home
        }
    }

    /** Playback stops and the picture above the list goes away; the previous channel is kept. */
    fun stopWatching() {
        playback.close()
        if (_screen.value == Screen.Player) _screen.value = Screen.Home
    }

    /** Start-up on the channel watched last. */
    private suspend fun openLastChannel() {
        val id = app.settings.lastChannelId.takeIf { it >= 0 } ?: return
        val channel = withContext(Dispatchers.IO) { app.database.channels().get(id) } ?: return
        // A channel chosen while this was read stands
        if (playback.chosen.value == null) play(channel)
    }

    // ---- Setup ------------------------------------------------------------------

    /** The current source, for the edit form (server and username filled in). */
    val currentAccount: XtreamAccount? get() = repository.account.value

    /** The setup form for the current source (from the settings). */
    fun editSource() {
        // No failure of an earlier attempt on the new form
        _setup.value = SetupState()
        _screen.value = Screen.Setup(SetupMode.EDIT)
    }

    /**
     * Connects the source typed in the setup. Editing, an empty password keeps the current one
     * when the server and username are the same.
     */
    fun connect(server: String, username: String, password: String) {
        // First: the keyboard can still submit while connecting, and must not reset busy
        if (_setup.value.busy) return
        val current = repository.account.value
        val editing = (_screen.value as? Screen.Setup)?.mode == SetupMode.EDIT
        val keepPassword = editing && password.isEmpty() && current != null
        val account = AccountInput.parse(server, username, if (keepPassword) current!!.password else password).getOrElse {
            _setup.value = SetupState(inputError = (it as? AccountInput.InputError)?.problem)
            return
        }
        // Another server or username needs its own password
        if (keepPassword && !account.sameProvider(current!!)) {
            _setup.value = SetupState(inputError = AccountInput.Problem.PASSWORD)
            return
        }
        start(account)
    }

    private fun start(account: XtreamAccount) {
        _setup.value = SetupState(busy = true)
        setupJob = viewModelScope.launch {
            val previousAccount = repository.account.value
            try {
                // A refresh or guide sync of the current source is stopped, the new source goes first
                sync.alone { repository.connect(account) }
                _setup.value = SetupState()
                accountConnected()
            } catch (e: CancellationException) {
                // A commit already in progress finishes even if Back was pressed.
                if (repository.account.value != previousAccount) accountConnected()
                throw e
            } catch (e: Exception) {
                _setup.value = SetupState(error = LoadError.from(e))
            } finally {
                _setup.update { it.copy(busy = false) }
            }
        }
    }

    private fun accountConnected() {
        resetTo(Screen.Home)
        // The new channels get their guide
        sync.maintain()
    }

    /** Another source, or none: nothing of the previous one stays on screen. */
    private fun resetTo(screen: Screen) {
        playback.reset()
        _searching.value = false
        _screen.value = screen
    }

    // ---- Maintenance: automatic channel refresh and guide sync (SyncCoordinator) -------

    /** App back in front: catch up with what is stale (start-up does it once the account is read). */
    private fun maintain() {
        if (_screen.value != Screen.Loading) sync.maintain()
    }

    fun eraseAll() {
        viewModelScope.launch {
            try {
                playback.reset()
                sync.alone { repository.eraseAll() }
                // Only logos: a failure here must not keep the screens of an account already erased
                withContext(Dispatchers.IO) {
                    runCatching {
                        val loader = SingletonImageLoader.get(getApplication<Application>())
                        loader.memoryCache?.clear()
                        loader.diskCache?.clear()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(getApplication<Application>(), R.string.settings_erase_failed, Toast.LENGTH_LONG).show()
                return@launch
            }
            _setup.value = SetupState()
            resetTo(Screen.Setup(SetupMode.FIRST))
        }
    }
}
