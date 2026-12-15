package com.example.game.world

import com.example.game.hooks.GameAudioEngine
import com.example.game.hooks.HaseebAiState
import com.example.game.hooks.HaseebController
import com.example.game.hooks.HaseebSnapshot
import com.example.game.model.Aabb
import com.example.game.model.BackyardGateLocks
import com.example.game.model.BearTrapEntity
import com.example.game.model.BearTrapTarget
import com.example.game.model.DifficultyLevel
import com.example.game.model.DoorEntity
import com.example.game.model.DoorGeometryHelper
import com.example.game.model.DoorLockType
import com.example.game.model.DrawerEntity
import com.example.game.model.FootprintDecal
import com.example.game.model.FrontExitLocks
import com.example.game.model.FxParticle
import com.example.game.model.FxParticleKind
import com.example.game.model.HideSpotEntity
import com.example.game.model.ItemType
import com.example.game.model.LightSwitchEntity
import com.example.game.model.NoiseEvent
import com.example.game.model.NoisePropEntity
import com.example.game.model.PlayerMode
import com.example.game.model.RoomLightZone
import com.example.game.model.ThrownItemEntity
import com.example.game.model.Vec3
import com.example.game.model.WorldItem
import com.example.game.model.physicsSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

sealed interface InteractTarget {
    val prompt: String
    val actionable: Boolean

    data class ItemTarget(val item: WorldItem, override val prompt: String) : InteractTarget {
        override val actionable = true
    }

    data class DoorTarget(
        val door: DoorEntity,
        override val prompt: String,
        override val actionable: Boolean
    ) : InteractTarget

    data class DrawerTarget(val drawer: DrawerEntity, override val prompt: String) : InteractTarget {
        override val actionable = true
    }

    data class CabinetTarget(val cabinet: DoorEntity, override val prompt: String) : InteractTarget {
        override val actionable = true
    }

    data class HideTarget(val spot: HideSpotEntity, override val prompt: String) : InteractTarget {
        override val actionable = true
    }

    data class BreakerTarget(
        override val prompt: String,
        override val actionable: Boolean
    ) : InteractTarget

    data class NoisePropTarget(val prop: NoisePropEntity, override val prompt: String) : InteractTarget {
        override val actionable = true
    }

    data class AlarmWireTarget(
        override val prompt: String,
        override val actionable: Boolean
    ) : InteractTarget

    data class WellTarget(
        override val prompt: String,
        override val actionable: Boolean
    ) : InteractTarget

    data class LightSwitchTarget(
        val switch: LightSwitchEntity,
        override val prompt: String
    ) : InteractTarget {
        override val actionable = true
    }
}

class HouseEngine(
    private val audioEngine: GameAudioEngine,
    private val haseebController: HaseebController
) {
    @Volatile
    var world: BuiltHouseWorld = HouseLayoutBuilder.build()
        private set

    val lock = Any()

    var playerPos = world.spawnPos
        private set
    var yawDeg = world.spawnYawDeg
        private set
    var pitchDeg = -4f
        private set
    var cameraRollDeg = 0f
        private set
    var eyeHeight = 1.65f
        private set
    var walkBobPhase = 0f
        private set

    var playerMode = PlayerMode.STANDING
        private set
    var activeHideSpot: HideSpotEntity? = null
        private set

    var difficulty: DifficultyLevel = DifficultyLevel.NORMAL
        private set
    var darkMode: Boolean = false
        private set

    @Volatile
    var stormWeatherEnabled: Boolean = true
    @Volatile
    var volumetricFxEnabled: Boolean = true
    @Volatile
    var dynamicBlackoutsEnabled: Boolean = true

    var isFlashlightOn = false
    var heldItem: ItemType? = null
        private set
    var heldItemCharges = 0
        private set
    var taserCooldownSec = 0f
        private set
    val taserMaxCooldownSec = 12f
    var stunFlashAlpha = 0f
        private set
    var frontLocks = FrontExitLocks()
        private set
    var backyardLocks = BackyardGateLocks()
        private set
    var escapeRouteLabel = "Front Exit Door"
        private set
    var currentSeed = System.currentTimeMillis()
        private set

    val thrownItems = mutableListOf<ThrownItemEntity>()

    var currentDay = 1
        private set
    val maxDays = 5
    var elapsedTimeSec = 0f
        private set
    var noiseLevel = 0f
        private set
    var doorsOpenedCount = 0
        private set
    var drawersSearchedCount = 0
        private set
    val toastMessage: String? = null

    var isWakingUp = false
        private set
    var wakeTimer = 0f
        private set
    var wakeEyelidOpen = 1f
        private set

    var isCollapsing = false
        private set
    var collapseTimer = 0f
        private set
    var wasPulledFromHiding = false
        private set
    private var pullStartPos = Vec3(0f, 0f, 0f)
    private var pullEndPos = Vec3(0f, 0f, 0f)

    var trappedTimer = 0f
        private set
    private val maxTrapTimer = 2.6f
    val isTrappedInBearTrap: Boolean
        get() = trappedTimer > 0f
    val bearTrapEscapeProgress: Float
        get() = if (trappedTimer <= 0f) 1f else (1f - trappedTimer / maxTrapTimer).coerceIn(0f, 1f)

    private var haseebTrapDropTimer = 16f
    private val trapChokeSpots = arrayOf(
        Vec3(0.1f, 0.0f, 1.5f),     // Center Foyer Archway
        Vec3(-3.2f, 0.0f, 5.35f),   // Living Room Doorway
        Vec3(3.2f, 0.0f, 5.35f),    // Kitchen Doorway
        Vec3(0.0f, 0.0f, -7.8f),    // Backyard Door Interior
        Vec3(-2.0f, 3.0f, -2.2f),   // Upper Stair Landing
        Vec3(1.8f, 3.0f, 3.6f),     // Upper Hallway Choke
        Vec3(2.04f, -3.0f, -6.5f)   // Basement Stair Bottom
    )

    var isBalconyCutscene = false
        private set
    var balconyCutsceneTimer = 0f
        private set
    var balconyCutsceneCaption: String? = null
        private set
    private var balconyShovePlayed = false
    private var balconyImpactPlayed = false

    var knockoutFlashAlpha = 0f
        private set

    var currentTarget: InteractTarget? = null
        private set

    @Volatile
    var moveInputX = 0f
    @Volatile
    var moveInputY = 0f

    private var stepDistanceAcc = 0f
    private var playerVelX = 0f
    private var playerVelZ = 0f
    private var noiseSeq = 0L
    private var isEscaped = false
    private var raycastTimer = 0f
    private var propRng = kotlin.random.Random(System.currentTimeMillis())
    private val bumpCooldowns = HashMap<String, Float>()

    var lightningFlashAlpha = 0f
        private set
    private var lightningNextCooldownSec = 9f
    private var pendingThunderTimer = -1f
    private var pendingThunderIntensity = 0f
    private var lightningSurgePulsesLeft = 0
    private var rainSpawnAcc = 0f
    private var dustSpawnAcc = 0f

    val zoneLightFactors = FloatArray(RoomLightZone.entries.size) { 1f }
    private var blackoutSabotageTimer = 20f

    var cameraTrauma = 0f
        private set
    var tensionLevel = 0f
        private set
    var heartbeatPulse = 0f
        private set
    private var heartbeatTimer = 0f

    val particles = Array(220) { FxParticle() }
    private var particleCursor = 0
    val footprints = Array(36) { FootprintDecal() }
    private var footprintCursor = 0

    val haseebSnapshot: HaseebSnapshot
        get() = haseebController.snapshot

    val isChasedByHaseeb: Boolean
        get() = haseebController.snapshot.aiState == HaseebAiState.CHASING

    fun newGame(
        difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
        darkMode: Boolean = false,
        seed: Long = System.currentTimeMillis()
    ) {
        synchronized(lock) {
            this.difficulty = difficulty
            this.darkMode = darkMode
            this.currentSeed = seed
            world = HouseLayoutBuilder.build(seed)
            haseebController.configureWorld(
                waypoints = world.waypoints,
                doors = world.doors,
                colliders = world.wallAndPropColliders,
                characterBarriers = world.characterBarrierColliders,
                floorSupports = world.floorSupports,
                stairRamps = world.stairRamps,
                losBlockingBoxes = world.losBlockingBoxes,
                hideSpots = world.hideSpots,
                hasLineOfSightFn = ::hasLineOfSight
            )
            playerPos = world.spawnPos
            yawDeg = world.spawnYawDeg
            playerMode = PlayerMode.STANDING
            activeHideSpot = null
            isFlashlightOn = darkMode
            heldItem = null
            heldItemCharges = 0
            taserCooldownSec = 0f
            stunFlashAlpha = 0f
            thrownItems.clear()
            bumpCooldowns.clear()
            propRng = kotlin.random.Random(seed)
            frontLocks = FrontExitLocks()
            backyardLocks = BackyardGateLocks()
            escapeRouteLabel = "Front Exit Door"
            currentDay = 1
            elapsedTimeSec = 0f
            noiseLevel = 0f
            doorsOpenedCount = 0
            drawersSearchedCount = 0
            isCollapsing = false
            collapseTimer = 0f
            wasPulledFromHiding = false
            trappedTimer = 0f
            haseebTrapDropTimer = 16f
            isBalconyCutscene = false
            balconyCutsceneTimer = 0f
            balconyCutsceneCaption = null
            balconyShovePlayed = false
            balconyImpactPlayed = false
            knockoutFlashAlpha = 0f
            isEscaped = false
            stepDistanceAcc = 0f
            playerVelX = 0f
            playerVelZ = 0f
            raycastTimer = 0f
            resetFxAndAtmosphere(resetSwitches = true)
            wireHaseebCallbacks()
            beginWakeUpAnimation()
            haseebController.onGameStarted(currentDay, difficulty)
            updateRaycastTarget()
        }
    }

    private fun startNextDayAfterCollapse() {
        currentDay++
        playerPos = world.spawnPos
        yawDeg = world.spawnYawDeg
        playerMode = PlayerMode.STANDING
        activeHideSpot = null
        isCollapsing = false
        collapseTimer = 0f
        wasPulledFromHiding = false
        trappedTimer = 0f
        knockoutFlashAlpha = 0f
        noiseLevel = 0f
        resetFxAndAtmosphere(resetSwitches = true)
        beginWakeUpAnimation(playAudioImmediately = true)
        haseebController.onGameStarted(currentDay, difficulty)
        updateRaycastTarget()
    }

    private fun beginWakeUpAnimation(playAudioImmediately: Boolean = false) {
        isWakingUp = true
        wakeTimer = 0f
        wakeEyelidOpen = 0.18f
        eyeHeight = 0.98f
        cameraRollDeg = 18f
        pitchDeg = 14f
        if (playAudioImmediately) {
            audioEngine.playDayShowing()
            audioEngine.playWakeUpFromBed()
        }
    }

    fun triggerWakeUpAudioAfterLoading() {
        synchronized(lock) {
            if (isWakingUp) {
                audioEngine.playDayShowing()
                audioEngine.playWakeUpFromBed()
            }
        }
    }

    fun addLookDelta(dx: Float, dy: Float, sensitivity: Float) {
        synchronized(lock) {
            if (isWakingUp || isCollapsing || isBalconyCutscene) return
            val scale = 0.22f * sensitivity
            yawDeg = (yawDeg - dx * scale) % 360f
            if (yawDeg < 0f) yawDeg += 360f

            if (playerMode == PlayerMode.HIDING && activeHideSpot != null) {
                val baseYaw = activeHideSpot!!.hideLookYawDeg
                var diff = yawDeg - baseYaw
                while (diff > 180f) diff -= 360f
                while (diff < -180f) diff += 360f
                diff = diff.coerceIn(-45f, 45f)
                yawDeg = (baseYaw + diff + 360f) % 360f
                pitchDeg = 0f
            } else {
                pitchDeg = (pitchDeg - dy * scale).coerceIn(-72f, 72f)
            }
        }
    }

    fun toggleCrouch() {
        synchronized(lock) {
            if (isCollapsing || isBalconyCutscene || playerMode == PlayerMode.HIDING) return
            playerMode = if (playerMode == PlayerMode.CROUCHING) {
                PlayerMode.STANDING
            } else {
                PlayerMode.CROUCHING
            }
            audioEngine.playUiClick()
        }
    }

    fun toggleFlashlight() {
        if (isCollapsing || isBalconyCutscene || !darkMode) return
        isFlashlightOn = !isFlashlightOn
        audioEngine.playFlashlightClick()
    }

    fun throwHeldItem(): Boolean {
        synchronized(lock) {
            if (isCollapsing || isBalconyCutscene || isWakingUp || playerMode == PlayerMode.HIDING) return false
            val item = heldItem ?: return false
            val spec = item.physicsSpec()
            val eye = getEyePosition()
            val dir = getLookDirection()
            var spawnDist = 0.08f
            for (candidate in floatArrayOf(0.40f, 0.28f, 0.18f, 0.10f)) {
                val sx = eye.x + dir.x * candidate
                val sy = (eye.y + dir.y * candidate - 0.05f).coerceAtLeast(playerPos.y + spec.restContactRadius + 0.12f)
                val sz = eye.z + dir.z * candidate
                if (!collidesAt(
                        x = sx,
                        z = sz,
                        radius = spec.projRadius,
                        bottomY = sy - spec.projRadius,
                        topY = sy + spec.projRadius,
                        includeCharacterBarriers = false
                    )
                ) {
                    spawnDist = candidate
                    break
                }
            }
            val spawn = Vec3(
                eye.x + dir.x * spawnDist,
                (eye.y + dir.y * spawnDist - 0.05f).coerceAtLeast(playerPos.y + spec.restContactRadius + 0.12f),
                eye.z + dir.z * spawnDist
            )
            // Compact natural throw arc + inherited player movement momentum
            val throwSpeed = 4.65f
            val velocity = Vec3(
                dir.x * throwSpeed + playerVelX * 0.42f,
                (dir.y * 4.35f + 1.15f).coerceIn(-5.5f, 6.0f),
                dir.z * throwSpeed + playerVelZ * 0.42f
            )
            val initYaw = Math.toDegrees(atan2(velocity.x.toDouble(), velocity.z.toDouble())).toFloat()
            thrownItems.add(
                ThrownItemEntity(
                    id = "thrown_${item.name}_${System.nanoTime()}",
                    type = item,
                    pos = spawn,
                    vel = velocity,
                    chargesRemaining = heldItemCharges.takeIf { it > 0 } ?: item.maxCharges,
                    yawDeg = ((initYaw % 360f) + 360f) % 360f,
                    pitchDeg = 0f,
                    rollDeg = 0f,
                    sideSign = if (propRng.nextBoolean()) 1f else -1f
                )
            )
            heldItem = null
            heldItemCharges = 0
            audioEngine.playThrowWhoosh()
            updateRaycastTarget()
            return true
        }
    }

    fun useHeldDefenseTool(): Boolean {
        synchronized(lock) {
            if (isCollapsing || isBalconyCutscene || isWakingUp || playerMode == PlayerMode.HIDING) return false
            val item = heldItem ?: return false
            val eye = getEyePosition()
            val dir = getLookDirection()
            val hSnap = haseebController.snapshot

            return when (item) {
                ItemType.PEPPER_SPRAY -> {
                    if (heldItemCharges <= 0) {
                        heldItem = null
                        return false
                    }
                    heldItemCharges--
                    audioEngine.playPepperSpray()
                    emitNoise(playerPos, radius = 5.5f, intensity = 0.42f, label = "Pepper Spray")
                    emitParticleBurst(
                        kind = FxParticleKind.PEPPER_MIST,
                        pos = eye + dir * 0.48f,
                        count = 24,
                        spread = 0.24f,
                        speedMin = 2.2f,
                        speedMax = 4.6f,
                        baseDir = dir
                    )
                    var hitHaseeb = false
                    if (hSnap.isActive &&
                        hSnap.aiState != HaseebAiState.BALCONY_THROW &&
                        hSnap.aiState != HaseebAiState.KNOCKING_OUT_PLAYER
                    ) {
                        val targetChest = Vec3(hSnap.position.x, hSnap.position.y + 1.25f, hSnap.position.z)
                        val toH = targetChest - eye
                        val dist = toH.length()
                        val forwardDot = (toH * (1f / maxOf(dist, 0.001f))).dot(dir)
                        if (dist <= 3.85f && forwardDot >= 0.45f && hasLineOfSight(eye, targetChest)) {
                            haseebController.applyStun(4.5f, "Pepper Spray")
                            hitHaseeb = true
                        }
                    }
                    stunFlashAlpha = if (hitHaseeb) 0.52f else 0.24f
                    if (heldItemCharges <= 0) {
                        heldItem = null
                    }
                    true
                }

                ItemType.SHOCK_TASER -> {
                    if (taserCooldownSec > 0f) {
                        audioEngine.playLockedRattle()
                        return false
                    }
                    taserCooldownSec = taserMaxCooldownSec
                    audioEngine.playTaserZap()
                    addCameraTrauma(0.38f)
                    emitNoise(playerPos, radius = 7.5f, intensity = 0.58f, label = "Shock Taser")
                    emitParticleBurst(
                        kind = FxParticleKind.ELECTRIC_SPARK,
                        pos = eye + dir * 0.52f,
                        count = 22,
                        spread = 0.18f,
                        speedMin = 2.6f,
                        speedMax = 5.6f,
                        baseDir = dir
                    )
                    var hitHaseeb = false
                    if (hSnap.isActive &&
                        hSnap.aiState != HaseebAiState.BALCONY_THROW &&
                        hSnap.aiState != HaseebAiState.KNOCKING_OUT_PLAYER
                    ) {
                        val targetChest = Vec3(hSnap.position.x, hSnap.position.y + 1.25f, hSnap.position.z)
                        val toH = targetChest - eye
                        val dist = toH.length()
                        val forwardDot = (toH * (1f / maxOf(dist, 0.001f))).dot(dir)
                        if (dist <= 5.5f && forwardDot >= 0.62f && hasLineOfSight(eye, targetChest)) {
                            haseebController.applyStun(5.5f, "Shock Taser")
                            emitParticleBurst(
                                kind = FxParticleKind.ELECTRIC_SPARK,
                                pos = targetChest,
                                count = 18,
                                spread = 0.26f,
                                speedMin = 1.8f,
                                speedMax = 4.4f
                            )
                            hitHaseeb = true
                        }
                    }
                    stunFlashAlpha = if (hitHaseeb) 0.72f else 0.36f
                    true
                }

                else -> false
            }
        }
    }

    fun interact(): Boolean {
        synchronized(lock) {
            if (isCollapsing || isBalconyCutscene) return false
            if (trappedTimer > 0f) {
                trappedTimer = (trappedTimer - 0.65f).coerceAtLeast(0f)
                if (trappedTimer <= 0f) {
                    audioEngine.playUnlock()
                } else {
                    audioEngine.playLockedRattle()
                }
                return true
            }
            if (playerMode == PlayerMode.HIDING) {
                exitHiding()
                return true
            }
            val target = currentTarget ?: return false
            when (target) {
                is InteractTarget.ItemTarget -> {
                    val prev = heldItem
                    val prevCharges = heldItemCharges
                    target.item.isCollected = true
                    heldItem = target.item.type
                    heldItemCharges = if (target.item.type == ItemType.PEPPER_SPRAY && target.item.chargesRemaining > 0) {
                        target.item.chargesRemaining
                    } else {
                        target.item.type.maxCharges
                    }
                    if (prev != null) {
                        world.items.add(
                            WorldItem(
                                id = "swapped_${prev.name}_${System.nanoTime()}",
                                type = prev,
                                position = target.item.position,
                                isCollected = false,
                                containerId = target.item.containerId,
                                chargesRemaining = prevCharges
                            )
                        )
                        emitNoise(playerPos, radius = 5.5f, intensity = 0.45f, label = "Swapped item")
                    }
                    audioEngine.playPickupItem()
                }

                is InteractTarget.DoorTarget -> handleDoorInteract(target.door)

                is InteractTarget.DrawerTarget -> {
                    val drawer = target.drawer
                    drawer.isOpen = !drawer.isOpen
                    if (drawer.isOpen) drawersSearchedCount++
                    audioEngine.playDrawerSlide(drawer.isOpen)
                    emitNoise(drawer.basePos, radius = 4.5f, intensity = 0.34f, label = "Drawer")
                }

                is InteractTarget.CabinetTarget -> {
                    val cab = target.cabinet
                    cab.isOpen = !cab.isOpen
                    if (cab.isOpen) drawersSearchedCount++
                    val isSmallCab = cab.height < 0.70f ||
                        cab.id.contains("nightstand") ||
                        cab.id.contains("vanity") ||
                        cab.id.contains("upper") ||
                        cab.id.contains("living") ||
                        cab.id.contains("dresser") ||
                        cab.id == "cab_kitchen_1" ||
                        cab.id == "cab_kitchen_2"
                    audioEngine.playCabinetOpen(isSmall = isSmallCab, opening = cab.isOpen)
                    emitNoise(cab.hingePos, radius = 4.8f, intensity = 0.36f, label = cab.label)
                }

                is InteractTarget.HideTarget -> enterHiding(target.spot)

                is InteractTarget.BreakerTarget -> {
                    if (heldItem == ItemType.FUSE && !frontLocks.powerRestored) {
                        heldItem = null
                        heldItemCharges = 0
                        frontLocks = frontLocks.copy(powerRestored = true)
                        audioEngine.playShortCircuitSparks()
                        addCameraTrauma(0.28f)
                        emitParticleBurst(
                            kind = FxParticleKind.ELECTRIC_SPARK,
                            pos = world.breakerAnchor + Vec3(0f, 0f, -0.18f),
                            count = 16,
                            spread = 0.18f,
                            speedMin = 1.4f,
                            speedMax = 4.2f
                        )
                        emitNoise(playerPos, radius = 7.5f, intensity = 0.6f, label = "Breaker Powered")
                    } else if (!frontLocks.powerRestored) {
                        audioEngine.playLockedRattle()
                    }
                }

                is InteractTarget.AlarmWireTarget -> {
                    if (heldItem == ItemType.CUTTING_PLIERS && !frontLocks.alarmWireCut) {
                        heldItem = null
                        heldItemCharges = 0
                        frontLocks = frontLocks.copy(alarmWireCut = true)
                        audioEngine.playShortCircuitSparks()
                        addCameraTrauma(0.22f)
                        emitParticleBurst(
                            kind = FxParticleKind.ELECTRIC_SPARK,
                            pos = world.alarmWireAnchor + Vec3(0f, 0f, -0.05f),
                            count = 14,
                            spread = 0.14f,
                            speedMin = 1.2f,
                            speedMax = 3.8f
                        )
                        emitNoise(playerPos, radius = 6.5f, intensity = 0.5f, label = "Alarm Wire")
                    } else if (!frontLocks.alarmWireCut) {
                        audioEngine.playLockedRattle()
                    }
                }

                is InteractTarget.WellTarget -> {
                    if (!world.well.isCranked) {
                        world.well.isCranked = true
                        audioEngine.playDoorCreak(true)
                        audioEngine.playUnlock()
                        emitNoise(world.well.bucketItemSpot, radius = 8.5f, intensity = 0.65f, label = "Wishing Well")
                    }
                }

                is InteractTarget.NoisePropTarget -> knockOverProp(target.prop)

                is InteractTarget.LightSwitchTarget -> {
                    toggleLightSwitch(target.switch)
                }
            }
            updateRaycastTarget()
            return true
        }
    }

    fun toggleLightSwitch(sw: LightSwitchEntity) {
        sw.isOn = !sw.isOn
        sw.flickerTimer = if (sw.isOn) 0.24f else 0f
        audioEngine.playLightSwitch(sw.isOn)
        emitNoise(sw.pos, radius = 3.2f, intensity = 0.18f, label = "Light Switch")
    }

    private fun handleDoorInteract(door: DoorEntity) {
        when (door.lockType) {
            DoorLockType.NONE -> {
                door.isOpen = !door.isOpen
                if (door.isOpen) {
                    doorsOpenedCount++
                    audioEngine.playDoorCreak(true)
                }
                emitNoise(door.hingePos, radius = 6.0f, intensity = 0.40f, label = door.label)
            }

            DoorLockType.SAFE_DOOR -> {
                if (door.isUnlocked) {
                    door.isOpen = !door.isOpen
                    if (door.isOpen) audioEngine.playDoorCreak(true)
                } else if (heldItem == ItemType.SAFE_KEY) {
                    heldItem = null
                    heldItemCharges = 0
                    door.isUnlocked = true
                    door.isOpen = true
                    doorsOpenedCount++
                    audioEngine.playUnlock()
                } else {
                    audioEngine.playLockedRattle()
                }
            }

            DoorLockType.FRONT_EXIT -> {
                if (frontLocks.allUnlocked) {
                    door.isUnlocked = true
                    door.isOpen = !door.isOpen
                    if (door.isOpen) audioEngine.playDoorCreak(true)
                } else {
                    when (heldItem) {
                        ItemType.PADLOCK_KEY if !frontLocks.padlockUnlocked -> {
                            heldItem = null
                            heldItemCharges = 0
                            frontLocks = frontLocks.copy(padlockUnlocked = true)
                            audioEngine.playUnlock()
                            emitNoise(door.hingePos, radius = 7.0f, intensity = 0.55f, label = "Padlock")
                        }
                        ItemType.CROWBAR if !frontLocks.plankRemoved -> {
                            heldItem = null
                            heldItemCharges = 0
                            frontLocks = frontLocks.copy(plankRemoved = true)
                            audioEngine.playUnlock()
                            emitNoise(door.hingePos, radius = 11.0f, intensity = 0.9f, label = "Plank")
                        }
                        else -> {
                            audioEngine.playLockedRattle()
                        }
                    }
                }
            }

            DoorLockType.BACKYARD_GATE -> {
                if (backyardLocks.allUnlocked) {
                    door.isUnlocked = true
                    door.isOpen = !door.isOpen
                    if (door.isOpen) audioEngine.playDoorCreak(true)
                } else {
                    when (heldItem) {
                        ItemType.WRENCH if !backyardLocks.wrenchUnbolted -> {
                            heldItem = null
                            heldItemCharges = 0
                            backyardLocks = backyardLocks.copy(wrenchUnbolted = true)
                            audioEngine.playUnlock()
                            emitNoise(door.hingePos, radius = 9.5f, intensity = 0.80f, label = "Gate Bolt")
                        }
                        ItemType.GATE_KEY if !backyardLocks.gateKeyUnlocked -> {
                            heldItem = null
                            heldItemCharges = 0
                            backyardLocks = backyardLocks.copy(gateKeyUnlocked = true)
                            audioEngine.playUnlock()
                            emitNoise(door.hingePos, radius = 6.5f, intensity = 0.50f, label = "Gate Padlock")
                        }
                        else -> {
                            audioEngine.playLockedRattle()
                        }
                    }
                }
            }
        }
    }

    private fun enterHiding(spot: HideSpotEntity) {
        activeHideSpot = spot
        playerMode = PlayerMode.HIDING
        yawDeg = spot.hideLookYawDeg
        pitchDeg = 0f
        audioEngine.playHideToggle()
    }

    fun exitHiding() {
        synchronized(lock) {
            val spot = activeHideSpot ?: return
            playerPos = spot.exitPos
            yawDeg = spot.hideLookYawDeg
            pitchDeg = 0f
            activeHideSpot = null
            playerMode = PlayerMode.CROUCHING
            eyeHeight = 0.90f
            audioEngine.playHideToggle()
        }
    }

    private fun knockOverProp(prop: NoisePropEntity, impulseX: Float = 0f, impulseZ: Float = 0f) {
        if (prop.isKnockedOver) return
        prop.isKnockedOver = true
        val dx = if (impulseX != 0f || impulseZ != 0f) impulseX else (prop.pos.x - playerPos.x)
        val dz = if (impulseX != 0f || impulseZ != 0f) impulseZ else (prop.pos.z - playerPos.z)
        val len = sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
        val nx = dx / len
        val nz = dz / len
        prop.velX = nx * 1.65f
        prop.velZ = nz * 1.65f
        prop.knockYawDeg = Math.toDegrees(atan2(nx.toDouble(), nz.toDouble())).toFloat()
        audioEngine.playNoiseClatter(label = prop.label)
        emitParticleBurst(
            kind = FxParticleKind.WOOD_DUST,
            pos = prop.pos + Vec3(0f, 0.16f, 0f),
            count = 10,
            spread = 0.20f,
            speedMin = 0.5f,
            speedMax = 1.8f
        )
        emitNoise(prop.pos, radius = 14.0f, intensity = 0.98f, label = prop.label)
    }

    fun step(
        dtRaw: Float,
        onDayResetCollapse: () -> Unit,
        onBalconyCutsceneStarted: () -> Unit = {},
        onGameOver: () -> Unit,
        onEscaped: () -> Unit
    ) {
        val dt = dtRaw.coerceIn(0.001f, 0.05f)
        synchronized(lock) {
            if (isEscaped) return

            if (isBalconyCutscene) {
                stepBalconyCutscene(dt, onGameOver)
                return
            }

            if (isCollapsing) {
                collapseTimer += dt
                val dragOffset = if (wasPulledFromHiding) 0.42f else 0f
                val hPos = haseebController.snapshot.position
                val toH = hPos - playerPos
                val targetYaw = Math.toDegrees(atan2(-toH.x.toDouble(), -toH.z.toDouble())).toFloat()
                var diff = targetYaw - yawDeg
                while (diff > 180f) diff -= 360f
                while (diff < -180f) diff += 360f

                when {
                    // Phase 0 (if pulled out of hiding): yank player out from under bed/wardrobe toward Haseeb
                    wasPulledFromHiding && collapseTimer < dragOffset -> {
                        val pullT = (collapseTimer / dragOffset).coerceIn(0f, 1f)
                        val smooth = pullT * pullT * (3f - 2f * pullT)
                        playerPos = Vec3(
                            pullStartPos.x + (pullEndPos.x - pullStartPos.x) * smooth,
                            pullStartPos.y + (pullEndPos.y - pullStartPos.y) * smooth,
                            pullStartPos.z + (pullEndPos.z - pullStartPos.z) * smooth
                        )
                        yawDeg = (yawDeg + diff * (dt * 14f).coerceAtMost(1f) + 360f) % 360f
                        eyeHeight = 0.42f + smooth * 1.14f
                        cameraRollDeg = sin(pullT * PI).toFloat() * 14f
                        pitchDeg = 4f
                        knockoutFlashAlpha = 0.25f
                    }
                    // Phase 1: Camera whips straight onto Haseeb as he winds back
                    collapseTimer - dragOffset < 0.34f -> {
                        val p1 = ((collapseTimer - dragOffset) / 0.34f).coerceIn(0f, 1f)
                        yawDeg = (yawDeg + diff * (dt * 18f).coerceAtMost(1f) + 360f) % 360f
                        pitchDeg = 4f
                        cameraRollDeg = -8f * p1
                        eyeHeight = 1.56f
                        knockoutFlashAlpha = 0.18f * p1 + (if (wasPulledFromHiding) 0.14f else 0f)
                    }
                    // Phase 2: Heavy knockout impact & screen whip!
                    collapseTimer - dragOffset < 0.62f -> {
                        val p2 = ((collapseTimer - dragOffset - 0.34f) / 0.28f).coerceIn(0f, 1f)
                        yawDeg = (yawDeg + 95f * dt + 360f) % 360f
                        cameraRollDeg = -8f + p2 * 44f
                        pitchDeg = 4f - p2 * 14f
                        eyeHeight = 1.56f - p2 * 0.20f
                        knockoutFlashAlpha = (0.90f * (1f - p2 * 0.38f)).coerceIn(0f, 0.92f)
                    }
                    // Phase 3: Collapse onto the hardwood floor & black out
                    else -> {
                        val fallT = ((collapseTimer - dragOffset - 0.62f) / 0.85f).coerceIn(0f, 1f)
                        val smoothFall = fallT * fallT * (3f - 2f * fallT)
                        eyeHeight = 1.36f - smoothFall * 1.12f
                        cameraRollDeg = 36f + smoothFall * 36f
                        pitchDeg = -10f - smoothFall * 14f
                        knockoutFlashAlpha = (0.56f + fallT * 0.36f).coerceIn(0f, 0.92f)
                    }
                }

                haseebController.onTick(dt, playerPos, false, false) {}
                cameraTrauma = (cameraTrauma - dt * 1.25f).coerceAtLeast(0f)

                if (collapseTimer >= 2.05f + dragOffset) {
                    if (currentDay >= maxDays) {
                        beginBalconyCutscene(onBalconyCutsceneStarted)
                    } else {
                        startNextDayAfterCollapse()
                        onDayResetCollapse()
                    }
                }
                return
            }

            elapsedTimeSec += dt
            taserCooldownSec = (taserCooldownSec - dt).coerceAtLeast(0f)
            stunFlashAlpha = (stunFlashAlpha - dt * 1.9f).coerceAtLeast(0f)
            noiseLevel = (noiseLevel - dt * 0.40f).coerceAtLeast(0f)
            stepAtmosphereAndFx(dt)

            if (isWakingUp) {
                val wakeDt = dtRaw.coerceIn(0.001f, 0.16f)
                wakeTimer += wakeDt
                val standFrac = ((wakeTimer - 0.32f) / 1.56f).coerceIn(0f, 1f)
                val smooth = standFrac * standFrac * (3f - 2f * standFrac)
                eyeHeight = 0.98f + smooth * (1.65f - 0.98f)
                cameraRollDeg = 18f * (1f - smooth)
                pitchDeg = 14f * (1f - smooth)
                wakeEyelidOpen = when {
                    wakeTimer < 0.38f -> 0.18f + (wakeTimer / 0.38f) * 0.62f
                    wakeTimer < 0.54f -> 0.80f - ((wakeTimer - 0.38f) / 0.16f) * 0.24f
                    wakeTimer < 1.18f -> 0.56f + ((wakeTimer - 0.54f) / 0.64f) * 0.44f
                    else -> 1f
                }.coerceIn(0f, 1f)
                if (wakeTimer >= 1.90f) {
                    isWakingUp = false
                    wakeEyelidOpen = 1f
                    cameraRollDeg = 0f
                    pitchDeg = 0f
                    eyeHeight = 1.65f
                    updateRaycastTarget()
                }
            } else {
                val targetEye = when (playerMode) {
                    PlayerMode.STANDING -> 1.65f
                    PlayerMode.CROUCHING -> 0.88f
                    PlayerMode.HIDING -> 0.38f
                }
                eyeHeight += (targetEye - eyeHeight) * (dt * 10f).coerceAtMost(1f)
                cameraRollDeg += (0f - cameraRollDeg) * (dt * 8f).coerceAtMost(1f)
                if (playerMode == PlayerMode.HIDING) {
                    pitchDeg = 0f
                }
            }

            if (playerMode != PlayerMode.HIDING && !isWakingUp) {
                if (trappedTimer > 0f) {
                    playerVelX = 0f
                    playerVelZ = 0f
                    trappedTimer = (trappedTimer - dt).coerceAtLeast(0f)
                    if (trappedTimer <= 0f) {
                        audioEngine.playUnlock()
                    }
                } else {
                    // Balanced horror pace (~0.72x slower): deliberate walking & tense adrenaline sprint
                    val speed = when {
                        playerMode == PlayerMode.CROUCHING -> 1.35f
                        isChasedByHaseeb -> 3.25f
                        else -> 2.35f
                    }
                    val rad = Math.toRadians(yawDeg.toDouble())
                    val fx = (-sin(rad)).toFloat()
                    val fz = (-cos(rad)).toFloat()
                    val rx = cos(rad).toFloat()
                    val rz = (-sin(rad)).toFloat()

                    val wishX = rx * moveInputX + fx * moveInputY
                    val wishZ = rz * moveInputX + fz * moveInputY
                    val wishLen = sqrt(wishX * wishX + wishZ * wishZ)
                    if (wishLen > 0.04f) {
                        val normScale = minOf(1f, wishLen) / wishLen
                        val dx = wishX * normScale * speed * dt
                        val dz = wishZ * normScale * speed * dt

                        val oldX = playerPos.x
                        val oldZ = playerPos.z
                        moveWithCollision(dx, dz)

                        val actualDx = playerPos.x - oldX
                        val actualDz = playerPos.z - oldZ
                        playerVelX = actualDx / dt
                        playerVelZ = actualDz / dt
                        val moved = sqrt(actualDx * actualDx + actualDz * actualDz)
                        if (moved > 0.001f) {
                            walkBobPhase += moved * (if (isChasedByHaseeb) 4.6f else 3.8f)
                            stepDistanceAcc += moved
                            val stepThreshold = if (playerMode == PlayerMode.CROUCHING) 1.38f else 1.12f
                            if (stepDistanceAcc >= stepThreshold) {
                                stepDistanceAcc = 0f
                                val crouching = playerMode == PlayerMode.CROUCHING
                                audioEngine.playFootstep(
                                    crouching = crouching,
                                    sprinting = isChasedByHaseeb,
                                    surface = HouseLayoutBuilder.getFootstepSurface(playerPos)
                                )
                                if (!crouching) {
                                    emitNoise(playerPos, radius = 4.2f, intensity = 0.26f, label = "Movement")
                                }
                            }
                        }
                    } else {
                        playerVelX = 0f
                        playerVelZ = 0f
                    }
                }
                checkPropBumps(dt)
            } else {
                playerVelX = 0f
                playerVelZ = 0f
            }

            stepThrownItems(dt)
            animateEntities(dt)

            // On Normal/Hard patrol, Haseeb sets bear traps at high-traffic choke points
            val maxTraps = if (difficulty == DifficultyLevel.HARD) 4 else 3
            if (haseebSnapshot.isActive &&
                haseebSnapshot.aiState == HaseebAiState.PATROL &&
                difficulty != DifficultyLevel.EASY &&
                world.bearTraps.size < maxTraps
            ) {
                haseebTrapDropTimer -= dt
                if (haseebTrapDropTimer <= 0f) {
                    haseebTrapDropTimer = if (difficulty == DifficultyLevel.HARD) 18f else 24f
                    val hp = haseebSnapshot.position
                    var matchedChoke: Vec3? = null
                    for (spot in trapChokeSpots) {
                        if (abs(spot.y - hp.y) < 0.45f &&
                            hp.horizontalDistTo(spot) < 1.35f &&
                            spot.horizontalDistTo(playerPos) > 3.0f
                        ) {
                            var tooClose = false
                            for (existing in world.bearTraps) {
                                if (abs(existing.pos.y - spot.y) < 0.8f && existing.pos.horizontalDistTo(spot) < 2.2f) {
                                    tooClose = true
                                    break
                                }
                            }
                            if (!tooClose) {
                                matchedChoke = spot
                                break
                            }
                        }
                    }
                    if (matchedChoke != null) {
                        world.bearTraps.add(
                            BearTrapEntity(
                                id = "trap_haseeb_${world.bearTraps.size}",
                                pos = matchedChoke,
                                setterGraceSec = 4.5f
                            )
                        )
                        audioEngine.playBearTrapDrop(distance = matchedChoke.horizontalDistTo(playerPos))
                    } else {
                        // Retry shortly when passing a choke point instead of sleeping full 24s
                        haseebTrapDropTimer = 2.0f
                    }
                }
            }

            haseebController.onTick(
                dt = dt,
                playerPos = playerPos,
                isPlayerHidden = playerMode == PlayerMode.HIDING,
                isPlayerCrouching = playerMode == PlayerMode.CROUCHING
            ) {
                // Haseeb caught player (pulled from hiding spot OR open catch)!
                if (playerMode == PlayerMode.HIDING && activeHideSpot != null) {
                    val spot = activeHideSpot!!
                    wasPulledFromHiding = true
                    pullStartPos = Vec3(spot.hideCameraPos.x, spot.exitPos.y, spot.hideCameraPos.z)
                    pullEndPos = spot.exitPos
                    playerPos = pullStartPos
                    eyeHeight = 0.42f
                    activeHideSpot = null
                    playerMode = PlayerMode.STANDING
                } else {
                    wasPulledFromHiding = false
                    val hPos = haseebController.snapshot.position
                    val sep = playerPos - hPos
                    val dist = sep.horizontalDistTo(Vec3(0f, 0f, 0f))
                    if (dist < 0.98f && dist > 0.02f) {
                        val push = (1.05f - dist)
                        moveWithCollision((sep.x / dist) * push, (sep.z / dist) * push)
                    }
                }
                trappedTimer = 0f
                isWakingUp = false
                wakeEyelidOpen = 1f
                isCollapsing = true
                collapseTimer = 0f
                knockoutFlashAlpha = 0.25f
                addCameraTrauma(0.95f)
            }

            tickBearTraps(dt)
            raycastTimer += dt
            if (raycastTimer >= 0.055f) {
                raycastTimer = 0f
                updateRaycastTarget()
            }

            val frontVictory = frontLocks.allUnlocked && world.frontExitZone.containsXZ(playerPos.x, playerPos.z)
            val gateVictory = backyardLocks.allUnlocked && world.backyardGateZone.containsXZ(playerPos.x, playerPos.z)
            if (frontVictory || gateVictory) {
                escapeRouteLabel = if (gateVictory) "Backyard Gate" else "Front Exit Door"
                isEscaped = true
                audioEngine.setHuntMusicActive(false)
                audioEngine.setGameplayRandomNoisesActive(false)
                audioEngine.playUnlock()
                onEscaped()
            }
        }
    }

    private fun beginBalconyCutscene(onBalconyCutsceneStarted: () -> Unit) {
        isCollapsing = false
        isBalconyCutscene = true
        balconyCutsceneTimer = 0f
        balconyShovePlayed = false
        balconyImpactPlayed = false
        playerMode = PlayerMode.STANDING
        activeHideSpot = null
        heldItem = null
        playerPos = Vec3(0f, 3.0f, 11.55f)
        eyeHeight = 1.55f
        yawDeg = 0f
        pitchDeg = -4f
        cameraRollDeg = 0f
        knockoutFlashAlpha = 0f
        balconyCutsceneCaption = "DAY 5 OVER — HASEEB DRAGS YOU TO THE BALCONY..."
        world.doors.find { it.id == "door_balcony" }?.let {
            it.isOpen = true
            it.currentYawDeg = it.openYawDeg
        }
        haseebController.setBalconyCutscenePose(Vec3(0f, 3.0f, 10.15f), yawDeg = 0f, armThrowDeg = -45f)
        audioEngine.playHaseebAlert()
        onBalconyCutsceneStarted()
    }

    private fun stepBalconyCutscene(dt: Float, onGameOver: () -> Unit) {
        balconyCutsceneTimer += dt
        val t = balconyCutsceneTimer
        if (t < 1.15f) {
            val p = (t / 1.15f).coerceIn(0f, 1f)
            val hz = 10.15f + p * 0.78f
            val armAngle = if (p < 0.72f) {
                -45f - p * 45f
            } else {
                val shove = ((p - 0.72f) / 0.28f).coerceIn(0f, 1f)
                -77f - shove * 35f
            }
            haseebController.setBalconyCutscenePose(Vec3(0f, 3.0f, hz), yawDeg = 0f, armThrowDeg = armAngle)
            balconyCutsceneCaption = "DAY 5 OVER — HASEEB THROWS YOU OFF THE BALCONY!"
        } else {
            if (!balconyShovePlayed) {
                balconyShovePlayed = true
                audioEngine.playKnockoutCatch()
                knockoutFlashAlpha = 0.50f
                haseebController.setBalconyCutscenePose(Vec3(0f, 3.0f, 10.95f), yawDeg = 0f, armThrowDeg = -112f)
            }
            val fallT = ((t - 1.15f) / 2.0f).coerceIn(0f, 1f)
            val totalEyeY = 4.55f + sin(fallT * PI).toFloat() * 0.85f - (fallT * fallT) * 4.20f
            playerPos = Vec3(0f, 0f, 11.55f + fallT * 3.35f)
            eyeHeight = totalEyeY
            pitchDeg = -4f + fallT * 36f
            cameraRollDeg = sin(fallT * PI * 1.4).toFloat() * 34f
            knockoutFlashAlpha = if (fallT < 0.90f) {
                (0.50f * (1f - fallT)).coerceAtLeast(0.08f)
            } else {
                ((fallT - 0.90f) / 0.10f).coerceIn(0.15f, 0.92f)
            }
            if (fallT >= 0.96f && !balconyImpactPlayed) {
                balconyImpactPlayed = true
                audioEngine.playNoiseClatter()
                balconyCutsceneCaption = "GAME OVER — THROWN FROM THE BALCONY!"
            }
        }
        if (t >= 3.85f) {
            isBalconyCutscene = false
            onGameOver()
        }
    }

    fun hasLineOfSight(from: Vec3, to: Vec3): Boolean {
        val diff = to - from
        val dist = diff.length()
        if (dist < 0.1f) return true
        val dir = diff * (1f / dist)

        for (box in world.losBlockingBoxes) {
            if (box.rayIntersect(from, dir, dist) != null) return false
        }
        for (door in world.doors) {
            if (DoorGeometryHelper.rayIntersectOriented(door, from, dir, dist, door.currentYawDeg) != null) {
                return false
            }
        }
        return true
    }

    private fun moveWithCollision(dx: Float, dz: Float) {
        val radius = 0.34f
        val bodyBottom = playerPos.y + 0.15f
        val bodyTop = playerPos.y + if (playerMode == PlayerMode.CROUCHING) 1.05f else 1.85f

        var nextX = playerPos.x + dx
        var nextZ = playerPos.z

        if (collidesAt(nextX, nextZ, radius, bodyBottom, bodyTop)) {
            nextX = playerPos.x
        }
        nextZ = playerPos.z + dz
        if (collidesAt(nextX, nextZ, radius, bodyBottom, bodyTop)) {
            nextZ = playerPos.z
        }

        val nextY = solveFloorY(nextX, nextZ, playerPos.y)
        playerPos = Vec3(nextX, nextY, nextZ)
    }

    private fun collidesAt(
        x: Float,
        z: Float,
        radius: Float,
        bottomY: Float,
        topY: Float,
        includeCharacterBarriers: Boolean = true
    ): Boolean {
        for (box in world.wallAndPropColliders) {
            if (!box.overlapsY(bottomY, topY)) continue
            val closestX = x.coerceIn(box.minX, box.maxX)
            val closestZ = z.coerceIn(box.minZ, box.maxZ)
            val distSq = (x - closestX) * (x - closestX) + (z - closestZ) * (z - closestZ)
            if (distSq < radius * radius) return true
        }
        if (includeCharacterBarriers) {
            for (box in world.characterBarrierColliders) {
                if (!box.overlapsY(bottomY, topY)) continue
                val closestX = x.coerceIn(box.minX, box.maxX)
                val closestZ = z.coerceIn(box.minZ, box.maxZ)
                val distSq = (x - closestX) * (x - closestX) + (z - closestZ) * (z - closestZ)
                if (distSq < radius * radius) return true
            }
        }
        for (door in world.doors) {
            if (DoorGeometryHelper.collidesCircle(door, x, z, radius, bottomY, topY, door.currentYawDeg)) {
                return true
            }
        }
        return false
    }

    private fun solveFloorY(x: Float, z: Float, currentY: Float): Float {
        for (ramp in world.stairRamps) {
            if (ramp.containsXZ(x, z)) {
                val rampY = ramp.heightAtZ(z)
                if (abs(rampY - currentY) <= 1.25f) return rampY
            }
        }
        var bestY = currentY
        var bestDiff = Float.MAX_VALUE
        for (floor in world.floorSupports) {
            if (floor.containsXZ(x, z)) {
                val diff = abs(floor.surfaceY - currentY)
                if (diff < 1.1f && diff < bestDiff) {
                    bestDiff = diff
                    bestY = floor.surfaceY
                }
            }
        }
        if (BackyardTerrain.isInsideBackyardWalkArea(x, z) &&
            !BackyardTerrain.isInsideShed(x, z) &&
            abs(bestY) <= 0.04f &&
            currentY in -0.5f..0.95f
        ) {
            return BackyardTerrain.heightAt(x, z)
        }
        return bestY
    }

    private fun tickBearTraps(dt: Float) {
        val hSnap = haseebController.snapshot
        for (trap in world.bearTraps) {
            if (trap.setterGraceSec > 0f) {
                trap.setterGraceSec = (trap.setterGraceSec - dt).coerceAtLeast(0f)
            }
            if (!trap.isTriggered) {
                // Check player step-in
                if (playerMode != PlayerMode.HIDING &&
                    trappedTimer <= 0f &&
                    abs(trap.pos.y - playerPos.y) < 0.65f &&
                    playerPos.horizontalDistTo(trap.pos) < 0.46f
                ) {
                    trap.isTriggered = true
                    trap.trappedTarget = BearTrapTarget.PLAYER
                    trap.rearmCooldown = 16.0f
                    trappedTimer = maxTrapTimer
                    audioEngine.playBearTrapSnap()
                    addCameraTrauma(0.85f)
                    emitParticleBurst(
                        kind = FxParticleKind.WOOD_DUST,
                        pos = trap.pos + Vec3(0f, 0.08f, 0f),
                        count = 14,
                        spread = 0.22f,
                        speedMin = 1.2f,
                        speedMax = 3.2f
                    )
                    emitNoise(trap.pos, radius = 15.5f, intensity = 0.99f, label = "Bear Trap")
                    continue
                }
                // Check Haseeb step-in (honoring brief setterGraceSec right after he places one)
                if (trap.setterGraceSec <= 0f &&
                    hSnap.isActive &&
                    hSnap.aiState != HaseebAiState.STUNNED &&
                    hSnap.aiState != HaseebAiState.KNOCKING_OUT_PLAYER &&
                    hSnap.aiState != HaseebAiState.BALCONY_THROW &&
                    hSnap.aiState != HaseebAiState.WAITING_AT_HIDE &&
                    abs(trap.pos.y - hSnap.position.y) < 0.65f &&
                    hSnap.position.horizontalDistTo(trap.pos) < 0.52f
                ) {
                    trap.isTriggered = true
                    trap.trappedTarget = BearTrapTarget.HASEEB
                    trap.rearmCooldown = 18.0f
                    audioEngine.playBearTrapSnap(distance = trap.pos.horizontalDistTo(playerPos))
                    emitParticleBurst(
                        kind = FxParticleKind.WOOD_DUST,
                        pos = trap.pos + Vec3(0f, 0.08f, 0f),
                        count = 12,
                        spread = 0.20f,
                        speedMin = 1.0f,
                        speedMax = 2.8f
                    )
                    haseebController.applyStun(3.6f, "Bear Trap")
                }
            } else {
                val canRearmCountDown = trap.trappedTarget != BearTrapTarget.PLAYER || trappedTimer <= 0f
                if (canRearmCountDown) {
                    trap.rearmCooldown -= dt
                    if (trap.rearmCooldown <= 0f) {
                        trap.isTriggered = false
                        trap.trappedTarget = BearTrapTarget.NONE
                        trap.rearmCooldown = 0f
                    }
                }
            }
        }
    }

    private fun solveProjectileSupportY(x: Float, z: Float, curY: Float): Float {
        var bestY = -10f
        for (ramp in world.stairRamps) {
            if (ramp.containsXZ(x, z)) {
                val rampY = ramp.heightAtZ(z)
                if (rampY <= curY + 0.25f && rampY > bestY) {
                    bestY = rampY
                }
            }
        }
        for (floor in world.floorSupports) {
            if (floor.containsXZ(x, z) && floor.surfaceY <= curY + 0.25f && floor.surfaceY > bestY) {
                bestY = floor.surfaceY
            }
        }
        for (box in world.wallAndPropColliders) {
            val h = box.maxY - box.minY
            if (h in 0.16f..1.38f &&
                x in (box.minX - 0.02f)..(box.maxX + 0.02f) &&
                z in (box.minZ - 0.02f)..(box.maxZ + 0.02f) &&
                box.maxY <= curY + 0.12f &&
                box.maxY > bestY
            ) {
                bestY = box.maxY
            }
        }
        if (bestY < -9f) {
            for (floor in world.floorSupports) {
                if (floor.containsXZ(x, z) && floor.surfaceY > bestY) {
                    bestY = floor.surfaceY
                }
            }
        }
        val resolvedY = if (bestY < -9f) 0f else bestY
        if (BackyardTerrain.isInsideBackyardWalkArea(x, z) &&
            !BackyardTerrain.isInsideShed(x, z) &&
            resolvedY <= 0.02f &&
            curY in -0.5f..0.95f
        ) {
            val terrainY = BackyardTerrain.heightAt(x, z)
            if (terrainY <= curY + 0.25f) return terrainY
        }
        return resolvedY
    }

    /**
     * Exact circle-vs-AABB & swinging-door depenetration for thrown/rolling items.
     * Excludes characterBarriers so items pass cleanly through open stair & balcony railings.
     * Returns [resolvedX, resolvedZ, resolvedVx, resolvedVz, hitFlag].
     */
    private fun resolveProjectileCollisions(
        pxIn: Float,
        py: Float,
        pzIn: Float,
        vxIn: Float,
        vzIn: Float,
        radius: Float,
        restContactRadius: Float,
        bounceWall: Float
    ): FloatArray {
        var px = pxIn
        var pz = pzIn
        var vx = vxIn
        var vz = vzIn
        var hitAny = 0f

        val bottomY = py - restContactRadius + 0.025f
        val topY = py + maxOf(radius, 0.10f)

        for (box in world.wallAndPropColliders) {
            if (topY <= box.minY + 0.01f || bottomY >= box.maxY - 0.025f) continue
            val closestX = px.coerceIn(box.minX, box.maxX)
            val closestZ = pz.coerceIn(box.minZ, box.maxZ)
            val dx = px - closestX
            val dz = pz - closestZ
            val distSq = dx * dx + dz * dz
            if (distSq < radius * radius) {
                hitAny = 1f
                var nx = 0f
                var nz = 0f
                if (distSq > 1e-6f) {
                    val dist = sqrt(distSq)
                    nx = dx / dist
                    nz = dz / dist
                    px = closestX + nx * (radius + 0.003f)
                    pz = closestZ + nz * (radius + 0.003f)
                } else {
                    val dMinX = abs(px - box.minX)
                    val dMaxX = abs(box.maxX - px)
                    val dMinZ = abs(pz - box.minZ)
                    val dMaxZ = abs(box.maxZ - pz)
                    when {
                        dMinX <= dMaxX && dMinX <= dMinZ && dMinX <= dMaxZ -> {
                            nx = -1f
                            px = box.minX - radius - 0.003f
                        }
                        dMaxX <= dMinZ && dMaxX <= dMaxZ -> {
                            nx = 1f
                            px = box.maxX + radius + 0.003f
                        }
                        dMinZ <= dMaxZ -> {
                            nz = -1f
                            pz = box.minZ - radius - 0.003f
                        }
                        else -> {
                            nz = 1f
                            pz = box.maxZ + radius + 0.003f
                        }
                    }
                }
                val vn = vx * nx + vz * nz
                if (vn < 0f) {
                    vx -= (1f + bounceWall) * vn * nx
                    vz -= (1f + bounceWall) * vn * nz
                    vx *= 0.88f
                    vz *= 0.88f
                }
            }
        }

        for (door in world.doors) {
            if (topY <= door.hingePos.y + 0.04f || bottomY >= door.hingePos.y + door.height - 0.04f) continue
            val (p0, p1) = DoorGeometryHelper.leafEndpoints(door, door.currentYawDeg)
            val segX = p1.x - p0.x
            val segZ = p1.z - p0.z
            val segLenSq = segX * segX + segZ * segZ
            val t = if (segLenSq > 1e-6f) {
                (((px - p0.x) * segX + (pz - p0.z) * segZ) / segLenSq).coerceIn(0f, 1f)
            } else 0f
            val closestX = p0.x + segX * t
            val closestZ = p0.z + segZ * t
            val dx = px - closestX
            val dz = pz - closestZ
            val combinedRadius = radius + maxOf(0.045f, door.thickness * 0.5f)
            val distSq = dx * dx + dz * dz
            if (distSq < combinedRadius * combinedRadius) {
                hitAny = 1f
                val dist = sqrt(distSq).coerceAtLeast(1e-4f)
                val nx = if (distSq > 1e-6f) dx / dist else 0f
                val nz = if (distSq > 1e-6f) dz / dist else 1f
                px = closestX + nx * (combinedRadius + 0.003f)
                pz = closestZ + nz * (combinedRadius + 0.003f)
                val vn = vx * nx + vz * nz
                if (vn < 0f) {
                    vx -= (1f + bounceWall) * vn * nx
                    vz -= (1f + bounceWall) * vn * nz
                    vx *= 0.88f
                    vz *= 0.88f
                }
            }
        }

        return floatArrayOf(px, pz, vx, vz, hitAny)
    }

    private fun stepThrownItems(dt: Float) {
        if (thrownItems.isEmpty()) return
        val radToDeg = (180.0 / PI).toFloat()
        val iter = thrownItems.iterator()
        while (iter.hasNext()) {
            val item = iter.next()
            val spec = item.type.physicsSpec()
            item.ageSec += dt

            var settled = false
            val subSteps = 3
            val subDt = dt / subSteps
            for (sub in 0 until subSteps) {
                var vx = item.vel.x
                var vy = item.vel.y
                var vz = item.vel.z
                var nextX = item.pos.x
                var nextY = item.pos.y
                var nextZ = item.pos.z

                if (!item.isGroundedRolling) {
                    vy -= 13.8f * subDt
                    nextX += vx * subDt
                    nextY += vy * subDt
                    nextZ += vz * subDt

                    // Deflect cleanly off ceilings (Basement ~-0.22m, 1F ~2.80m, 2F ~5.80m)
                    val ceilLimit = when {
                        item.pos.y < -0.15f -> -0.22f
                        item.pos.y < 2.86f -> 2.80f
                        else -> 5.80f
                    }
                    if (vy > 0f && nextY > ceilLimit) {
                        nextY = ceilLimit
                        vy = -vy * 0.35f
                    }
                } else {
                    nextX += vx * subDt
                    nextZ += vz * subDt
                }

                // Resolve wall, prop, baluster post, & door impacts without embedding
                val col = resolveProjectileCollisions(
                    pxIn = nextX,
                    py = nextY,
                    pzIn = nextZ,
                    vxIn = vx,
                    vzIn = vz,
                    radius = spec.projRadius,
                    restContactRadius = spec.restContactRadius,
                    bounceWall = (spec.bounciness * 1.15f).coerceIn(0.24f, 0.48f)
                )
                nextX = col[0]
                nextZ = col[1]
                vx = col[2]
                vz = col[3]
                val hitWall = col[4] > 0.5f

                if (hitWall && !item.bounced) {
                    item.bounced = true
                    audioEngine.playDropItem(item.type, lightImpact = true)
                    emitNoise(Vec3(nextX, nextY, nextZ), radius = 7.5f, intensity = 0.65f, label = "Ricochet")
                }

                // Knock over upright NoiseProps hit mid-flight or while rolling
                for (prop in world.noiseProps) {
                    if (!prop.isKnockedOver &&
                        abs(nextY - (prop.pos.y + prop.height * 0.5f)) < 0.54f &&
                        Vec3(nextX, prop.pos.y, nextZ).horizontalDistTo(prop.pos) < 0.44f
                    ) {
                        knockOverProp(prop, vx, vz)
                    }
                }

                val supportY = solveProjectileSupportY(nextX, nextZ, item.pos.y)
                val floorCenterY = supportY + spec.restContactRadius
                val timedOut = item.ageSec > 2.25f

                if (!item.isGroundedRolling) {
                    item.spinDeg = (item.spinDeg + subDt * 340f) % 360f
                    item.pitchDeg = (item.pitchDeg + subDt * 420f * item.sideSign) % 360f
                    item.rollDeg = (item.rollDeg + subDt * 240f) % 360f
                    val horizSq = vx * vx + vz * vz
                    if (horizSq > 0.02f) {
                        item.yawDeg = (Math.toDegrees(atan2(vx.toDouble(), vz.toDouble())).toFloat() + 360f) % 360f
                    }

                    if ((nextY <= floorCenterY && vy <= 0f) || timedOut) {
                        // Evaluate 1-in-10 decor break chance once on primary ground impact
                        if (!item.hasCheckedBreak) {
                            item.hasCheckedBreak = true
                            val breaks = item.type.isDecorProp &&
                                item.type.breakChanceOnThrow > 0f &&
                                propRng.nextFloat() < item.type.breakChanceOnThrow
                            if (breaks) {
                                val shatterPos = Vec3(nextX, floorCenterY, nextZ)
                                audioEngine.playCeramicShatter()
                                addCameraTrauma(0.20f)
                                emitParticleBurst(
                                    kind = FxParticleKind.CERAMIC_SHARD,
                                    pos = shatterPos,
                                    count = 22,
                                    spread = 0.18f,
                                    speedMin = 1.5f,
                                    speedMax = 4.2f
                                )
                                emitNoise(shatterPos, radius = 16.5f, intensity = 1.0f, label = "Shattered ${item.type.displayName}")
                                settled = true
                                break
                            }
                        }

                        if (!item.bounced) {
                            item.bounced = true
                            audioEngine.playDropItem(item.type, lightImpact = false)
                            emitNoise(
                                Vec3(nextX, floorCenterY, nextZ),
                                radius = if (item.type.isDecorProp) 14.5f else 13.0f,
                                intensity = if (item.type.isDecorProp) 0.96f else 0.92f,
                                label = "Thrown ${item.type.displayName}"
                            )
                        }

                        val bounceVy = (-vy * spec.bounciness).coerceAtMost(2.5f)
                        if (!timedOut && bounceVy > 0.80f && item.bounceCount < 3) {
                            item.bounceCount++
                            nextY = floorCenterY + 0.005f
                            vy = bounceVy
                            val horizKeep = 0.58f + spec.rolliness * 0.24f
                            vx *= horizKeep
                            vz *= horizKeep
                            if (item.bounceCount == 1 && !item.type.isDecorProp) {
                                audioEngine.playDropItem(item.type, lightImpact = true)
                            }
                        } else {
                            // Transition to smooth grounded rolling / sliding
                            item.isGroundedRolling = true
                            nextY = floorCenterY
                            vy = 0f
                            val horizRetention = 0.62f + spec.rolliness * 0.28f
                            vx *= horizRetention
                            vz *= horizRetention
                            item.pitchDeg = if (spec.staysFlat) 0f else spec.tippedPitchDeg * item.sideSign
                            item.rollDeg = if (spec.staysFlat) 0f else spec.tippedRollDeg * item.sideSign
                        }
                    }
                } else {
                    // Grounded rolling/sliding phase
                    if (!timedOut && item.pos.y > floorCenterY + 0.065f) {
                        // Rolled off a table, step, or ledge -> drop into airborne fall
                        item.isGroundedRolling = false
                        vy = -0.15f
                    } else {
                        nextY = floorCenterY
                        vy = 0f
                        val horizSpeedBefore = sqrt(vx * vx + vz * vz)
                        if (horizSpeedBefore > 0.001f) {
                            val stepDist = horizSpeedBefore * subDt
                            val travelYaw = (Math.toDegrees(atan2(vx.toDouble(), vz.toDouble())).toFloat() + 360f) % 360f
                            // Align cylinder axis perpendicular to motion when rolling freely
                            item.yawDeg = if (!spec.staysFlat && spec.rolliness > 0.35f && spec.tippedPitchDeg != 0f) {
                                (travelYaw + 90f) % 360f
                            } else {
                                travelYaw
                            }
                            if (!spec.staysFlat) {
                                val rEff = spec.restContactRadius.coerceAtLeast(0.03f)
                                item.barrelSpinDeg = (item.barrelSpinDeg + (stepDist / rEff) * radToDeg * spec.rolliness) % 360f
                            }
                        }
                        // Shape-dependent surface friction: vases/kettles/cans roll smoothly, tools skid briefly
                        val dampRate = 3.85f * (1f - spec.rolliness * 0.70f)
                        val scale = (1f - dampRate * subDt).coerceIn(0f, 1f)
                        vx *= scale
                        vz *= scale
                    }
                }

                val horizSpeedAfter = sqrt(vx * vx + vz * vz)
                if ((item.isGroundedRolling && horizSpeedAfter < 0.12f) || timedOut) {
                    val finalCol = resolveProjectileCollisions(
                        pxIn = nextX,
                        py = nextY,
                        pzIn = nextZ,
                        vxIn = 0f,
                        vzIn = 0f,
                        radius = spec.projRadius,
                        restContactRadius = spec.restContactRadius,
                        bounceWall = 0.25f
                    )
                    val finalX = finalCol[0]
                    val finalZ = finalCol[1]
                    val finalSupportY = solveProjectileSupportY(finalX, finalZ, nextY)
                    val landPos = Vec3(finalX, finalSupportY + spec.restContactRadius, finalZ)

                    if (!item.hasCheckedBreak) {
                        item.hasCheckedBreak = true
                        val breaks = item.type.isDecorProp &&
                            item.type.breakChanceOnThrow > 0f &&
                            propRng.nextFloat() < item.type.breakChanceOnThrow
                        if (breaks) {
                            audioEngine.playCeramicShatter()
                            addCameraTrauma(0.20f)
                            emitParticleBurst(
                                kind = FxParticleKind.CERAMIC_SHARD,
                                pos = landPos,
                                count = 22,
                                spread = 0.18f,
                                speedMin = 1.5f,
                                speedMax = 4.2f
                            )
                            emitNoise(landPos, radius = 16.5f, intensity = 1.0f, label = "Shattered ${item.type.displayName}")
                            settled = true
                            break
                        }
                    }

                    val restPitch = if (spec.staysFlat) 0f else spec.tippedPitchDeg * item.sideSign
                    val restRoll = if (spec.staysFlat) 0f else spec.tippedRollDeg * item.sideSign
                    val yawJitter = (propRng.nextFloat() - 0.5f) * 32f
                    val restYaw = ((item.yawDeg + yawJitter) % 360f + 360f) % 360f

                    world.items.add(
                        WorldItem(
                            id = item.id,
                            type = item.type,
                            position = landPos,
                            isCollected = false,
                            containerId = null,
                            chargesRemaining = item.chargesRemaining,
                            restYawDeg = restYaw,
                            restPitchDeg = restPitch,
                            restRollDeg = restRoll
                        )
                    )
                    if (!item.bounced) {
                        if (item.type.isDecorProp) {
                            audioEngine.playNoiseClatter(itemType = item.type)
                            emitNoise(landPos, radius = 14.5f, intensity = 0.96f, label = "Thrown ${item.type.displayName}")
                        } else {
                            audioEngine.playDropItem(item.type, lightImpact = false)
                            emitNoise(landPos, radius = 13.0f, intensity = 0.92f, label = "Thrown ${item.type.displayName}")
                        }
                    }
                    settled = true
                    break
                } else {
                    item.pos = Vec3(nextX, nextY, nextZ)
                    item.vel = Vec3(vx, vy, vz)
                }
            }
            if (settled) {
                iter.remove()
            }
        }
    }

    private fun checkPropBumps(dt: Float) {
        if (bumpCooldowns.isNotEmpty()) {
            val iter = bumpCooldowns.entries.iterator()
            while (iter.hasNext()) {
                val entry = iter.next()
                val rem = entry.value - dt
                if (rem <= 0f) iter.remove() else entry.setValue(rem)
            }
        }
        if (playerMode == PlayerMode.CROUCHING) return
        for (prop in world.noiseProps) {
            if (!prop.isKnockedOver &&
                abs(prop.pos.y - playerPos.y) < 1.3f &&
                prop.pos.horizontalDistTo(playerPos) < 0.65f
            ) {
                knockOverProp(prop)
            }
        }
        for (item in world.items) {
            if (!item.isCollected &&
                item.type.isDecorProp &&
                item.containerId == null &&
                abs(item.position.y - playerPos.y) < 1.15f &&
                item.position.horizontalDistTo(playerPos) < 0.48f &&
                !bumpCooldowns.containsKey(item.id)
            ) {
                bumpCooldowns[item.id] = 4.0f
                audioEngine.playNoiseClatter(itemType = item.type)
                emitNoise(item.position, radius = 10.5f, intensity = 0.84f, label = item.type.displayName)
            }
        }
    }

    private fun animateEntities(dt: Float) {
        for (door in world.doors) {
            val targetYaw = if (door.isOpen) door.openYawDeg else door.closedYawDeg
            val prevClosedDelta = abs(door.currentYawDeg - door.closedYawDeg)
            val swingRate = when {
                door.slamActive -> 19f
                door.isOpen -> 8f
                else -> 9.5f
            }
            door.currentYawDeg += (targetYaw - door.currentYawDeg) * (dt * swingRate).coerceAtMost(1f)
            if (!door.isOpen && abs(door.currentYawDeg - door.closedYawDeg) <= 1.5f) {
                door.currentYawDeg = door.closedYawDeg
                if (prevClosedDelta > 1.5f) {
                    val dist = playerPos.horizontalDistTo(door.hingePos) +
                        abs(playerPos.y - door.hingePos.y) * 1.4f
                    val impactDist = if (door.slamActive) dist * 0.52f else dist
                    audioEngine.playDoorCloseImpact(distance = impactDist)
                    if (door.slamActive && dist < 9.5f) {
                        addCameraTrauma(((1f - dist / 9.5f) * 0.42f).coerceIn(0.08f, 0.42f))
                        emitParticleBurst(
                            kind = FxParticleKind.WOOD_DUST,
                            pos = Vec3(door.hingePos.x, door.hingePos.y + 1.15f, door.hingePos.z),
                            count = 9,
                            spread = 0.22f,
                            speedMin = 0.5f,
                            speedMax = 1.6f
                        )
                    }
                }
                door.slamActive = false
            } else if (door.isOpen && abs(door.currentYawDeg - door.openYawDeg) <= 2.0f) {
                door.slamActive = false
            }
            if (playerMode != PlayerMode.HIDING &&
                !isCollapsing &&
                abs(door.currentYawDeg - targetYaw) > 0.6f &&
                DoorGeometryHelper.collidesCircle(
                    door, playerPos.x, playerPos.z, 0.34f,
                    playerPos.y + 0.15f, playerPos.y + 1.85f, door.currentYawDeg
                )
            ) {
                val rad = Math.toRadians(door.currentYawDeg.toDouble())
                val normX = sin(rad).toFloat()
                val normZ = cos(rad).toFloat()
                val relX = playerPos.x - door.hingePos.x
                val relZ = playerPos.z - door.hingePos.z
                val sideSign = if (relX * normX + relZ * normZ >= 0f) 1f else -1f
                moveWithCollision(normX * sideSign * 0.08f, normZ * sideSign * 0.08f)
            }
        }
        for (cab in world.cabinets) {
            val targetYaw = if (cab.isOpen) cab.openYawDeg else cab.closedYawDeg
            cab.currentYawDeg += (targetYaw - cab.currentYawDeg) * (dt * 10f).coerceAtMost(1f)
        }
        for (drawer in world.drawers) {
            val targetSlide = if (drawer.isOpen) drawer.maxSlide else 0f
            val prevSlide = drawer.currentSlide
            drawer.currentSlide += (targetSlide - drawer.currentSlide) * (dt * 10f).coerceAtMost(1f)
            val deltaSlide = drawer.currentSlide - prevSlide
            if (abs(deltaSlide) > 1e-5f) {
                for (item in world.items) {
                    if (!item.isCollected && item.containerId == drawer.id) {
                        item.position = item.position + drawer.slideDir * deltaSlide
                    }
                }
            }
        }
        for (prop in world.noiseProps) {
            if (prop.isKnockedOver && prop.tiltAngle < 82f) {
                prop.tiltAngle = (prop.tiltAngle + dt * 340f).coerceAtMost(82f)
            }
            if (prop.isKnockedOver && (abs(prop.velX) > 0.03f || abs(prop.velZ) > 0.03f)) {
                val candX = prop.pos.x + prop.velX * dt
                val candZ = prop.pos.z + prop.velZ * dt
                val col = resolveProjectileCollisions(
                    pxIn = candX,
                    py = prop.pos.y + 0.14f,
                    pzIn = candZ,
                    vxIn = prop.velX,
                    vzIn = prop.velZ,
                    radius = prop.radius * 0.75f,
                    restContactRadius = 0.12f,
                    bounceWall = 0.28f
                )
                val newSupportY = solveProjectileSupportY(col[0], col[1], prop.pos.y + 0.08f)
                prop.pos = Vec3(col[0], newSupportY, col[1])
                val damp = (1f - 3.4f * dt).coerceIn(0f, 1f)
                prop.velX = col[2] * damp
                prop.velZ = col[3] * damp
            }
        }
        if (world.well.isCranked && world.well.crankProgress < 1f) {
            world.well.crankProgress = (world.well.crankProgress + dt / 1.35f).coerceAtMost(1f)
        }
    }

    fun getEyePosition(): Vec3 {
        if (playerMode == PlayerMode.HIDING && activeHideSpot != null) {
            return activeHideSpot!!.hideCameraPos
        }
        if (isWakingUp) {
            val standFrac = ((wakeTimer - 0.32f) / 1.56f).coerceIn(0f, 1f)
            val smooth = standFrac * standFrac * (3f - 2f * standFrac)
            val bedPillowX = -10.42f
            val bedPillowZ = 2.30f
            val camX = bedPillowX + smooth * (playerPos.x - bedPillowX)
            val camZ = bedPillowZ + smooth * (playerPos.z - bedPillowZ)
            val liftArc = sin(smooth * Math.PI).toFloat() * 0.08f
            return Vec3(camX, playerPos.y + eyeHeight + liftArc, camZ)
        }
        val bobOffset = if (playerMode == PlayerMode.STANDING && !isCollapsing && !isBalconyCutscene) sin(walkBobPhase) * 0.028f else 0f
        return Vec3(playerPos.x, playerPos.y + eyeHeight + bobOffset, playerPos.z)
    }

    fun getLookDirection(): Vec3 {
        val yawRad = Math.toRadians(yawDeg.toDouble())
        val pitchRad = Math.toRadians(pitchDeg.toDouble())
        val cosP = cos(pitchRad)
        return Vec3(
            (-sin(yawRad) * cosP).toFloat(),
            sin(pitchRad).toFloat(),
            (-cos(yawRad) * cosP).toFloat()
        ).normalized()
    }

    private fun lookHorizontalVector(): Vec3 {
        val yawRad = Math.toRadians(yawDeg.toDouble())
        return Vec3((-sin(yawRad)).toFloat(), 0f, (-cos(yawRad)).toFloat()).normalized()
    }

    private fun Aabb.containsPoint(p: Vec3, pad: Float = 0.08f): Boolean =
        p.x in (minX - pad)..(maxX + pad) &&
            p.y in (minY - pad)..(maxY + pad) &&
            p.z in (minZ - pad)..(maxZ + pad)

    private fun isTargetOccluded(
        origin: Vec3,
        dir: Vec3,
        hitDist: Float,
        targetCenter: Vec3,
        excludeDoorId: String? = null,
        excludeCabinetId: String? = null,
        allowSelfColliderAtTarget: Boolean = true
    ): Boolean {
        val clipDist = (hitDist - 0.03f).coerceAtLeast(0f)
        if (clipDist <= 0.01f) return false

        for (box in world.losBlockingBoxes) {
            if (box.rayIntersect(origin, dir, clipDist) != null) return true
        }
        for (door in world.doors) {
            if (door.id == excludeDoorId) continue
            if (DoorGeometryHelper.rayIntersectOriented(door, origin, dir, clipDist, door.currentYawDeg) != null) {
                return true
            }
        }
        for (cab in world.cabinets) {
            if (cab.id == excludeCabinetId) continue
            if (DoorGeometryHelper.rayIntersectOriented(cab, origin, dir, clipDist, cab.currentYawDeg) != null) {
                return true
            }
        }
        val propClipDist = (hitDist - 0.08f).coerceAtLeast(0f)
        if (propClipDist > 0.01f) {
            for (box in world.wallAndPropColliders) {
                if (allowSelfColliderAtTarget && box.containsPoint(targetCenter, pad = 0.22f)) continue
                if (box.rayIntersect(origin, dir, propClipDist) != null) return true
            }
        }
        return false
    }

    private fun updateRaycastTarget() {
        if (playerMode == PlayerMode.HIDING || isCollapsing) {
            currentTarget = null
            return
        }
        val origin = getEyePosition()
        val dir = getLookDirection()
        val maxReach = 2.75f
        var bestDist = maxReach
        var bestTarget: InteractTarget? = null

        for (item in world.items) {
            if (item.isCollected) continue
            val p = item.position
            val dx = p.x - origin.x
            val dy = p.y - origin.y
            val dz = p.z - origin.z
            if (dx * dx + dy * dy + dz * dz > 11.5f) continue
            val containerId = item.containerId
            if (containerId != null) {
                if (containerId == "well_bucket" && !world.well.isCranked) continue
                val drawerOpen = world.drawers.find { it.id == containerId }?.isOpen
                val safeOpen = world.doors.find { it.id == containerId }?.isOpen
                val cabOpen = world.cabinets.find { it.id == containerId }?.isOpen
                if (drawerOpen == false || safeOpen == false || cabOpen == false) continue
            }
            val itemBox = Aabb(p.x - 0.24f, p.y - 0.18f, p.z - 0.24f, p.x + 0.24f, p.y + 0.30f, p.z + 0.24f)
            val hit = itemBox.rayIntersect(origin, dir, bestDist)
            if (hit != null && hit < bestDist && !isTargetOccluded(origin, dir, hit, p)) {
                bestDist = hit
                bestTarget = InteractTarget.ItemTarget(item, "Pick up ${item.type.displayName}")
            }
        }

        for (door in world.doors) {
            val dx = door.hingePos.x - origin.x
            val dz = door.hingePos.z - origin.z
            if (dx * dx + dz * dz > 16.5f) continue
            val hit = DoorGeometryHelper.rayIntersectOriented(door, origin, dir, bestDist, door.currentYawDeg)
            if (hit != null && hit < bestDist) {
                val center = Vec3(door.hingePos.x, door.hingePos.y + door.height * 0.5f, door.hingePos.z)
                if (!isTargetOccluded(origin, dir, hit, center, excludeDoorId = door.id, allowSelfColliderAtTarget = true)) {
                    bestDist = hit
                    val (prompt, actionable) = buildDoorPrompt(door)
                    bestTarget = InteractTarget.DoorTarget(door, prompt, actionable)
                }
            }
        }

        for (cab in world.cabinets) {
            val dx = cab.hingePos.x - origin.x
            val dz = cab.hingePos.z - origin.z
            if (dx * dx + dz * dz > 14.5f) continue
            val hit = DoorGeometryHelper.rayIntersectOriented(cab, origin, dir, bestDist, cab.currentYawDeg)
            if (hit != null && hit < bestDist) {
                val center = Vec3(cab.hingePos.x, cab.hingePos.y + cab.height * 0.5f, cab.hingePos.z)
                if (!isTargetOccluded(origin, dir, hit, center, excludeCabinetId = cab.id, allowSelfColliderAtTarget = true)) {
                    bestDist = hit
                    val verb = if (cab.isOpen) "Close" else "Open"
                    bestTarget = InteractTarget.CabinetTarget(cab, "$verb ${cab.label}")
                }
            }
        }

        for (drawer in world.drawers) {
            val dx = drawer.basePos.x - origin.x
            val dz = drawer.basePos.z - origin.z
            if (dx * dx + dz * dz > 13.0f) continue
            val offset = drawer.slideDir * drawer.currentSlide
            val cx = drawer.basePos.x + offset.x
            val cy = drawer.basePos.y + offset.y
            val cz = drawer.basePos.z + offset.z
            val box = Aabb(
                cx - drawer.width * 0.5f - 0.06f, cy - drawer.height * 0.5f - 0.04f, cz - drawer.depth * 0.5f - 0.06f,
                cx + drawer.width * 0.5f + 0.06f, cy + drawer.height * 0.5f + 0.04f, cz + drawer.depth * 0.5f + 0.06f
            )
            val hit = box.rayIntersect(origin, dir, bestDist)
            if (hit != null && hit < bestDist && !isTargetOccluded(origin, dir, hit, Vec3(cx, cy, cz))) {
                bestDist = hit
                val verb = if (drawer.isOpen) "Close" else "Search"
                bestTarget = InteractTarget.DrawerTarget(drawer, "$verb ${drawer.label}")
            }
        }

        world.breakerBoxBox.rayIntersect(origin, dir, bestDist)?.let { hit ->
            if (hit < bestDist && !isTargetOccluded(origin, dir, hit, world.breakerAnchor)) {
                bestDist = hit
                val (prompt, act) = when {
                    frontLocks.powerRestored -> "Breaker Powered (Active)" to false
                    heldItem == ItemType.FUSE -> "Insert Power Fuse" to true
                    else -> "Breaker Box (Needs Fuse)" to true
                }
                bestTarget = InteractTarget.BreakerTarget(prompt, act)
            }
        }

        world.alarmWireBox.rayIntersect(origin, dir, bestDist)?.let { hit ->
            if (hit < bestDist && !isTargetOccluded(origin, dir, hit, world.alarmWireAnchor)) {
                bestDist = hit
                val (prompt, act) = when {
                    frontLocks.alarmWireCut -> "Security Wire Snipped" to false
                    heldItem == ItemType.CUTTING_PLIERS -> "Cut Security Wire (Pliers)" to true
                    else -> "Security Wire (Needs Pliers)" to true
                }
                bestTarget = InteractTarget.AlarmWireTarget(prompt, act)
            }
        }

        world.well.interactBox.rayIntersect(origin, dir, bestDist)?.let { hit ->
            if (hit < bestDist && !isTargetOccluded(origin, dir, hit, world.well.bucketItemSpot)) {
                bestDist = hit
                val (prompt, act) = if (world.well.isCranked) {
                    "Wishing Well (Cranked)" to false
                } else {
                    "Crank Wishing Well" to true
                }
                bestTarget = InteractTarget.WellTarget(prompt, act)
            }
        }

        for (spot in world.hideSpots) {
            val hit = spot.interactBox.rayIntersect(origin, dir, bestDist)
            if (hit != null && hit < bestDist && !isTargetOccluded(origin, dir, hit, spot.exitPos)) {
                bestDist = hit
                bestTarget = InteractTarget.HideTarget(spot, spot.label)
            }
        }

        for (prop in world.noiseProps) {
            if (prop.isKnockedOver) continue
            val box = Aabb(
                prop.pos.x - 0.22f, prop.pos.y, prop.pos.z - 0.22f,
                prop.pos.x + 0.22f, prop.pos.y + prop.height, prop.pos.z + 0.22f
            )
            val hit = box.rayIntersect(origin, dir, bestDist)
            if (hit != null && hit < bestDist && !isTargetOccluded(origin, dir, hit, prop.pos)) {
                bestDist = hit
                bestTarget = InteractTarget.NoisePropTarget(prop, "Touch ${prop.label}")
            }
        }

        for (sw in world.lightSwitches) {
            val dx = sw.pos.x - origin.x
            val dz = sw.pos.z - origin.z
            if (dx * dx + dz * dz > 11.5f) continue
            val hit = sw.interactBox.rayIntersect(origin, dir, bestDist)
            if (hit != null && hit < bestDist && !isTargetOccluded(origin, dir, hit, sw.pos)) {
                bestDist = hit
                val verb = if (sw.isOn) "Turn Off" else "Turn On"
                bestTarget = InteractTarget.LightSwitchTarget(sw, "$verb ${sw.label}")
            }
        }

        currentTarget = bestTarget
    }

    private fun buildDoorPrompt(door: DoorEntity): Pair<String, Boolean> {
        return when (door.lockType) {
            DoorLockType.NONE -> (if (door.isOpen) "Close ${door.label}" else "Open ${door.label}") to true
            DoorLockType.SAFE_DOOR -> when {
                door.isUnlocked -> (if (door.isOpen) "Close Iron Safe" else "Open Iron Safe") to true
                heldItem == ItemType.SAFE_KEY -> "Unlock Iron Safe (Safe Key)" to true
                else -> "Iron Safe (Needs Safe Key)" to true
            }
            DoorLockType.FRONT_EXIT -> when {
                frontLocks.allUnlocked -> (if (door.isOpen) "Close Front Exit" else "Open Front Exit!") to true
                heldItem == ItemType.PADLOCK_KEY && !frontLocks.padlockUnlocked -> "Unlock Padlock (Padlock Key)" to true
                heldItem == ItemType.CROWBAR && !frontLocks.plankRemoved -> "Pry Off Wooden Plank (Crowbar)" to true
                else -> "Front Exit Sealed (${frontLocks.unlockedCount}/4)" to true
            }
            DoorLockType.BACKYARD_GATE -> when {
                backyardLocks.allUnlocked -> (if (door.isOpen) "Close Backyard Gate" else "Open Backyard Gate!") to true
                heldItem == ItemType.WRENCH && !backyardLocks.wrenchUnbolted -> "Unbolt Steel Latch (Wrench)" to true
                heldItem == ItemType.GATE_KEY && !backyardLocks.gateKeyUnlocked -> "Unlock Gate Padlock (Gate Key)" to true
                else -> "Backyard Gate Locked (${backyardLocks.unlockedCount}/2)" to true
            }
        }
    }

    fun computeDoorAabb(door: DoorEntity, yawDeg: Float): Aabb =
        DoorGeometryHelper.boundingAabb(door, yawDeg)

    fun exportRunSnapshot(): SavedRunSnapshot {
        synchronized(lock) {
            val hSnap = haseebController.snapshot
            return SavedRunSnapshot(
                seed = currentSeed,
                difficulty = difficulty,
                darkMode = darkMode,
                currentDay = currentDay,
                elapsedTimeSec = elapsedTimeSec,
                doorsOpenedCount = doorsOpenedCount,
                drawersSearchedCount = drawersSearchedCount,
                playerPos = playerPos,
                yawDeg = yawDeg,
                pitchDeg = pitchDeg,
                playerMode = if (playerMode == PlayerMode.HIDING) PlayerMode.CROUCHING else playerMode,
                isFlashlightOn = isFlashlightOn,
                heldItem = heldItem,
                heldItemCharges = heldItemCharges,
                taserCooldownSec = taserCooldownSec,
                frontLocks = frontLocks,
                backyardLocks = backyardLocks,
                wellCranked = world.well.isCranked,
                doors = world.doors.map { SavedDoorState(it.id, it.isOpen, it.isUnlocked, it.currentYawDeg) },
                cabinets = world.cabinets.map { SavedDoorState(it.id, it.isOpen, it.isUnlocked, it.currentYawDeg) },
                drawers = world.drawers.map { SavedDrawerState(it.id, it.isOpen, it.currentSlide) },
                items = world.items.map {
                    SavedItemState(
                        it.id, it.type, it.position, it.isCollected, it.containerId, it.chargesRemaining,
                        it.restYawDeg, it.restPitchDeg, it.restRollDeg
                    )
                },
                bearTraps = world.bearTraps.map { SavedTrapState(it.id, it.pos, it.isTriggered, it.rearmCooldown, it.trappedTarget) },
                knockedPropIds = world.noiseProps.filter { it.isKnockedOver }.map { it.id },
                lightSwitches = world.lightSwitches.map { SavedLightSwitchState(it.id, it.isOn) },
                haseebPos = hSnap.position,
                haseebYawDeg = hSnap.yawDeg,
                haseebState = hSnap.aiState,
                haseebStunRemainingSec = hSnap.stunRemainingSec
            )
        }
    }

    fun restoreFromRunSnapshot(snap: SavedRunSnapshot) {
        synchronized(lock) {
            this.difficulty = snap.difficulty
            this.darkMode = snap.darkMode
            this.currentSeed = snap.seed
            world = HouseLayoutBuilder.build(snap.seed)

            snap.doors.forEach { saved ->
                world.doors.find { it.id == saved.id }?.let { d ->
                    d.isOpen = saved.isOpen
                    d.isUnlocked = saved.isUnlocked
                    d.currentYawDeg = saved.currentYawDeg
                }
            }
            snap.cabinets.forEach { saved ->
                world.cabinets.find { it.id == saved.id }?.let { c ->
                    c.isOpen = saved.isOpen
                    c.isUnlocked = saved.isUnlocked
                    c.currentYawDeg = saved.currentYawDeg
                }
            }
            snap.drawers.forEach { saved ->
                world.drawers.find { it.id == saved.id }?.let { dr ->
                    dr.isOpen = saved.isOpen
                    dr.currentSlide = saved.currentSlide
                }
            }
            world.items.clear()
            snap.items.forEach { saved ->
                world.items.add(
                    WorldItem(
                        id = saved.id,
                        type = saved.type,
                        position = saved.position,
                        isCollected = saved.isCollected,
                        containerId = saved.containerId,
                        chargesRemaining = saved.chargesRemaining,
                        restYawDeg = saved.restYawDeg,
                        restPitchDeg = saved.restPitchDeg,
                        restRollDeg = saved.restRollDeg
                    )
                )
            }
            world.bearTraps.clear()
            snap.bearTraps.forEach { saved ->
                world.bearTraps.add(
                    BearTrapEntity(
                        id = saved.id,
                        pos = saved.pos,
                        isTriggered = saved.isTriggered,
                        rearmCooldown = saved.rearmCooldown,
                        trappedTarget = saved.trappedTarget
                    )
                )
            }
            val knockedSet = snap.knockedPropIds.toHashSet()
            world.noiseProps.forEach { prop ->
                if (prop.id in knockedSet) {
                    prop.isKnockedOver = true
                    prop.tiltAngle = 82f
                }
            }
            world.well.isCranked = snap.wellCranked
            world.well.crankProgress = if (snap.wellCranked) 1f else 0f
            snap.lightSwitches.forEach { saved ->
                world.lightSwitches.find { it.id == saved.id }?.let { sw ->
                    sw.isOn = saved.isOn
                    sw.flickerTimer = 0f
                }
            }
            bumpCooldowns.clear()
            propRng = kotlin.random.Random(snap.seed)

            haseebController.configureWorld(
                waypoints = world.waypoints,
                doors = world.doors,
                colliders = world.wallAndPropColliders,
                characterBarriers = world.characterBarrierColliders,
                floorSupports = world.floorSupports,
                stairRamps = world.stairRamps,
                losBlockingBoxes = world.losBlockingBoxes,
                hideSpots = world.hideSpots,
                hasLineOfSightFn = ::hasLineOfSight
            )

            playerPos = snap.playerPos
            yawDeg = snap.yawDeg
            pitchDeg = snap.pitchDeg
            playerMode = snap.playerMode
            activeHideSpot = null
            isFlashlightOn = darkMode && snap.isFlashlightOn
            heldItem = snap.heldItem
            heldItemCharges = snap.heldItemCharges
            taserCooldownSec = snap.taserCooldownSec
            stunFlashAlpha = 0f
            thrownItems.clear()
            frontLocks = snap.frontLocks
            backyardLocks = snap.backyardLocks
            escapeRouteLabel = "Front Exit Door"
            currentDay = snap.currentDay.coerceIn(1, maxDays)
            elapsedTimeSec = snap.elapsedTimeSec
            noiseLevel = 0f
            doorsOpenedCount = snap.doorsOpenedCount
            drawersSearchedCount = snap.drawersSearchedCount
            isCollapsing = false
            collapseTimer = 0f
            wasPulledFromHiding = false
            trappedTimer = 0f
            isWakingUp = false
            wakeEyelidOpen = 1f
            cameraRollDeg = 0f
            eyeHeight = if (playerMode == PlayerMode.CROUCHING) 0.88f else 1.65f
            isBalconyCutscene = false
            balconyCutsceneTimer = 0f
            balconyCutsceneCaption = null
            knockoutFlashAlpha = 0f
            isEscaped = false
            stepDistanceAcc = 0f
            resetFxAndAtmosphere(resetSwitches = false)
            wireHaseebCallbacks()

            haseebController.onGameStarted(currentDay, difficulty)
            haseebController.restoreFromSave(
                position = snap.haseebPos,
                yawDeg = snap.haseebYawDeg,
                aiState = snap.haseebState,
                stunRemainingSec = snap.haseebStunRemainingSec
            )
            updateRaycastTarget()
        }
    }

    fun addCameraTrauma(amount: Float) {
        cameraTrauma = (cameraTrauma + amount).coerceIn(0f, 1.0f)
    }

    fun getCameraShakeOffsets(out: FloatArray) {
        val traumaSq = cameraTrauma * cameraTrauma
        val hb = heartbeatPulse * tensionLevel * 0.45f
        val t = elapsedTimeSec
        if (out.isNotEmpty()) out[0] = (sin(t * 37.3f) * 2.4f + cos(t * 23.1f) * 1.4f) * traumaSq
        if (out.size > 1) out[1] = (cos(t * 43.7f) * 2.1f + sin(t * 29.4f) * 1.2f) * traumaSq + hb * 0.48f
        if (out.size > 2) out[2] = (sin(t * 31.9f) * 4.2f) * traumaSq
        if (out.size > 3) out[3] = sin(t * 51.0f) * 0.018f * traumaSq
        if (out.size > 4) out[4] = cos(t * 47.0f) * 0.018f * traumaSq
    }

    fun getZoneIndexAt(pos: Vec3): Int {
        if (pos.y < -1.1f) return RoomLightZone.BASEMENT.index
        if (pos.z < -9.02f || pos.z > 9.55f) return RoomLightZone.BACKYARD.index
        if (pos.y >= 2.3f) {
            return when {
                pos.x < -4.6f -> RoomLightZone.MASTER_NURSERY.index
                pos.x > 4.6f -> RoomLightZone.GUEST_ATTIC.index
                else -> RoomLightZone.UPPER_HALL.index
            }
        }
        if (pos.x > 3.2f) return RoomLightZone.KITCHEN_STUDY.index
        if (pos.z < 1.2f) return RoomLightZone.BATH_NORTH_HALL.index
        return RoomLightZone.FOYER_LIVING.index
    }

    fun isCurrentZoneBlackedOut(): Boolean {
        if (!dynamicBlackoutsEnabled) return false
        val idx = getZoneIndexAt(playerPos)
        return zoneLightFactors[idx] < 0.45f
    }

    fun computeOutdoorExposure(pos: Vec3): Float {
        if (pos.z < -9.02f || pos.z > 9.55f || abs(pos.x) > 11.55f) return 1.0f
        if (pos.y < -1.1f) return 0.04f
        if (pos.z > 6.8f || pos.z < -6.8f || abs(pos.x) > 8.8f) return 0.38f
        return 0.15f
    }

    private fun resetFxAndAtmosphere(resetSwitches: Boolean) {
        lightningFlashAlpha = 0f
        lightningNextCooldownSec = 8f + propRng.nextFloat() * 7f
        pendingThunderTimer = -1f
        pendingThunderIntensity = 0f
        lightningSurgePulsesLeft = 0
        rainSpawnAcc = 0f
        dustSpawnAcc = 0f
        blackoutSabotageTimer = 18f
        cameraTrauma = 0f
        tensionLevel = 0f
        heartbeatPulse = 0f
        heartbeatTimer = 0f
        if (resetSwitches) {
            for (sw in world.lightSwitches) {
                sw.isOn = true
                sw.flickerTimer = 0f
            }
        }
        for (i in zoneLightFactors.indices) {
            zoneLightFactors[i] = if (resetSwitches) 1f else {
                val sw = world.lightSwitches.find { it.zone.index == i }
                if (sw == null || sw.isOn) 1f else 0f
            }
        }
        for (p in particles) p.active = false
        for (fp in footprints) fp.active = false
    }

    private fun wireHaseebCallbacks() {
        haseebController.setHorrorFxCallbacks(
            onDoorSlam = { door ->
                door.slamActive = true
                val dist = playerPos.horizontalDistTo(door.hingePos) +
                    abs(playerPos.y - door.hingePos.y) * 1.3f
                if (dist < 10f) {
                    addCameraTrauma(((1f - dist / 10f) * 0.46f).coerceIn(0.08f, 0.46f))
                }
                emitParticleBurst(
                    kind = FxParticleKind.WOOD_DUST,
                    pos = Vec3(door.hingePos.x, door.hingePos.y + 1.15f, door.hingePos.z),
                    count = 10,
                    spread = 0.25f,
                    speedMin = 0.6f,
                    speedMax = 1.9f
                )
            },
            onFootprint = { pos, yaw, isLeft ->
                spawnFootprintDecal(pos, yaw, isLeft)
            }
        )
    }

    fun emitParticleBurst(
        kind: FxParticleKind,
        pos: Vec3,
        count: Int,
        spread: Float,
        speedMin: Float,
        speedMax: Float,
        baseDir: Vec3? = null
    ) {
        repeat(count) {
            val p = particles[particleCursor]
            particleCursor = (particleCursor + 1) % particles.size
            p.active = true
            p.kind = kind
            p.x = pos.x + (propRng.nextFloat() - 0.5f) * spread
            p.y = pos.y + (propRng.nextFloat() - 0.5f) * spread
            p.z = pos.z + (propRng.nextFloat() - 0.5f) * spread

            val spd = speedMin + propRng.nextFloat() * (speedMax - speedMin)
            if (baseDir != null) {
                val jx = (propRng.nextFloat() - 0.5f) * 0.65f
                val jy = (propRng.nextFloat() - 0.4f) * 0.55f
                val jz = (propRng.nextFloat() - 0.5f) * 0.65f
                val dir = Vec3(baseDir.x + jx, baseDir.y + jy, baseDir.z + jz).normalized()
                p.vx = dir.x * spd
                p.vy = dir.y * spd
                p.vz = dir.z * spd
            } else {
                val ang = propRng.nextFloat() * (2f * PI.toFloat())
                val up = if (kind == FxParticleKind.WOOD_DUST || kind == FxParticleKind.CERAMIC_SHARD) {
                    0.45f + propRng.nextFloat() * 0.85f
                } else {
                    (propRng.nextFloat() - 0.3f) * 0.9f
                }
                p.vx = cos(ang) * spd
                p.vy = up * spd
                p.vz = sin(ang) * spd
            }
            p.life = 0f
            when (kind) {
                FxParticleKind.ELECTRIC_SPARK -> {
                    p.maxLife = 0.24f + propRng.nextFloat() * 0.22f
                    p.size = 0.028f + propRng.nextFloat() * 0.018f
                    p.r = 0.52f; p.g = 0.88f; p.b = 1.0f; p.alpha = 0.96f
                }
                FxParticleKind.CERAMIC_SHARD -> {
                    p.maxLife = 0.72f + propRng.nextFloat() * 0.40f
                    p.size = 0.036f + propRng.nextFloat() * 0.022f
                    p.r = 0.86f; p.g = 0.80f; p.b = 0.74f; p.alpha = 0.95f
                }
                FxParticleKind.PEPPER_MIST -> {
                    p.maxLife = 0.55f + propRng.nextFloat() * 0.35f
                    p.size = 0.075f + propRng.nextFloat() * 0.055f
                    p.r = 0.96f; p.g = 0.36f; p.b = 0.14f; p.alpha = 0.68f
                }
                FxParticleKind.WOOD_DUST -> {
                    p.maxLife = 0.52f + propRng.nextFloat() * 0.32f
                    p.size = 0.044f + propRng.nextFloat() * 0.028f
                    p.r = 0.66f; p.g = 0.54f; p.b = 0.42f; p.alpha = 0.72f
                }
                FxParticleKind.DUST_MOTE -> {
                    p.maxLife = 2.6f + propRng.nextFloat() * 1.4f
                    p.size = 0.018f + propRng.nextFloat() * 0.010f
                    p.r = 0.98f; p.g = 0.92f; p.b = 0.76f; p.alpha = 0.34f
                }
                FxParticleKind.RAIN_STREAK -> {
                    p.maxLife = 0.48f + propRng.nextFloat() * 0.18f
                    p.size = 0.016f
                    p.r = 0.72f; p.g = 0.82f; p.b = 0.96f; p.alpha = 0.42f
                }
            }
        }
    }

    fun spawnFootprintDecal(pos: Vec3, yawDeg: Float, isLeft: Boolean) {
        val rad = Math.toRadians(yawDeg.toDouble())
        val rightX = cos(rad).toFloat()
        val rightZ = (-sin(rad)).toFloat()
        val latOffset = if (isLeft) -0.11f else 0.11f
        val fp = footprints[footprintCursor]
        footprintCursor = (footprintCursor + 1) % footprints.size
        fp.active = true
        fp.x = pos.x + rightX * latOffset
        fp.y = pos.y + 0.008f
        fp.z = pos.z + rightZ * latOffset
        fp.yawDeg = yawDeg
        fp.life = 0f
        fp.maxLife = 14.0f
        fp.isLeft = isLeft
        if (pos.z < -9.0f) {
            fp.r = 0.18f; fp.g = 0.14f; fp.b = 0.11f
        } else {
            fp.r = 0.14f; fp.g = 0.10f; fp.b = 0.09f
        }
    }

    private fun stepAtmosphereAndFx(dt: Float) {
        cameraTrauma = (cameraTrauma - dt * 1.45f).coerceAtLeast(0f)

        val exposure = computeOutdoorExposure(playerPos)
        if (stormWeatherEnabled) {
            if (lightningSurgePulsesLeft > 0 && lightningFlashAlpha < 0.24f) {
                lightningFlashAlpha = 0.68f + propRng.nextFloat() * 0.24f
                lightningSurgePulsesLeft--
            } else {
                lightningFlashAlpha = (lightningFlashAlpha - dt * 2.8f).coerceAtLeast(0f)
            }

            if (pendingThunderTimer > 0f) {
                pendingThunderTimer -= dt
                if (pendingThunderTimer <= 0f) {
                    audioEngine.playThunderCrack(pendingThunderIntensity)
                    addCameraTrauma(0.32f * pendingThunderIntensity * exposure.coerceAtLeast(0.25f))
                }
            }

            lightningNextCooldownSec -= dt
            if (lightningNextCooldownSec <= 0f) {
                lightningFlashAlpha = 0.85f + propRng.nextFloat() * 0.15f
                lightningSurgePulsesLeft = if (propRng.nextFloat() < 0.65f) 1 else 0
                pendingThunderIntensity = 0.65f + propRng.nextFloat() * 0.35f
                pendingThunderTimer = 0.35f + propRng.nextFloat() * 1.10f
                lightningNextCooldownSec = 10f + propRng.nextFloat() * 12f
            }

            if (exposure >= 0.32f && playerPos.y > -1.0f) {
                rainSpawnAcc += dt * (if (exposure >= 0.9f) 52f else 22f)
                while (rainSpawnAcc >= 1f) {
                    rainSpawnAcc -= 1f
                    val p = particles[particleCursor]
                    particleCursor = (particleCursor + 1) % particles.size
                    val rx = (propRng.nextFloat() - 0.5f) * 9.5f
                    val rz = (propRng.nextFloat() - 0.5f) * 9.5f
                    val px = playerPos.x + rx
                    val pz = playerPos.z + rz
                    val isSpotOutside = pz < -9.05f || pz > 9.55f || abs(px) > 11.55f
                    if (isSpotOutside) {
                        p.active = true
                        p.kind = FxParticleKind.RAIN_STREAK
                        p.x = px
                        p.y = playerPos.y + 3.2f + propRng.nextFloat() * 1.4f
                        p.z = pz
                        p.vx = -0.75f
                        p.vy = -10.5f
                        p.vz = 0.45f
                        p.life = 0f
                        p.maxLife = 0.45f
                        p.size = 0.014f
                        p.r = 0.72f; p.g = 0.84f; p.b = 0.98f; p.alpha = 0.44f
                    }
                }
            }
            audioEngine.updateStormAmbience(active = true, outdoorExposure = exposure, enabled = true)
        } else {
            lightningFlashAlpha = 0f
            pendingThunderTimer = -1f
            lightningSurgePulsesLeft = 0
            audioEngine.updateStormAmbience(active = false, outdoorExposure = 0f, enabled = false)
        }

        if (volumetricFxEnabled) {
            dustSpawnAcc += dt
            if (dustSpawnAcc >= 0.14f) {
                dustSpawnAcc = 0f
                val eye = getEyePosition()
                val dir = lookHorizontalVector()
                val p = particles[particleCursor]
                particleCursor = (particleCursor + 1) % particles.size
                p.active = true
                p.kind = FxParticleKind.DUST_MOTE
                p.x = eye.x + dir.x * (0.6f + propRng.nextFloat() * 2.2f) + (propRng.nextFloat() - 0.5f) * 1.8f
                p.y = eye.y - 0.5f + propRng.nextFloat() * 1.2f
                p.z = eye.z + dir.z * (0.6f + propRng.nextFloat() * 2.2f) + (propRng.nextFloat() - 0.5f) * 1.8f
                p.vx = (propRng.nextFloat() - 0.5f) * 0.08f
                p.vy = 0.02f + propRng.nextFloat() * 0.05f
                p.vz = (propRng.nextFloat() - 0.5f) * 0.08f
                p.life = 0f
                p.maxLife = 2.4f + propRng.nextFloat() * 1.2f
                p.size = 0.016f + propRng.nextFloat() * 0.010f
                p.r = 0.96f; p.g = 0.90f; p.b = 0.74f; p.alpha = 0.34f
            }
        }

        updateZoneLights(dt)
        updateTensionAndHeartbeat(dt)
        stepParticlesAndFootprints(dt)
    }

    private fun updateZoneLights(dt: Float) {
        if (!dynamicBlackoutsEnabled) {
            for (i in zoneLightFactors.indices) zoneLightFactors[i] = 1f
            return
        }
        val hSnap = haseebController.snapshot
        if (difficulty != DifficultyLevel.PRACTICE && hSnap.isActive && hSnap.aiState != HaseebAiState.STUNNED) {
            blackoutSabotageTimer -= dt
            if (blackoutSabotageTimer <= 0f) {
                blackoutSabotageTimer = if (difficulty == DifficultyLevel.HARD) 16f else 22f
                val hZone = getZoneIndexAt(hSnap.position)
                val pZone = getZoneIndexAt(playerPos)
                val candidate = world.lightSwitches.firstOrNull { it.isOn && it.zone.index == hZone }
                    ?: world.lightSwitches.firstOrNull { it.isOn && it.zone.index == pZone }
                    ?: world.lightSwitches.firstOrNull { it.isOn }
                if (candidate != null) {
                    candidate.isOn = false
                    candidate.flickerTimer = 1.65f
                    if (playerPos.horizontalDistTo(candidate.pos) < 13f) {
                        audioEngine.playLightSwitch(isOn = false)
                    }
                    emitParticleBurst(
                        kind = FxParticleKind.ELECTRIC_SPARK,
                        pos = candidate.pos + Vec3(candidate.facingSignX * 0.06f, 0f, candidate.facingSignZ * 0.06f),
                        count = 10,
                        spread = 0.10f,
                        speedMin = 0.8f,
                        speedMax = 2.2f
                    )
                }
            }
        }

        for (sw in world.lightSwitches) {
            if (sw.flickerTimer > 0f) {
                sw.flickerTimer = (sw.flickerTimer - dt).coerceAtLeast(0f)
            }
            val factor = when {
                sw.flickerTimer > 0f -> {
                    if (sin(elapsedTimeSec * 44f + sw.zone.index * 1.7f) > 0.05f) 0.88f else 0.10f
                }
                sw.isOn -> 1f
                else -> 0f
            }
            val idx = sw.zone.index
            if (idx in zoneLightFactors.indices) {
                zoneLightFactors[idx] = factor
            }
        }
    }

    private fun updateTensionAndHeartbeat(dt: Float) {
        val hSnap = haseebController.snapshot
        if (!hSnap.isActive || !difficulty.haseebPresent || hSnap.aiState == HaseebAiState.STUNNED) {
            tensionLevel = (tensionLevel - dt * 1.8f).coerceAtLeast(0f)
            heartbeatPulse = (heartbeatPulse - dt * 3.0f).coerceAtLeast(0f)
            return
        }
        val dist = hSnap.distanceToPlayer
        var target = (1f - ((dist - 2.2f) / 11.5f)).coerceIn(0f, 1f)
        if (hSnap.hasLineOfSight) target = maxOf(target, (target + 0.25f).coerceAtMost(1f))
        if (hSnap.aiState == HaseebAiState.CHASING) target = maxOf(target, 0.86f)
        if (playerMode == PlayerMode.HIDING && dist < 5.5f) target = maxOf(target, 0.72f)

        tensionLevel += (target - tensionLevel) * (dt * 4.5f).coerceAtMost(1f)
        heartbeatPulse = (heartbeatPulse - dt * 3.4f).coerceAtLeast(0f)

        if (tensionLevel > 0.20f) {
            heartbeatTimer -= dt
            if (heartbeatTimer <= 0f) {
                val period = 1.15f - tensionLevel * 0.66f
                heartbeatTimer = period.coerceIn(0.45f, 1.15f)
                heartbeatPulse = tensionLevel.coerceIn(0.25f, 1f)
                audioEngine.playHeartbeatPulse(tensionLevel)
            }
        } else {
            heartbeatTimer = 0.2f
        }
    }

    private fun stepParticlesAndFootprints(dt: Float) {
        for (p in particles) {
            if (!p.active) continue
            p.life += dt
            if (p.life >= p.maxLife) {
                p.active = false
                continue
            }
            when (p.kind) {
                FxParticleKind.CERAMIC_SHARD -> p.vy -= 11.0f * dt
                FxParticleKind.ELECTRIC_SPARK -> p.vy -= 4.5f * dt
                FxParticleKind.WOOD_DUST -> p.vy -= 2.4f * dt
                FxParticleKind.PEPPER_MIST -> {
                    val drag = (1f - 2.8f * dt).coerceAtLeast(0.1f)
                    p.vx *= drag; p.vy *= drag; p.vz *= drag
                    p.vy += 0.35f * dt
                }
                else -> {}
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            if (p.kind == FxParticleKind.RAIN_STREAK && p.y < -0.15f) {
                p.active = false
            }
        }

        for (fp in footprints) {
            if (!fp.active) continue
            fp.life += dt
            if (fp.life >= fp.maxLife) {
                fp.active = false
            }
        }
    }

    private fun emitNoise(pos: Vec3, radius: Float, intensity: Float, label: String) {
        noiseLevel = maxOf(noiseLevel, intensity).coerceIn(0f, 1f)
        haseebController.onNoiseEmitted(
            NoiseEvent(
                id = ++noiseSeq,
                position = pos,
                radius = radius,
                intensity = intensity,
                sourceLabel = label
            )
        )
    }
}

data class SavedDoorState(
    val id: String,
    val isOpen: Boolean,
    val isUnlocked: Boolean,
    val currentYawDeg: Float
)

data class SavedDrawerState(
    val id: String,
    val isOpen: Boolean,
    val currentSlide: Float
)

data class SavedItemState(
    val id: String,
    val type: ItemType,
    val position: Vec3,
    val isCollected: Boolean,
    val containerId: String?,
    val chargesRemaining: Int,
    val restYawDeg: Float = 0f,
    val restPitchDeg: Float = 0f,
    val restRollDeg: Float = 0f
)

data class SavedTrapState(
    val id: String,
    val pos: Vec3,
    val isTriggered: Boolean,
    val rearmCooldown: Float,
    val trappedTarget: BearTrapTarget
)

data class SavedLightSwitchState(
    val id: String,
    val isOn: Boolean
)

data class SavedRunSnapshot(
    val seed: Long,
    val difficulty: DifficultyLevel,
    val darkMode: Boolean,
    val currentDay: Int,
    val elapsedTimeSec: Float,
    val doorsOpenedCount: Int,
    val drawersSearchedCount: Int,
    val playerPos: Vec3,
    val yawDeg: Float,
    val pitchDeg: Float,
    val playerMode: PlayerMode,
    val isFlashlightOn: Boolean,
    val heldItem: ItemType?,
    val heldItemCharges: Int,
    val taserCooldownSec: Float,
    val frontLocks: FrontExitLocks,
    val backyardLocks: BackyardGateLocks,
    val wellCranked: Boolean,
    val doors: List<SavedDoorState>,
    val cabinets: List<SavedDoorState>,
    val drawers: List<SavedDrawerState>,
    val items: List<SavedItemState>,
    val bearTraps: List<SavedTrapState>,
    val knockedPropIds: List<String>,
    val lightSwitches: List<SavedLightSwitchState> = emptyList(),
    val haseebPos: Vec3,
    val haseebYawDeg: Float,
    val haseebState: HaseebAiState,
    val haseebStunRemainingSec: Float
)
