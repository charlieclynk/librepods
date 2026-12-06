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


package me.kavishdevar.librepods.presentation.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.view.View
import android.widget.RemoteViews
import androidx.compose.material3.ExperimentalMaterial3Api
import me.kavishdevar.librepods.MainActivity
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.data.Battery
import me.kavishdevar.librepods.data.BatteryComponent
import me.kavishdevar.librepods.data.BatteryStatus
import me.kavishdevar.librepods.services.ServiceManager
import java.text.NumberFormat

internal enum class WidgetType(
    val provider: Class<out AppWidgetProvider>,
    val layout: Int,
    val hasBattery: Boolean,
    val hasControls: Boolean,
) {
    BATTERY(BatteryWidget::class.java, R.layout.battery_widget, true, false),
    LISTENING(NoiseControlWidget::class.java, R.layout.listening_mode_widget, false, true),
    COMBINED(AirPodsControlsWidget::class.java, R.layout.airpods_controls_widget, true, true);

    fun ids(context: Context, manager: AppWidgetManager): IntArray =
        manager.getAppWidgetIds(ComponentName(context, provider))
}

internal data class WidgetState(
    val batteries: List<Battery> = emptyList(),
    val includePhone: Boolean = false,
    val phone: PhoneBattery? = null,
    val connected: Boolean = false,
    val listeningMode: Int? = null,
    val allowOff: Boolean = true,
)

internal data class PhoneBattery(val level: Int, val charging: Boolean)

class AirPodsControlsWidget : AirPodsWidget() {
    override val widgetType get() = WidgetType.COMBINED
}

abstract class AirPodsWidget : AppWidgetProvider() {
    internal abstract val widgetType: WidgetType

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val service = ServiceManager.getService()
        service?.updateWidgetBatteryReceiver()
        val state = service?.homeWidgetState() ?: WidgetState(
            includePhone = widgetType == WidgetType.BATTERY &&
                context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                    .getBoolean("show_phone_battery_in_widget", true),
            phone = if (widgetType == WidgetType.BATTERY) AirPodsWidgets.phoneBattery(context) else null
        )
        AirPodsWidgets.render(context, manager, widgetType, appWidgetIds, state)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        ServiceManager.getService()?.updateWidgetBatteryReceiver()
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == AirPodsWidgets.SET_LISTENING_MODE && widgetType.hasControls) {
            ServiceManager.getService()?.setWidgetListeningMode(intent.getIntExtra("mode", 0))
        }
    }
}

internal object AirPodsWidgets {
    const val SET_LISTENING_MODE = "me.kavishdevar.librepods.widget.SET_LISTENING_MODE"

    private data class BatteryCell(
        val component: Int,
        val container: Int,
        val text: Int,
        val label: Int,
    )

    private data class ListeningControl(val mode: Int, val view: Int, val label: Int)

    private val cells = listOf(
        BatteryCell(BatteryComponent.LEFT, R.id.left_battery_cell, R.id.left_battery_percent, R.string.widget_battery_left),
        BatteryCell(BatteryComponent.RIGHT, R.id.right_battery_cell, R.id.right_battery_percent, R.string.widget_battery_right),
        BatteryCell(BatteryComponent.CASE, R.id.case_battery_cell, R.id.case_battery_percent, R.string.case_alt),
    )
    private val phoneCell = BatteryCell(0, R.id.phone_battery_cell, R.id.phone_battery_percent, R.string.widget_battery_phone)
    private val controls = listOf(
        ListeningControl(1, R.id.widget_off_button, R.string.off),
        ListeningControl(3, R.id.widget_transparency_button, R.string.transparency),
        ListeningControl(4, R.id.widget_adaptive_button, R.string.adaptive),
        ListeningControl(2, R.id.widget_anc_button, R.string.noise_cancellation),
    )

    fun phoneBattery(context: Context): PhoneBattery? {
        val battery = context.getSystemService(BatteryManager::class.java)
        val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return level.takeIf { it in 0..100 }?.let { PhoneBattery(it, battery.isCharging) }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    fun render(
        context: Context,
        manager: AppWidgetManager,
        type: WidgetType,
        ids: IntArray,
        state: WidgetState,
    ) {
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, type.layout)
        val launchApp = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(android.R.id.background, launchApp)
        if (type.hasBattery) {
            val formatter = NumberFormat.getPercentInstance(context.resources.configuration.locales[0])
            cells.forEach { cell ->
                val battery = state.batteries.find {
                    it.component == cell.component && it.status != BatteryStatus.DISCONNECTED
                }
                renderBattery(
                    context, views, formatter, cell, battery?.level,
                    battery?.status == BatteryStatus.CHARGING || battery?.status == BatteryStatus.OPTIMIZED_CHARGING
                )
            }
            val showPhone = type == WidgetType.BATTERY && state.includePhone
            views.setViewVisibility(phoneCell.container, if (showPhone) View.VISIBLE else View.GONE)
            if (showPhone) {
                renderBattery(context, views, formatter, phoneCell, state.phone?.level, state.phone?.charging == true)
            }
        }
        if (type.hasControls) {
            controls.forEach { control ->
                if (control.mode == 1) {
                    views.setViewVisibility(control.view, if (state.allowOff) View.VISIBLE else View.GONE)
                }
                val selected = state.connected && state.listeningMode == control.mode
                views.setInt(control.view, "setBackgroundResource", if (selected) {
                    R.drawable.widget_control_selected
                } else {
                    R.drawable.widget_control
                })
                views.setInt(control.view, "setImageAlpha", if (state.connected) 255 else 110)
                val label = context.getString(control.label)
                views.setContentDescription(control.view, when {
                    selected -> context.getString(R.string.widget_mode_selected, label)
                    !state.connected -> context.getString(R.string.widget_mode_disconnected, label)
                    else -> label
                })
                views.setOnClickPendingIntent(control.view, if (state.connected) {
                    val intent = Intent(context, type.provider).apply {
                        action = SET_LISTENING_MODE
                        putExtra("mode", control.mode)
                    }
                    PendingIntent.getBroadcast(context, control.mode, intent, PendingIntent.FLAG_IMMUTABLE)
                } else {
                    launchApp
                })
            }
        }
        manager.updateAppWidget(ids, views)
    }

    private fun renderBattery(
        context: Context,
        views: RemoteViews,
        formatter: NumberFormat,
        cell: BatteryCell,
        level: Int?,
        charging: Boolean,
    ) {
        val percent = level?.takeIf { it in 0..100 }?.let { formatter.format(it / 100.0) }
        val label = context.getString(cell.label)
        views.setTextViewText(cell.text, percent ?: context.getString(R.string.widget_battery_unknown))
        views.setTextColor(cell.text, context.getColor(if (charging) R.color.widget_charging else R.color.widget_text))
        views.setContentDescription(cell.container, when {
            percent == null -> context.getString(R.string.widget_battery_unavailable, label)
            charging -> context.getString(R.string.widget_battery_charging, label, percent)
            else -> context.getString(R.string.widget_battery_level, label, percent)
        })
    }
}
