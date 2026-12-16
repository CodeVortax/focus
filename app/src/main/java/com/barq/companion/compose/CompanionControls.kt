package com.barq.companion.compose

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.barq.companion.core.Animal
import com.barq.companion.core.CompanionLines
import com.barq.companion.core.CompanionMode
import com.barq.companion.core.CompanionState

/**
 * Compact companion card showing the pet, its calm status line, and optional tap-to-pet interaction.
 */
@Composable
fun CompanionCard(
    state: CompanionState,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CompanionPet(state = state, size = 72.dp, onTap = onTap)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${state.animal.displayName} · ${state.mode.displayName}",
                style = MaterialTheme.typography.labelMedium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = CompanionLines.lineFor(state),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/**
 * Horizontal selectors for choosing an [Animal] and [CompanionMode].
 */
@Composable
fun CompanionPicker(
    selectedAnimal: Animal,
    selectedMode: CompanionMode,
    onSelectAnimal: (Animal) -> Unit,
    onSelectMode: (CompanionMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text("Companion animal", style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Animal.values().forEach { animal ->
                FilterChip(
                    selected = selectedAnimal == animal,
                    onClick = { onSelectAnimal(animal) },
                    label = { Text(animal.displayName) },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Companion mode", style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompanionMode.values().forEach { mode ->
                FilterChip(
                    selected = selectedMode == mode,
                    onClick = { onSelectMode(mode) },
                    label = { Text(mode.displayName) },
                )
            }
        }
    }
}
