package com.fitbuddy.feature.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fitbuddy.R
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.MuscleGroup.ABS
import com.fitbuddy.domain.model.MuscleGroup.BACK
import com.fitbuddy.domain.model.MuscleGroup.BICEPS
import com.fitbuddy.domain.model.MuscleGroup.CALVES
import com.fitbuddy.domain.model.MuscleGroup.CHEST
import com.fitbuddy.domain.model.MuscleGroup.CORE
import com.fitbuddy.domain.model.MuscleGroup.FOREARMS
import com.fitbuddy.domain.model.MuscleGroup.GLUTES
import com.fitbuddy.domain.model.MuscleGroup.HAMSTRINGS
import com.fitbuddy.domain.model.MuscleGroup.QUADRICEPS
import com.fitbuddy.domain.model.MuscleGroup.SHOULDERS
import com.fitbuddy.domain.model.MuscleGroup.TRICEPS

// Each figure is drawn in a 100 x 200 unit box. Muscle regions are mirrored ovals,
// so one small table of shapes serves every exercise; no image files are bundled.
private const val FIGURE_WIDTH = 100f
private const val FIGURE_HEIGHT = 200f
private const val FIGURE_GAP = 24f

private fun pair(left: Float, top: Float, right: Float, bottom: Float) =
    listOf(Rect(left, top, right, bottom), Rect(FIGURE_WIDTH - right, top, FIGURE_WIDTH - left, bottom))

private val silhouette = listOf(
    Rect(31f, 28f, 69f, 100f),
) + pair(19f, 30f, 29f, 68f) + pair(16f, 70f, 27f, 106f) + pair(32f, 102f, 49f, 151f) + pair(33f, 152f, 47f, 194f)

private val frontRegions: Map<MuscleGroup, List<Rect>> = mapOf(
    SHOULDERS to pair(17f, 27f, 33f, 41f),
    CHEST to pair(34f, 32f, 49f, 50f),
    BICEPS to pair(20f, 42f, 28f, 65f),
    FOREARMS to pair(17f, 72f, 26f, 101f),
    ABS to listOf(Rect(43f, 53f, 57f, 94f)),
    CORE to pair(33f, 55f, 41f, 92f),
    QUADRICEPS to pair(33f, 106f, 48f, 147f),
    CALVES to pair(35f, 158f, 45f, 186f),
)

private val backRegions: Map<MuscleGroup, List<Rect>> = mapOf(
    SHOULDERS to pair(17f, 27f, 33f, 41f),
    BACK to listOf(Rect(34f, 30f, 66f, 76f)),
    TRICEPS to pair(20f, 38f, 28f, 65f),
    FOREARMS to pair(17f, 72f, 26f, 101f),
    CORE to listOf(Rect(40f, 78f, 60f, 97f)),
    GLUTES to pair(33f, 97f, 49f, 117f),
    HAMSTRINGS to pair(33f, 119f, 48f, 149f),
    CALVES to pair(34f, 156f, 46f, 188f),
)

@Composable
fun MuscleMap(
    primary: Set<MuscleGroup>,
    secondary: Set<MuscleGroup>,
    modifier: Modifier = Modifier,
) {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = primaryColor.copy(alpha = 0.4f)
    val fullBody = MuscleGroup.FULL_BODY in primary
    val description = stringResource(
        R.string.exercise_muscle_map_description,
        primary.labels(),
        secondary.labels().ifEmpty { stringResource(R.string.exercise_none) },
    )

    Column(modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
        Canvas(Modifier.fillMaxWidth().height(220.dp)) {
            val scale = minOf(size.width / (FIGURE_WIDTH * 2 + FIGURE_GAP), size.height / FIGURE_HEIGHT)
            val startX = (size.width - (FIGURE_WIDTH * 2 + FIGURE_GAP) * scale) / 2
            listOf(frontRegions, backRegions).forEachIndexed { index, regions ->
                val origin = Offset(startX + index * (FIGURE_WIDTH + FIGURE_GAP) * scale, 0f)
                drawFigure(origin, scale, base)
                regions.forEach { (muscle, rects) ->
                    val color = when {
                        fullBody || muscle in primary -> primaryColor
                        muscle in secondary -> secondaryColor
                        else -> null
                    }
                    if (color != null) rects.forEach { drawOval(color, origin + it.topLeft * scale, it.size * scale) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Caption(stringResource(R.string.exercise_front))
            Caption(stringResource(R.string.exercise_back))
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg, Alignment.CenterHorizontally),
        ) {
            LegendItem(primaryColor, stringResource(R.string.exercise_primary))
            LegendItem(secondaryColor, stringResource(R.string.exercise_secondary))
        }
    }
}

private fun DrawScope.drawFigure(origin: Offset, scale: Float, color: Color) {
    drawCircle(color, radius = 10f * scale, center = origin + Offset(50f, 14f) * scale)
    silhouette.forEach {
        drawRoundRect(color, origin + it.topLeft * scale, it.size * scale, CornerRadius(6f * scale))
    }
}

private operator fun Size.times(scale: Float) = Size(width * scale, height * scale)

@Composable
private fun Set<MuscleGroup>.labels(): String =
    MuscleGroup.entries.filter { it in this }.map { stringResource(it.labelRes()) }.joinToString(", ")

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Caption(label)
    }
}
