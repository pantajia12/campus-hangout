package com.campushangout.android.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campushangout.android.designsystem.theme.LightBlue
import com.campushangout.android.designsystem.theme.Background
import com.campushangout.android.designsystem.theme.Gray300
import com.campushangout.android.designsystem.theme.Ink
import com.campushangout.android.designsystem.theme.White
import com.campushangout.android.designsystem.theme.Inter
import com.campushangout.android.designsystem.theme.avatarColors

/** "Jamie Lee" -> "JL", "ParkJinho" -> "P". */
fun initialsOf(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.substring(0, 1).uppercase() }
        .ifEmpty { "?" }

/** Initials on the profile color; anonymous members get the mask on sky blue. */
@Composable
fun ChAvatar(
    name: String,
    colorIndex: Int,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    anonymous: Boolean = false,
    ring: Boolean = false,
) {
    val (fill, text) = when {
        ring -> White to Ink
        anonymous -> Background to Ink
        else -> avatarColors(colorIndex)
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(fill)
            .then(if (ring || anonymous) Modifier.border(1.dp, Gray300, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (anonymous && !ring) {
            Icon(painterResource(ChIcons.Mask), contentDescription = null, tint = text, modifier = Modifier.size(size * 0.55f))
        } else {
            Text(
                text = if (anonymous) "?" else initialsOf(name),
                color = text,
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.38f).sp),
                maxLines = 1,
            )
        }
    }
}

/** Overlapping avatars, e.g. room members. [extra] adds a "+N" bubble. */
@Composable
fun ChAvatarStack(
    people: List<Pair<String, Int>>,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    anonymous: Boolean = false,
    ring: Boolean = true,
    extra: Int = 0,
) {
    val step = size * 0.7f
    val count = people.size + if (extra > 0) 1 else 0
    if (count == 0) return
    Box(modifier = modifier.width(size + step * (count - 1))) {
        people.forEachIndexed { index, (name, color) ->
            ChAvatar(
                name = name,
                colorIndex = color,
                size = size,
                anonymous = anonymous,
                ring = ring,
                modifier = Modifier.offset(x = step * index),
            )
        }
        if (extra > 0) {
            Box(
                modifier = Modifier
                    .offset(x = step * people.size)
                    .size(size)
                    .clip(CircleShape)
                    .background(LightBlue),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$extra",
                    color = Ink,
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.36f).sp),
                )
            }
        }
    }
}
