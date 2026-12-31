package com.fitbuddy.feature.library

import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.SurfaceView
import android.widget.ImageView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.SectionTitle
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.core.media.AnimatedImageLoader
import com.fitbuddy.core.media.DownloadState
import com.fitbuddy.core.media.ExerciseMediaManager
import com.fitbuddy.core.media.ManifestState
import com.fitbuddy.core.media.MediaFailure
import com.fitbuddy.domain.media.DemoSource
import com.fitbuddy.domain.media.MediaFallback
import com.fitbuddy.domain.media.MediaItem
import com.fitbuddy.domain.media.MediaType
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.feature.planner.formatWeightNumber
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DemoUiState(
    val manifest: ManifestState = ManifestState.NotLoaded,
    val animation: MediaItem? = null,
    val video: MediaItem? = null,
    val animationState: DownloadState = DownloadState.Idle,
    val videoState: DownloadState = DownloadState.Idle,
    val animationSupported: Boolean = false,
    /** Video plays only after the user asked for it in this visit. */
    val videoRequested: Boolean = false,
    /** The file is fine but this device's decoders could not play it. */
    val videoUnplayable: Boolean = false,
) {
    val primary: DemoSource
        get() = MediaFallback.primary(animationState is DownloadState.Ready, animationSupported)
}

class ExerciseDemoViewModel(
    private val exerciseId: String,
    private val media: ExerciseMediaManager,
    private val animations: AnimatedImageLoader,
) : ViewModel() {

    private val videoRequested = MutableStateFlow(false)
    private val videoUnplayable = MutableStateFlow(false)
    private var animationJob: Job? = null
    private var videoJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<DemoUiState> = media.manifest.flatMapLatest { manifest ->
        val loaded = (manifest as? ManifestState.Loaded)?.manifest
        val animation = loaded?.item(exerciseId, MediaType.ANIMATED_WEBP)
        val video = loaded?.item(exerciseId, MediaType.VIDEO)
        combine(
            animation?.let(media::downloadState) ?: flowOf(DownloadState.Idle),
            video?.let(media::downloadState) ?: flowOf(DownloadState.Idle),
            combine(videoRequested, videoUnplayable, ::Pair),
        ) { animationState, videoState, (requested, unplayable) ->
            DemoUiState(manifest, animation, video, animationState, videoState, animations.isSupported, requested, unplayable)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DemoUiState(animationSupported = animations.isSupported))

    init {
        // Disk only: show what was downloaded before without touching the network.
        viewModelScope.launch {
            val manifest = (media.loadCachedManifest() as? ManifestState.Loaded)?.manifest ?: return@launch
            manifest.itemsFor(exerciseId).forEach { media.cachedFile(it) }
        }
    }

    /** One tap: fetch the media list if needed, then the animation if there is one. */
    fun loadDemonstration() {
        animationJob?.cancel()
        animationJob = viewModelScope.launch {
            val manifest = (media.manifest.value as? ManifestState.Loaded)?.manifest
                ?: (media.refreshManifest() as? ManifestState.Loaded)?.manifest
                ?: return@launch
            val item = manifest.item(exerciseId, MediaType.ANIMATED_WEBP)
            if (item != null && animations.isSupported) {
                if (media.cachedFile(item) == null) media.download(item)
            }
            manifest.item(exerciseId, MediaType.VIDEO)?.let { media.cachedFile(it) }
        }
    }

    fun downloadAnimation() {
        val item = uiState.value.animation ?: return
        animationJob?.cancel()
        animationJob = viewModelScope.launch { media.download(item) }
    }

    fun playVideo() {
        val item = uiState.value.video ?: return
        videoRequested.value = true
        videoUnplayable.value = false
        videoJob?.cancel()
        videoJob = viewModelScope.launch { media.download(item) }
    }

    fun cancelDownloads() {
        animationJob?.cancel()
        videoJob?.cancel()
        videoRequested.value = false
    }

    fun removeVideo() {
        val item = uiState.value.video ?: return
        videoRequested.value = false
        viewModelScope.launch { media.remove(item) }
    }

    /** The file will not decode: delete it so it is fetched again, and fall back to the illustration. */
    fun onCorrupt(item: MediaItem) {
        if (item.type == MediaType.VIDEO) videoRequested.value = false
        viewModelScope.launch { media.markCorrupt(item) }
    }

    /** A decoder problem on this device, not a bad file: keep the download and explain. */
    fun onVideoUnplayable() {
        videoRequested.value = false
        videoUnplayable.value = true
    }

    companion object {
        fun factory(exerciseId: String, media: ExerciseMediaManager, animations: AnimatedImageLoader) =
            viewModelFactory { initializer { ExerciseDemoViewModel(exerciseId, media, animations) } }
    }
}

@Composable
fun ExerciseDemoCard(exerciseId: String, exerciseName: String, pattern: MovementPattern) {
    val container = appContainer()
    val viewModel: ExerciseDemoViewModel = viewModel(
        key = "demo_$exerciseId",
        factory = ExerciseDemoViewModel.factory(exerciseId, container.mediaManager, container.animatedImageLoader),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val bundled by produceState<ExerciseAnimation?>(null, exerciseId) { value = container.exerciseAnimations.animation(exerciseId) }
    val realistic by produceState<BundledDemo?>(null, exerciseId) { value = container.bundledDemos.demo(exerciseId) }
    var clipUnplayable by rememberSaveable(exerciseId) { mutableStateOf(false) }
    val animationFile = (state.animationState as? DownloadState.Ready)?.file
    val videoFile = (state.videoState as? DownloadState.Ready)?.file

    FitBuddyCard(Modifier.testTag("demo_card")) {
        SectionTitle(stringResource(R.string.demo_title))
        Spacer(Modifier.height(Spacing.sm))
        val animation = state.animation
        val bundledAnimation = bundled
        val demo = realistic
        val primary = MediaFallback.primary(
            animationCached = animationFile != null,
            canPlayAnimation = state.animationSupported,
            hasBundledAnimation = bundledAnimation != null,
            hasBundledClip = demo?.clip == true && !clipUnplayable,
            hasBundledDrawing = demo != null && demo.drawings > 0,
        )
        if (state.videoRequested && videoFile != null && state.video != null) {
            VideoDemo(videoFile, onError = { corrupt -> if (corrupt) viewModel.onCorrupt(state.video!!) else viewModel.onVideoUnplayable() })
        } else if (primary == DemoSource.ANIMATED_WEBP && animationFile != null && animation != null) {
            AnimatedDemo(animationFile, container.animatedImageLoader, onCorrupt = { viewModel.onCorrupt(animation) })
        } else if (primary == DemoSource.BUNDLED_CLIP) {
            ClipDemo(exerciseId, exerciseName, onUnplayable = { clipUnplayable = true })
            CreditNote(
                demo?.clipCredit?.let { stringResource(R.string.demo_clip_credit_other, it) } ?: stringResource(R.string.demo_clip_credit),
            )
        } else if (primary == DemoSource.BUNDLED_DRAWING && demo != null) {
            DrawingDemo(exerciseId, demo, exerciseName)
            CreditNote(stringResource(R.string.demo_drawing_credit))
        } else if (primary == DemoSource.BUNDLED_ANIMATION && bundledAnimation != null) {
            BundledDemo(bundledAnimation, exerciseName)
        } else {
            ExerciseIllustration(pattern, Modifier.fillMaxWidth().height(160.dp).testTag("demo_vector"))
        }
        Spacer(Modifier.height(Spacing.sm))
        DemoActions(state, viewModel, hasBundled = bundledAnimation != null || demo != null)
    }
}

/** The licence asks for credit where the picture is shown; full details are under Profile, About. */
@Composable
private fun CreditNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("demo_credit"))
}

/** The best demonstration that ships with the app, for places without room for downloads, such as the workout screen. */
@Composable
internal fun BuiltInDemo(exerciseId: String, exerciseName: String, pattern: MovementPattern) {
    val container = appContainer()
    var clipUnplayable by rememberSaveable(exerciseId) { mutableStateOf(false) }
    // Null until both lookups are done, so the wrong picture never flashes first.
    val sources by produceState<Pair<BundledDemo?, ExerciseAnimation?>?>(null, exerciseId) {
        value = container.bundledDemos.demo(exerciseId) to container.exerciseAnimations.animation(exerciseId)
    }
    val (demo, animation) = sources ?: return
    val source = MediaFallback.primary(
        animationCached = false,
        canPlayAnimation = false,
        hasBundledAnimation = animation != null,
        hasBundledClip = demo?.clip == true && !clipUnplayable,
        hasBundledDrawing = demo != null && demo.drawings > 0,
    )
    when {
        source == DemoSource.BUNDLED_CLIP -> ClipDemo(exerciseId, exerciseName, onUnplayable = { clipUnplayable = true })
        source == DemoSource.BUNDLED_DRAWING && demo != null -> DrawingDemo(exerciseId, demo, exerciseName)
        source == DemoSource.BUNDLED_ANIMATION && animation != null -> ExerciseAnimationView(
            animation = animation,
            playing = rememberIsResumed(),
            contentDescription = stringResource(R.string.demo_animation_description, exerciseName),
            modifier = Modifier.fillMaxWidth().height(180.dp).testTag("how_to_animation"),
        )
        else -> ExerciseIllustration(pattern, Modifier.fillMaxWidth().height(120.dp))
    }
}

@Composable
private fun DemoActions(state: DemoUiState, viewModel: ExerciseDemoViewModel, hasBundled: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        when (val manifest = state.manifest) {
            // With a built-in animation there is nothing missing to explain.
            ManifestState.NotConfigured -> if (!hasBundled) Note(stringResource(R.string.demo_not_configured), "demo_not_configured")
            ManifestState.Loading -> Note(stringResource(R.string.demo_checking), "demo_checking")
            ManifestState.NotLoaded -> ActionButton(stringResource(R.string.demo_load), "demo_load", viewModel::loadDemonstration)
            is ManifestState.Failed -> {
                Note(failureText(manifest.failure), "demo_error", error = true)
                ActionButton(stringResource(R.string.demo_retry), "demo_retry", viewModel::loadDemonstration)
            }
            is ManifestState.Loaded -> {
                if (state.animation == null && state.video == null) Note(stringResource(R.string.demo_none), "demo_none")
                state.animation?.let { item ->
                    if (!state.animationSupported) {
                        Note(stringResource(R.string.demo_animation_unsupported), "demo_unsupported")
                    } else {
                        DownloadRow(
                            state = state.animationState,
                            label = stringResource(R.string.demo_download_animation, sizeText(item.sizeBytes)),
                            tag = "demo_animation_download",
                            onStart = viewModel::downloadAnimation,
                            onCancel = viewModel::cancelDownloads,
                            showWhenReady = false,
                        )
                    }
                }
                if (state.videoUnplayable) Note(stringResource(R.string.demo_video_unplayable), "demo_video_unplayable", error = true)
                state.video?.let { item ->
                    val ready = state.videoState is DownloadState.Ready
                    if (!state.videoRequested || !ready) {
                        DownloadRow(
                            // A failure (including a damaged file found while playing) stays visible.
                            state = if (state.videoRequested || state.videoState is DownloadState.Failed) state.videoState else DownloadState.Idle,
                            label = stringResource(if (ready) R.string.demo_play_video else R.string.demo_download_video, sizeText(item.sizeBytes)),
                            tag = "demo_video",
                            onStart = viewModel::playVideo,
                            onCancel = viewModel::cancelDownloads,
                            showWhenReady = true,
                        )
                    }
                    if (ready) {
                        TextButton(onClick = viewModel::removeVideo, modifier = Modifier.testTag("demo_video_remove")) {
                            Text(stringResource(R.string.demo_remove_video))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(
    state: DownloadState,
    label: String,
    tag: String,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    showWhenReady: Boolean,
) {
    when (state) {
        is DownloadState.Downloading -> Column {
            LinearProgressIndicator(progress = { state.fraction }, modifier = Modifier.fillMaxWidth().testTag("${tag}_progress"))
            TextButton(onClick = onCancel, modifier = Modifier.testTag("${tag}_cancel")) { Text(stringResource(R.string.action_cancel)) }
        }
        is DownloadState.Failed -> {
            Note(failureText(state.failure), "${tag}_error", error = true)
            ActionButton(stringResource(R.string.demo_retry), "${tag}_retry", onStart)
        }
        is DownloadState.Ready -> if (showWhenReady) ActionButton(label, tag, onStart)
        DownloadState.Idle -> ActionButton(label, tag, onStart)
    }
}

@Composable
private fun ActionButton(label: String, tag: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.minimum).testTag(tag)) { Text(label) }
}

@Composable
private fun Note(text: String, tag: String, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun failureText(failure: MediaFailure): String = stringResource(
    when (failure) {
        MediaFailure.NOT_CONFIGURED -> R.string.demo_not_configured
        MediaFailure.NETWORK -> R.string.demo_error_network
        MediaFailure.NOT_FOUND -> R.string.demo_error_not_found
        MediaFailure.CORRUPT -> R.string.demo_error_corrupt
        MediaFailure.TOO_LARGE -> R.string.demo_error_corrupt
    },
)

@Composable
internal fun sizeText(bytes: Long): String = when {
    bytes >= 1_000_000 -> stringResource(R.string.size_mb, formatWeightNumber(bytes / 1_000_000.0))
    else -> stringResource(R.string.size_kb, ((bytes + 999) / 1_000).toInt())
}

/** Built-in animation: plays only while the screen is in the foreground, with pause and replay. */
@Composable
private fun BundledDemo(animation: ExerciseAnimation, exerciseName: String) {
    var playing by rememberSaveable { mutableStateOf(true) }
    var restarts by remember { mutableIntStateOf(0) }
    val resumed = rememberIsResumed()
    ExerciseAnimationView(
        animation = animation,
        playing = playing && resumed,
        contentDescription = stringResource(R.string.demo_animation_description, exerciseName),
        restartKey = restarts,
        modifier = Modifier.fillMaxWidth().height(220.dp).testTag("demo_bundled"),
    )
    Text(
        stringResource(R.string.demo_bundled_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        TextButton(onClick = { playing = !playing }, modifier = Modifier.testTag("demo_bundled_toggle")) {
            Text(stringResource(if (playing) R.string.demo_pause else R.string.demo_play))
        }
        TextButton(
            onClick = {
                restarts++
                playing = true
            },
            modifier = Modifier.testTag("demo_bundled_replay"),
        ) { Text(stringResource(R.string.demo_replay)) }
    }
}

/** True while the screen is in the foreground; animations and video run only then. */
@Composable
internal fun rememberIsResumed(): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return resumed
}

@Composable
private fun AnimatedDemo(file: File, loader: AnimatedImageLoader, onCorrupt: () -> Unit) {
    var drawable by remember(file) { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(file) {
        drawable = loader.load(file)
        if (drawable == null) onCorrupt()
    }
    var playing by rememberSaveable { mutableStateOf(true) }
    val resumed = rememberIsResumed()
    val current = drawable ?: return

    AndroidView(
        factory = { ImageView(it).apply { adjustViewBounds = true } },
        update = { view ->
            if (view.drawable !== current) view.setImageDrawable(current)
            val animatable = current as? Animatable
            if (playing && resumed) animatable?.start() else animatable?.stop()
        },
        modifier = Modifier.fillMaxWidth().height(220.dp).testTag("demo_animation"),
    )
    DisposableEffect(current) { onDispose { (current as? Animatable)?.stop() } }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        TextButton(onClick = { playing = !playing }, modifier = Modifier.testTag("demo_animation_toggle")) {
            Text(stringResource(if (playing) R.string.demo_pause else R.string.demo_play))
        }
        TextButton(
            onClick = {
                (current as? Animatable)?.let {
                    it.stop()
                    it.start()
                }
                playing = true
            },
            modifier = Modifier.testTag("demo_animation_replay"),
        ) { Text(stringResource(R.string.demo_replay)) }
    }
}

/**
 * Muted, looping, local-file playback. The player exists only while this is on screen,
 * pauses when the app leaves the foreground and is released when the screen closes.
 */
private val CONTAINER_ERRORS =
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED..PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED

@Composable
private fun VideoDemo(file: File, onError: (corrupt: Boolean) -> Unit) {
    val context = LocalContext.current
    val player = remember(file) {
        // Decoder fallback: if one decoder fails to start, the next one is tried.
        val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderers).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(Uri.fromFile(file)))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            playWhenReady = true
            prepare()
        }
    }
    var isPlaying by remember(player) { mutableStateOf(true) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            // Container errors mean the file itself is bad; anything else is the device.
            override fun onPlayerError(error: PlaybackException) = onError(error.errorCode in CONTAINER_ERRORS)
        }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) player.pause() }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    AndroidView(
        factory = { SurfaceView(it).also(player::setVideoSurfaceView) },
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).testTag("demo_video_player"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Button(onClick = { if (isPlaying) player.pause() else player.play() }, modifier = Modifier.testTag("demo_video_toggle")) {
            Text(stringResource(if (isPlaying) R.string.demo_pause else R.string.demo_play))
        }
        OutlinedButton(
            onClick = {
                player.seekTo(0)
                player.play()
            },
            modifier = Modifier.testTag("demo_video_replay"),
        ) { Text(stringResource(R.string.demo_replay)) }
    }
}
