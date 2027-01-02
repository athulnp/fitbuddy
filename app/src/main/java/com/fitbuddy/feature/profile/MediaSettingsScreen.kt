package com.fitbuddy.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.core.designsystem.component.SecondaryButton
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.core.media.ExerciseMediaManager
import com.fitbuddy.core.media.ManifestState
import com.fitbuddy.core.media.MediaUsage
import com.fitbuddy.core.media.StoredMedia
import com.fitbuddy.domain.media.MediaRules
import com.fitbuddy.domain.repository.ExerciseRepository
import com.fitbuddy.feature.library.sizeText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MediaSettingsUiState(
    val manifest: ManifestState = ManifestState.NotLoaded,
    val usage: MediaUsage? = null,
    val exerciseNames: Map<String, String> = emptyMap(),
)

class MediaSettingsViewModel(
    private val media: ExerciseMediaManager,
    exerciseRepository: ExerciseRepository,
) : ViewModel() {

    private val usage = MutableStateFlow<MediaUsage?>(null)

    val uiState: StateFlow<MediaSettingsUiState> = combine(media.manifest, usage, exerciseRepository.observeExercises()) { manifest, usage, exercises ->
        MediaSettingsUiState(manifest, usage, exercises.associate { it.id to it.name })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MediaSettingsUiState())

    init {
        viewModelScope.launch {
            media.loadCachedManifest()
            usage.value = media.usage()
        }
    }

    /** The only network call here, and only on the user's tap. */
    fun refresh() = viewModelScope.launch { media.refreshManifest() }

    fun remove(video: StoredMedia) = viewModelScope.launch {
        media.remove(video)
        usage.value = media.usage()
    }

    fun clearAll() = viewModelScope.launch {
        media.clearAll()
        usage.value = media.usage()
    }

    companion object {
        fun factory(media: ExerciseMediaManager, exerciseRepository: ExerciseRepository) =
            viewModelFactory { initializer { MediaSettingsViewModel(media, exerciseRepository) } }
    }
}

@Composable
fun MediaSettingsScreen(onBack: () -> Unit) {
    val container = appContainer()
    val viewModel: MediaSettingsViewModel = viewModel(factory = MediaSettingsViewModel.factory(container.mediaManager, container.exerciseRepository))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().testTag("screen_media")) {
        FitBuddyTopBar(title = stringResource(R.string.media_title), onBack = onBack)
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "source") {
                FitBuddyCard {
                    SectionTitle(stringResource(R.string.media_source))
                    when (val manifest = state.manifest) {
                        ManifestState.NotConfigured -> Text(stringResource(R.string.media_source_none), modifier = Modifier.testTag("media_not_configured"))
                        is ManifestState.Loaded -> Text(stringResource(R.string.media_list_version, manifest.manifest.version, manifest.manifest.items.size))
                        else -> Text(stringResource(R.string.media_list_missing))
                    }
                    if (state.manifest != ManifestState.NotConfigured) {
                        SecondaryButton(
                            onClick = { viewModel.refresh() },
                            enabled = state.manifest != ManifestState.Loading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("media_refresh"),
                        ) { Text(stringResource(R.string.media_refresh)) }
                    }
                }
            }
            state.usage?.let { usage ->
                item(key = "usage") {
                    FitBuddyCard(Modifier.testTag("media_usage")) {
                        Text(stringResource(R.string.media_animations, sizeText(usage.imageBytes), sizeText(MediaRules.DEFAULT_IMAGE_CACHE_BYTES)))
                        Text(stringResource(R.string.media_videos, sizeText(usage.videoBytes), sizeText(MediaRules.DEFAULT_VIDEO_CACHE_BYTES)))
                        Text(
                            stringResource(R.string.media_limits_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item(key = "videos_title") { SectionTitle(stringResource(R.string.media_downloaded_videos)) }
                if (usage.videos.isEmpty()) {
                    item(key = "no_videos") { Text(stringResource(R.string.media_no_videos), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                items(usage.videos, key = { it.file.name }) { video ->
                    val name = state.exerciseNames[video.exerciseId] ?: video.exerciseId
                    Row(Modifier.fillMaxWidth().testTag("media_video_${video.exerciseId}"), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.titleSmall)
                            Text(sizeText(video.file.length()), style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { viewModel.remove(video) }, modifier = Modifier.testTag("media_remove_${video.exerciseId}")) {
                            Text(stringResource(R.string.media_remove))
                        }
                    }
                }
                item(key = "clear") {
                    SecondaryButton(
                        onClick = { confirmClear = true },
                        enabled = usage.imageBytes + usage.videoBytes > 0,
                        modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag("media_clear"),
                    ) { Text(stringResource(R.string.media_clear)) }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.media_clear_title)) },
            text = { Text(stringResource(R.string.media_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        viewModel.clearAll()
                    },
                    modifier = Modifier.testTag("media_clear_confirm"),
                ) { Text(stringResource(R.string.media_clear), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
