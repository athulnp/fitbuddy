package com.fitbuddy.feature.library

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.view.TextureView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.padding
import androidx.annotation.VisibleForTesting
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.domain.model.Exercise
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The realistic demonstrations shipped for one exercise: a short clip of a person
 * (3D animated), and/or anatomical drawings of its positions. Built by `tools/exercises`; sources
 * and licences are in `docs/CREDITS.md`.
 */
@Serializable
data class BundledDemo(
    val clip: Boolean = false,
    /** Who made the clip, and its licence when it is not FitBuddy's own. */
    val clipCredit: String? = null,
    /** Number of drawings, in the order of the movement. */
    val drawings: Int = 0,
    /** The thumbnail is a photo; otherwise it is ink that takes the theme's colour. */
    val photoThumb: Boolean = false,
)

object BundledDemos {
    const val FOLDER = "demos"
    const val INDEX = "$FOLDER/index.json"

    fun parse(text: String): Map<String, BundledDemo> = Json.decodeFromString(text)

    fun clipPath(exerciseId: String) = "$FOLDER/clips/$exerciseId.mp4"
    fun drawingPath(exerciseId: String, number: Int) = "$FOLDER/drawings/${exerciseId}_$number.webp"
    fun thumbPath(exerciseId: String) = "$FOLDER/thumbs/$exerciseId.webp"
}

/** Reads the index once and decodes pictures off the main thread. Only thumbnails are cached: lists reuse them. */
class BundledDemoRepository(private val assets: AssetManager) {
    private val mutex = Mutex()
    private var index: Map<String, BundledDemo>? = null
    private val thumbs = LruCache<String, ImageBitmap>(MAX_THUMBS)

    /** Replaces what ships for some exercises (null: nothing), to test the fallbacks: every exercise has a clip. */
    @VisibleForTesting
    @Volatile
    var overrides: Map<String, BundledDemo?> = emptyMap()

    suspend fun demo(exerciseId: String): BundledDemo? = index()[exerciseId]

    /** Exercises demonstrated on video. */
    suspend fun clipIds(): Set<String> = index().filterValues { it.clip }.keys

    private suspend fun index(): Map<String, BundledDemo> = mutex.withLock {
        index ?: withContext(Dispatchers.IO) {
            BundledDemos.parse(assets.open(BundledDemos.INDEX).bufferedReader().use { it.readText() })
        }.also { index = it }
    }.let { shipped ->
        val replaced = overrides
        if (replaced.isEmpty()) shipped else (shipped + replaced).mapNotNull { (id, demo) -> demo?.let { id to it } }.toMap()
    }

    suspend fun drawings(exerciseId: String, count: Int): List<ImageBitmap> =
        List(count) { decode(BundledDemos.drawingPath(exerciseId, it)) }.filterNotNull()

    /** Already decoded thumbnail, so scrolling back does not flash the placeholder. */
    fun cachedThumb(exerciseId: String): ImageBitmap? = thumbs[exerciseId]

    suspend fun thumb(exerciseId: String): ImageBitmap? =
        cachedThumb(exerciseId) ?: decode(BundledDemos.thumbPath(exerciseId))?.also { thumbs.put(exerciseId, it) }

    private suspend fun decode(path: String): ImageBitmap? = withContext(Dispatchers.IO) {
        try {
            assets.open(path).use(BitmapFactory::decodeStream)?.asImageBitmap()
        } catch (error: IOException) {
            null
        }
    }

    private companion object {
        const val MAX_THUMBS = 80
    }
}

/** List picture: the exercise's own drawing or photo, or the movement illustration when it has none. */
@Composable
fun ExerciseThumbnail(exercise: Exercise, modifier: Modifier = Modifier) {
    val repository = appContainer().bundledDemos
    val picture by produceState(repository.cachedThumb(exercise.id)?.let { it to false }, exercise.id) {
        val demo = repository.demo(exercise.id)
        value = if (demo == null) null else repository.thumb(exercise.id)?.let { it to demo.photoThumb }
    }
    val current = picture
    if (current == null) {
        ExerciseIllustration(exercise.movementPattern, modifier)
    } else {
        val (bitmap, isPhoto) = current
        Image(
            bitmap,
            contentDescription = null, // The name next to it describes it.
            modifier = modifier.clip(RoundedCornerShape(12.dp)),
            contentScale = if (isPhoto) ContentScale.Crop else ContentScale.Fit,
            colorFilter = if (isPhoto) null else ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
        )
    }
}

/**
 * Loops through the drawings, holding each position and blending to the next. Stops while
 * the screen is not in the foreground; with system animations off the positions are shown
 * side by side instead.
 */
@Composable
fun DrawingDemo(exerciseId: String, demo: BundledDemo, exerciseName: String, modifier: Modifier = Modifier) {
    val repository = appContainer().bundledDemos
    val frames by produceState(emptyList<ImageBitmap>(), exerciseId) { value = repository.drawings(exerciseId, demo.drawings) }
    val description = stringResource(R.string.demo_drawing_description, exerciseName)
    val ink = ColorFilter.tint(MaterialTheme.colorScheme.onSurface)
    val described = modifier.fillMaxWidth().height(220.dp).testTag("demo_drawing").semantics { contentDescription = description }
    if (animationsDisabled()) {
        Row(described, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            frames.forEach { Image(it, null, Modifier.weight(1f).fillMaxSize(), contentScale = ContentScale.Fit, colorFilter = ink) }
        }
        return
    }
    val resumed = rememberIsResumed()
    // Whole numbers are positions; the fraction in between blends one drawing into the next.
    val progress = remember(exerciseId) { Animatable(0f) }
    LaunchedEffect(frames, resumed) {
        if (frames.size < 2 || !resumed) return@LaunchedEffect
        // Forwards, then back the same way, as the exercise itself goes.
        val route = (1 until frames.size) + (frames.size - 2 downTo 0)
        while (true) {
            for (next in route) {
                delay(HOLD_MILLIS)
                progress.animateTo(next.toFloat(), tween(BLEND_MILLIS))
            }
        }
    }
    Box(described) {
        frames.forEachIndexed { number, frame ->
            val alpha = (1f - kotlin.math.abs(progress.value - number)).coerceIn(0f, 1f)
            if (alpha > 0f) {
                Image(frame, null, Modifier.fillMaxSize(), alignment = Alignment.Center, contentScale = ContentScale.Fit, alpha = alpha, colorFilter = ink)
            }
        }
    }
}

/**
 * Muted, looping clip from the app's own files. It plays by itself like the other built-in
 * demonstrations, except with system animations off, when it waits for Play. The player
 * exists only while this is on screen and pauses when the app leaves the foreground.
 */
@Composable
fun ClipDemo(exerciseId: String, exerciseName: String, onUnplayable: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reduceMotion = animationsDisabled()
    var wanted by rememberSaveable(exerciseId) { mutableStateOf(!reduceMotion) }
    val resumed = rememberIsResumed()
    var showing by remember(exerciseId) { mutableStateOf(false) }
    val player = remember(exerciseId) {
        // Android's own decoder manages these small clips easily and behaves the same on every
        // device; hardware decoders are few, and some fail after they have started.
        val renderers = DefaultRenderersFactory(context)
            .setMediaCodecSelector(MediaCodecSelector.PREFER_SOFTWARE)
            .setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderers).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse("asset:///${BundledDemos.clipPath(exerciseId)}")))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            prepare()
        }
    }
    LaunchedEffect(player, wanted, resumed) { player.playWhenReady = wanted && resumed }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = onUnplayable()
            override fun onRenderedFirstFrame() {
                showing = true
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    val description = stringResource(R.string.demo_clip_description, exerciseName)
    Box(modifier) {
        // A TextureView scrolls and clips with the list and works inside dialogs.
        AndroidView(
            factory = { TextureView(it) },
            update = player::setVideoTextureView,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .testTag("demo_clip")
                .semantics {
                    contentDescription = description
                    // Tells tests a picture is on screen, not just an empty player.
                    clipShowing = showing
                },
        )
        FilledIconButton(
            onClick = { wanted = !wanted },
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f), contentColor = Color.White),
            modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.xs).testTag("demo_clip_toggle"),
        ) {
            Icon(
                painterResource(if (wanted) R.drawable.ic_pause else R.drawable.ic_play),
                stringResource(if (wanted) R.string.demo_pause else R.string.demo_play),
            )
        }
    }
}

/** True once the clip has drawn its first picture. */
internal val ClipShowing = SemanticsPropertyKey<Boolean>("ClipShowing")
private var SemanticsPropertyReceiver.clipShowing by ClipShowing

private const val HOLD_MILLIS = 800L
private const val BLEND_MILLIS = 350
