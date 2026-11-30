package com.campushangout.android.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.campushangout.android.R
import com.campushangout.android.designsystem.component.ChIcons

/** The bottom tabs, in order. Selected tabs use the filled icon (Figma bottom navigation). */
enum class TopLevelDestination(
    val route: Any,
    @param:DrawableRes val iconRes: Int,
    @param:DrawableRes val selectedIconRes: Int,
    @param:StringRes val labelRes: Int,
) {
    HOME(HomeRoute, ChIcons.HomeOutline, ChIcons.HomeFilled, R.string.nav_home),
    CHATS(ChatsRoute, ChIcons.ChatOutline, ChIcons.ChatFilled, R.string.nav_chats),
    FRIENDS(FriendsRoute, ChIcons.FriendsOutline, ChIcons.FriendsFilled, R.string.nav_friends),
    MY(MyRoute, ChIcons.MyOutline, ChIcons.MyFilled, R.string.nav_my),
}
