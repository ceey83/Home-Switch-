package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class RoomIconKey(val label: String) {
    LIVING("Living"),
    BEDROOM("Bedroom"),
    KITCHEN("Kitchen"),
    OFFICE("Office"),
    BATHROOM("Bathroom"),
    GARAGE("Garage"),
    OUTDOOR("Outdoor"),
    HALLWAY("Hallway");

    companion object {
        fun fromRaw(raw: String): RoomIconKey =
            entries.firstOrNull { it.name == raw } ?: LIVING
    }
}

enum class DeviceCategory(
    val label: String,
    val defaultWatts: Long,
    val supportsLevel: Boolean,
    val levelUnit: String
) {
    LIGHT("Light", 14L, true, "%"),
    OUTLET("Smart Plug", 85L, false, ""),
    FAN("Fan", 55L, true, "%"),
    THERMOSTAT("Climate", 1200L, true, "°C"),
    LOCK("Smart Lock", 2L, false, ""),
    BLINDS("Blinds", 25L, true, "%"),
    MEDIA("Media", 120L, true, "%"),
    APPLIANCE("Appliance", 600L, false, "");

    companion object {
        fun fromRaw(raw: String): DeviceCategory =
            entries.firstOrNull { it.name == raw } ?: LIGHT
    }
}

enum class SceneIconKey(val label: String) {
    MORNING("Morning"),
    NIGHT("Night"),
    AWAY("Away"),
    MOVIE("Movie"),
    WORK("Focus"),
    PARTY("Social");

    companion object {
        fun fromRaw(raw: String): SceneIconKey =
            entries.firstOrNull { it.name == raw } ?: MORNING
    }
}

enum class WebhookMethod {
    GET,
    POST;

    companion object {
        fun fromRaw(raw: String): WebhookMethod =
            entries.firstOrNull { it.name == raw } ?: GET
    }
}

enum class ActivityActionType {
    SWITCH_ON,
    SWITCH_OFF,
    LEVEL,
    SCENE,
    MASTER;

    companion object {
        fun fromRaw(raw: String): ActivityActionType =
            entries.firstOrNull { it.name == raw } ?: SWITCH_ON
    }
}

enum class WebhookStatus {
    NONE,
    SUCCESS,
    FAILED;

    companion object {
        fun fromRaw(raw: String): WebhookStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

@Keep
@IgnoreExtraProperties
data class HomeRoom(
    @DocumentId val id: String = "",
    val name: String = "",
    val iconKey: String = RoomIconKey.LIVING.name,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedIcon: RoomIconKey
        get() = RoomIconKey.fromRaw(iconKey)
}

@Keep
@IgnoreExtraProperties
data class SmartDevice(
    @DocumentId val id: String = "",
    val name: String = "",
    val roomId: String = "",
    val roomName: String = "",
    val category: String = DeviceCategory.LIGHT.name,
    val powerOn: Boolean = false,
    val level: Long = 100L,
    val wattage: Long = 14L,
    val favorite: Boolean = false,
    val webhookOnUrl: String = "",
    val webhookOffUrl: String = "",
    val webhookMethod: String = WebhookMethod.GET.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedCategory: DeviceCategory
        get() = DeviceCategory.fromRaw(category)

    val resolvedWebhookMethod: WebhookMethod
        get() = WebhookMethod.fromRaw(webhookMethod)

    val hasWebhook: Boolean
        get() = webhookOnUrl.isNotBlank() || webhookOffUrl.isNotBlank()

    val activeWatts: Long
        get() = if (!powerOn) {
            0L
        } else if (resolvedCategory == DeviceCategory.LIGHT || resolvedCategory == DeviceCategory.FAN) {
            ((wattage * level.coerceIn(10L, 100L)) / 100L).coerceAtLeast(1L)
        } else {
            wattage
        }
}

@Keep
@IgnoreExtraProperties
data class AutomationScene(
    @DocumentId val id: String = "",
    val name: String = "",
    val subtitle: String = "",
    val iconKey: String = SceneIconKey.MORNING.name,
    val turnOnDeviceIds: List<String> = emptyList(),
    val turnOffDeviceIds: List<String> = emptyList(),
    val lastTriggeredAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedIcon: SceneIconKey
        get() = SceneIconKey.fromRaw(iconKey)

    val totalDeviceActions: Int
        get() = turnOnDeviceIds.size + turnOffDeviceIds.size
}

@Keep
@IgnoreExtraProperties
data class SwitchActivity(
    @DocumentId val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val actionType: String = ActivityActionType.SWITCH_ON.name,
    val webhookStatus: String = WebhookStatus.NONE.name,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val resolvedActionType: ActivityActionType
        get() = ActivityActionType.fromRaw(actionType)

    val resolvedWebhookStatus: WebhookStatus
        get() = WebhookStatus.fromRaw(webhookStatus)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
