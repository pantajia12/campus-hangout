package com.campushangout.android.feature.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.campushangout.android.R
import com.campushangout.android.designsystem.component.ChEmptyState
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChTopAppBar

/** Figma "Meet people". Recommendations and Knocks arrive with the knock server. */
@Composable
fun FriendsScreen(onExplore: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ChTopAppBar(title = stringResource(R.string.friends_title), large = true)
        ChEmptyState(
            title = stringResource(R.string.friends_empty_title),
            body = stringResource(R.string.friends_empty_body),
            icon = ChIcons.Knock,
            actionLabel = stringResource(R.string.chats_explore),
            onAction = onExplore,
        )
    }
}
