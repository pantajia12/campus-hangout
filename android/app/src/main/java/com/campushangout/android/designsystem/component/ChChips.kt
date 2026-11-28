package com.campushangout.android.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.campushangout.android.designsystem.theme.Coral200
import com.campushangout.android.designsystem.theme.Coral900
import com.campushangout.android.designsystem.theme.Ink300
import com.campushangout.android.designsystem.theme.Ink700
import com.campushangout.android.designsystem.theme.Ink900
import com.campushangout.android.designsystem.theme.Navy600
import com.campushangout.android.designsystem.theme.Sky50
import com.campushangout.android.designsystem.theme.White

/** Figma filter chip: outlined white, selected coral with a check. [emoji] is the category mark. */
@Composable
fun ChChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emoji: String? = null,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 36.dp)
            .semantics { this.selected = selected },
        enabled = enabled,
        shape = CircleShape,
        color = if (selected) Coral200 else White,
        contentColor = if (selected) Coral900 else if (enabled) Ink900 else Ink300,
        border = if (selected) null else BorderStroke(1.dp, if (enabled) Ink700 else Ink300),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (emoji != null) Text(text = emoji, style = MaterialTheme.typography.labelLarge)
            if (selected) Icon(painterResource(ChIcons.Check), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Full-width choice row (Figma "Languages you use"): selected is navy with a check, others outlined. */
@Composable
fun ChChoiceRow(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .semantics { this.selected = selected },
        shape = CircleShape,
        color = if (selected) Navy600 else White,
        contentColor = if (selected) White else Ink900,
        border = if (selected) null else BorderStroke(1.dp, Ink700),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (selected) Icon(painterResource(ChIcons.Check), contentDescription = null, modifier = Modifier.size(16.dp))
                Text(text = text, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Small non-interactive label (category, real-name, anonymous, full). */
@Composable
fun ChBadge(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = Sky50,
    content: Color = Ink900,
    emoji: String? = null,
    @DrawableRes icon: Int? = null,
) {
    Surface(modifier = modifier, shape = CircleShape, color = container, contentColor = content) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (emoji != null) Text(text = emoji, style = MaterialTheme.typography.labelSmall)
            if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(12.dp))
            Text(text = text, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Two-option segmented control (Figma "Real-name / Anonymous"). */
@Composable
fun ChSegmented(
    options: List<Pair<String, Int?>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = White,
        border = BorderStroke(1.dp, Ink300),
    ) {
        Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { index, (label, icon) ->
                val selected = index == selectedIndex
                Surface(
                    onClick = { onSelect(index) },
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .semantics {
                            this.selected = selected
                            role = Role.Tab
                        },
                    shape = CircleShape,
                    color = if (selected) Coral200 else Color.Transparent,
                    contentColor = if (selected) Coral900 else if (enabled) Ink700 else Ink300,
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (icon != null) {
                            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(text = " ", style = MaterialTheme.typography.labelLarge)
                        }
                        Text(text = label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
