package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DeviceCategory
import com.example.model.HomeRoom
import com.example.model.SmartDevice
import com.example.model.UiState
import com.example.ui.components.DeviceSwitchCard
import com.example.ui.components.deviceCategoryIcon
import com.example.ui.components.roomIcon

@Composable
fun DevicesDashboardScreen(
    roomsState: UiState<List<HomeRoom>>,
    devicesState: UiState<List<SmartDevice>>,
    selectedRoomId: String?,
    selectedCategory: DeviceCategory?,
    searchQuery: String,
    switchingDeviceIds: Set<String>,
    isBusy: Boolean,
    onSelectRoom: (String?) -> Unit,
    onSelectCategory: (DeviceCategory?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleDevice: (SmartDevice) -> Unit,
    onLevelCommitted: (SmartDevice, Int) -> Unit,
    onToggleFavorite: (SmartDevice) -> Unit,
    onEditDevice: (SmartDevice) -> Unit,
    onAddDevice: () -> Unit,
    onAddRoom: () -> Unit,
    onEditRoom: (HomeRoom) -> Unit,
    onSwitchRoom: (HomeRoom, List<SmartDevice>, Boolean) -> Unit,
    onSwitchAll: (List<SmartDevice>, Boolean) -> Unit,
    onLoadStarterHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        roomsState is UiState.Loading || devicesState is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        roomsState is UiState.Error -> {
            ErrorBanner(message = roomsState.message, modifier = modifier)
        }

        devicesState is UiState.Error -> {
            ErrorBanner(message = devicesState.message, modifier = modifier)
        }

        roomsState is UiState.Success && devicesState is UiState.Success -> {
            val rooms = roomsState.data
            val allDevices = devicesState.data

            if (rooms.isEmpty() && allDevices.isEmpty()) {
                EmptyHomeSetupView(
                    isBusy = isBusy,
                    onLoadStarterHome = onLoadStarterHome,
                    onAddRoom = onAddRoom,
                    modifier = modifier
                )
                return
            }

            val selectedRoom = rooms.firstOrNull { it.id == selectedRoomId }
            val activeCount = allDevices.count { it.powerOn }
            val totalWatts = allDevices.sumOf { it.activeWatts }

            val filteredDevices = allDevices.filter { device ->
                val matchesRoom = selectedRoomId == null || device.roomId == selectedRoomId
                val matchesCategory = selectedCategory == null || device.resolvedCategory == selectedCategory
                val q = searchQuery.trim()
                val matchesQuery = q.isEmpty() ||
                    device.name.contains(q, ignoreCase = true) ||
                    device.roomName.contains(q, ignoreCase = true)
                matchesRoom && matchesCategory && matchesQuery
            }

            val pinnedDevices = if (selectedRoomId == null && selectedCategory == null && searchQuery.isBlank()) {
                allDevices.filter { it.favorite }
            } else {
                emptyList()
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 164.dp),
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 96.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Master Home Status Hero Card
                item(span = { GridItemSpan(maxLineSpan) }) {
                    HomeMasterHeroCard(
                        totalDevices = allDevices.size,
                        activeCount = activeCount,
                        totalWatts = totalWatts,
                        roomCount = rooms.size,
                        isBusy = isBusy,
                        onAllOn = { onSwitchAll(allDevices, true) },
                        onAllOff = { onSwitchAll(allDevices, false) }
                    )
                }

                // 2. Rooms Horizontal Selector
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Rooms",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            TextButtonChip(
                                label = "New Room",
                                icon = Icons.Rounded.Add,
                                onClick = onAddRoom,
                                modifier = Modifier.testTag("add_room_button")
                            )
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = selectedRoomId == null,
                                    onClick = { onSelectRoom(null) },
                                    label = {
                                        Text("${stringResource(R.string.all_rooms)} (${allDevices.size})")
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                            items(rooms, key = { it.id }) { room ->
                                val roomDevices = allDevices.filter { it.roomId == room.id }
                                val roomOnCount = roomDevices.count { it.powerOn }
                                FilterChip(
                                    selected = selectedRoomId == room.id,
                                    onClick = { onSelectRoom(room.id) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = roomIcon(room.resolvedIcon),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text("${room.name} ($roomOnCount/${roomDevices.size})")
                                    },
                                    modifier = Modifier.testTag("room_chip_${room.id}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }
                    }
                }

                // 3. Selected Room Master Switch Bar
                if (selectedRoom != null) {
                    val devicesInRoom = allDevices.filter { it.roomId == selectedRoom.id }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        RoomControlBanner(
                            room = selectedRoom,
                            devicesInRoom = devicesInRoom,
                            isBusy = isBusy,
                            onRoomOn = { onSwitchRoom(selectedRoom, devicesInRoom, true) },
                            onRoomOff = { onSwitchRoom(selectedRoom, devicesInRoom, false) },
                            onEditRoom = { onEditRoom(selectedRoom) }
                        )
                    }
                }

                // 4. Quick Controls Strip (Pinned Devices)
                if (pinnedDevices.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Quick Controls",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(pinnedDevices, key = { "pin_${it.id}" }) { device ->
                                    QuickControlPill(
                                        device = device,
                                        onToggle = { onToggleDevice(device) }
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Search & Category Filters
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Search devices or rooms…") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedCategory == null,
                                    onClick = { onSelectCategory(null) },
                                    label = { Text("All Types") }
                                )
                            }
                            items(DeviceCategory.entries) { category ->
                                FilterChip(
                                    selected = selectedCategory == category,
                                    onClick = {
                                        onSelectCategory(if (selectedCategory == category) null else category)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = deviceCategoryIcon(category, true),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(category.label) }
                                )
                            }
                        }
                    }
                }

                // 6. Device Grid or Empty Filtered State
                if (filteredDevices.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = if (allDevices.isEmpty()) "No devices yet" else "No matching devices",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (allDevices.isEmpty()) {
                                        "Add your first smart light, plug, fan, or webhook switch."
                                    } else {
                                        "Try clearing your room or category filter."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (rooms.isNotEmpty()) {
                                    Button(onClick = onAddDevice) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.add_device))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(filteredDevices, key = { it.id }) { device ->
                        DeviceSwitchCard(
                            device = device,
                            isSwitching = device.id in switchingDeviceIds,
                            onTogglePower = { onToggleDevice(device) },
                            onLevelCommitted = { level -> onLevelCommitted(device, level) },
                            onToggleFavorite = { onToggleFavorite(device) },
                            onEditDevice = { onEditDevice(device) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeMasterHeroCard(
    totalDevices: Int,
    activeCount: Int,
    totalWatts: Long,
    roomCount: Int,
    isBusy: Boolean,
    onAllOn: () -> Unit,
    onAllOff: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                RoundedCornerShape(28.dp)
            )
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_smart_home_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xEB0B111E),
                            Color(0xD6131C2E),
                            Color(0xB80B111E)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "$activeCount of $totalDevices Active",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                    Text(
                        text = "$roomCount rooms connected",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1)
                    )
                }

                Surface(
                    color = Color(0xCC1B263B),
                    shape = CircleShape,
                    modifier = Modifier.border(1.dp, Color(0x552DD4BF), CircleShape)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Live wattage",
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "$totalWatts W",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAllOff,
                    enabled = !isBusy && activeCount > 0,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("master_all_off_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1E293B),
                        contentColor = Color.White,
                        disabledContainerColor = Color(0x771E293B),
                        disabledContentColor = Color(0x88FFFFFF)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PowerOff,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.master_all_off))
                }

                Button(
                    onClick = onAllOn,
                    enabled = !isBusy && activeCount < totalDevices,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("master_all_on_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.master_all_on))
                }
            }
        }
    }
}

@Composable
private fun RoomControlBanner(
    room: HomeRoom,
    devicesInRoom: List<SmartDevice>,
    isBusy: Boolean,
    onRoomOn: () -> Unit,
    onRoomOff: () -> Unit,
    onEditRoom: () -> Unit
) {
    val onCount = devicesInRoom.count { it.powerOn }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = roomIcon(room.resolvedIcon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = room.name,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "$onCount of ${devicesInRoom.size} active",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(
                    onClick = onRoomOff,
                    enabled = !isBusy && onCount > 0,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Off", style = MaterialTheme.typography.labelLarge)
                }
                FilledTonalButton(
                    onClick = onRoomOn,
                    enabled = !isBusy && onCount < devicesInRoom.size,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("On", style = MaterialTheme.typography.labelLarge)
                }
                IconButton(onClick = onEditRoom) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit ${room.name}",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickControlPill(
    device: SmartDevice,
    onToggle: () -> Unit
) {
    val active = device.powerOn
    Surface(
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .border(
                1.dp,
                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = deviceCategoryIcon(device.resolvedCategory, active),
                contentDescription = null,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (active) "ON" else "OFF",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TextButtonChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = CircleShape,
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun EmptyHomeSetupView(
    isBusy: Boolean,
    onLoadStarterHome: () -> Unit,
    onAddRoom: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MeetingRoom,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = "Set up your smart home",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Create rooms and add switches with optional local HTTP webhooks, or load a ready-to-use starter layout.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onLoadStarterHome,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("load_starter_home_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Load Starter Home (4 Rooms, 8 Devices)")
                    }
                }

                OutlinedButton(
                    onClick = onAddRoom,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("empty_add_room_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Create First Room Manually")
                }
            }
        }
    }
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(20.dp)
            )
        }
    }
}
