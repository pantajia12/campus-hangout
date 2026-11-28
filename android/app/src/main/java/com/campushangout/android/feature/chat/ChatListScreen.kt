package com.campushangout.android.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.campushangout.android.R
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChEmptyState
import com.campushangout.android.designsystem.component.ChScreenHeader
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.Spacing

/** Figma "My chats". Group chat arrives with the chat server; until then this explains where chats come from. */
@Composable
fun ChatListScreen(onExplore: () -> Unit, onMyRooms: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ChTopAppBar(title = stringResource(R.string.chats_title), large = true)
        Column(
            modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            ChScreenHeader(title = stringResource(R.string.chats_header), subtitle = stringResource(R.string.chats_body))
            ChButton(text = stringResource(R.string.my_rooms_title), onClick = onMyRooms, style = ChButtonStyle.Secondary)
        }
        ChEmptyState(
            title = stringResource(R.string.chats_empty_title),
            body = stringResource(R.string.chats_empty_body),
            actionLabel = stringResource(R.string.chats_explore),
            onAction = onExplore,
        )
    }
}
