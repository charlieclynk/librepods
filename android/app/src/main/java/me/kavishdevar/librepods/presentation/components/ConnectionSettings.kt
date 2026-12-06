/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

@file:OptIn(ExperimentalEncodingApi::class)

package me.kavishdevar.librepods.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.data.EarDetectionSettings
import kotlin.io.encoding.ExperimentalEncodingApi

@Composable
fun ConnectionSettings(
    automaticEarDetectionEnabled: Boolean,
    onAutomaticEarDetectionChanged: (Boolean) -> Unit,
    removalDelay: Int,
    insertionDelay: Int,
    pauseOnSingleRemoval: Boolean,
    onRemovalDelayChanged: (Int) -> Unit,
    onInsertionDelayChanged: (Int) -> Unit,
    onPauseOnSingleRemovalChanged: (Boolean) -> Unit,
    automaticConnectionEnabled: Boolean,
    onAutomaticConnectionChanged: (Boolean) -> Unit,
) {
    StyledList {
        StyledToggle(
            label = stringResource(R.string.ear_detection),
            checked = automaticEarDetectionEnabled,
            onCheckedChange = onAutomaticEarDetectionChanged
        )

        if (automaticEarDetectionEnabled) {
            EarDelaySetting(R.string.ear_removal_delay, removalDelay, onRemovalDelayChanged)
            EarDelaySetting(R.string.ear_insertion_delay, insertionDelay, onInsertionDelayChanged)
            StyledToggle(
                label = stringResource(R.string.ear_pause_on_single_removal),
                description = stringResource(R.string.ear_pause_on_single_removal_description),
                checked = pauseOnSingleRemoval,
                onCheckedChange = onPauseOnSingleRemovalChanged
            )
        }
        StyledToggle(
            label = stringResource(R.string.automatically_connect),
            description = stringResource(R.string.automatically_connect_description),
            checked = automaticConnectionEnabled,
            onCheckedChange = onAutomaticConnectionChanged
        )
    }
}

@Composable
private fun EarDelaySetting(label: Int, seconds: Int, onChanged: (Int) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        StyledListItem(
            name = stringResource(label),
            description = earDelayText(seconds),
            onClick = { expanded = true }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            EarDetectionSettings.delayRange.forEach { delay ->
                DropdownMenuItem(
                    text = { Text(earDelayText(delay)) },
                    onClick = {
                        expanded = false
                        onChanged(delay)
                    }
                )
            }
        }
    }
}

@Composable
private fun earDelayText(seconds: Int): String = if (seconds == 0) {
    stringResource(R.string.ear_delay_immediate)
} else {
    pluralStringResource(R.plurals.ear_delay_seconds, seconds, seconds)
}
