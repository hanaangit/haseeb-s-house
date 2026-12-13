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
import com.example.game.model.FrontExitLocks
import com.example.game.model.HideSpotEntity
import com.example.game.model.ItemType
import com.example.game.model.NoiseEvent
import com.example.game.model.NoisePropEntity
import com.example.game.model.PlayerMode
import com.example.game.model.ThrownItemEntity
import com.example.game.model.Vec3
import com.example.game.model.WorldItem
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
    var toastMessage: String? = null
        private set
    private var toastTimer = 0f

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
    private var noiseSeq = 0L
    private var isEscaped = false
    private var propRng = kotlin.random.Random(System.currentTimeMillis())
    private val bumpCooldowns = HashMap<String, Float>()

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
            beginWakeUpAnimation()
            val introToast = if (!difficulty.haseebPresent) {
                "Practice Mode — Haseeb isn't home! Explore the house & backyard freely."
            } else {
                "Day 1 (${difficulty.label}) — Unlock the Front Door or Backyard Gate!"
            }
            showToast(introToast)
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
        beginWakeUpAnimation()
        haseebController.onGameStarted(currentDay, difficulty)
        showToast("Day $currentDay — You woke up bruised in the bedroom...")
        updateRaycastTarget()
    }

    private fun beginWakeUpAnimation() {
        isWakingUp = true
        wakeTimer = 0f
        wakeEyelidOpen = 0.04f
        eyeHeight = 0.72f
        cameraRollDeg = 22f
        pitchDeg = 16f
    }

    fun addLookDelta(dx: Float, dy: Float, sensitivity: Float) {
        synchronized(lock) {
            if (isCollapsing || isBalconyCutscene) return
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
                pitchDeg = (pitchDeg - dy * scale).coerceIn(-25f, 25f)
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

    fun dropHeldItem() {
        synchronized(lock) {
            if (isCollapsing || isBalconyCutscene) return
            val item = heldItem ?: return
            val forward = lookHorizontalVector()
            val dropPos = Vec3(
                playerPos.x + forward.x * 0.55f,
                playerPos.y + 0.08f,
                playerPos.z + forward.z * 0.55f
            )
            world.items.add(
                WorldItem(
                    id = "dropped_${item.name}_${System.nanoTime()}",
                    type = item,
                    position = dropPos,
                    isCollected = false,
                    containerId = null,
                    chargesRemaining = heldItemCharges.takeIf { it > 0 } ?: item.maxCharges
                )
            )
            heldItem = null
            heldItemCharges = 0
            emitNoise(dropPos, radius = 10.5f, intensity = 0.85f, label = "Dropped ${item.displayName}")
            audioEngine.playDropItem()
            showToast("Dropped ${item.displayName} (Haseeb heard that!)")
        }
    }

    fun throwHeldItem(): Boolean {
        synchronized(lock) {
            if (isCollapsing || isBalconyCutscene || isWakingUp || playerMode == PlayerMode.HIDING) return false
            val item = heldItem ?: return false
            val eye = getEyePosition()
            val dir = getLookDirection()
            val spawn = Vec3(
                eye.x + dir.x * 0.45f,
                eye.y + dir.y * 0.45f - 0.06f,
                eye.z + dir.z * 0.45f
            )
            val velocity = Vec3(
                dir.x * 9.2f,
                dir.y * 9.2f + 1.85f,
                dir.z * 9.2f
            )
            thrownItems.add(
                ThrownItemEntity(
                    id = "thrown_${item.name}_${System.nanoTime()}",
                    type = item,
                    pos = spawn,
                    vel = velocity,
                    chargesRemaining = heldItemCharges.takeIf { it > 0 } ?: item.maxCharges
                )
            )
            heldItem = null
            heldItemCharges = 0
            audioEngine.playThrowWhoosh()
            showToast("Threw ${item.displayName}!")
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
                        showToast("Pepper Spray canister is empty!")
                        return false
                    }
                    heldItemCharges--
                    audioEngine.playPepperSpray()
                    emitNoise(playerPos, radius = 5.5f, intensity = 0.42f, label = "Pepper Spray")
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
                    val chargesLeft = heldItemCharges
                    if (chargesLeft <= 0) {
                        heldItem = null
                        showToast(
                            if (hitHaseeb) "Blinded Haseeb! Pepper Spray empty."
                            else "Sprayed Pepper Spray — canister empty!"
                        )
                    } else {
                        showToast(
                            if (hitHaseeb) "Blinded Haseeb for 4.5s! ($chargesLeft left)"
                            else "Sprayed Pepper Spray! ($chargesLeft left)"
                        )
                    }
                    true
                }

                ItemType.SHOCK_TASER -> {
                    if (taserCooldownSec > 0f) {
                        audioEngine.playLockedRattle()
                        showToast("Taser recharging (${ceil(taserCooldownSec).toInt()}s)...")
                        return false
                    }
                    taserCooldownSec = taserMaxCooldownSec
                    audioEngine.playTaserZap()
                    emitNoise(playerPos, radius = 7.5f, intensity = 0.58f, label = "Shock Taser")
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
                            hitHaseeb = true
                        }
                    }
                    stunFlashAlpha = if (hitHaseeb) 0.72f else 0.36f
                    showToast(
                        if (hitHaseeb) "ZAPPED! Haseeb stunned for 5.5s!"
                        else "Taser discharged! Recharging (${taserMaxCooldownSec.toInt()}s)..."
                    )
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
                    showToast("Pried the bear trap open!")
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
                    showToast("Picked up ${target.item.type.displayName}: ${target.item.type.shortHint}")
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
                    audioEngine.playDrawerSlide(cab.isOpen)
                    emitNoise(cab.hingePos, radius = 4.8f, intensity = 0.36f, label = cab.label)
                }

                is InteractTarget.HideTarget -> enterHiding(target.spot)

                is InteractTarget.BreakerTarget -> {
                    if (heldItem == ItemType.FUSE && !frontLocks.powerRestored) {
                        heldItem = null
                        heldItemCharges = 0
                        frontLocks = frontLocks.copy(powerRestored = true)
                        audioEngine.playUnlock()
                        emitNoise(playerPos, radius = 7.5f, intensity = 0.6f, label = "Breaker Powered")
                        showToast("Power restored! (${frontLocks.unlockedCount}/4 Seals)")
                    } else if (!frontLocks.powerRestored) {
                        audioEngine.playLockedRattle()
                        showToast("Breaker Box is missing a Power Fuse.")
                    }
                }

                is InteractTarget.AlarmWireTarget -> {
                    if (heldItem == ItemType.CUTTING_PLIERS && !frontLocks.alarmWireCut) {
                        heldItem = null
                        heldItemCharges = 0
                        frontLocks = frontLocks.copy(alarmWireCut = true)
                        audioEngine.playUnlock()
                        emitNoise(playerPos, radius = 6.5f, intensity = 0.5f, label = "Alarm Wire")
                        showToast("Security wire snipped! (${frontLocks.unlockedCount}/4 Seals)")
                    } else if (!frontLocks.alarmWireCut) {
                        audioEngine.playLockedRattle()
                        showToast("Live security wire! Find the Cutting Pliers in the Backyard.")
                    }
                }

                is InteractTarget.WellTarget -> {
                    if (!world.well.isCranked) {
                        world.well.isCranked = true
                        audioEngine.playDoorCreak(true)
                        audioEngine.playUnlock()
                        emitNoise(world.well.bucketItemSpot, radius = 8.5f, intensity = 0.65f, label = "Wishing Well")
                        showToast("Cranked up the well bucket! Inspect the rim.")
                    } else {
                        showToast("Wishing Well bucket is already raised.")
                    }
                }

                is InteractTarget.NoisePropTarget -> knockOverProp(target.prop)
            }
            updateRaycastTarget()
            return true
        }
    }

    private fun handleDoorInteract(door: DoorEntity) {
        when (door.lockType) {
            DoorLockType.NONE -> {
                door.isOpen = !door.isOpen
                if (door.isOpen) doorsOpenedCount++
                audioEngine.playDoorCreak(door.isOpen)
                emitNoise(door.hingePos, radius = 6.0f, intensity = 0.40f, label = door.label)
            }

            DoorLockType.SAFE_DOOR -> {
                if (door.isUnlocked) {
                    door.isOpen = !door.isOpen
                    audioEngine.playDoorCreak(door.isOpen)
                } else if (heldItem == ItemType.SAFE_KEY) {
                    heldItem = null
                    heldItemCharges = 0
                    door.isUnlocked = true
                    door.isOpen = true
                    doorsOpenedCount++
                    audioEngine.playUnlock()
                    showToast("Unlocked Iron Safe!")
                } else {
                    audioEngine.playLockedRattle()
                    showToast("Locked! Find the Safe Key to open the Iron Safe.")
                }
            }

            DoorLockType.FRONT_EXIT -> {
                if (frontLocks.allUnlocked) {
                    door.isUnlocked = true
                    door.isOpen = !door.isOpen
                    audioEngine.playDoorCreak(door.isOpen)
                    if (door.isOpen) showToast("Front Door is open! Run out onto the porch!")
                } else {
                    when (heldItem) {
                        ItemType.PADLOCK_KEY if !frontLocks.padlockUnlocked -> {
                            heldItem = null
                            heldItemCharges = 0
                            frontLocks = frontLocks.copy(padlockUnlocked = true)
                            audioEngine.playUnlock()
                            emitNoise(door.hingePos, radius = 7.0f, intensity = 0.55f, label = "Padlock")
                            showToast("Padlock removed! (${frontLocks.unlockedCount}/4 Seals)")
                        }
                        ItemType.CROWBAR if !frontLocks.plankRemoved -> {
                            heldItem = null
                            heldItemCharges = 0
                            frontLocks = frontLocks.copy(plankRemoved = true)
                            audioEngine.playUnlock()
                            emitNoise(door.hingePos, radius = 11.0f, intensity = 0.9f, label = "Plank")
                            showToast("Wooden plank pried off! (${frontLocks.unlockedCount}/4 Seals)")
                        }
                        else -> {
                            audioEngine.playLockedRattle()
                            val missing = buildList {
                                if (!frontLocks.padlockUnlocked) add("Padlock Key")
                                if (!frontLocks.plankRemoved) add("Crowbar")
                                if (!frontLocks.powerRestored) add("Basement Fuse")
                                if (!frontLocks.alarmWireCut) add("Cutting Pliers (Wire)")
                            }.joinToString(", ")
                            showToast("Front Door sealed! Missing: $missing")
                        }
                    }
                }
            }

            DoorLockType.BACKYARD_GATE -> {
                if (backyardLocks.allUnlocked) {
                    door.isUnlocked = true
                    door.isOpen = !door.isOpen
                    audioEngine.playDoorCreak(door.isOpen)
                    if (door.isOpen) showToast("Backyard Gate is open! Sprint through to escape!")
                } else {
                    when (heldItem) {
                        ItemType.WRENCH if !backyardLocks.wrenchUnbolted -> {
                            heldItem = null
                            heldItemCharges = 0
                            backyardLocks = backyardLocks.copy(wrenchUnbolted = true)
                            audioEngine.playUnlock()
                            emitNoise(door.hingePos, radius = 9.5f, intensity = 0.80f, label = "Gate Bolt")
                            showToast("Steel gate bolt unbolted! (${backyardLocks.unlockedCount}/2 Locks)")
                        }
                        ItemType.GATE_KEY if !backyardLocks.gateKeyUnlocked -> {
                            heldItem = null
                            heldItemCharges = 0
                            backyardLocks = backyardLocks.copy(gateKeyUnlocked = true)
                            audioEngine.playUnlock()
                            emitNoise(door.hingePos, radius = 6.5f, intensity = 0.50f, label = "Gate Padlock")
                            showToast("Backyard Gate padlock unlocked! (${backyardLocks.unlockedCount}/2 Locks)")
                        }
                        else -> {
                            audioEngine.playLockedRattle()
                            val missing = buildList {
                                if (!backyardLocks.wrenchUnbolted) add("Heavy Wrench")
                                if (!backyardLocks.gateKeyUnlocked) add("Gate Key")
                            }.joinToString(" & ")
                            showToast("Backyard Gate locked! Needs: $missing")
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
        showToast("Hiding (${spot.label.removePrefix("Hide ")}). Stay quiet!")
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

    private fun knockOverProp(prop: NoisePropEntity) {
        if (prop.isKnockedOver) return
        prop.isKnockedOver = true
        audioEngine.playNoiseClatter()
        emitNoise(prop.pos, radius = 14.0f, intensity = 0.98f, label = prop.label)
        showToast("CRASH! Knocked over ${prop.label}!")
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
            if (toastTimer > 0f) {
                toastTimer -= dt
                if (toastTimer <= 0f) toastMessage = null
            }
            noiseLevel = (noiseLevel - dt * 0.40f).coerceAtLeast(0f)

            if (isWakingUp) {
                wakeTimer += dt
                val p = (wakeTimer / 1.55f).coerceIn(0f, 1f)
                val smooth = p * p * (3f - 2f * p)
                eyeHeight = 0.72f + smooth * (1.65f - 0.72f)
                cameraRollDeg = 22f * (1f - smooth)
                pitchDeg = 16f - smooth * 20f
                wakeEyelidOpen = when {
                    wakeTimer < 0.42f -> 0.04f + (wakeTimer / 0.42f) * 0.54f
                    wakeTimer < 0.62f -> 0.58f - ((wakeTimer - 0.42f) / 0.20f) * 0.42f
                    wakeTimer < 1.45f -> 0.16f + ((wakeTimer - 0.62f) / 0.83f) * 0.84f
                    else -> 1f
                }.coerceIn(0f, 1f)
                if (wakeTimer >= 1.65f) {
                    isWakingUp = false
                    wakeEyelidOpen = 1f
                    cameraRollDeg = 0f
                    eyeHeight = 1.65f
                }
            } else {
                val targetEye = when (playerMode) {
                    PlayerMode.STANDING -> 1.65f
                    PlayerMode.CROUCHING -> 0.88f
                    PlayerMode.HIDING -> 0.38f
                }
                eyeHeight += (targetEye - eyeHeight) * (dt * 10f).coerceAtMost(1f)
                cameraRollDeg += (0f - cameraRollDeg) * (dt * 8f).coerceAtMost(1f)
            }

            if (playerMode != PlayerMode.HIDING && (!isWakingUp || wakeTimer >= 0.95f)) {
                if (trappedTimer > 0f) {
                    trappedTimer = (trappedTimer - dt).coerceAtLeast(0f)
                    if (trappedTimer <= 0f) {
                        audioEngine.playUnlock()
                        showToast("Freed yourself from the bear trap!")
                    }
                } else {
                    // Adrenaline sprint when Haseeb is chasing so player can run faster & hide!
                    val speed = when {
                        playerMode == PlayerMode.CROUCHING -> 1.85f
                        isChasedByHaseeb -> 4.55f
                        else -> 3.25f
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

                        val moved = sqrt(
                            (playerPos.x - oldX) * (playerPos.x - oldX) +
                                (playerPos.z - oldZ) * (playerPos.z - oldZ)
                        )
                        if (moved > 0.001f) {
                            walkBobPhase += moved * (if (isChasedByHaseeb) 6.2f else 5.0f)
                            stepDistanceAcc += moved
                            val stepThreshold = if (playerMode == PlayerMode.CROUCHING) 1.25f else 0.88f
                            if (stepDistanceAcc >= stepThreshold) {
                                stepDistanceAcc = 0f
                                val crouching = playerMode == PlayerMode.CROUCHING
                                audioEngine.playFootstep(crouching = crouching, sprinting = isChasedByHaseeb)
                                if (!crouching) {
                                    emitNoise(playerPos, radius = 4.2f, intensity = 0.26f, label = "Movement")
                                }
                            }
                        }
                    }
                }
                checkPropBumps(dt)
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
                    showToast("HASEEB SAW YOU HIDE — KNOCKED YOU UNCONSCIOUS!")
                } else {
                    wasPulledFromHiding = false
                    val hPos = haseebController.snapshot.position
                    val sep = playerPos - hPos
                    val dist = sep.horizontalDistTo(Vec3(0f, 0f, 0f))
                    if (dist < 0.98f && dist > 0.02f) {
                        val push = (1.05f - dist)
                        moveWithCollision((sep.x / dist) * push, (sep.z / dist) * push)
                    }
                    showToast("HASEEB KNOCKED YOU UNCONSCIOUS!")
                }
                trappedTimer = 0f
                isWakingUp = false
                wakeEyelidOpen = 1f
                isCollapsing = true
                collapseTimer = 0f
                knockoutFlashAlpha = 0.25f
            }

            tickBearTraps(dt)
            updateRaycastTarget()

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
        toastMessage = null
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

    private fun collidesAt(x: Float, z: Float, radius: Float, bottomY: Float, topY: Float): Boolean {
        for (box in world.wallAndPropColliders) {
            if (!box.overlapsY(bottomY, topY)) continue
            val closestX = x.coerceIn(box.minX, box.maxX)
            val closestZ = z.coerceIn(box.minZ, box.maxZ)
            val distSq = (x - closestX) * (x - closestX) + (z - closestZ) * (z - closestZ)
            if (distSq < radius * radius) return true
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
                    emitNoise(trap.pos, radius = 15.5f, intensity = 0.99f, label = "Bear Trap")
                    showToast("BEAR TRAP! Tap Hand repeatedly to pry free!")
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
                    audioEngine.playBearTrapSnap()
                    haseebController.applyStun(3.6f, "Bear Trap")
                    showToast("Haseeb stepped in a Bear Trap! Stunned for 3.6s!")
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

    private fun stepThrownItems(dt: Float) {
        if (thrownItems.isEmpty()) return
        val iter = thrownItems.iterator()
        while (iter.hasNext()) {
            val item = iter.next()
            item.ageSec += dt
            item.spinDeg = (item.spinDeg + dt * 520f) % 360f
            item.vel = Vec3(item.vel.x, item.vel.y - 14.5f * dt, item.vel.z)

            val nx = item.pos.x + item.vel.x * dt
            val ny = item.pos.y + item.vel.y * dt
            val nz = item.pos.z + item.vel.z * dt

            // Bounce off walls/props/closed doors cleanly
            var vx = item.vel.x
            var vz = item.vel.z
            var nextX = nx
            var nextZ = nz
            val hitX = collidesAt(nx, item.pos.z, 0.14f, item.pos.y - 0.1f, item.pos.y + 0.14f)
            if (hitX) {
                nextX = item.pos.x
                vx = -vx * 0.40f
            }
            val hitZ = collidesAt(nextX, nz, 0.14f, item.pos.y - 0.1f, item.pos.y + 0.14f)
            if (hitZ) {
                nextZ = item.pos.z
                vz = -vz * 0.40f
            }
            if ((hitX || hitZ) && !item.bounced) {
                item.bounced = true
                audioEngine.playDropItem()
                emitNoise(Vec3(nextX, item.pos.y, nextZ), radius = 8.0f, intensity = 0.68f, label = "Ricochet")
            }
            item.vel = Vec3(vx, item.vel.y, vz)

            // Knock over upright NoiseProps hit mid-flight!
            for (prop in world.noiseProps) {
                if (!prop.isKnockedOver &&
                    abs(ny - (prop.pos.y + prop.height * 0.5f)) < 0.52f &&
                    Vec3(nextX, prop.pos.y, nextZ).horizontalDistTo(prop.pos) < 0.48f
                ) {
                    knockOverProp(prop)
                }
            }

            val floorY = solveFloorY(nextX, nextZ, item.pos.y)
            val landed = ny <= floorY + 0.09f || item.ageSec > 3.2f
            if (landed) {
                val landPos = Vec3(nextX, maxOf(floorY + 0.08f, ny), nextZ)
                val breaks = item.type.isDecorProp &&
                    item.type.breakChanceOnThrow > 0f &&
                    propRng.nextFloat() < item.type.breakChanceOnThrow
                if (breaks) {
                    audioEngine.playCeramicShatter()
                    emitNoise(landPos, radius = 16.5f, intensity = 1.0f, label = "Shattered ${item.type.displayName}")
                    showToast("CRASH! ${item.type.displayName} shattered — Haseeb heard that!")
                } else {
                    world.items.add(
                        WorldItem(
                            id = item.id,
                            type = item.type,
                            position = landPos,
                            isCollected = false,
                            containerId = null,
                            chargesRemaining = item.chargesRemaining
                        )
                    )
                    if (item.type.isDecorProp) {
                        audioEngine.playNoiseClatter()
                        emitNoise(landPos, radius = 14.5f, intensity = 0.96f, label = "Thrown ${item.type.displayName}")
                        showToast("${item.type.displayName} crashed loudly!")
                    } else {
                        audioEngine.playDropItem()
                        emitNoise(landPos, radius = 13.0f, intensity = 0.92f, label = "Thrown ${item.type.displayName}")
                    }
                }
                iter.remove()
            } else {
                item.pos = Vec3(nextX, ny, nextZ)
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
                audioEngine.playNoiseClatter()
                emitNoise(item.position, radius = 10.5f, intensity = 0.84f, label = item.type.displayName)
            }
        }
    }

    private fun animateEntities(dt: Float) {
        for (door in world.doors) {
            val targetYaw = if (door.isOpen) door.openYawDeg else door.closedYawDeg
            door.currentYawDeg += (targetYaw - door.currentYawDeg) * (dt * 8f).coerceAtMost(1f)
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
                prop.tiltAngle = (prop.tiltAngle + dt * 360f).coerceAtMost(82f)
            }
        }
        if (world.well.isCranked && world.well.crankProgress < 1f) {
            world.well.crankProgress = (world.well.crankProgress + dt / 1.35f).coerceAtMost(1f)
        }
        for (item in world.items) {
            if (!item.isCollected) {
                item.bobPhase = (item.bobPhase + dt * 3.0f) % (2f * PI.toFloat())
            }
        }
    }

    fun getEyePosition(): Vec3 {
        if (playerMode == PlayerMode.HIDING && activeHideSpot != null) {
            return activeHideSpot!!.hideCameraPos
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
            val containerId = item.containerId
            if (containerId != null) {
                if (containerId == "well_bucket" && !world.well.isCranked) continue
                val drawerOpen = world.drawers.find { it.id == containerId }?.isOpen
                val safeOpen = world.doors.find { it.id == containerId }?.isOpen
                val cabOpen = world.cabinets.find { it.id == containerId }?.isOpen
                if (drawerOpen == false || safeOpen == false || cabOpen == false) continue
            }
            val p = item.position
            val itemBox = Aabb(p.x - 0.24f, p.y - 0.18f, p.z - 0.24f, p.x + 0.24f, p.y + 0.30f, p.z + 0.24f)
            val hit = itemBox.rayIntersect(origin, dir, bestDist)
            if (hit != null && hit < bestDist && !isTargetOccluded(origin, dir, hit, p)) {
                bestDist = hit
                bestTarget = InteractTarget.ItemTarget(item, "Pick up ${item.type.displayName}")
            }
        }

        for (door in world.doors) {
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
                items = world.items.map { SavedItemState(it.id, it.type, it.position, it.isCollected, it.containerId, it.chargesRemaining) },
                bearTraps = world.bearTraps.map { SavedTrapState(it.id, it.pos, it.isTriggered, it.rearmCooldown, it.trappedTarget) },
                knockedPropIds = world.noiseProps.filter { it.isKnockedOver }.map { it.id },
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
                        chargesRemaining = saved.chargesRemaining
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
            bumpCooldowns.clear()
            propRng = kotlin.random.Random(snap.seed)

            haseebController.configureWorld(
                waypoints = world.waypoints,
                doors = world.doors,
                colliders = world.wallAndPropColliders,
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

            haseebController.onGameStarted(currentDay, difficulty)
            haseebController.restoreFromSave(
                position = snap.haseebPos,
                yawDeg = snap.haseebYawDeg,
                aiState = snap.haseebState,
                stunRemainingSec = snap.haseebStunRemainingSec
            )
            showToast("Resumed Day $currentDay (${difficulty.label})")
            updateRaycastTarget()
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

    private fun showToast(msg: String) {
        toastMessage = msg
        toastTimer = 3.2f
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
    val chargesRemaining: Int
)

data class SavedTrapState(
    val id: String,
    val pos: Vec3,
    val isTriggered: Boolean,
    val rearmCooldown: Float,
    val trappedTarget: BearTrapTarget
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
    val haseebPos: Vec3,
    val haseebYawDeg: Float,
    val haseebState: HaseebAiState,
    val haseebStunRemainingSec: Float
)
