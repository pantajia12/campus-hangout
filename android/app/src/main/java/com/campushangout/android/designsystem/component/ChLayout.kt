package com.campushangout.android.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.campushangout.android.designsystem.theme.Background
import com.campushangout.android.designsystem.theme.CauBlue
import com.campushangout.android.designsystem.theme.Gray300
import com.campushangout.android.designsystem.theme.Gray700
import com.campushangout.android.designsystem.theme.Ink
import com.campushangout.android.designsystem.theme.Red
import com.campushangout.android.designsystem.theme.White
import com.campushangout.android.designsystem.theme.Spacing

/** Centered spinner. */
@Composable
fun ChLoading(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

/** Title and supporting line at the top of a form or status page. */
@Composable
fun ChScreenHeader(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        if (subtitle != null) {
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Figma status page (offline, session ended, waiting, errors): title and body at the top,
 * full-width actions below. A [standalone] page draws its own background and system bar padding;
 * inside a screen that already has bars, pass false.
 */
@Composable
fun ChStatusPage(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    standalone: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit = {},
    actions: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(if (standalone) Modifier.safeDrawingPadding() else Modifier)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screen, vertical = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        icon?.invoke()
        ChScreenHeader(title = title, subtitle = body)
        content()
        Spacer(Modifier.height(Spacing.xs))
        actions()
        if (footer != null) {
            Spacer(Modifier.height(Spacing.xs))
            ChFooterNote(text = footer)
        }
    }
}

/** Soft circle with an icon, used on empty states and status pages. */
@Composable
fun ChIconBadge(@DrawableRes icon: Int, modifier: Modifier = Modifier, container: Color = Background, tint: Color = CauBlue) {
    Box(
        modifier = modifier.size(52.dp).clip(CircleShape).background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

/** Figma empty state: icon, title, body and an optional button, centered. */
@Composable
fun ChEmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = ChIcons.ChatOutline,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        ChIconBadge(icon = icon)
        Text(text = title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            ChButton(text = actionLabel, onClick = onAction, fillWidth = false, size = ChButtonSize.Small)
        }
    }
}

/** Tone of [ChInfoBox]. */
enum class ChInfoTone { Info, Error, White }

/** Figma tip box ("Name and photo must be visible") or error box ("Verification rejected"). */
@Composable
fun ChInfoBox(
    body: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    tone: ChInfoTone = ChInfoTone.Info,
    @DrawableRes icon: Int? = null,
) {
    val (container, content, border) = when (tone) {
        ChInfoTone.Info -> Triple(Background, Ink, BorderStroke(1.dp, Gray300))
        ChInfoTone.Error -> Triple(White, Red, BorderStroke(1.dp, Red))
        ChInfoTone.White -> Triple(White, MaterialTheme.colorScheme.onSurface, null)
    }
    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = container, contentColor = content, border = border) {
        Row(modifier = Modifier.padding(Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (title != null) Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (tone == ChInfoTone.Error) MaterialTheme.colorScheme.onSurface else content,
                )
            }
        }
    }
}

/** Small centered note with a lock ("A campus community built on trust."). */
@Composable
fun ChFooterNote(text: String, modifier: Modifier = Modifier, @DrawableRes icon: Int = ChIcons.Lock) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = Gray700, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = Gray700)
    }
}

/** White card used to group content on the sky background. */
@Composable
fun ChCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = White) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md), content = content)
    }
}

/** Settings style row: icon, title, subtitle and a chevron (Figma "My campus" menu). */
@Composable
fun ChListRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    @DrawableRes icon: Int? = null,
    tint: Color = Color.Unspecified,
    showChevron: Boolean = true,
) {
    Surface(onClick = onClick, modifier = modifier.fillMaxWidth().heightIn(min = 56.dp), color = White) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val color = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurface else tint
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(Spacing.md))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = color)
                if (subtitle != null) {
                    Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (showChevron) {
                Icon(painterResource(ChIcons.ChevronRight), contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Red error line under a form. */
@Composable
fun ChErrorText(text: String, modifier: Modifier = Modifier) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = modifier)
}
