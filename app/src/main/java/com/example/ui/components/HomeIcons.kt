package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bathtub
import androidx.compose.material.icons.rounded.Bed
import androidx.compose.material.icons.rounded.Blinds
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Outlet
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Yard
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.model.ActivityActionType
import com.example.model.DeviceCategory
import com.example.model.RoomIconKey
import com.example.model.SceneIconKey

fun roomIcon(key: RoomIconKey): ImageVector = when (key) {
    RoomIconKey.LIVING -> Icons.Rounded.Weekend
    RoomIconKey.BEDROOM -> Icons.Rounded.Bed
    RoomIconKey.KITCHEN -> Icons.Rounded.Kitchen
    RoomIconKey.OFFICE -> Icons.Rounded.Computer
    RoomIconKey.BATHROOM -> Icons.Rounded.Bathtub
    RoomIconKey.GARAGE -> Icons.Rounded.DirectionsCar
    RoomIconKey.OUTDOOR -> Icons.Rounded.Yard
    RoomIconKey.HALLWAY -> Icons.Rounded.DoorFront
}

fun deviceCategoryIcon(category: DeviceCategory, powerOn: Boolean = true): ImageVector = when (category) {
    DeviceCategory.LIGHT -> Icons.Rounded.Lightbulb
    DeviceCategory.OUTLET -> Icons.Rounded.Outlet
    DeviceCategory.FAN -> Icons.Rounded.Air
    DeviceCategory.THERMOSTAT -> Icons.Rounded.AcUnit
    DeviceCategory.LOCK -> if (powerOn) Icons.Rounded.Lock else Icons.Rounded.LockOpen
    DeviceCategory.BLINDS -> Icons.Rounded.Blinds
    DeviceCategory.MEDIA -> Icons.Rounded.Speaker
    DeviceCategory.APPLIANCE -> Icons.Rounded.Kitchen
}

fun sceneIcon(key: SceneIconKey): ImageVector = when (key) {
    SceneIconKey.MORNING -> Icons.Rounded.WbSunny
    SceneIconKey.NIGHT -> Icons.Rounded.NightsStay
    SceneIconKey.AWAY -> Icons.Rounded.FlightTakeoff
    SceneIconKey.MOVIE -> Icons.Rounded.Movie
    SceneIconKey.WORK -> Icons.Rounded.Work
    SceneIconKey.PARTY -> Icons.Rounded.Celebration
}

fun activityIcon(type: ActivityActionType): ImageVector = when (type) {
    ActivityActionType.SWITCH_ON -> Icons.Rounded.PowerSettingsNew
    ActivityActionType.SWITCH_OFF -> Icons.Rounded.PowerSettingsNew
    ActivityActionType.LEVEL -> Icons.Rounded.Tune
    ActivityActionType.SCENE -> Icons.Rounded.Sensors
    ActivityActionType.MASTER -> Icons.Rounded.PowerSettingsNew
}
