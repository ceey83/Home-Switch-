package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.AutomationScene
import com.example.model.DeviceCategory
import com.example.model.HomeRoom
import com.example.model.RoomIconKey
import com.example.model.SceneIconKey
import com.example.model.SmartDevice
import com.example.model.WebhookMethod

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditRoomDialog(
    existingRoom: HomeRoom?,
    onDismiss: () -> Unit,
    onSave: (name: String, icon: RoomIconKey) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember(existingRoom) { mutableStateOf(existingRoom?.name ?: "") }
    var selectedIcon by remember(existingRoom) {
        mutableStateOf(existingRoom?.resolvedIcon ?: RoomIconKey.LIVING)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingRoom == null) "Add Room" else "Edit Room",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    label = { Text("Room name") },
                    placeholder = { Text("e.g. Living Room, Patio") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("room_name_input")
                )

                Text(
                    text = "Room icon",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RoomIconKey.entries.forEach { icon ->
                        val selected = selectedIcon == icon
                        FilterChip(
                            selected = selected,
                            onClick = { selectedIcon = icon },
                            label = { Text(icon.label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = roomIcon(icon),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }

                if (existingRoom != null && onDelete != null) {
                    OutlinedButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete room & its devices")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), selectedIcon) },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("save_room_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditDeviceDialog(
    existingDevice: SmartDevice?,
    rooms: List<HomeRoom>,
    defaultRoomId: String?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        room: HomeRoom,
        category: DeviceCategory,
        level: Int,
        wattage: Long,
        favorite: Boolean,
        webhookOnUrl: String,
        webhookOffUrl: String,
        webhookMethod: WebhookMethod
    ) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember(existingDevice) { mutableStateOf(existingDevice?.name ?: "") }
    var selectedRoomId by remember(existingDevice, rooms, defaultRoomId) {
        mutableStateOf(
            existingDevice?.roomId
                ?: defaultRoomId
                ?: rooms.firstOrNull()?.id.orEmpty()
        )
    }
    var selectedCategory by remember(existingDevice) {
        mutableStateOf(existingDevice?.resolvedCategory ?: DeviceCategory.LIGHT)
    }
    var levelFloat by remember(existingDevice) {
        mutableFloatStateOf(
            existingDevice?.level?.toFloat()
                ?: if (selectedCategory == DeviceCategory.THERMOSTAT) 22f else 80f
        )
    }
    var wattageText by remember(existingDevice) {
        mutableStateOf((existingDevice?.wattage ?: selectedCategory.defaultWatts).toString())
    }
    var favorite by remember(existingDevice) {
        mutableStateOf(existingDevice?.favorite ?: false)
    }
    var showWebhookSection by remember(existingDevice) {
        mutableStateOf(existingDevice?.hasWebhook == true)
    }
    var webhookOnUrl by remember(existingDevice) {
        mutableStateOf(existingDevice?.webhookOnUrl ?: "")
    }
    var webhookOffUrl by remember(existingDevice) {
        mutableStateOf(existingDevice?.webhookOffUrl ?: "")
    }
    var webhookMethod by remember(existingDevice) {
        mutableStateOf(existingDevice?.resolvedWebhookMethod ?: WebhookMethod.GET)
    }

    val selectedRoom = rooms.firstOrNull { it.id == selectedRoomId } ?: rooms.firstOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingDevice == null) "Add Smart Switch" else "Configure Switch",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 50) name = it },
                    label = { Text("Device name") },
                    placeholder = { Text("e.g. Ceiling Chandelier, Espresso Plug") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("device_name_input")
                )

                Text(
                    text = "Room",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rooms.forEach { room ->
                        FilterChip(
                            selected = room.id == selectedRoom?.id,
                            onClick = { selectedRoomId = room.id },
                            label = { Text(room.name) }
                        )
                    }
                }

                Text(
                    text = "Device type",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DeviceCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                selectedCategory = cat
                                if (existingDevice == null) {
                                    wattageText = cat.defaultWatts.toString()
                                    levelFloat = if (cat == DeviceCategory.THERMOSTAT) 22f else 80f
                                }
                            },
                            label = { Text(cat.label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = deviceCategoryIcon(cat, true),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }

                if (selectedCategory.supportsLevel) {
                    val range = if (selectedCategory == DeviceCategory.THERMOSTAT) 16f..32f else 5f..100f
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (selectedCategory == DeviceCategory.THERMOSTAT) "Target temperature" else "Default level",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${levelFloat.toInt()}${selectedCategory.levelUnit}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = levelFloat.coerceIn(range.start, range.endInclusive),
                            onValueChange = { levelFloat = it },
                            valueRange = range
                        )
                    }
                }

                OutlinedTextField(
                    value = wattageText,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() } && input.length <= 5) {
                            wattageText = input
                        }
                    },
                    label = { Text("Power draw (Watts)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pin to Quick Controls",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Keep this switch at the top of your dashboard",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = favorite,
                        onCheckedChange = { favorite = it }
                    )
                }

                // Expandable LAN / Webhook section
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showWebhookSection = !showWebhookSection }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Http,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column {
                                Text(
                                    text = "Smart Hub / LAN Webhook (Optional)",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "Connect Shelly, Tasmota, or Home Assistant HTTP URLs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = if (showWebhookSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null
                        )
                    }
                }

                AnimatedVisibility(visible = showWebhookSection) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WebhookMethod.entries.forEach { method ->
                                FilterChip(
                                    selected = webhookMethod == method,
                                    onClick = { webhookMethod = method },
                                    label = { Text("HTTP ${method.name}") }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = webhookOnUrl,
                            onValueChange = { if (it.length <= 500) webhookOnUrl = it },
                            label = { Text("Switch ON URL") },
                            placeholder = { Text("http://192.168.1.50/relay/0?turn=on") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = webhookOffUrl,
                            onValueChange = { if (it.length <= 500) webhookOffUrl = it },
                            label = { Text("Switch OFF URL") },
                            placeholder = { Text("http://192.168.1.50/relay/0?turn=off") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (existingDevice != null && onDelete != null) {
                    OutlinedButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Remove device")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val room = selectedRoom ?: return@Button
                    val watts = wattageText.toLongOrNull()?.coerceIn(0L, 10000L) ?: selectedCategory.defaultWatts
                    onSave(
                        name.trim(),
                        room,
                        selectedCategory,
                        levelFloat.toInt(),
                        watts,
                        favorite,
                        webhookOnUrl.trim(),
                        webhookOffUrl.trim(),
                        webhookMethod
                    )
                },
                enabled = name.trim().isNotEmpty() && selectedRoom != null,
                modifier = Modifier.testTag("save_device_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private enum class SceneDeviceAction(val label: String) {
    SKIP("Keep"),
    TURN_ON("Switch ON"),
    TURN_OFF("Switch OFF")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditSceneDialog(
    existingScene: AutomationScene?,
    devices: List<SmartDevice>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        subtitle: String,
        iconKey: SceneIconKey,
        turnOnIds: List<String>,
        turnOffIds: List<String>
    ) -> Unit
) {
    var name by remember(existingScene) { mutableStateOf(existingScene?.name ?: "") }
    var subtitle by remember(existingScene) { mutableStateOf(existingScene?.subtitle ?: "") }
    var iconKey by remember(existingScene) {
        mutableStateOf(existingScene?.resolvedIcon ?: SceneIconKey.MORNING)
    }

    val deviceActions = remember(existingScene, devices) {
        mutableStateMapOf<String, SceneDeviceAction>().apply {
            devices.forEach { d ->
                val action = when (d.id) {
                    in (existingScene?.turnOnDeviceIds ?: emptyList()) -> SceneDeviceAction.TURN_ON
                    in (existingScene?.turnOffDeviceIds ?: emptyList()) -> SceneDeviceAction.TURN_OFF
                    else -> SceneDeviceAction.SKIP
                }
                put(d.id, action)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingScene == null) "Create Scene" else "Edit Scene",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    label = { Text("Scene name") },
                    placeholder = { Text("e.g. Good Night, Away Mode") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scene_name_input")
                )

                OutlinedTextField(
                    value = subtitle,
                    onValueChange = { if (it.length <= 80) subtitle = it },
                    label = { Text("Description (optional)") },
                    placeholder = { Text("e.g. Lock doors and turn off downstairs lights") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Scene icon",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SceneIconKey.entries.forEach { key ->
                        FilterChip(
                            selected = iconKey == key,
                            onClick = { iconKey = key },
                            label = { Text(key.label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = sceneIcon(key),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }

                Text(
                    text = "Device switch actions (tap to cycle)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (devices.isEmpty()) {
                    Text(
                        text = "Add devices first to include them in a scene.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        devices.forEach { device ->
                            val action = deviceActions[device.id] ?: SceneDeviceAction.SKIP
                            val pillColor = when (action) {
                                SceneDeviceAction.TURN_ON -> MaterialTheme.colorScheme.primaryContainer
                                SceneDeviceAction.TURN_OFF -> MaterialTheme.colorScheme.errorContainer
                                SceneDeviceAction.SKIP -> MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                            val textColor = when (action) {
                                SceneDeviceAction.TURN_ON -> MaterialTheme.colorScheme.onPrimaryContainer
                                SceneDeviceAction.TURN_OFF -> MaterialTheme.colorScheme.onErrorContainer
                                SceneDeviceAction.SKIP -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable {
                                        val next = when (action) {
                                            SceneDeviceAction.SKIP -> SceneDeviceAction.TURN_ON
                                            SceneDeviceAction.TURN_ON -> SceneDeviceAction.TURN_OFF
                                            SceneDeviceAction.TURN_OFF -> SceneDeviceAction.SKIP
                                        }
                                        deviceActions[device.id] = next
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = device.roomName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(pillColor)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = action.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val onIds = deviceActions.filterValues { it == SceneDeviceAction.TURN_ON }.keys.toList()
                    val offIds = deviceActions.filterValues { it == SceneDeviceAction.TURN_OFF }.keys.toList()
                    onSave(name.trim(), subtitle.trim(), iconKey, onIds, offIds)
                },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("save_scene_button")
            ) {
                Text("Save Scene")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
