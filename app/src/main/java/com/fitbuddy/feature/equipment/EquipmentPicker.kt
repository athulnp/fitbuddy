package com.fitbuddy.feature.equipment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.fitbuddy.core.designsystem.component.ChipGroup
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.domain.model.Equipment
import com.fitbuddy.domain.model.EquipmentCategory

/** Equipment chips grouped by category. Bodyweight is excluded: it is always available. */
@Composable
fun EquipmentPicker(
    catalog: List<Equipment>,
    selectedIds: Set<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val groups = remember(catalog) {
        catalog.filter { it.category != EquipmentCategory.NO_EQUIPMENT }.groupBy { it.category }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        groups.forEach { (category, items) ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = stringResource(category.labelRes()),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                ChipGroup(
                    options = items,
                    isSelected = { it.id in selectedIds },
                    label = { it.name },
                    onToggle = { onToggle(it.id) },
                )
            }
        }
    }
}
