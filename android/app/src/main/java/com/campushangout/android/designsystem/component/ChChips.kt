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
import com.campushangout.android.designsystem.theme.CauBlue
import com.campushangout.android.designsystem.theme.Gray300
import com.campushangout.android.designsystem.theme.Gray500
import com.campushangout.android.designsystem.theme.Gray700
import com.campushangout.android.designsystem.theme.Ink
import com.campushangout.android.designsystem.theme.LightBlue
import com.campushangout.android.designsystem.theme.White

/**
 * Filter or choice chip. Selected is filled CAU Blue with a check, so the choice is clear
 * even in grayscale; unselected is white with a gray border.
 */
@Composable
fun ChChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 40.dp)
            .semantics { this.selected = selected },
        enabled = enabled,
        shape = CircleShape,
        color = if (selected) CauBlue else White,
        contentColor = when {
            selected -> White
            enabled -> Ink
            else -> Gray500
        },
        border = if (selected) null else BorderStroke(1.dp, if (enabled) Gray500 else Gray300),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected) Icon(painterResource(ChIcons.Check), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Full-width choice row ("Languages you use"): selected is CAU Blue with a check, others outlined. */
@Composable
fun ChChoiceRow(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { this.selected = selected },
        shape = CircleShape,
        color = if (selected) CauBlue else White,
        contentColor = if (selected) White else Ink,
        border = if (selected) null else BorderStroke(1.dp, Gray500),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (selected) Icon(painterResource(ChIcons.Check), contentDescription = null, modifier = Modifier.size(16.dp))
                Text(text = text, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Small non-interactive label (category, anonymous, full). */
@Composable
fun ChBadge(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = LightBlue,
    content: Color = Ink,
    @DrawableRes icon: Int? = null,
) {
    Surface(modifier = modifier, shape = CircleShape, color = container, contentColor = content) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(12.dp))
            Text(text = text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Two-option segmented control ("Real-name / Anonymous"). */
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
        border = BorderStroke(1.dp, Gray500),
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
                    color = if (selected) CauBlue else Color.Transparent,
                    contentColor = when {
                        selected -> White
                        enabled -> Gray700
                        else -> Gray500
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(text = label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
