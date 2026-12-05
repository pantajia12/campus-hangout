package com.campushangout.android.feature.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campushangout.android.R
import com.campushangout.android.core.model.Category
import com.campushangout.android.core.model.CreateRoomBody
import com.campushangout.android.core.model.RoomDetail
import com.campushangout.android.core.model.RoomValues
import com.campushangout.android.core.model.UpdateRoomBody
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.MEETUP_ZONE
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.meetupDateTime
import com.campushangout.android.core.ui.meetupInstant
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.room.RoomRepository
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which fields failed validation, shown under each field. */
data class RoomFormErrors(
    val title: Boolean = false,
    val category: Boolean = false,
    val location: Boolean = false,
    val when_: Boolean = false,
    val nickname: Boolean = false,
) {
    val any: Boolean get() = title || category || location || when_ || nickname
}

data class RoomFormUiState(
    val editing: Boolean = false,
    val loading: Boolean = false,
    val categories: List<Category> = emptyList(),
    val title: String = "",
    val categoryId: Long? = null,
    val anonymous: Boolean = false,
    /** Host approval: people ask to join and the host accepts them. Off = anyone can join right away. */
    val approval: Boolean = false,
    val hostNickname: String = "",
    val description: String = "",
    val date: LocalDate = defaultStart().toLocalDate(),
    val time: LocalTime = defaultStart().toLocalTime(),
    val location: String = "",
    val maxMembers: Int = RoomValues.DEFAULT_MEMBERS,
    /** People already in the room; the capacity cannot go below this when editing. */
    val memberCount: Int = 1,
    val errors: RoomFormErrors = RoomFormErrors(),
    val submitting: Boolean = false,
    val error: UiText? = null,
)

/** Tomorrow at 14:00 Korea time, a friendly default for a new meetup. */
private fun defaultStart(): ZonedDateTime =
    ZonedDateTime.now(MEETUP_ZONE).plusDays(1).withHour(14).withMinute(0).withSecond(0).withNano(0)

sealed interface RoomFormEvent {
    data class Created(val roomId: Long) : RoomFormEvent
    data object Saved : RoomFormEvent
}

/** Create room (Figma 08) and, for hosts, edit room. [roomId] is null when creating. */
class RoomFormViewModel(
    private val roomId: Long?,
    private val rooms: RoomRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(RoomFormUiState(editing = roomId != null, loading = roomId != null))
    val state: StateFlow<RoomFormUiState> = _state.asStateFlow()

    private val _events = Channel<RoomFormEvent>(Channel.BUFFERED)
    val events: Flow<RoomFormEvent> = _events.receiveAsFlow()

    private var original: RoomDetail? = null

    init {
        viewModelScope.launch {
            val result = rooms.categories()
            if (result is ApiResult.Success) _state.update { it.copy(categories = result.data) }
        }
        if (roomId != null) loadRoom(roomId)
    }

    private fun loadRoom(id: Long) {
        viewModelScope.launch {
            when (val result = rooms.detail(id)) {
                is ApiResult.Success -> {
                    val room = result.data
                    original = room
                    val dateTime = meetupDateTime(room.startsAt)
                    _state.update {
                        it.copy(
                            loading = false,
                            title = room.title,
                            categoryId = room.category.id,
                            anonymous = room.mode == RoomValues.MODE_ANONYMOUS,
                            approval = room.joinPolicy == RoomValues.POLICY_APPROVAL,
                            description = room.description,
                            date = dateTime?.first ?: it.date,
                            time = dateTime?.second ?: it.time,
                            location = room.location,
                            maxMembers = room.maxMembers,
                            memberCount = room.memberCount,
                        )
                    }
                }
                else -> _state.update { it.copy(loading = false, error = result.toUiText()) }
            }
        }
    }

    fun onTitle(value: String) = _state.update {
        it.copy(title = value.take(RoomValues.TITLE_MAX), errors = it.errors.copy(title = false))
    }

    fun onCategory(id: Long) = _state.update { it.copy(categoryId = id, errors = it.errors.copy(category = false)) }

    fun onAnonymous(value: Boolean) = _state.update { it.copy(anonymous = value, errors = it.errors.copy(nickname = false)) }

    fun onApproval(value: Boolean) = _state.update { it.copy(approval = value) }

    fun onNickname(value: String) = _state.update {
        it.copy(hostNickname = value.take(RoomValues.NICKNAME_MAX), errors = it.errors.copy(nickname = false))
    }

    fun onDescription(value: String) = _state.update { it.copy(description = value.take(RoomValues.DESCRIPTION_MAX)) }

    fun onDate(value: LocalDate) = _state.update { it.copy(date = value, errors = it.errors.copy(when_ = false)) }

    fun onTime(value: LocalTime) = _state.update { it.copy(time = value, errors = it.errors.copy(when_ = false)) }

    fun onLocation(value: String) = _state.update {
        it.copy(location = value.take(RoomValues.LOCATION_MAX), errors = it.errors.copy(location = false))
    }

    fun changeMaxMembers(delta: Int) = _state.update {
        val min = maxOf(RoomValues.MIN_MEMBERS, it.memberCount)
        it.copy(maxMembers = (it.maxMembers + delta).coerceIn(min, RoomValues.MAX_MEMBERS))
    }

    fun submit() {
        val s = _state.value
        if (s.submitting || s.loading) return
        val start = s.date.atTime(s.time).atZone(MEETUP_ZONE)
        val errors = RoomFormErrors(
            title = s.title.isBlank(),
            category = s.categoryId == null,
            location = s.location.isBlank(),
            when_ = !start.isAfter(ZonedDateTime.now(MEETUP_ZONE)),
            nickname = !s.editing && s.anonymous && s.hostNickname.trim().length !in RoomValues.NICKNAME_MIN..RoomValues.NICKNAME_MAX,
        )
        if (errors.any) {
            _state.update { it.copy(errors = errors, error = UiText.Res(R.string.room_form_check)) }
            return
        }
        _state.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            val startsAt = meetupInstant(s.date, s.time)
            if (roomId == null) {
                val body = CreateRoomBody(
                    title = s.title.trim(),
                    description = s.description.trim().ifEmpty { null },
                    categoryId = s.categoryId ?: return@launch,
                    startsAt = startsAt,
                    location = s.location.trim(),
                    maxMembers = s.maxMembers,
                    mode = if (s.anonymous) RoomValues.MODE_ANONYMOUS else RoomValues.MODE_REAL_NAME,
                    joinPolicy = policyOf(s.approval),
                    hostNickname = if (s.anonymous) s.hostNickname.trim() else null,
                )
                when (val result = rooms.create(body)) {
                    is ApiResult.Success -> _events.send(RoomFormEvent.Created(result.data.id))
                    else -> _state.update { it.copy(error = result.toUiText()) }
                }
            } else {
                val before = original
                val body = UpdateRoomBody(
                    title = s.title.trim().takeIf { it != before?.title },
                    description = s.description.trim().takeIf { it != before?.description },
                    startsAt = startsAt.takeIf { it != before?.startsAt },
                    location = s.location.trim().takeIf { it != before?.location },
                    maxMembers = s.maxMembers.takeIf { it != before?.maxMembers },
                    joinPolicy = policyOf(s.approval).takeIf { it != before?.joinPolicy },
                )
                when (val result = rooms.update(roomId, body)) {
                    is ApiResult.Success -> _events.send(RoomFormEvent.Saved)
                    else -> _state.update { it.copy(error = result.toUiText()) }
                }
            }
            _state.update { it.copy(submitting = false) }
        }
    }
}

private fun policyOf(approval: Boolean): String =
    if (approval) RoomValues.POLICY_APPROVAL else RoomValues.POLICY_OPEN
