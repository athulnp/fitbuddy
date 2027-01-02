package com.fitbuddy.feature.library

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.PrimaryButton
import com.fitbuddy.core.designsystem.component.SupportingText
import com.fitbuddy.core.designsystem.component.ToggleChip
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.MuscleGroup.ABS
import com.fitbuddy.domain.model.MuscleGroup.BACK
import com.fitbuddy.domain.model.MuscleGroup.BICEPS
import com.fitbuddy.domain.model.MuscleGroup.CALVES
import com.fitbuddy.domain.model.MuscleGroup.CHEST
import com.fitbuddy.domain.model.MuscleGroup.CORE
import com.fitbuddy.domain.model.MuscleGroup.FOREARMS
import com.fitbuddy.domain.model.MuscleGroup.FULL_BODY
import com.fitbuddy.domain.model.MuscleGroup.GLUTES
import com.fitbuddy.domain.model.MuscleGroup.HAMSTRINGS
import com.fitbuddy.domain.model.MuscleGroup.QUADRICEPS
import com.fitbuddy.domain.model.MuscleGroup.SHOULDERS
import com.fitbuddy.domain.model.MuscleGroup.TRICEPS

/** A name beside the figure, with a line to a point on its muscle. */
private class Label(val muscle: MuscleGroup, val x: Float, val y: Float)

private val LEFT_LABELS = mapOf(
    BodySide.FRONT to listOf(Label(SHOULDERS, 165f, 370f), Label(BICEPS, 165f, 530f), Label(CORE, 290f, 690f), Label(QUADRICEPS, 250f, 1040f)),
    BodySide.BACK to listOf(Label(SHOULDERS, 165f, 370f), Label(TRICEPS, 140f, 530f), Label(CORE, 300f, 680f), Label(HAMSTRINGS, 250f, 1080f)),
)
private val RIGHT_LABELS = mapOf(
    BodySide.FRONT to listOf(Label(CHEST, 510f, 420f), Label(ABS, 445f, 625f), Label(FOREARMS, 715f, 690f), Label(CALVES, 648f, 1480f)),
    BodySide.BACK to listOf(Label(BACK, 530f, 430f), Label(FOREARMS, 715f, 690f), Label(GLUTES, 500f, 830f), Label(CALVES, 590f, 1450f)),
)

private val LABEL_WIDTH = 98.dp
private const val PREVIEW_COUNT = 8

/** What a muscle does, in one plain sentence. */
@StringRes
private fun MuscleGroup.aboutRes(): Int = when (this) {
    CHEST -> R.string.muscle_about_chest
    BACK -> R.string.muscle_about_back
    SHOULDERS -> R.string.muscle_about_shoulders
    BICEPS -> R.string.muscle_about_biceps
    TRICEPS -> R.string.muscle_about_triceps
    FOREARMS -> R.string.muscle_about_forearms
    ABS -> R.string.muscle_about_abs
    CORE -> R.string.muscle_about_core
    QUADRICEPS -> R.string.muscle_about_quadriceps
    HAMSTRINGS -> R.string.muscle_about_hamstrings
    GLUTES -> R.string.muscle_about_glutes
    CALVES -> R.string.muscle_about_calves
    FULL_BODY -> R.string.muscle_about_full_body
}

/** Pick a muscle on the body, see what it does and the exercises for it. */
@Composable
fun MuscleExplorerScreen(onBack: () -> Unit, onOpenMuscle: (MuscleGroup) -> Unit, onOpenExercise: (String) -> Unit) {
    val repository = appContainer().exerciseRepository
    val exercises by remember(repository) { repository.observeExercises() }.collectAsStateWithLifecycle(emptyList())
    var side by rememberSaveable { mutableStateOf(BodySide.FRONT) }
    var selected by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }

    Column(Modifier.fillMaxSize().testTag("screen_muscles")) {
        FitBuddyTopBar(title = stringResource(R.string.muscles_title), onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.screenGutter),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            SideSwitch(side, onSide = { side = it })
            LabelledBody(side, selected, onSelect = { selected = it })
            val muscle = selected
            if (muscle == null) {
                FitBuddyCard {
                    SupportingText(stringResource(R.string.muscles_hint))
                    ToggleChip(stringResource(R.string.muscles_full_body), selected = false, onClick = { selected = FULL_BODY }, modifier = Modifier.testTag("explore_FULL_BODY"))
                }
            } else {
                MusclePanel(muscle, exercises, onOpenMuscle, onOpenExercise)
            }
            Box(Modifier.height(Spacing.sm))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SideSwitch(side: BodySide, onSide: (BodySide) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        BodySide.entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == side,
                onClick = { onSide(option) },
                shape = SegmentedButtonDefaults.itemShape(index, BodySide.entries.size),
                modifier = Modifier.height(TouchTarget.minimum).testTag("side_${option.name.lowercase()}"),
            ) { Text(stringResource(if (option == BodySide.FRONT) R.string.exercise_front else R.string.exercise_back)) }
        }
    }
}

/** The figure in the middle, tappable, with every muscle named beside it: the names are the easy, screen-reader friendly targets. */
@Composable
private fun LabelledBody(side: BodySide, selected: MuscleGroup?, onSelect: (MuscleGroup) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val figureWidth = (maxWidth - LABEL_WIDTH * 2).coerceAtLeast(120.dp).coerceAtMost(176.dp)
        val scale = figureWidth / BodyFigure.WIDTH
        val figureLeft = (maxWidth - figureWidth) / 2
        val left = LEFT_LABELS.getValue(side)
        val right = RIGHT_LABELS.getValue(side)
        val leftTops = labelTops(left, scale)
        val rightTops = labelTops(right, scale)
        val line = MaterialTheme.colorScheme.outline
        val active = MaterialTheme.colorScheme.primary
        val labelsLeft = figureLeft - LABEL_WIDTH
        val width = maxWidth

        Box(Modifier.fillMaxWidth().height(scale * BodyFigure.HEIGHT)) {
            BodyView(
                side,
                setOfNotNull(selected),
                Modifier.offset(x = figureLeft).width(figureWidth).testTag("explore_body").clearAndSetSemantics { },
                onMuscle = onSelect,
            )
            Canvas(Modifier.matchParentSize()) {
                fun connect(label: Label, top: Dp, from: Dp) {
                    val color = if (label.muscle == selected) active else line
                    val start = Offset(from.toPx(), (top + TouchTarget.minimum / 2).toPx())
                    val end = Offset((figureLeft + scale * label.x).toPx(), (scale * label.y).toPx())
                    drawLine(color, start, end, 1.dp.toPx())
                    drawCircle(Color.Black, 3.5.dp.toPx(), end)
                    drawCircle(if (label.muscle == selected) Color.White else active, 2.5.dp.toPx(), end)
                }
                left.forEachIndexed { i, label -> connect(label, leftTops[i], labelsLeft + LABEL_WIDTH) }
                right.forEachIndexed { i, label -> connect(label, rightTops[i], width - labelsLeft - LABEL_WIDTH) }
            }
            left.forEachIndexed { i, label ->
                MuscleLabel(label.muscle, label.muscle == selected, Alignment.CenterEnd, Modifier.offset(labelsLeft, leftTops[i])) { onSelect(label.muscle) }
            }
            right.forEachIndexed { i, label ->
                MuscleLabel(label.muscle, label.muscle == selected, Alignment.CenterStart, Modifier.offset(figureLeft + figureWidth, rightTops[i])) { onSelect(label.muscle) }
            }
        }
    }
}

/** Each label level with its muscle, pushed down where the one above needs the room. */
private fun labelTops(labels: List<Label>, scale: Dp): List<Dp> {
    var free = 0.dp
    return labels.map { label ->
        val top = (scale * label.y - TouchTarget.minimum / 2).coerceAtLeast(free)
        free = top + TouchTarget.minimum
        top
    }
}

@Composable
private fun MuscleLabel(muscle: MuscleGroup, selected: Boolean, alignment: Alignment, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .width(LABEL_WIDTH)
            .height(TouchTarget.minimum)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag("explore_${muscle.name}"),
        contentAlignment = alignment,
    ) {
        Text(
            stringResource(muscle.labelRes()),
            style = MaterialTheme.typography.labelMedium,
            // The names have to fit beside the figure, so larger text grows them only a little.
            fontSize = 12.sp * (LocalDensity.current.fontScale.coerceIn(1f, 1.15f) / LocalDensity.current.fontScale.coerceAtLeast(1f)),
            softWrap = false,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier
                .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, CircleShape)
                .border(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun MusclePanel(muscle: MuscleGroup, exercises: List<Exercise>, onOpenMuscle: (MuscleGroup) -> Unit, onOpenExercise: (String) -> Unit) {
    val main = remember(muscle, exercises) { exercises.filter { muscle in it.primaryMuscles } }
    val helping = remember(muscle, exercises) { exercises.count { muscle in it.secondaryMuscles && muscle !in it.primaryMuscles } }
    FitBuddyCard(Modifier.testTag("muscle_panel")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(muscle.labelRes()),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.testTag("muscle_panel_name").semantics { heading() },
                    )
                    SupportingText(stringResource(muscle.aboutRes()))
                }
                // Beside the name, so it is in view as soon as a muscle is tapped.
                PrimaryButton(onClick = { onOpenMuscle(muscle) }, modifier = Modifier.testTag("muscle_see_all")) {
                    Text(pluralStringResource(R.plurals.muscles_see_all, main.size, main.size))
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                items(main.take(PREVIEW_COUNT), key = { it.id }) { exercise ->
                    Column(
                        Modifier.width(104.dp).clickable { onOpenExercise(exercise.id) },
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        ExerciseThumbnail(exercise, Modifier.size(104.dp, 84.dp))
                        Text(exercise.name, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (helping > 0) SupportingText(pluralStringResource(R.plurals.muscles_helping, helping, helping))
        }
    }
}
