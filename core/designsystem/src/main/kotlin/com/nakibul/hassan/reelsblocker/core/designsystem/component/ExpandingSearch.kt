// SearchLabels only carries the texts of the composable this file is named after.
@file:Suppress("MatchingDeclarationName")

package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens

/** The spoken and visible texts of an [ExpandingSearch]. */
data class SearchLabels(val hint: String, val open: String, val close: String)

/**
 * A search icon at the end of the row that grows into a full-width field over [title], takes focus,
 * and shrinks back when closed (ADR-075). Closing clears the query.
 */
@Composable
fun ExpandingSearch(
    query: String,
    expanded: Boolean,
    labels: SearchLabels,
    onQueryChange: (String) -> Unit,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val reduced = ReelsTokens.motion.reduced
    val focus = remember { FocusRequester() }
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = FIELD_HEIGHT.dp)) {
        val full = maxWidth
        val width by animateDpAsState(
            targetValue = if (expanded) full else FIELD_HEIGHT.dp,
            animationSpec = if (reduced) snap() else spring(OPEN_DAMPING, OPEN_STIFFNESS),
            label = "searchWidth"
        )
        if (!expanded) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(end = FIELD_HEIGHT.dp)
                    // The title comes back as the field leaves.
                    .graphicsLayer { alpha = (1f - (width - FIELD_HEIGHT.dp) / full).coerceIn(0f, 1f) }
            ) { title() }
        }
        Row(
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(width.coerceIn(FIELD_HEIGHT.dp, full))
                    .heightIn(min = FIELD_HEIGHT.dp)
                    .glass(FIELD_HEIGHT / 2)
                    .clip(CircleShape),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (expanded) {
                LaunchedEffect(Unit) { focus.requestFocus() }
                Icon(
                    painterResource(ReelsIcons.Search),
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = ReelsTokens.spacing.md).size(ReelsSizes.icon)
                )
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(horizontal = ReelsTokens.spacing.sm)
                            .focusRequester(focus)
                            .semantics { contentDescription = labels.hint },
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    labels.hint,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            field()
                        }
                    }
                )
                IconButton(onClick = {
                    onQueryChange("")
                    onExpandedChange(false)
                }) { Icon(painterResource(ReelsIcons.Close), contentDescription = labels.close) }
            } else {
                IconButton(onClick = { onExpandedChange(true) }) {
                    Icon(painterResource(ReelsIcons.Search), contentDescription = labels.open)
                }
            }
        }
    }
}

private const val FIELD_HEIGHT = 48
private const val OPEN_DAMPING = 0.82f
private const val OPEN_STIFFNESS = 380f
