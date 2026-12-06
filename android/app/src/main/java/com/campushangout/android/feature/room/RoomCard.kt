package com.campushangout.android.feature.room

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.campushangout.android.R
import com.campushangout.android.core.model.MemberView
import com.campushangout.android.core.model.RoomSummary
import com.campushangout.android.core.model.RoomValues
import com.campushangout.android.core.model.isAnonymous
import com.campushangout.android.core.model.isJoined
import com.campushangout.android.core.ui.formatMeetupTime
import com.campushangout.android.core.ui.label
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChAvatarStack
import com.campushangout.android.designsystem.component.StackPerson
import com.campushangout.android.designsystem.component.ChBadge
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.theme.ChTheme
import com.campushangout.android.designsystem.theme.Spacing

/** What the card's button does for this room. */
enum class RoomCardAction { Join, AskToJoin, OpenChat, Requested, Full, Ended, Canceled }

fun RoomSummary.cardAction(): RoomCardAction = when {
    isJoined -> RoomCardAction.OpenChat
    status == RoomValues.STATUS_CANCELED -> RoomCardAction.Canceled
    status == RoomValues.STATUS_ENDED -> RoomCardAction.Ended
    myStatus == RoomValues.MY_PENDING -> RoomCardAction.Requested
    status == RoomValues.STATUS_FULL -> RoomCardAction.Full
    joinPolicy == RoomValues.POLICY_APPROVAL -> RoomCardAction.AskToJoin
    else -> RoomCardAction.Join
}

/**
 * Figma room card: category, two-line title, host and members, time, place, capacity and one action.
 * Variants: default, joined, full; real-name and anonymous.
 */
@Composable
fun RoomCard(
    room: RoomSummary,
    onClick: () -> Unit,
    onAction: (RoomCardAction) -> Unit,
    modifier: Modifier = Modifier,
    actionLoading: Boolean = false,
) {
    val action = room.cardAction()
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = ChTheme.colors.roomCard,
        border = BorderStroke(1.dp, ChTheme.colors.roomCardBorder),
    ) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChBadge(text = room.category.label())
                Spacer(Modifier.weight(1f))
                StatusBadge(status = room.status)
            }
            Text(
                text = room.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            HostRow(host = room.host, anonymous = room.isAnonymous, preview = room.memberPreview)
            InfoLine(icon = ChIcons.Calendar, text = formatMeetupTime(room.startsAt))
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfoLine(icon = ChIcons.Pin, text = room.location, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(Spacing.sm))
                InfoLine(icon = ChIcons.People, text = stringResource(R.string.room_count, room.memberCount, room.maxMembers))
            }
            RoomActionButton(action = action, onAction = onAction, loading = actionLoading)
        }
    }
}

@Composable
internal fun StatusBadge(status: String) {
    when (status) {
        RoomValues.STATUS_FULL -> ChBadge(text = stringResource(R.string.room_status_full))
        RoomValues.STATUS_ENDED -> ChBadge(text = stringResource(R.string.room_status_ended))
        RoomValues.STATUS_CANCELED -> ChBadge(
            text = stringResource(R.string.room_status_canceled),
            container = MaterialTheme.colorScheme.errorContainer,
            content = MaterialTheme.colorScheme.error,
        )
    }
}

/** "Host: ParkJinho" with the host avatar, the anonymous badge, and up to three member initials. */
@Composable
internal fun HostRow(host: MemberView?, anonymous: Boolean, preview: List<MemberView>) {
    if (host == null && !anonymous && preview.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (anonymous) {
            ChBadge(text = stringResource(R.string.room_tag_anonymous), icon = ChIcons.Mask)
        }
        if (host != null) {
            ChAvatar(name = host.displayName, colorIndex = host.avatarColor, size = 24.dp, anonymous = anonymous, photoUrl = host.photoUrl)
            Text(
                text = stringResource(R.string.room_host_name, host.displayName),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        Spacer(Modifier.weight(1f))
        ChAvatarStack(
            people = preview.take(3).map { StackPerson(it.displayName, it.avatarColor, it.photoUrl) },
            anonymous = anonymous,
            size = 24.dp,
        )
    }
}

@Composable
internal fun InfoLine(icon: Int, text: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(Spacing.sm))
        Text(text = text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RoomActionButton(action: RoomCardAction, onAction: (RoomCardAction) -> Unit, loading: Boolean) {
    val (label, style, enabled) = when (action) {
        RoomCardAction.Join -> Triple(R.string.room_join, ChButtonStyle.Primary, true)
        RoomCardAction.AskToJoin -> Triple(R.string.room_ask_to_join, ChButtonStyle.Primary, true)
        RoomCardAction.OpenChat -> Triple(R.string.room_joined_open_chat, ChButtonStyle.Tonal, true)
        RoomCardAction.Requested -> Triple(R.string.room_requested, ChButtonStyle.Secondary, false)
        RoomCardAction.Full -> Triple(R.string.room_full, ChButtonStyle.Primary, false)
        RoomCardAction.Ended -> Triple(R.string.room_status_ended, ChButtonStyle.Primary, false)
        RoomCardAction.Canceled -> Triple(R.string.room_status_canceled, ChButtonStyle.Primary, false)
    }
    ChButton(
        text = stringResource(label),
        onClick = { onAction(action) },
        style = style,
        size = ChButtonSize.Large,
        enabled = enabled,
        loading = loading,
    )
}
