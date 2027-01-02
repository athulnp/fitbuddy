package com.fitbuddy.feature.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fitbuddy.R
import com.fitbuddy.core.designsystem.component.ChipGroup
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.BodyMapColors
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.MuscleGroup

/** A finger is wider than a forearm on the map: taps this close to a muscle still count. */
private val TAP_REACH = 14.dp

// ---------------------------------------------------------------- Drawing

/** The figure as paths, built once for the whole app. */
private object BodyPaths {
    val outline: Path by lazy { BodyFigure.outline.toPath() }
    private val muscles by lazy { BodySide.entries.associateWith { side -> BodyFigure.muscles(side).mapValues { (_, shapes) -> shapes.joined() } } }
    private val details by lazy { BodySide.entries.associateWith { BodyFigure.details(it).joined() } }

    fun muscles(side: BodySide): Map<MuscleGroup, Path> = muscles.getValue(side)
    fun details(side: BodySide): Path = details.getValue(side)

    private fun List<Outline>.joined() = Path().also { all -> forEach { all.addPath(it.toPath()) } }

    /** A Catmull-Rom curve: smooth, and through every corner point. */
    private fun Outline.toPath() = Path().apply {
        moveTo(x(0), y(0))
        for (i in 0 until size) {
            cubicTo(
                x(i) + (x(i + 1) - x(i - 1)) / 6, y(i) + (y(i + 1) - y(i - 1)) / 6,
                x(i + 1) - (x(i + 2) - x(i)) / 6, y(i + 1) - (y(i + 2) - y(i)) / 6,
                x(i + 1), y(i + 1),
            )
        }
        close()
    }
}

private fun DrawScope.drawBody(side: BodySide, topLeft: Offset, scale: Float, main: Color, primary: Set<MuscleGroup>, secondary: Set<MuscleGroup>) {
    val whole = MuscleGroup.FULL_BODY in primary
    withTransform({
        translate(topLeft.x, topLeft.y)
        scale(scale, scale, Offset.Zero)
    }) {
        drawPath(BodyPaths.outline, BodyMapColors.figure)
        drawPath(BodyPaths.details(side), BodyMapColors.resting)
        BodyPaths.muscles(side).forEach { (muscle, path) ->
            drawPath(
                path,
                when {
                    whole || muscle in primary -> main
                    muscle in secondary || MuscleGroup.FULL_BODY in secondary -> BodyMapColors.helping
                    else -> BodyMapColors.resting
                },
            )
        }
    }
}

/**
 * One side of the body, as large as its space allows. With [onMuscle] the muscles can be tapped.
 * It is a picture to screen readers, so every place that uses it offers the same choice as text too.
 */
@Composable
fun BodyView(
    side: BodySide,
    primary: Set<MuscleGroup>,
    modifier: Modifier = Modifier,
    secondary: Set<MuscleGroup> = emptySet(),
    onMuscle: ((MuscleGroup) -> Unit)? = null,
) {
    val main = MaterialTheme.colorScheme.primary
    val tapped by rememberUpdatedState(onMuscle)
    val touch = if (onMuscle == null) Modifier else Modifier.pointerInput(side) {
        detectTapGestures { at ->
            val scale = size.width / BodyFigure.WIDTH
            BodyFigure.muscleAt(side, at.x / scale, at.y / scale, TAP_REACH.toPx() / scale)?.let { tapped?.invoke(it) }
        }
    }
    Canvas(modifier.aspectRatio(BodyFigure.WIDTH / BodyFigure.HEIGHT).then(touch)) {
        drawBody(side, Offset.Zero, size.width / BodyFigure.WIDTH, main, primary, secondary)
    }
}

/** Front and back side by side. */
@Composable
fun BodyPair(
    primary: Set<MuscleGroup>,
    modifier: Modifier = Modifier,
    secondary: Set<MuscleGroup> = emptySet(),
    onMuscle: ((MuscleGroup) -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        BodySide.entries.forEach { side ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                BodyView(side, primary, Modifier.height(260.dp).testTag("body_${side.name.lowercase()}"), secondary, onMuscle)
                Caption(stringResource(if (side == BodySide.FRONT) R.string.exercise_front else R.string.exercise_back))
            }
        }
    }
}

// ---------------------------------------------------------------- One exercise

/** What an exercise trains: the map, then the same as names. With [onMuscle] the names open more exercises for that muscle. */
@Composable
fun MuscleMap(
    primary: Set<MuscleGroup>,
    secondary: Set<MuscleGroup>,
    modifier: Modifier = Modifier,
    onMuscle: ((MuscleGroup) -> Unit)? = null,
) {
    val description = stringResource(
        R.string.exercise_muscle_map_description,
        primary.labels(),
        secondary.labels().ifEmpty { stringResource(R.string.exercise_none) },
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        BodyPair(primary, Modifier.clearAndSetSemantics { contentDescription = description }, secondary)
        MuscleNames(stringResource(R.string.exercise_primary), primary, MaterialTheme.colorScheme.primary, onMuscle)
        if (secondary.isNotEmpty()) MuscleNames(stringResource(R.string.exercise_secondary), secondary, BodyMapColors.helping, onMuscle)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MuscleNames(
    title: String,
    muscles: Set<MuscleGroup>,
    color: Color,
    onMuscle: ((MuscleGroup) -> Unit)?,
    label: @Composable (MuscleGroup) -> String = { stringResource(it.labelRes()) },
) {
    Column {
        Caption(title)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MuscleGroup.entries.filter { it in muscles }.forEach { muscle ->
                // 40 dp to look at inside 48 dp to touch, like the chips.
                Box(
                    Modifier
                        .height(TouchTarget.minimum)
                        .clip(CircleShape)
                        .then(
                            if (onMuscle == null) Modifier
                            else Modifier.clickable(onClickLabel = stringResource(R.string.muscle_see_exercises)) { onMuscle(muscle) },
                        )
                        .testTag("muscle_${muscle.name}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier
                            .height(40.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                            .padding(horizontal = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Box(Modifier.size(10.dp).background(color, CircleShape))
                        Text(label(muscle), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Choosing several

/** Choose any number of muscles, on the body or by name. */
@Composable
fun MusclePicker(
    options: List<MuscleGroup>,
    selected: Set<MuscleGroup>,
    onToggle: (MuscleGroup) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        // The names below say the same, so the picture is left out for screen readers.
        BodyPair(selected, Modifier.clearAndSetSemantics { }, onMuscle = { if (it in options) onToggle(it) })
        ChipGroup(options, isSelected = { it in selected }, label = { stringResource(it.labelRes()) }, onToggle = onToggle, testTagPrefix = testTagPrefix)
    }
}

// ---------------------------------------------------------------- Quick row

/** The part of the figure a tile shows, chosen so the muscle fills it and the place on the body stays clear. */
private fun closeUp(muscle: MuscleGroup): Rect {
    val (x, y, size) = when (muscle) {
        MuscleGroup.CHEST -> Triple(412f, 430f, 500f)
        MuscleGroup.BACK -> Triple(412f, 440f, 560f)
        MuscleGroup.SHOULDERS -> Triple(412f, 380f, 620f)
        MuscleGroup.BICEPS -> Triple(200f, 510f, 360f)
        MuscleGroup.TRICEPS -> Triple(200f, 510f, 360f)
        MuscleGroup.FOREARMS -> Triple(140f, 690f, 360f)
        MuscleGroup.ABS -> Triple(412f, 690f, 460f)
        MuscleGroup.CORE -> Triple(412f, 660f, 440f)
        MuscleGroup.QUADRICEPS -> Triple(412f, 1060f, 540f)
        MuscleGroup.HAMSTRINGS -> Triple(412f, 1090f, 540f)
        MuscleGroup.GLUTES -> Triple(412f, 810f, 460f)
        MuscleGroup.CALVES -> Triple(412f, 1520f, 560f)
        MuscleGroup.FULL_BODY -> Triple(412f, 916f, 1960f)
    }
    return Rect(Offset(x, y), size / 2)
}

/** A close-up of one muscle on the body, filling its space. */
@Composable
fun MusclePicture(muscle: MuscleGroup, modifier: Modifier = Modifier) {
    val main = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val part = closeUp(muscle)
        val scale = size.minDimension / part.width
        val topLeft = Offset(size.width / 2 - part.center.x * scale, size.height / 2 - part.center.y * scale)
        clipRect { drawBody(BodyFigure.bestSide(muscle), topLeft, scale, main, setOf(muscle), emptySet()) }
    }
}

/** Every muscle as a picture to tap; scrolls sideways to the edges of the screen. */
@Composable
fun MuscleRail(onMuscle: (MuscleGroup) -> Unit, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp)) {
    LazyRow(modifier.testTag("muscle_rail"), contentPadding = contentPadding, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        items(MuscleGroup.entries, key = { it.name }) { muscle ->
            Column(
                Modifier
                    .width(84.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClickLabel = stringResource(R.string.muscle_see_exercises)) { onMuscle(muscle) }
                    .testTag("rail_${muscle.name}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                MusclePicture(
                    muscle,
                    Modifier.size(84.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surface),
                )
                Text(
                    stringResource(muscle.labelRes()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = Spacing.xs),
                )
            }
        }
    }
}

@Composable
internal fun Iterable<MuscleGroup>.labels(): String =
    MuscleGroup.entries.filter { it in this }.map { stringResource(it.labelRes()) }.joinToString(", ")

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
