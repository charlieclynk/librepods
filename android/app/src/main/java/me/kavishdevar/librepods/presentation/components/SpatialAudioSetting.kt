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


package me.kavishdevar.librepods.presentation.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.Spatializer
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.kavishdevar.librepods.R

private val spatialMedia = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
    .build()

private val surroundFormat = AudioFormat.Builder()
    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
    .setChannelMask(AudioFormat.CHANNEL_OUT_5POINT1)
    .setSampleRate(48_000)
    .build()

@Composable
fun SpatialAudioSetting() {
    val context = LocalContext.current
    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }
    val spatializer = audioManager.spatializer
    if (spatializer.immersiveAudioLevel == Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE) return

    fun supported(): Boolean =
        spatializer.isAvailable && spatializer.canBeSpatialized(spatialMedia, surroundFormat)

    var available by remember(spatializer) { mutableStateOf(supported()) }
    var enabled by remember(spatializer) { mutableStateOf(spatializer.isEnabled) }
    DisposableEffect(spatializer) {
        val listener = object : Spatializer.OnSpatializerStateChangedListener {
            override fun onSpatializerEnabledChanged(spatializer: Spatializer, isEnabled: Boolean) {
                enabled = isEnabled
                available = supported()
            }

            override fun onSpatializerAvailableChanged(spatializer: Spatializer, isAvailable: Boolean) {
                available = isAvailable && supported()
            }
        }
        spatializer.addOnSpatializerStateChangedListener(context.mainExecutor, listener)
        onDispose { spatializer.removeOnSpatializerStateChangedListener(listener) }
    }
    if (!available) return
    Spacer(Modifier.height(16.dp))
    StyledListItem(
        name = stringResource(R.string.spatial_audio_android),
        description = stringResource(
            if (enabled) R.string.spatial_audio_android_on else R.string.spatial_audio_android_off
        ),
        onClick = {
            try {
                context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
    )
}
