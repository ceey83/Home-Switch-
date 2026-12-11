package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.HomeAutomationRepository
import com.example.model.AutomationScene
import com.example.model.DeviceCategory
import com.example.model.HomeRoom
import com.example.model.RoomIconKey
import com.example.model.SceneIconKey
import com.example.model.SmartDevice
import com.example.model.SwitchActivity
import com.example.model.UiState
import com.example.model.WebhookMethod
import com.example.model.WebhookStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class HomeAutomationViewModel(
    private val repository: HomeAutomationRepository,
    private val currentUserId: String
) : ViewModel() {

    val roomsState: StateFlow<UiState<List<HomeRoom>>> =
        repository.observeRooms(currentUserId)
            .toUiStateFlow("rooms")

    val devicesState: StateFlow<UiState<List<SmartDevice>>> =
        repository.observeDevices(currentUserId)
            .toUiStateFlow("devices")

    val scenesState: StateFlow<UiState<List<AutomationScene>>> =
        repository.observeScenes(currentUserId)
            .toUiStateFlow("scenes")

    val activityState: StateFlow<UiState<List<SwitchActivity>>> =
        repository.observeActivity(currentUserId)
            .toUiStateFlow("activity")

    private val _selectedRoomId = MutableStateFlow<String?>(null)
    val selectedRoomId: StateFlow<String?> = _selectedRoomId.asStateFlow()

    private val _selectedCategory = MutableStateFlow<DeviceCategory?>(null)
    val selectedCategory: StateFlow<DeviceCategory?> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _switchingDeviceIds = MutableStateFlow<Set<String>>(emptySet())
    val switchingDeviceIds: StateFlow<Set<String>> = _switchingDeviceIds.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private fun <T> Flow<T>.toUiStateFlow(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    fun selectRoom(roomId: String?) {
        _selectedRoomId.value = roomId
    }

    fun selectCategory(category: DeviceCategory?) {
        _selectedCategory.value = category
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleDevice(device: SmartDevice) {
        if (device.id in _switchingDeviceIds.value) return
        val nextPower = !device.powerOn
        viewModelScope.launch {
            _switchingDeviceIds.value = _switchingDeviceIds.value + device.id
            val result = repository.toggleDevice(device, nextPower)
            _switchingDeviceIds.value = _switchingDeviceIds.value - device.id
            result.onSuccess { outcome ->
                val webhookNote = when (outcome.webhookResult.status) {
                    WebhookStatus.NONE -> ""
                    WebhookStatus.SUCCESS -> " • Webhook ${outcome.webhookResult.detail}"
                    WebhookStatus.FAILED -> " • Webhook failed (${outcome.webhookResult.detail})"
                }
                if (webhookNote.isNotEmpty()) {
                    val stateText = if (outcome.powerOn) "ON" else "OFF"
                    _events.tryEmit("${outcome.deviceName} $stateText$webhookNote")
                }
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Could not switch ${device.name}")
            }
        }
    }

    fun updateDeviceLevel(device: SmartDevice, newLevel: Int) {
        viewModelScope.launch {
            repository.updateDeviceLevel(device, newLevel)
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not update level")
                }
        }
    }

    fun toggleFavorite(device: SmartDevice) {
        viewModelScope.launch {
            repository.toggleFavorite(device)
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not update pin")
                }
        }
    }

    fun switchRoomDevices(room: HomeRoom, devicesInRoom: List<SmartDevice>, powerOn: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.switchDevicesBatch(devicesInRoom, powerOn, room.name)
                .onSuccess { count ->
                    val label = if (powerOn) "ON" else "OFF"
                    _events.tryEmit(
                        if (count == 0) "${room.name} devices already $label"
                        else "${room.name}: $count devices switched $label"
                    )
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Batch switch failed")
                }
            _isBusy.value = false
        }
    }

    fun switchAllDevices(devices: List<SmartDevice>, powerOn: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.switchDevicesBatch(devices, powerOn, "Whole Home")
                .onSuccess { count ->
                    val label = if (powerOn) "ON" else "OFF"
                    _events.tryEmit(
                        if (count == 0) "All devices are already $label"
                        else "Switched $count devices $label"
                    )
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Master switch failed")
                }
            _isBusy.value = false
        }
    }

    fun addRoom(name: String, iconKey: RoomIconKey, currentRoomCount: Int, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.addRoom(name, iconKey, currentRoomCount.toLong())
                .onSuccess {
                    _events.tryEmit("Room \"$name\" added")
                    onDone()
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not add room")
                }
            _isBusy.value = false
        }
    }

    fun updateRoom(room: HomeRoom, name: String, iconKey: RoomIconKey, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateRoom(room.id, name, iconKey, room.sortOrder)
                .onSuccess {
                    _events.tryEmit("Room updated")
                    onDone()
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not update room")
                }
            _isBusy.value = false
        }
    }

    fun deleteRoom(room: HomeRoom, roomDevices: List<SmartDevice>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteRoom(room.id, roomDevices)
                .onSuccess {
                    if (_selectedRoomId.value == room.id) {
                        _selectedRoomId.value = null
                    }
                    _events.tryEmit("Removed ${room.name}")
                    onDone()
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not remove room")
                }
            _isBusy.value = false
        }
    }

    fun addDevice(
        name: String,
        room: HomeRoom,
        category: DeviceCategory,
        level: Int,
        wattage: Long,
        favorite: Boolean,
        webhookOnUrl: String,
        webhookOffUrl: String,
        webhookMethod: WebhookMethod,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.addDevice(
                name = name,
                room = room,
                category = category,
                initialLevel = level,
                wattage = wattage,
                favorite = favorite,
                webhookOnUrl = webhookOnUrl,
                webhookOffUrl = webhookOffUrl,
                webhookMethod = webhookMethod
            ).onSuccess {
                _events.tryEmit("Added $name to ${room.name}")
                onDone()
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Could not add device")
            }
            _isBusy.value = false
        }
    }

    fun updateDevice(
        deviceId: String,
        name: String,
        room: HomeRoom,
        category: DeviceCategory,
        level: Int,
        wattage: Long,
        favorite: Boolean,
        webhookOnUrl: String,
        webhookOffUrl: String,
        webhookMethod: WebhookMethod,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateDevice(
                deviceId = deviceId,
                name = name,
                room = room,
                category = category,
                level = level,
                wattage = wattage,
                favorite = favorite,
                webhookOnUrl = webhookOnUrl,
                webhookOffUrl = webhookOffUrl,
                webhookMethod = webhookMethod
            ).onSuccess {
                _events.tryEmit("Updated $name")
                onDone()
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Could not update device")
            }
            _isBusy.value = false
        }
    }

    fun deleteDevice(device: SmartDevice, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteDevice(device.id)
                .onSuccess {
                    _events.tryEmit("Removed ${device.name}")
                    onDone()
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not delete device")
                }
            _isBusy.value = false
        }
    }

    fun addScene(
        name: String,
        subtitle: String,
        iconKey: SceneIconKey,
        turnOnDeviceIds: List<String>,
        turnOffDeviceIds: List<String>,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.addScene(name, subtitle, iconKey, turnOnDeviceIds, turnOffDeviceIds)
                .onSuccess {
                    _events.tryEmit("Scene \"$name\" saved")
                    onDone()
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not save scene")
                }
            _isBusy.value = false
        }
    }

    fun updateScene(
        sceneId: String,
        name: String,
        subtitle: String,
        iconKey: SceneIconKey,
        turnOnDeviceIds: List<String>,
        turnOffDeviceIds: List<String>,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateScene(sceneId, name, subtitle, iconKey, turnOnDeviceIds, turnOffDeviceIds)
                .onSuccess {
                    _events.tryEmit("Scene \"$name\" updated")
                    onDone()
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not update scene")
                }
            _isBusy.value = false
        }
    }

    fun deleteScene(scene: AutomationScene) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteScene(scene.id)
                .onSuccess { _events.tryEmit("Deleted scene \"${scene.name}\"") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Could not delete scene") }
            _isBusy.value = false
        }
    }

    fun runScene(scene: AutomationScene, devices: List<SmartDevice>) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.runScene(scene, devices)
                .onSuccess { count ->
                    _events.tryEmit("Scene \"${scene.name}\" ran ($count devices)")
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Failed to run scene")
                }
            _isBusy.value = false
        }
    }

    fun loadStarterHome() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.loadStarterHome()
                .onSuccess { _events.tryEmit("Starter home ready with 4 rooms & 8 switches") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Could not load starter home") }
            _isBusy.value = false
        }
    }

    fun clearActivity(activities: List<SwitchActivity>) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.clearActivity(activities)
                .onSuccess { _events.tryEmit("Activity log cleared") }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Could not clear activity") }
            _isBusy.value = false
        }
    }

    private companion object {
        const val TAG = "HomeAutomationVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
