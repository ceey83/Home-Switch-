package com.example.data

import android.content.Context
import com.example.R
import com.example.model.ActivityActionType
import com.example.model.AutomationScene
import com.example.model.DeviceCategory
import com.example.model.HomeRoom
import com.example.model.RoomIconKey
import com.example.model.SceneIconKey
import com.example.model.SmartDevice
import com.example.model.SwitchActivity
import com.example.model.WebhookMethod
import com.example.model.WebhookStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException

data class SwitchToggleOutcome(
    val deviceName: String,
    val powerOn: Boolean,
    val webhookResult: WebhookDispatchResult
)

class HomeAutomationRepository(
    private val db: FirebaseFirestore,
    private val webhookDispatcher: WebhookDispatcher = WebhookDispatcher(),
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeRooms(userId: String): Flow<List<HomeRoom>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/rooms"
        emitAll(
            userDoc(userId).collection("rooms")
                .orderBy("sortOrder", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        HomeRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<HomeRoom> { it.sortOrder }.thenBy { it.name })
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeDevices(userId: String): Flow<List<SmartDevice>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/devices"
        emitAll(
            userDoc(userId).collection("devices")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SmartDevice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareByDescending<SmartDevice> { it.favorite }.thenBy { it.name })
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeScenes(userId: String): Flow<List<AutomationScene>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/scenes"
        emitAll(
            userDoc(userId).collection("scenes")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AutomationScene::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeActivity(userId: String): Flow<List<SwitchActivity>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/activity"
        emitAll(
            userDoc(userId).collection("activity")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SwitchActivity::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        userId: String,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    suspend fun addRoom(
        name: String,
        iconKey: RoomIconKey,
        sortOrder: Long
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/rooms"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.length in 1..40) { "Room name must be 1 to 40 characters" }
            val clampedSort = sortOrder.coerceIn(0L, 1000L)
            val docRef = userDoc(uid).collection("rooms").document()
            docPath = docRef.path
            val payload = mapOf(
                "name" to cleanName,
                "iconKey" to iconKey.name,
                "sortOrder" to clampedSort,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateRoom(
        roomId: String,
        name: String,
        iconKey: RoomIconKey,
        sortOrder: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/rooms/$roomId"
        return try {
            val uid = requireUserId()
            require(roomId.isNotBlank()) { "Room ID must not be blank" }
            val cleanName = name.trim()
            require(cleanName.length in 1..40) { "Room name must be 1 to 40 characters" }
            val docRef = userDoc(uid).collection("rooms").document(roomId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "iconKey" to iconKey.name,
                    "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRoom(roomId: String, roomDevices: List<SmartDevice>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/rooms/$roomId"
        return try {
            val uid = requireUserId()
            require(roomId.isNotBlank()) { "Room ID must not be blank" }
            docPath = "users/$uid/rooms/$roomId"
            val batch = db.batch()
            batch.delete(userDoc(uid).collection("rooms").document(roomId))
            roomDevices.forEach { device ->
                if (device.id.isNotBlank()) {
                    batch.delete(userDoc(uid).collection("devices").document(device.id))
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addDevice(
        name: String,
        room: HomeRoom,
        category: DeviceCategory,
        initialLevel: Int,
        wattage: Long,
        favorite: Boolean,
        webhookOnUrl: String,
        webhookOffUrl: String,
        webhookMethod: WebhookMethod
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.length in 1..50) { "Device name must be 1 to 50 characters" }
            require(room.id.isNotBlank()) { "Please select a valid room" }
            val cleanRoomName = room.name.trim().take(40)
            require(cleanRoomName.isNotEmpty()) { "Room name must not be empty" }
            val cleanOnUrl = webhookOnUrl.trim().take(500)
            val cleanOffUrl = webhookOffUrl.trim().take(500)

            val docRef = userDoc(uid).collection("devices").document()
            docPath = docRef.path
            val payload = mapOf(
                "name" to cleanName,
                "roomId" to room.id,
                "roomName" to cleanRoomName,
                "category" to category.name,
                "powerOn" to false,
                "level" to initialLevel.coerceIn(0, 100).toLong(),
                "wattage" to wattage.coerceIn(0L, 10000L),
                "favorite" to favorite,
                "webhookOnUrl" to cleanOnUrl,
                "webhookOffUrl" to cleanOffUrl,
                "webhookMethod" to webhookMethod.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDevice(
        deviceId: String,
        name: String,
        room: HomeRoom,
        category: DeviceCategory,
        level: Int,
        wattage: Long,
        favorite: Boolean,
        webhookOnUrl: String,
        webhookOffUrl: String,
        webhookMethod: WebhookMethod
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices/$deviceId"
        return try {
            val uid = requireUserId()
            require(deviceId.isNotBlank()) { "Device ID must not be blank" }
            val cleanName = name.trim()
            require(cleanName.length in 1..50) { "Device name must be 1 to 50 characters" }
            require(room.id.isNotBlank()) { "Please select a valid room" }
            val docRef = userDoc(uid).collection("devices").document(deviceId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "roomId" to room.id,
                    "roomName" to room.name.trim().take(40),
                    "category" to category.name,
                    "level" to level.coerceIn(0, 100).toLong(),
                    "wattage" to wattage.coerceIn(0L, 10000L),
                    "favorite" to favorite,
                    "webhookOnUrl" to webhookOnUrl.trim().take(500),
                    "webhookOffUrl" to webhookOffUrl.trim().take(500),
                    "webhookMethod" to webhookMethod.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDevice(deviceId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices/$deviceId"
        return try {
            val uid = requireUserId()
            require(deviceId.isNotBlank()) { "Device ID must not be blank" }
            val docRef = userDoc(uid).collection("devices").document(deviceId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleDevice(
        device: SmartDevice,
        newPowerOn: Boolean
    ): Result<SwitchToggleOutcome> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices/${device.id}"
        return try {
            val uid = requireUserId()
            require(device.id.isNotBlank()) { "Device ID must not be blank" }
            val docRef = userDoc(uid).collection("devices").document(device.id)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "powerOn" to newPowerOn,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val targetUrl = if (newPowerOn) device.webhookOnUrl else device.webhookOffUrl
            val webhookResult = webhookDispatcher.dispatch(
                url = targetUrl,
                method = device.resolvedWebhookMethod,
                powerOn = newPowerOn,
                deviceName = device.name
            )

            val verb = when (device.resolvedCategory) {
                DeviceCategory.LOCK -> if (newPowerOn) "locked" else "unlocked"
                DeviceCategory.BLINDS -> if (newPowerOn) "opened" else "closed"
                else -> if (newPowerOn) "switched ON" else "switched OFF"
            }
            val title = "${device.name} $verb".take(80)
            val subtitleParts = buildList {
                add(device.roomName)
                if (newPowerOn && device.wattage > 0L) add("${device.wattage}W")
                if (webhookResult.status != WebhookStatus.NONE) {
                    add("Webhook ${webhookResult.detail}")
                }
            }
            recordActivity(
                uid = uid,
                title = title,
                subtitle = subtitleParts.joinToString(" • ").take(120),
                actionType = if (newPowerOn) ActivityActionType.SWITCH_ON else ActivityActionType.SWITCH_OFF,
                webhookStatus = webhookResult.status
            )
            Result.success(SwitchToggleOutcome(device.name, newPowerOn, webhookResult))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDeviceLevel(
        device: SmartDevice,
        newLevel: Int
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices/${device.id}"
        return try {
            val uid = requireUserId()
            require(device.id.isNotBlank()) { "Device ID must not be blank" }
            val clamped = if (device.resolvedCategory == DeviceCategory.THERMOSTAT) {
                newLevel.coerceIn(16, 32)
            } else {
                newLevel.coerceIn(0, 100)
            }
            val docRef = userDoc(uid).collection("devices").document(device.id)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "level" to clamped.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val unit = device.resolvedCategory.levelUnit
            recordActivity(
                uid = uid,
                title = "${device.name} set to $clamped$unit".take(80),
                subtitle = device.roomName.take(120),
                actionType = ActivityActionType.LEVEL,
                webhookStatus = WebhookStatus.NONE
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(device: SmartDevice): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices/${device.id}"
        return try {
            val uid = requireUserId()
            require(device.id.isNotBlank()) { "Device ID must not be blank" }
            val docRef = userDoc(uid).collection("devices").document(device.id)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "favorite" to !device.favorite,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun switchDevicesBatch(
        devices: List<SmartDevice>,
        powerOn: Boolean,
        scopeLabel: String
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices"
        return try {
            val uid = requireUserId()
            val targets = devices.filter { it.id.isNotBlank() && it.powerOn != powerOn }
            if (targets.isEmpty()) return Result.success(0)

            docPath = "users/$uid/devices"
            val batch = db.batch()
            targets.forEach { device ->
                val ref = userDoc(uid).collection("devices").document(device.id)
                batch.update(
                    ref,
                    mapOf(
                        "powerOn" to powerOn,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            var webhookFailures = 0
            var webhookSuccesses = 0
            targets.forEach { device ->
                val url = if (powerOn) device.webhookOnUrl else device.webhookOffUrl
                if (url.isNotBlank()) {
                    val outcome = webhookDispatcher.dispatch(
                        url = url,
                        method = device.resolvedWebhookMethod,
                        powerOn = powerOn,
                        deviceName = device.name
                    )
                    if (outcome.status == WebhookStatus.SUCCESS) webhookSuccesses++
                    if (outcome.status == WebhookStatus.FAILED) webhookFailures++
                }
            }

            val webhookStatus = when {
                webhookFailures > 0 -> WebhookStatus.FAILED
                webhookSuccesses > 0 -> WebhookStatus.SUCCESS
                else -> WebhookStatus.NONE
            }
            val stateLabel = if (powerOn) "ON" else "OFF"
            recordActivity(
                uid = uid,
                title = "$scopeLabel: ${targets.size} devices switched $stateLabel".take(80),
                subtitle = if (webhookSuccesses + webhookFailures > 0) {
                    "$webhookSuccesses webhooks OK, $webhookFailures failed"
                } else {
                    "Master switch control"
                }.take(120),
                actionType = ActivityActionType.MASTER,
                webhookStatus = webhookStatus
            )
            Result.success(targets.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addScene(
        name: String,
        subtitle: String,
        iconKey: SceneIconKey,
        turnOnDeviceIds: List<String>,
        turnOffDeviceIds: List<String>
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scenes"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.length in 1..40) { "Scene name must be 1 to 40 characters" }
            val docRef = userDoc(uid).collection("scenes").document()
            docPath = docRef.path
            val payload = mapOf(
                "name" to cleanName,
                "subtitle" to subtitle.trim().take(80),
                "iconKey" to iconKey.name,
                "turnOnDeviceIds" to turnOnDeviceIds.distinct().take(50),
                "turnOffDeviceIds" to turnOffDeviceIds.distinct().take(50),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateScene(
        sceneId: String,
        name: String,
        subtitle: String,
        iconKey: SceneIconKey,
        turnOnDeviceIds: List<String>,
        turnOffDeviceIds: List<String>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            require(sceneId.isNotBlank()) { "Scene ID must not be blank" }
            val cleanName = name.trim()
            require(cleanName.length in 1..40) { "Scene name must be 1 to 40 characters" }
            val docRef = userDoc(uid).collection("scenes").document(sceneId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "subtitle" to subtitle.trim().take(80),
                    "iconKey" to iconKey.name,
                    "turnOnDeviceIds" to turnOnDeviceIds.distinct().take(50),
                    "turnOffDeviceIds" to turnOffDeviceIds.distinct().take(50),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteScene(sceneId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            require(sceneId.isNotBlank()) { "Scene ID must not be blank" }
            val docRef = userDoc(uid).collection("scenes").document(sceneId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun runScene(
        scene: AutomationScene,
        allDevices: List<SmartDevice>
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scenes/${scene.id}"
        return try {
            val uid = requireUserId()
            require(scene.id.isNotBlank()) { "Scene ID must not be blank" }
            val deviceById = allDevices.associateBy { it.id }
            val batch = db.batch()
            val sceneRef = userDoc(uid).collection("scenes").document(scene.id)
            docPath = sceneRef.path

            batch.update(
                sceneRef,
                mapOf(
                    "lastTriggeredAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            var affectedCount = 0
            val webhookTargets = mutableListOf<Pair<SmartDevice, Boolean>>()

            scene.turnOnDeviceIds.forEach { deviceId ->
                val device = deviceById[deviceId]
                if (device != null) {
                    val devRef = userDoc(uid).collection("devices").document(deviceId)
                    batch.update(
                        devRef,
                        mapOf("powerOn" to true, "updatedAt" to FieldValue.serverTimestamp())
                    )
                    affectedCount++
                    if (device.webhookOnUrl.isNotBlank()) {
                        webhookTargets.add(device to true)
                    }
                }
            }
            scene.turnOffDeviceIds.forEach { deviceId ->
                val device = deviceById[deviceId]
                if (device != null) {
                    val devRef = userDoc(uid).collection("devices").document(deviceId)
                    batch.update(
                        devRef,
                        mapOf("powerOn" to false, "updatedAt" to FieldValue.serverTimestamp())
                    )
                    affectedCount++
                    if (device.webhookOffUrl.isNotBlank()) {
                        webhookTargets.add(device to false)
                    }
                }
            }

            batch.commit().await()

            var okCount = 0
            var failCount = 0
            webhookTargets.forEach { (device, targetOn) ->
                val url = if (targetOn) device.webhookOnUrl else device.webhookOffUrl
                val res = webhookDispatcher.dispatch(
                    url = url,
                    method = device.resolvedWebhookMethod,
                    powerOn = targetOn,
                    deviceName = device.name
                )
                if (res.status == WebhookStatus.SUCCESS) okCount++
                if (res.status == WebhookStatus.FAILED) failCount++
            }

            val webhookStatus = when {
                failCount > 0 -> WebhookStatus.FAILED
                okCount > 0 -> WebhookStatus.SUCCESS
                else -> WebhookStatus.NONE
            }

            recordActivity(
                uid = uid,
                title = "Scene \"${scene.name}\" activated".take(80),
                subtitle = "$affectedCount devices updated".take(120),
                actionType = ActivityActionType.SCENE,
                webhookStatus = webhookStatus
            )
            Result.success(affectedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun loadStarterHome(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/rooms"
            val batch = db.batch()

            val livingRef = userDoc(uid).collection("rooms").document()
            val bedroomRef = userDoc(uid).collection("rooms").document()
            val kitchenRef = userDoc(uid).collection("rooms").document()
            val officeRef = userDoc(uid).collection("rooms").document()

            fun roomMap(name: String, icon: RoomIconKey, order: Long) = mapOf(
                "name" to name,
                "iconKey" to icon.name,
                "sortOrder" to order,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            batch.set(livingRef, roomMap("Living Room", RoomIconKey.LIVING, 0L))
            batch.set(bedroomRef, roomMap("Bedroom", RoomIconKey.BEDROOM, 1L))
            batch.set(kitchenRef, roomMap("Kitchen", RoomIconKey.KITCHEN, 2L))
            batch.set(officeRef, roomMap("Home Office", RoomIconKey.OFFICE, 3L))

            val devRefs = List(8) { userDoc(uid).collection("devices").document() }
            fun devMap(
                name: String,
                roomId: String,
                roomName: String,
                category: DeviceCategory,
                powerOn: Boolean,
                level: Long,
                watts: Long,
                favorite: Boolean
            ) = mapOf(
                "name" to name,
                "roomId" to roomId,
                "roomName" to roomName,
                "category" to category.name,
                "powerOn" to powerOn,
                "level" to level,
                "wattage" to watts,
                "favorite" to favorite,
                "webhookOnUrl" to "",
                "webhookOffUrl" to "",
                "webhookMethod" to WebhookMethod.GET.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            batch.set(devRefs[0], devMap("Pendant Lights", livingRef.id, "Living Room", DeviceCategory.LIGHT, true, 80L, 42L, true))
            batch.set(devRefs[1], devMap("Living Climate", livingRef.id, "Living Room", DeviceCategory.THERMOSTAT, true, 22L, 1150L, true))
            batch.set(devRefs[2], devMap("Front Door Lock", livingRef.id, "Living Room", DeviceCategory.LOCK, true, 100L, 2L, true))
            batch.set(devRefs[3], devMap("Bedside Lamp", bedroomRef.id, "Bedroom", DeviceCategory.LIGHT, false, 45L, 12L, false))
            batch.set(devRefs[4], devMap("Ceiling Fan", bedroomRef.id, "Bedroom", DeviceCategory.FAN, false, 60L, 55L, false))
            batch.set(devRefs[5], devMap("Espresso Outlet", kitchenRef.id, "Kitchen", DeviceCategory.OUTLET, false, 100L, 950L, true))
            batch.set(devRefs[6], devMap("Under-Cabinet Strip", kitchenRef.id, "Kitchen", DeviceCategory.LIGHT, true, 70L, 18L, false))
            batch.set(devRefs[7], devMap("Desk Monitor Plug", officeRef.id, "Home Office", DeviceCategory.OUTLET, true, 100L, 140L, false))

            val sceneMorning = userDoc(uid).collection("scenes").document()
            val sceneMovie = userDoc(uid).collection("scenes").document()
            val sceneNight = userDoc(uid).collection("scenes").document()

            batch.set(
                sceneMorning,
                mapOf(
                    "name" to "Good Morning",
                    "subtitle" to "Kitchen lights, espresso plug & climate on",
                    "iconKey" to SceneIconKey.MORNING.name,
                    "turnOnDeviceIds" to listOf(devRefs[1].id, devRefs[5].id, devRefs[6].id),
                    "turnOffDeviceIds" to listOf(devRefs[3].id),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                sceneMovie,
                mapOf(
                    "name" to "Movie Night",
                    "subtitle" to "Dim living mood & turn off kitchen strip",
                    "iconKey" to SceneIconKey.MOVIE.name,
                    "turnOnDeviceIds" to listOf(devRefs[0].id, devRefs[1].id),
                    "turnOffDeviceIds" to listOf(devRefs[6].id, devRefs[7].id),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                sceneNight,
                mapOf(
                    "name" to "Bedtime Lockdown",
                    "subtitle" to "Lock front door, power off common rooms",
                    "iconKey" to SceneIconKey.NIGHT.name,
                    "turnOnDeviceIds" to listOf(devRefs[2].id, devRefs[4].id),
                    "turnOffDeviceIds" to listOf(devRefs[0].id, devRefs[5].id, devRefs[6].id, devRefs[7].id),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val activityRef = userDoc(uid).collection("activity").document()
            batch.set(
                activityRef,
                mapOf(
                    "title" to "Starter Home configured",
                    "subtitle" to "4 rooms, 8 devices, 3 automation scenes",
                    "actionType" to ActivityActionType.MASTER.name,
                    "webhookStatus" to WebhookStatus.NONE.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearActivity(activities: List<SwitchActivity>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/activity"
        return try {
            val uid = requireUserId()
            if (activities.isEmpty()) return Result.success(Unit)
            docPath = "users/$uid/activity"
            val batch = db.batch()
            activities.forEach { item ->
                if (item.id.isNotBlank()) {
                    batch.delete(userDoc(uid).collection("activity").document(item.id))
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun recordActivity(
        uid: String,
        title: String,
        subtitle: String,
        actionType: ActivityActionType,
        webhookStatus: WebhookStatus
    ) {
        val docRef = userDoc(uid).collection("activity").document()
        val payload = mapOf(
            "title" to title,
            "subtitle" to subtitle,
            "actionType" to actionType.name,
            "webhookStatus" to webhookStatus.name,
            "createdAt" to FieldValue.serverTimestamp()
        )
        docRef.set(payload).await()
    }
}
