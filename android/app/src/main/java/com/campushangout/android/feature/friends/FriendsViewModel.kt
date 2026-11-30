package com.campushangout.android.feature.friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campushangout.android.R
import com.campushangout.android.core.model.Friend
import com.campushangout.android.core.model.FriendValues
import com.campushangout.android.core.model.Knock
import com.campushangout.android.core.model.Person
import com.campushangout.android.core.model.Recommendation
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.auth.AuthRepository
import com.campushangout.android.data.chat.ChatSocket
import com.campushangout.android.data.friend.FriendRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FriendsTab { RECOMMENDED, FRIENDS, KNOCKS }

data class FriendsUiState(
    val tab: FriendsTab = FriendsTab.RECOMMENDED,
    val recommendations: List<Recommendation> = emptyList(),
    val friends: List<Friend> = emptyList(),
    val received: List<Knock> = emptyList(),
    val sent: List<Knock> = emptyList(),
    /** Names for the ids in recommendations. */
    val interests: Map<Long, String> = emptyMap(),
    val languages: Map<Long, String> = emptyMap(),
    val loading: Boolean = true,
    val error: UiText? = null,
    /** The person in the Knock sheet. */
    val knockTarget: Person? = null,
    val sending: Boolean = false,
    val sendError: UiText? = null,
    /** Knocks being accepted, declined or canceled right now. */
    val busy: Set<Long> = emptySet(),
)

sealed interface FriendsEvent {
    data class OpenChat(val roomId: Long) : FriendsEvent
    data class Message(val text: UiText) : FriendsEvent
}

/** Figma "Find friends": recommendations, my friends, and Knocks I received or sent. */
class FriendsViewModel(
    private val friends: FriendRepository,
    private val auth: AuthRepository,
    socket: ChatSocket,
) : ViewModel() {

    private val _state = MutableStateFlow(FriendsUiState())
    val state: StateFlow<FriendsUiState> = _state.asStateFlow()

    private val _events = Channel<FriendsEvent>(Channel.BUFFERED)
    val events: Flow<FriendsEvent> = _events.receiveAsFlow()

    private var loadJob: Job? = null
    private var soonJob: Job? = null

    init {
        load()
        loadOptions()
        viewModelScope.launch {
            socket.events.collect { event ->
                if (event.type == FriendValues.SOCKET_KNOCK_RECEIVED || event.type == FriendValues.SOCKET_KNOCK_ACCEPTED) loadSoon()
            }
        }
    }

    fun selectTab(tab: FriendsTab) = _state.update { it.copy(tab = tab) }

    /** Everything at once, so the tab counts are right whichever tab is open. */
    fun load() {
        loadJob?.cancel()
        _state.update { it.copy(loading = it.recommendations.isEmpty() && it.friends.isEmpty() && it.received.isEmpty(), error = null) }
        loadJob = viewModelScope.launch {
            val recommended = async { friends.recommendations() }
            val mine = async { friends.friends() }
            val received = async { friends.received() }
            val sent = async { friends.sent() }
            val results = listOf(recommended.await(), mine.await(), received.await(), sent.await())
            val failure = results.firstOrNull { it !is ApiResult.Success }
            _state.update { state ->
                state.copy(
                    loading = false,
                    error = failure?.toUiText(),
                    recommendations = (recommended.await() as? ApiResult.Success)?.data ?: state.recommendations,
                    friends = (mine.await() as? ApiResult.Success)?.data ?: state.friends,
                    received = (received.await() as? ApiResult.Success)?.data ?: state.received,
                    sent = (sent.await() as? ApiResult.Success)?.data ?: state.sent,
                )
            }
        }
    }

    fun openKnock(person: Person) = _state.update { it.copy(knockTarget = person, sendError = null) }

    fun closeKnock() = _state.update { if (it.sending) it else it.copy(knockTarget = null, sendError = null) }

    fun send(message: String) {
        val target = _state.value.knockTarget ?: return
        if (_state.value.sending || message.isBlank()) return
        _state.update { it.copy(sending = true, sendError = null) }
        viewModelScope.launch {
            when (val result = friends.send(target.userId, message)) {
                is ApiResult.Success -> {
                    _state.update { state ->
                        state.copy(
                            sending = false,
                            knockTarget = null,
                            recommendations = state.recommendations.filterNot { it.user.userId == target.userId },
                            sent = listOf(result.data) + state.sent,
                        )
                    }
                    _events.send(FriendsEvent.Message(UiText.Res(R.string.knock_sent, listOf(target.displayName))))
                }
                else -> {
                    val error = result.toUiText(
                        mapOf(
                            FriendValues.ERROR_ALREADY_PENDING to R.string.knock_error_pending,
                            FriendValues.ERROR_ALREADY_FRIENDS to R.string.knock_error_friends,
                            FriendValues.ERROR_TARGET_NOT_FOUND to R.string.knock_error_gone,
                        ),
                    )
                    _state.update { it.copy(sending = false, sendError = error) }
                    if (result is ApiResult.Failure) load()
                }
            }
        }
    }

    /** Accepting opens the new 1:1 chat. */
    fun accept(knock: Knock) = decide(knock) {
        when (val result = friends.accept(knock.id)) {
            is ApiResult.Success -> {
                _events.send(FriendsEvent.OpenChat(result.data))
                null
            }
            else -> result
        }
    }

    fun decline(knock: Knock) = decide(knock) { friends.decline(knock.id).takeUnless { it is ApiResult.Success } }

    fun cancel(knock: Knock) = decide(knock) { friends.cancel(knock.id).takeUnless { it is ApiResult.Success } }

    /** [call] returns the failure, or null when it worked. Either way the lists are reloaded. */
    private fun decide(knock: Knock, call: suspend () -> ApiResult<*>?) {
        if (knock.id in _state.value.busy) return
        _state.update { it.copy(busy = it.busy + knock.id) }
        viewModelScope.launch {
            val failure = call()
            if (failure == null) {
                _state.update { state ->
                    state.copy(received = state.received.filterNot { it.id == knock.id }, sent = state.sent.filterNot { it.id == knock.id })
                }
            } else {
                val text = failure.toUiText(mapOf(FriendValues.ERROR_NOT_FOUND to R.string.knock_error_answered))
                _events.send(FriendsEvent.Message(text))
            }
            _state.update { it.copy(busy = it.busy - knock.id) }
            load()
        }
    }

    private fun loadOptions() {
        viewModelScope.launch {
            val interests = async { auth.interests() }
            val languages = async { auth.languages() }
            _state.update { state ->
                state.copy(
                    interests = (interests.await() as? ApiResult.Success)?.data?.associate { it.id to it.name } ?: state.interests,
                    languages = (languages.await() as? ApiResult.Success)?.data?.associate { it.id to it.name } ?: state.languages,
                )
            }
        }
    }

    /** One reload for a burst of events. */
    private fun loadSoon() {
        soonJob?.cancel()
        soonJob = viewModelScope.launch {
            delay(RELOAD_DELAY_MS)
            load()
        }
    }

    private companion object {
        const val RELOAD_DELAY_MS = 300L
    }
}
