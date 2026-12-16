package com.fitbuddy.feature.equipment

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitbuddy.R
import com.fitbuddy.app.appContainer
import com.fitbuddy.core.designsystem.component.ChipGroup
import com.fitbuddy.core.designsystem.component.FitBuddyCard
import com.fitbuddy.core.designsystem.component.FitBuddyTopBar
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.core.designsystem.theme.Spacing
import com.fitbuddy.core.designsystem.theme.TouchTarget
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.feature.profile.equipmentSummary

@Composable
fun LocationsScreen(onBack: () -> Unit, onOpenLocation: (Long) -> Unit) {
    val viewModel: LocationsViewModel = viewModel(factory = LocationsViewModel.factory(appContainer().locationRepository))
    val locations by viewModel.locations.collectAsStateWithLifecycle()
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().testTag("screen_locations")) {
        FitBuddyTopBar(
            title = stringResource(R.string.locations_title),
            onBack = onBack,
            actions = {
                IconButton(onClick = { showAddDialog = true }, modifier = Modifier.testTag("locations_add")) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.locations_add_title))
                }
            },
        )
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            items(locations.orEmpty(), key = { it.id }) { location ->
                FitBuddyCard(
                    Modifier
                        .clickable { onOpenLocation(location.id) }
                        .testTag("location_row_${location.name}"),
                ) {
                    Text(location.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${stringResource(location.type.labelRes())} · ${equipmentSummary(location)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddLocationDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { type, name ->
                showAddDialog = false
                viewModel.addLocation(type, name, onOpenLocation)
            },
        )
    }
}

@Composable
private fun AddLocationDialog(onDismiss: () -> Unit, onAdd: (LocationType, String) -> Unit) {
    var type by rememberSaveable { mutableStateOf(LocationType.CUSTOM) }
    var name by rememberSaveable { mutableStateOf("") }
    var nameEdited by rememberSaveable { mutableStateOf(false) }
    val typeLabel = stringResource(type.labelRes())
    // Standard types default to their label until the user types their own name.
    val effectiveName = if (nameEdited || type == LocationType.CUSTOM) name else typeLabel

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.locations_add_title)) },
        text = {
            Column(Modifier.imePadding(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(stringResource(R.string.locations_type), style = MaterialTheme.typography.titleSmall)
                ChipGroup(
                    options = LocationType.entries,
                    isSelected = { it == type },
                    label = { stringResource(it.labelRes()) },
                    onToggle = { type = it },
                )
                OutlinedTextField(
                    value = effectiveName,
                    onValueChange = {
                        name = it.take(40)
                        nameEdited = true
                    },
                    label = { Text(stringResource(R.string.location_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth().testTag("add_location_name"),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(type, effectiveName) },
                enabled = effectiveName.isNotBlank(),
                modifier = Modifier.testTag("add_location_confirm"),
            ) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun LocationEquipmentScreen(locationId: Long, onBack: () -> Unit) {
    val viewModel: LocationEquipmentViewModel = viewModel(
        factory = LocationEquipmentViewModel.factory(locationId, appContainer().locationRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val location = state.location

    Column(Modifier.fillMaxSize().imePadding().testTag("screen_location_equipment")) {
        FitBuddyTopBar(
            title = location?.name.orEmpty(),
            onBack = onBack,
            actions = {
                if (state.canDelete) {
                    IconButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("location_delete")) {
                        Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.action_delete))
                    }
                }
            },
        )
        when {
            state.isLoading -> Unit
            location == null -> Text(
                text = stringResource(R.string.location_not_found),
                modifier = Modifier.padding(Spacing.screenGutter),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                item(key = "name") { RenameField(currentName = location.name, onRename = viewModel::rename) }
                item(key = "hint") {
                    Text(
                        text = stringResource(R.string.location_equipment_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!state.canDelete) {
                    item(key = "last") {
                        Text(
                            text = stringResource(R.string.locations_last_location),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item(key = "equipment") {
                    EquipmentPicker(
                        catalog = state.catalog,
                        selectedIds = location.equipmentIds,
                        onToggle = viewModel::toggleEquipment,
                    )
                }
            }
        }
    }

    if (confirmDelete && location != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.locations_delete_title, location.name)) },
            text = { Text(stringResource(R.string.locations_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        viewModel.delete(onDeleted = onBack)
                    },
                    modifier = Modifier.testTag("location_delete_confirm"),
                ) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun RenameField(currentName: String, onRename: (String) -> Unit) {
    var name by rememberSaveable(currentName) { mutableStateOf(currentName) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text(stringResource(R.string.location_name)) },
            singleLine = true,
            isError = name.isBlank(),
            supportingText = if (name.isBlank()) {
                { Text(stringResource(R.string.error_location_name_blank)) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.weight(1f),
        )
        if (name.trim() != currentName && name.isNotBlank()) {
            TextButton(
                onClick = { onRename(name) },
                modifier = Modifier.heightIn(min = TouchTarget.minimum),
            ) { Text(stringResource(R.string.action_save)) }
        }
    }
}
