package com.nakibul.hassan.reelsblocker.feature.settings.channels

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ExpandingSearch
import com.nakibul.hassan.reelsblocker.core.designsystem.component.HeroIcon
import com.nakibul.hassan.reelsblocker.core.designsystem.component.MenuAction
import com.nakibul.hassan.reelsblocker.core.designsystem.component.OriginMenu
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsCard
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSnackbarHost
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsTopBar
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SearchLabels
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SectionHeader
import com.nakibul.hassan.reelsblocker.core.designsystem.component.readableWidth
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.model.BlockedChannels
import com.nakibul.hassan.reelsblocker.core.ui.PinPromptDialog
import com.nakibul.hassan.reelsblocker.core.ui.R as UiR
import com.nakibul.hassan.reelsblocker.feature.settings.R

@Composable
fun BlockedChannelsRoute(
    onBack: () -> Unit,
    viewModel: BlockedChannelsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BlockedChannelsScreen(state = state, onEvent = viewModel::onEvent, onBack = onBack)
}

/**
 * Blocked YouTube channels (ADR-073): an add field, the list as one card with a monogram per
 * channel, and Undo after unblocking. Same shape as Schedules: top bar, intro, content.
 */
@Composable
fun BlockedChannelsScreen(
    state: BlockedChannelsUiState,
    onEvent: (BlockedChannelsEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        onEvent(BlockedChannelsEvent.MessageShown)
        when (message) {
            is ChannelsMessage.Unblocked -> {
                val result =
                    snackbar.showSnackbar(
                        message = resources.getString(R.string.feature_settings_channels_unblocked, message.name),
                        actionLabel = resources.getString(R.string.feature_settings_channels_undo)
                    )
                if (result == SnackbarResult.ActionPerformed) onEvent(BlockedChannelsEvent.Add(message.name))
            }

            ChannelsMessage.CommitmentActive ->
                snackbar.showSnackbar(resources.getString(UiR.string.core_ui_commitment_active))
        }
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            ReelsTopBar(
                stringResource(R.string.feature_settings_channels),
                stringResource(UiR.string.core_ui_back),
                onBack
            )
        },
        snackbarHost = { ReelsSnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(horizontal = ReelsTokens.spacing.lg, vertical = ReelsTokens.spacing.sm)
                    .readableWidth()
                    .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
        ) {
            Text(
                stringResource(R.string.feature_settings_channels_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AddChannelField(state.channels, onEvent)
            when {
                state.loading -> Unit
                state.channels.isEmpty() -> EmptyState()
                else -> ChannelList(state.channels, onEvent)
            }
            CoverageNote()
        }
    }
    PinPromptDialog(
        state.pinPrompt,
        onSubmit = { onEvent(BlockedChannelsEvent.SubmitPin(it)) },
        onDismiss = { onEvent(BlockedChannelsEvent.DismissPin) }
    )
}

@Composable
private fun AddChannelField(
    channels: List<String>,
    onEvent: (BlockedChannelsEvent) -> Unit
) {
    var typed by rememberSaveable { mutableStateOf("") }
    val name = BlockedChannels.normalize(typed)
    val duplicate = name != null && channels.any { it.equals(name, ignoreCase = true) }
    val full = channels.size >= BlockedChannels.MAX_CHANNELS
    val canAdd = name != null && !duplicate && !full
    val add = {
        if (canAdd) {
            onEvent(BlockedChannelsEvent.Add(typed))
            typed = ""
        }
    }
    OutlinedTextField(
        value = typed,
        onValueChange = { typed = it.take(BlockedChannels.MAX_NAME_LENGTH) },
        enabled = !full,
        singleLine = true,
        isError = duplicate,
        shape = RoundedCornerShape(FIELD_RADIUS.dp),
        label = { Text(stringResource(R.string.feature_settings_channels_field)) },
        leadingIcon = { Icon(painterResource(ReelsIcons.PlayVideo), contentDescription = null) },
        trailingIcon = {
            IconButton(
                onClick = add,
                enabled = canAdd,
                colors =
                    IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                modifier = Modifier.padding(end = ReelsTokens.spacing.xs)
            ) {
                Icon(
                    painterResource(ReelsIcons.Add),
                    contentDescription = stringResource(R.string.feature_settings_channels_add)
                )
            }
        },
        supportingText = {
            Text(
                when {
                    full -> stringResource(R.string.feature_settings_channels_full, BlockedChannels.MAX_CHANNELS)
                    duplicate -> stringResource(R.string.feature_settings_channels_duplicate)
                    else -> stringResource(R.string.feature_settings_channels_hint)
                }
            )
        },
        keyboardOptions =
            KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        colors =
            OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = FIELD_FILL_ALPHA),
                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = FIELD_FILL_ALPHA)
            ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ChannelList(
    channels: List<String>,
    onEvent: (BlockedChannelsEvent) -> Unit
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val closeSearch = {
        query = ""
        searching = false
    }
    BackHandler(enabled = searching, onBack = closeSearch)
    ExpandingSearch(
        query = query,
        expanded = searching,
        labels =
            SearchLabels(
                hint = stringResource(R.string.feature_settings_channels_search),
                open = stringResource(R.string.feature_settings_channels_search),
                close = stringResource(R.string.feature_settings_channels_search_close)
            ),
        onQueryChange = { query = it },
        onExpandedChange = { searching = it }
    ) {
        SectionHeader(
            stringResource(R.string.feature_settings_channels_section, channels.size, BlockedChannels.MAX_CHANNELS)
        )
    }
    val shown = channels.filter { it.contains(query.trim(), ignoreCase = true) }
    if (shown.isEmpty()) {
        Text(
            stringResource(R.string.feature_settings_channels_no_match, query.trim()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    ReelsCard {
        shown.forEachIndexed { index, channel ->
            if (index > 0) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = DIVIDER_ALPHA),
                    modifier = Modifier.padding(start = MONOGRAM_SIZE.dp + ReelsTokens.spacing.md)
                )
            }
            ChannelRow(channel) { onEvent(BlockedChannelsEvent.Remove(channel)) }
        }
    }
}

@Composable
private fun ChannelRow(
    channel: String,
    onRemove: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = ReelsTokens.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
    ) {
        Monogram(channel)
        Column(Modifier.weight(1f)) {
            Text(
                channel,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                stringResource(R.string.feature_settings_channels_row_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    painterResource(ReelsIcons.More),
                    contentDescription = stringResource(R.string.feature_settings_channels_options, channel),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OriginMenu(
                expanded = menuOpen,
                onDismiss = { menuOpen = false },
                actions =
                    listOf(
                        MenuAction(stringResource(R.string.feature_settings_channels_find), ReelsIcons.Search) {
                            context.findOnYouTube(channel)
                        },
                        MenuAction(
                            stringResource(R.string.feature_settings_channels_unblock),
                            ReelsIcons.Delete,
                            onRemove
                        )
                    )
            )
        }
    }
}

/** Opens YouTube's search for the name, to check that it is spelled as the channel spells it. */
private fun Context.findOnYouTube(channel: String) {
    val search = "https://www.youtube.com/results?search_query=${Uri.encode(channel)}".toUri()
    try {
        startActivity(Intent(Intent.ACTION_VIEW, search))
    } catch (_: ActivityNotFoundException) {
        // No YouTube app and no browser: nowhere to look it up.
    }
}

/** The channel's first letter in a tinted circle; the tint is stable per name. */
@Composable
private fun Monogram(channel: String) {
    val colors = MaterialTheme.colorScheme
    val palette =
        listOf(
            colors.primaryContainer to colors.onPrimaryContainer,
            colors.secondaryContainer to colors.onSecondaryContainer,
            colors.tertiaryContainer to colors.onTertiaryContainer
        )
    val (container, content) = palette[channel.lowercase().hashCode().mod(palette.size)]
    Box(
        modifier =
            Modifier
                .size(MONOGRAM_SIZE.dp)
                .clip(CircleShape)
                .background(container)
                .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        Text(
            channel.firstOrNull()?.uppercase().orEmpty(),
            style = MaterialTheme.typography.titleMedium,
            color = content
        )
    }
}

@Composable
private fun EmptyState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = ReelsTokens.spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)
    ) {
        HeroIcon(ReelsIcons.Block)
        Text(
            stringResource(R.string.feature_settings_channels_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Text(
            stringResource(R.string.feature_settings_channels_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CoverageNote() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = ReelsTokens.spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)
    ) {
        Icon(
            painterResource(ReelsIcons.Info),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(NOTE_ICON_SIZE.dp)
        )
        Text(
            stringResource(R.string.feature_settings_channels_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private const val FIELD_RADIUS = 16
private const val FIELD_FILL_ALPHA = 0.6f
private const val MONOGRAM_SIZE = 40
private const val NOTE_ICON_SIZE = 18
private const val DIVIDER_ALPHA = 0.08f

@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Light")
@Composable
private fun BlockedChannelsPreview() {
    ReelsTheme {
        BlockedChannelsScreen(
            state = BlockedChannelsUiState(channels = listOf("Fixture Channel", "Another One"), loading = false),
            onEvent = {},
            onBack = {}
        )
    }
}
