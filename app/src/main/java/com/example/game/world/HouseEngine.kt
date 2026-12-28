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
import com.example.game.model.TvPlaybackState
import com.example.game.model.Vec3
import com.example.game.model.WorldItem
import com.example.game.model.naturalSurfaceRestPose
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

    data class LockTarget(
        val lockId: EscapeLockId,
        override val prompt: String,
        override val actionable: Boolean
    ) : InteractTarget

    data class TvTarget(
        override val prompt: String,
        override val actionable: Boolean
    ) : InteractTarget
}

enum class EscapeLockId {
    FRONT_PADLOCK,
    FRONT_PLANK,
    FRONT_KEYPAD,
    BACKYARD_LATCH,
    BACKYARD_PADLOCK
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
    var darkMode: Boolean = true
        private set

    var isFlashlightOn = true
    var heldItem: ItemType? = null
        private set
    var heldItemCharges = 0
        private set
    var taserCooldownSec = 0f
        private set
    val taserMaxCooldownSec = 40f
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
    private var toastTimerSec = 0f

    private fun showToast(message: String, durationSec: Float = 4.5f) {
        toastMessage = message
        toastTimerSec = durationSec
    }

    var isWakingUp = false
        private set
    var wakeTimer = 0f
        private set
    var wakeEyelidOpen = 1f
        private set
    private var wakeUpBedAudioPlayed = false

    var isCollapsing = false
        private set
    var collapseTimer = 0f
        private set
    var wasPulledFromHiding = false
        private set
    var isDay1PleaActive = false
        private set
    var day1PleaSubtitle: String? = null
        private set
    private var day1PleaPlayed = false
    private var day1PleaTimer = 0f
    private var day1PleaDurationSec = 2.95f
    private var day1PleaAudioCompleted = false
    private var day1PleaPendingAfterDrag = false
    private var day1PleaFinishedToSwing = false
    private var jumpscareCutTriggered = false
    private var hideCamBlending = false
    private var hideCamBlendTimer = 0f
    private val hideCamBlendDuration = 0.24f
    private var hideCamFromPos = Vec3(0f, 0f, 0f)
    private var pullStartPos = Vec3(0f, 0f, 0f)
    private var pullEndPos = Vec3(0f, 0f, 0f)
    private var catchStartPos = Vec3(0f, 0f, 0f)
    private var catchTargetPos = Vec3(0f, 0f, 0f)
    private var catchStartEyeHeight = 1.62f

    var trappedTimer = 0f
        private set
    private val maxTrapTimer = 5.5f
    val isTrappedInBearTrap: Boolean
        get() = trappedTimer > 0f
    val bearTrapEscapeProgress: Float
        get() = if (trappedTimer <= 0f) 1f else (1f - trappedTimer / maxTrapTimer).coerceIn(0f, 1f)

    var isWellCrankOpen = false
        private set
    private var wellCrankCreakCooldown = 0f

    private var haseebTrapDropTimer = 14f
    private val trapChokeSpots = arrayOf(
        Vec3(0.1f, 0.0f, 1.5f),     // Center Foyer Archway
        Vec3(-3.2f, 0.0f, 5.35f),   // Living Room Doorway
        Vec3(3.2f, 0.0f, 5.35f),    // Kitchen Doorway
        Vec3(0.0f, 0.0f, -7.8f),    // Backyard Door Interior
        Vec3(7.05f, 0.0f, 1.2f),    // Study Doorway
        Vec3(-3.2f, 0.0f, -3.45f),  // Bathroom Doorway
        Vec3(5.6f, 0.0f, -3.5f),    // Study Interior Path
        Vec3(1.2f, 0.0f, -13.6f),   // Backyard Path
        Vec3(-2.0f, 3.0f, -2.2f),   // Upper Stair Landing
        Vec3(1.8f, 3.0f, 3.6f),     // Upper Hallway Choke
        Vec3(0.0f, 3.0f, 8.2f),     // Upper South Hallway (clear of round table at z=6.0)
        Vec3(2.04f, -3.0f, -6.5f)   // Basement Stair Bottom
    )

    var isBalconyCutscene = false
        private set
    var balconyCutsceneTimer = 0f
        private set
    var balconyCutsceneCaption: String? = null
        private set
    var balconyBloodProgress = 0f
        private set
    var balconyBloodCenter = Vec3(0.08f, -0.126f, 18.50f)
        private set
    var balconyFadeToBlackAlpha = 0f
        private set
    private var balconyShovePlayed = false
    private var balconyImpactPlayed = false
    private var balconyGroanPlayed = false
    private var balconyTurnPlayed = false

    var knockoutFlashAlpha = 0f
        private set

    // Master Bedroom CRT TV + TAPE"haseeb's background" VHS tape sequence
    var tvPlaybackState = TvPlaybackState.IDLE
        private set
    var tvStateTimer = 0f
        private set
    var tvFadeToBlackAlpha = 0f
        private set
    var tvDestroyed = false
        private set
    var tvBlastProgress = 0f
        private set
    // Transient visual camera shake offsets applied during blast without altering player aim
    var cameraShakeYawDeg = 0f
        private set
    var cameraShakePitchDeg = 0f
        private set
    var cameraShakeRollDeg = 0f
        private set
    private var tvFadeInActive = false
    private var tvFadeInTimer = 0f
    private var tvBlastSoundPlayed = false

    val isTvSequenceBlockingGame: Boolean
        get() = tvPlaybackState == TvPlaybackState.STATIC_NOISE ||
            tvPlaybackState == TvPlaybackState.FADING_TO_VIDEO ||
            tvPlaybackState == TvPlaybackState.PLAYING_VIDEO ||
            tvPlaybackState == TvPlaybackState.FADING_FROM_VIDEO ||
            tvPlaybackState == TvPlaybackState.BLASTING

    fun onTvVideoFinished() {
        synchronized(lock) {
            if (tvPlaybackState != TvPlaybackState.PLAYING_VIDEO) return
            tvPlaybackState = TvPlaybackState.FADING_FROM_VIDEO
            tvStateTimer = 0f
            tvFadeInActive = true
            tvFadeInTimer = 0f
            tvFadeToBlackAlpha = 1f
            tvBlastProgress = 0f
            tvBlastSoundPlayed = false
            // Keep screen intact during fade-in; it only shatters when the blast erupts!
            tvDestroyed = false
            cameraShakeYawDeg = 0f
            cameraShakePitchDeg = 0f
            cameraShakeRollDeg = 0f
        }
    }

    var currentTarget: InteractTarget? = null
        private set

    @Volatile
    var moveInputX = 0f
    @Volatile
    var moveInputY = 0f
    @Volatile
    var flyVerticalInput = 0f

    @Volatile
    var modNoClip = false
        private set
    @Volatile
    var modFly = false
        private set
    @Volatile
    var modGhostMode = false
        private set
    @Volatile
    var modFreezeHaseeb = false
        private set
    @Volatile
    var modSpeedBoost = false
        private set
    @Volatile
    var modFullbright = false
        private set

    private var stepDistanceAcc = 0f
    private var playerVelX = 0f
    private var playerVelZ = 0f
    private var noiseSeq = 0L
    private var isEscaped = false
    private var raycastTimer = 0f
    private var propRng = kotlin.random.Random(System.currentTimeMillis())
    private val bumpCooldowns = HashMap<String, Float>()

    val haseebSnapshot: HaseebSnapshot
        get() = haseebController.snapshot

    val isChasedByHaseeb: Boolean
        get() = haseebController.snapshot.aiState == HaseebAiState.CHASING

    fun newGame(
        difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
        darkMode: Boolean = true,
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
            hideCamBlending = false
            hideCamBlendTimer = 0f
            isFlashlightOn = darkMode
            heldItem = null
            heldItemCharges = 0
            taserCooldownSec = 0f
            stunFlashAlpha = 0f
            toastMessage = null
            toastTimerSec = 0f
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
            isDay1PleaActive = false
            day1PleaSubtitle = null
            day1PleaPlayed = false
            day1PleaTimer = 0f
            day1PleaDurationSec = 2.95f
            day1PleaAudioCompleted = false
            day1PleaPendingAfterDrag = false
            day1PleaFinishedToSwing = false
            jumpscareCutTriggered = false
            audioEngine.resetHorrorEventState()
            trappedTimer = 0f
            isWellCrankOpen = false
            wellCrankCreakCooldown = 0f
            haseebTrapDropTimer = when (difficulty) {
                DifficultyLevel.HARD -> 8f
                DifficultyLevel.NORMAL -> 12f
                else -> 18f
            }
            isBalconyCutscene = false
            balconyCutsceneTimer = 0f
            balconyCutsceneCaption = null
            balconyBloodProgress = 0f
            balconyFadeToBlackAlpha = 0f
            balconyShovePlayed = false
            balconyImpactPlayed = false
            balconyGroanPlayed = false
            balconyTurnPlayed = false
            knockoutFlashAlpha = 0f
            tvPlaybackState = TvPlaybackState.IDLE
            tvStateTimer = 0f
            tvFadeToBlackAlpha = 0f
            tvDestroyed = false
            tvBlastProgress = 0f
            tvFadeInActive = false
            tvFadeInTimer = 0f
            tvBlastSoundPlayed = false
            cameraShakeYawDeg = 0f
            cameraShakePitchDeg = 0f
            cameraShakeRollDeg = 0f
            isEscaped = false
            stepDistanceAcc = 0f
            playerVelX = 0f
            playerVelZ = 0f
            raycastTimer = 0f
            flyVerticalInput = 0f
            modNoClip = false
            modFly = false
            modGhostMode = false
            modFreezeHaseeb = false
            modSpeedBoost = false
            modFullbright = false
            beginWakeUpAnimation()
            audioEngine.updateSpatialListener(
                pos = getEyePosition(),
                yawDeg = yawDeg,
                isOutdoors = playerPos.z < -8.0f || playerPos.z > 9.5f,
                lineOfSightFn = ::hasLineOfSight
            )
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
        isDay1PleaActive = false
        day1PleaSubtitle = null
        day1PleaTimer = 0f
        day1PleaAudioCompleted = false
        day1PleaPendingAfterDrag = false
        day1PleaFinishedToSwing = false
        jumpscareCutTriggered = false
        audioEngine.stopJumpscareScreamImmediate()
        audioEngine.stopForgivePleaImmediate()
        trappedTimer = 0f
        knockoutFlashAlpha = 0f
        toastMessage = null
        toastTimerSec = 0f
        noiseLevel = 0f
        beginWakeUpAnimation(playAudioImmediately = true)
        haseebController.onGameStarted(currentDay, difficulty)
        updateRaycastTarget()
    }

    private fun beginWakeUpAnimation(playAudioImmediately: Boolean = false) {
        isWakingUp = true
        wakeTimer = 0f
        wakeEyelidOpen = 0f
        eyeHeight = 0.92f
        cameraRollDeg = 22f
        pitchDeg = 20f
        wakeUpBedAudioPlayed = false
        if (playAudioImmediately) {
            audioEngine.playDayShowing()
        }
    }

    fun triggerWakeUpAudioAfterLoading() {
        synchronized(lock) {
            if (isWakingUp) {
                wakeTimer = 0f
                wakeEyelidOpen = 0f
                wakeUpBedAudioPlayed = false
                audioEngine.playDayShowing()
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
            if (playerMode == PlayerMode.CROUCHING) {
                if (!canStandUpAt(playerPos.x, playerPos.z, playerPos.y)) {
                    audioEngine.playUiClick()
                    return
                }
                playerMode = PlayerMode.STANDING
            } else {
                playerMode = PlayerMode.CROUCHING
            }
            audioEngine.playUiClick()
        }
    }

    private fun canStandUpAt(x: Float, z: Float, y: Float): Boolean {
        return !collidesAt(
            x = x,
            z = z,
            radius = 0.26f,
            bottomY = y + 1.06f,
            topY = y + 1.85f,
            includeCharacterBarriers = false
        )
    }

    fun toggleFlashlight() {
        if (isCollapsing || isBalconyCutscene || !darkMode) return
        isFlashlightOn = !isFlashlightOn
        audioEngine.playFlashlightClick()
    }

    fun setModNoClip(enabled: Boolean) {
        synchronized(lock) {
            modNoClip = enabled
            if (!enabled && !modFly) {
                playerPos = Vec3(playerPos.x, solveBestFloorBelow(playerPos.x, playerPos.z, playerPos.y), playerPos.z)
            }
        }
    }

    fun setModFly(enabled: Boolean) {
        synchronized(lock) {
            modFly = enabled
            flyVerticalInput = 0f
            if (enabled) {
                if (playerMode == PlayerMode.HIDING) {
                    activeHideSpot = null
                    playerMode = PlayerMode.STANDING
                    eyeHeight = 1.65f
                }
                trappedTimer = 0f
            } else {
                val landedY = solveBestFloorBelow(playerPos.x, playerPos.z, playerPos.y)
                playerPos = Vec3(playerPos.x, landedY, playerPos.z)
            }
        }
    }

    fun setModGhostMode(enabled: Boolean) {
        synchronized(lock) {
            modGhostMode = enabled
            if (enabled) {
                trappedTimer = 0f
            }
        }
    }

    fun setModFreezeHaseeb(enabled: Boolean) {
        synchronized(lock) {
            modFreezeHaseeb = enabled
        }
    }

    fun setModSpeedBoost(enabled: Boolean) {
        synchronized(lock) {
            modSpeedBoost = enabled
        }
    }

    fun setModFullbright(enabled: Boolean) {
        synchronized(lock) {
            modFullbright = enabled
        }
    }

    fun modSpawnItem(type: ItemType, equipInHand: Boolean) {
        synchronized(lock) {
            if (isCollapsing || isBalconyCutscene) return
            if (equipInHand) {
                val prev = heldItem
                if (prev != null) {
                    val prevCharges = heldItemCharges
                    val fwd = lookHorizontalVector()
                    val dropX = playerPos.x + fwd.x * 0.65f
                    val dropZ = playerPos.z + fwd.z * 0.65f
                    val dropY = solveProjectileSupportY(dropX, dropZ, playerPos.y + 0.6f)
                    val rest = prev.naturalSurfaceRestPose(dropY, yawDeg = yawDeg, inTightContainer = false)
                    world.items.add(
                        WorldItem(
                            id = "mod_drop_${prev.name}_${System.nanoTime()}",
                            type = prev,
                            position = Vec3(dropX, rest.offsetY, dropZ),
                            isCollected = false,
                            chargesRemaining = prevCharges,
                            restYawDeg = rest.yawDeg,
                            restPitchDeg = rest.pitchDeg,
                            restRollDeg = rest.rollDeg
                        )
                    )
                }
                heldItem = type
                heldItemCharges = type.maxCharges
                taserCooldownSec = 0f
                audioEngine.playPickupItem()
            } else {
                val fwd = lookHorizontalVector()
                val spawnX = playerPos.x + fwd.x * 1.15f
                val spawnZ = playerPos.z + fwd.z * 1.15f
                val supportY = solveProjectileSupportY(spawnX, spawnZ, playerPos.y + 0.9f)
                val rest = type.naturalSurfaceRestPose(
                    surfaceY = supportY,
                    yawDeg = ((yawDeg + 180f) % 360f),
                    inTightContainer = false
                )
                world.items.add(
                    WorldItem(
                        id = "mod_spawn_${type.name}_${System.nanoTime()}",
                        type = type,
                        position = Vec3(spawnX, rest.offsetY, spawnZ),
                        isCollected = false,
                        chargesRemaining = type.maxCharges,
                        restYawDeg = rest.yawDeg,
                        restPitchDeg = rest.pitchDeg,
                        restRollDeg = rest.rollDeg
                    )
                )
                audioEngine.playUiClick()
            }
            updateRaycastTarget()
        }
    }

    fun modTeleportTo(pos: Vec3, targetYawDeg: Float = yawDeg) {
        synchronized(lock) {
            if (playerMode == PlayerMode.HIDING) {
                activeHideSpot = null
                playerMode = PlayerMode.STANDING
                eyeHeight = 1.65f
            }
            isWakingUp = false
            wakeEyelidOpen = 1f
            isCollapsing = false
            collapseTimer = 0f
            trappedTimer = 0f
            playerVelX = 0f
            playerVelZ = 0f
            playerPos = pos
            yawDeg = ((targetYawDeg % 360f) + 360f) % 360f
            pitchDeg = -4f
            cameraRollDeg = 0f
            audioEngine.playUiClick()
            updateRaycastTarget()
        }
    }

    fun modStunHaseeb(durationSec: Float = 12f) {
        synchronized(lock) {
            haseebController.applyStun(durationSec, "Mod Menu")
            audioEngine.playUiClick()
        }
    }

    fun modUnlockAllEscapes() {
        synchronized(lock) {
            frontLocks = FrontExitLocks(
                padlockUnlocked = true,
                plankRemoved = true,
                powerRestored = true,
                alarmWireCut = true
            )
            backyardLocks = BackyardGateLocks(
                wrenchUnbolted = true,
                gateKeyUnlocked = true
            )
            for (door in world.doors) {
                if (door.lockType != DoorLockType.NONE) {
                    door.isUnlocked = true
                }
            }
            audioEngine.playUnlock()
            updateRaycastTarget()
        }
    }

    fun modOpenAllDoors() {
        synchronized(lock) {
            for (door in world.doors) {
                door.isUnlocked = true
                door.isOpen = true
                door.currentYawDeg = door.openYawDeg
            }
            for (cabinet in world.cabinets) {
                cabinet.isUnlocked = true
                cabinet.isOpen = true
                cabinet.currentYawDeg = cabinet.openYawDeg
            }
            for (drawer in world.drawers) {
                drawer.isOpen = true
                drawer.currentSlide = drawer.maxSlide
            }
            audioEngine.playDoorCreak(true)
            updateRaycastTarget()
        }
    }

    /** Immediately triggers Haseeb placing a bear trap (moves him into PLACING_TRAP at his current spot or nearby). */
    fun modTriggerHaseebTrap(): Boolean {
        synchronized(lock) {
            if (!difficulty.haseebPresent || isBalconyCutscene || isCollapsing) return false
            val hs = haseebController.snapshot
            val trapSpot = Vec3(hs.position.x, hs.position.y, hs.position.z)
            if (hs.aiState == HaseebAiState.PATROL || hs.aiState == HaseebAiState.INVESTIGATING_NOISE) {
                haseebController.startPlacingTrap(
                    durationSec = 2.0f,
                    targetPos = trapSpot
                ) {
                    world.bearTraps.add(
                        BearTrapEntity(
                            id = "trap_mod_${System.nanoTime()}",
                            pos = trapSpot,
                            setterGraceSec = 0f
                        )
                    )
                    audioEngine.playBearTrapDrop(
                        distance = trapSpot.horizontalDistTo(playerPos),
                        sourcePos = trapSpot
                    )
                }
            } else {
                // Force-spawn a trap right at Haseeb's feet if he is busy/frozen/stunned
                world.bearTraps.add(
                    BearTrapEntity(
                        id = "trap_mod_${System.nanoTime()}",
                        pos = trapSpot,
                        setterGraceSec = 0f
                    )
                )
                audioEngine.playBearTrapDrop(
                    distance = trapSpot.horizontalDistTo(playerPos),
                    sourcePos = trapSpot
                )
            }
            return true
        }
    }

    /** Immediately launches the Day 5 balcony throw cutscene from any day or room. */
    fun modTriggerBalconyThrow(onBalconyCutsceneStarted: () -> Unit) {
        synchronized(lock) {
            if (isBalconyCutscene) return
            currentDay = maxDays
            beginBalconyCutscene(onBalconyCutsceneStarted)
        }
    }

    /** Emits a loud noise lure at the player's location so Haseeb immediately heads toward them. */
    fun modCallHaseebToPlayer() {
        synchronized(lock) {
            emitNoise(playerPos, radius = 999f, intensity = 1.0f, label = "Mod Lure")
        }
    }

    /** Blinds Haseeb for 10 seconds with closed eyes (pepper spray effect). */
    fun modTriggerPepperSprayBlind() {
        synchronized(lock) {
            haseebController.applyStun(durationSec = 2.2f, sourceLabel = "Pepper Spray", isTaser = false)
            audioEngine.playPepperSpray()
        }
    }

    /** Electrocutes Haseeb into ragdoll death/fade state for the current difficulty's gone duration. */
    fun modTriggerTaserRagdoll() {
        synchronized(lock) {
            val goneSec = when (difficulty) {
                DifficultyLevel.EASY -> 60f
                DifficultyLevel.NORMAL -> 30f
                DifficultyLevel.HARD -> 15f
                DifficultyLevel.PRACTICE -> 60f
            }
            haseebController.applyStun(
                durationSec = 2.6f,
                sourceLabel = "Shock Taser",
                isTaser = true,
                goneDurationSec = goneSec
            )
            audioEngine.playTaserZap()
            val label = when (goneSec.toInt()) {
                60 -> "Haseeb is gone for 1 minute."
                30 -> "Haseeb is gone for 30 seconds."
                else -> "Haseeb is gone for ${goneSec.toInt()} seconds."
            }
            toastMessage = label
            toastTimerSec = 4.2f
        }
    }

    /** Forces a specific or random spatialized horror background audio event. */
    fun modTriggerAudioEvent(key: String = "random"): String? =
        audioEngine.playForcedBgEvent(key)

    /** Sets the current day (e.g. jump straight to Day 5). */
    fun modSkipToDay(day: Int) {
        synchronized(lock) {
            currentDay = day.coerceIn(1, maxDays)
            toastMessage = "Day $currentDay"
            toastTimerSec = 2.0f
            audioEngine.playUiClick()
        }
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
                        audioEngine.playLockedRattle()
                        return false
                    }
                    heldItemCharges--
                    audioEngine.playPepperSpray()
                    emitNoise(playerPos, radius = 5.5f, intensity = 0.42f, label = "Pepper Spray")
                    var hitHaseeb = false
                    if (hSnap.isActive &&
                        !hSnap.isRagdollDead &&
                        hSnap.aiState != HaseebAiState.DEAD_GONE &&
                        hSnap.aiState != HaseebAiState.BALCONY_THROW &&
                        hSnap.aiState != HaseebAiState.KNOCKING_OUT_PLAYER
                    ) {
                        val targetChest = Vec3(hSnap.position.x, hSnap.position.y + 1.25f, hSnap.position.z)
                        val toH = targetChest - eye
                        val dist = toH.length()
                        val forwardDot = (toH * (1f / maxOf(dist, 0.001f))).dot(dir)
                        if (dist <= 3.85f && forwardDot >= 0.45f && hasLineOfSight(eye, targetChest)) {
                            haseebController.applyStun(4.5f, "Pepper Spray", isTaser = false)
                            hitHaseeb = true
                        }
                    }
                    stunFlashAlpha = if (hitHaseeb) 0.52f else 0.24f
                    true
                }

                ItemType.SHOCK_TASER -> {
                    if (taserCooldownSec > 0f) {
                        audioEngine.playLockedRattle()
                        return false
                    }
                    taserCooldownSec = taserMaxCooldownSec
                    audioEngine.playTaserZap()
                    emitNoise(playerPos, radius = 7.5f, intensity = 0.58f, label = "Shock Taser")
                    var hitHaseeb = false
                    if (hSnap.isActive &&
                        !hSnap.isRagdollDead &&
                        hSnap.aiState != HaseebAiState.DEAD_GONE &&
                        hSnap.aiState != HaseebAiState.BALCONY_THROW &&
                        hSnap.aiState != HaseebAiState.KNOCKING_OUT_PLAYER
                    ) {
                        val targetChest = Vec3(hSnap.position.x, hSnap.position.y + 1.25f, hSnap.position.z)
                        val toH = targetChest - eye
                        val dist = toH.length()
                        val forwardDot = (toH * (1f / maxOf(dist, 0.001f))).dot(dir)
                        if (dist <= 5.5f && forwardDot >= 0.62f && hasLineOfSight(eye, targetChest)) {
                            val (goneSec, goneMsg) = when (difficulty) {
                                DifficultyLevel.EASY -> 60f to "Haseeb is gone for 1 minute."
                                DifficultyLevel.NORMAL -> 30f to "Haseeb is gone for 30 seconds."
                                DifficultyLevel.HARD -> 15f to "Haseeb is gone for 15 seconds."
                                DifficultyLevel.PRACTICE -> 30f to "Haseeb is gone for 30 seconds."
                            }
                            haseebController.applyStun(
                                durationSec = 2.6f,
                                sourceLabel = "Shock Taser",
                                isTaser = true,
                                goneDurationSec = goneSec
                            )
                            showToast(goneMsg, durationSec = 4.5f)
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
            if (isCollapsing || isBalconyCutscene || isTvSequenceBlockingGame) return false
            if (trappedTimer > 0f) {
                trappedTimer = (trappedTimer - 0.40f).coerceAtLeast(0f)
                if (trappedTimer <= 0f) {
                    beginReleasedTrapFadeOut()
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
                        val cid = target.item.containerId
                        val prevTargetSpec = target.item.type.physicsSpec()
                        val prevTargetTipped = abs(target.item.restPitchDeg) > 1f || abs(target.item.restRollDeg) > 1f
                        val containerSurfaceY = if (prevTargetTipped) {
                            target.item.position.y + prevTargetSpec.computeOrientedMinY(target.item.restPitchDeg, target.item.restRollDeg) - 0.002f
                        } else {
                            target.item.position.y - 0.002f
                        }
                        val surfaceY = if (cid == null) {
                            solveProjectileSupportY(target.item.position.x, target.item.position.z, target.item.position.y + 0.15f)
                        } else {
                            containerSurfaceY
                        }
                        val inTight = cid == "well_bucket" || (cid != null && cid.startsWith("drawer_"))
                        val swapRest = prev.naturalSurfaceRestPose(
                            surfaceY = surfaceY,
                            yawDeg = target.item.restYawDeg,
                            inTightContainer = inTight
                        )
                        world.items.add(
                            WorldItem(
                                id = "swapped_${prev.name}_${System.nanoTime()}",
                                type = prev,
                                position = Vec3(target.item.position.x, swapRest.offsetY, target.item.position.z),
                                isCollected = false,
                                containerId = cid,
                                chargesRemaining = prevCharges,
                                restYawDeg = swapRest.yawDeg,
                                restPitchDeg = swapRest.pitchDeg,
                                restRollDeg = swapRest.rollDeg
                            )
                        )
                        emitNoise(playerPos, radius = 14.0f, intensity = 0.85f, label = "Dropped ${prev.displayName}")
                    }
                    audioEngine.playPickupItem()
                }

                is InteractTarget.DoorTarget -> handleDoorInteract(target.door)

                is InteractTarget.DrawerTarget -> {
                    val drawer = target.drawer
                    drawer.isOpen = !drawer.isOpen
                    if (drawer.isOpen) drawersSearchedCount++
                    audioEngine.playDrawerSlide(drawer.isOpen)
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
                }

                is InteractTarget.HideTarget -> enterHiding(target.spot)

                is InteractTarget.BreakerTarget -> {
                    if (heldItem == ItemType.FUSE && !frontLocks.powerRestored) {
                        frontLocks = frontLocks.copy(powerRestored = true)
                        heldItem = null
                        heldItemCharges = 0
                        audioEngine.playShortCircuitSparks()
                        emitNoise(playerPos, radius = 7.5f, intensity = 0.6f, label = "Breaker Powered")
                        updateRaycastTarget()
                    } else if (!frontLocks.powerRestored) {
                        audioEngine.playLockedRattle()
                    }
                }

                is InteractTarget.AlarmWireTarget -> {
                    if (heldItem == ItemType.CUTTING_PLIERS && !frontLocks.alarmWireCut) {
                        frontLocks = frontLocks.copy(alarmWireCut = true)
                        audioEngine.playShortCircuitSparks()
                        emitNoise(playerPos, radius = 6.5f, intensity = 0.5f, label = "Alarm Wire")
                    } else if (!frontLocks.alarmWireCut) {
                        audioEngine.playLockedRattle()
                    }
                }

                is InteractTarget.WellTarget -> {
                    if (!world.well.isCranked) {
                        openWellCrank()
                    }
                }

                is InteractTarget.LockTarget -> handleLockInteract(target.lockId)

                is InteractTarget.TvTarget -> handleTvInteract()

                is InteractTarget.NoisePropTarget -> knockOverProp(target.prop)
            }
            updateRaycastTarget()
            return true
        }
    }

    private fun handleTvInteract() {
        when {
            tvDestroyed || tvPlaybackState == TvPlaybackState.DESTROYED -> {
                audioEngine.playLockedRattle(world.masterTv.anchor)
                showToast("Tape burned out", 2.2f)
            }
            tvPlaybackState != TvPlaybackState.IDLE -> Unit
            heldItem == ItemType.VHS_TAPE -> {
                heldItem = null
                heldItemCharges = 0
                tvPlaybackState = TvPlaybackState.STATIC_NOISE
                tvStateTimer = 0f
                tvFadeToBlackAlpha = 0f
                tvBlastProgress = 0f
                audioEngine.playTvTapeInsert(world.masterTv.vcrSlotCenter)
                audioEngine.playTvStaticBurst(durationSec = 1.95f)
            }
            else -> {
                audioEngine.playLockedRattle(world.masterTv.playButtonPos)
                showToast("No tape found", 2.6f)
            }
        }
    }

    private fun cosineEase(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return ((1.0 - cos(c * PI)) * 0.5).toFloat()
    }

    private fun stepTvSequence(dt: Float) {
        tvStateTimer += dt
        when (tvPlaybackState) {
            TvPlaybackState.STATIC_NOISE -> {
                cameraShakeYawDeg = 0f
                cameraShakePitchDeg = 0f
                cameraShakeRollDeg = 0f
                // Screen fills with animated static noise before smoothly fading into black
                if (tvStateTimer >= 1.35f) {
                    tvPlaybackState = TvPlaybackState.FADING_TO_VIDEO
                    tvStateTimer = 0f
                }
            }
            TvPlaybackState.FADING_TO_VIDEO -> {
                // Smooth 0.95s cosine fade to black + 0.25s quiet black settle hold before video starts
                val fadeDur = 0.95f
                val holdDur = 0.25f
                tvFadeToBlackAlpha = if (tvStateTimer < fadeDur) {
                    cosineEase(tvStateTimer / fadeDur)
                } else {
                    1f
                }
                if (tvStateTimer >= fadeDur + holdDur) {
                    tvPlaybackState = TvPlaybackState.PLAYING_VIDEO
                    tvStateTimer = 0f
                    tvFadeToBlackAlpha = 1f
                    moveInputX = 0f
                    moveInputY = 0f
                }
            }
            TvPlaybackState.PLAYING_VIDEO -> {
                tvFadeToBlackAlpha = 1f
                moveInputX = 0f
                moveInputY = 0f
                cameraShakeYawDeg = 0f
                cameraShakePitchDeg = 0f
                cameraShakeRollDeg = 0f
            }
            TvPlaybackState.FADING_FROM_VIDEO -> {
                // Brief 0.22s black settle hold after video audio ends, then smooth 0.95s cosine fade back in
                val holdDur = 0.22f
                val fadeDur = 0.95f
                tvFadeToBlackAlpha = if (tvStateTimer < holdDur) {
                    1f
                } else {
                    1f - cosineEase((tvStateTimer - holdDur) / fadeDur)
                }
                if (tvStateTimer >= holdDur + fadeDur) {
                    tvFadeToBlackAlpha = 0f
                    tvFadeInActive = false
                    tvPlaybackState = TvPlaybackState.BLASTING
                    tvStateTimer = 0f
                    tvBlastProgress = 0f
                    if (!tvBlastSoundPlayed) {
                        tvBlastSoundPlayed = true
                        audioEngine.playTvTapeBlast(world.masterTv.vcrSlotCenter)
                    }
                }
            }
            TvPlaybackState.BLASTING -> {
                val blastDuration = 1.65f
                val p = (tvStateTimer / blastDuration).coerceIn(0f, 1f)
                tvBlastProgress = p
                // First the blast erupts, then at peak impact the CRT glass cracks & TV becomes destroyed
                if (p >= 0.20f && !tvDestroyed) {
                    tvDestroyed = true
                }

                // Realistic damped multi-frequency trauma camera shake (yaw/pitch/roll) attenuated by distance
                val dx = playerPos.x - world.masterTv.anchor.x
                val dz = playerPos.z - world.masterTv.anchor.z
                val distSq = dx * dx + dz * dz
                val distAtten = (1f - (sqrt(distSq) / 9.5f)).coerceIn(0f, 1f)
                val trauma = if (p < 0.72f) {
                    val env = (1f - (p / 0.72f))
                    // Sharp initial shock jolt followed by heavy trembling decay
                    val punch = if (p < 0.08f) p / 0.08f else 1f
                    env * env * distAtten * punch
                } else {
                    0f
                }
                if (trauma > 0.001f) {
                    val t = tvStateTimer
                    val shakeWave1 = sin(t * 47.0f) * 0.65f + sin(t * 89.0f + 1.3f) * 0.35f
                    val shakeWave2 = cos(t * 53.0f + 0.7f) * 0.60f + sin(t * 97.0f + 2.1f) * 0.40f
                    val shakeWave3 = sin(t * 39.0f + 2.4f) * 0.70f + cos(t * 73.0f + 0.4f) * 0.30f
                    // Slight upward kick right on detonation
                    val initialKickPitch = if (p < 0.14f) (1f - p / 0.14f) * 2.4f * distAtten else 0f
                    cameraShakeYawDeg = shakeWave1 * 2.8f * trauma
                    cameraShakePitchDeg = shakeWave2 * 2.5f * trauma + initialKickPitch
                    cameraShakeRollDeg = shakeWave3 * 4.4f * trauma
                } else {
                    cameraShakeYawDeg = 0f
                    cameraShakePitchDeg = 0f
                    cameraShakeRollDeg = 0f
                }

                if (p >= 1f) {
                    tvPlaybackState = TvPlaybackState.DESTROYED
                    tvStateTimer = 0f
                    tvBlastProgress = 1f
                    tvDestroyed = true
                    cameraShakeYawDeg = 0f
                    cameraShakePitchDeg = 0f
                    cameraShakeRollDeg = 0f
                    cameraRollDeg = 0f
                }
            }
            TvPlaybackState.IDLE,
            TvPlaybackState.DESTROYED -> {
                cameraShakeYawDeg = 0f
                cameraShakePitchDeg = 0f
                cameraShakeRollDeg = 0f
            }
        }
    }

    private fun handleDoorInteract(door: DoorEntity) {
        when (door.lockType) {
            DoorLockType.NONE -> {
                door.isOpen = !door.isOpen
                if (door.isOpen) {
                    doorsOpenedCount++
                    audioEngine.playDoorCreak(true)
                }
            }

            DoorLockType.SAFE_DOOR -> {
                if (door.isUnlocked) {
                    door.isOpen = !door.isOpen
                    if (door.isOpen) audioEngine.playDoorCreak(true)
                } else if (heldItem == ItemType.SAFE_KEY) {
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
                            frontLocks = frontLocks.copy(padlockUnlocked = true)
                            audioEngine.playUnlock()
                            emitNoise(door.hingePos, radius = 7.0f, intensity = 0.55f, label = "Padlock")
                        }
                        ItemType.CROWBAR if !frontLocks.plankRemoved -> {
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
                            backyardLocks = backyardLocks.copy(wrenchUnbolted = true)
                            audioEngine.playUnlock()
                            emitNoise(door.hingePos, radius = 9.5f, intensity = 0.80f, label = "Gate Bolt")
                        }
                        ItemType.GATE_KEY if !backyardLocks.gateKeyUnlocked -> {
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
        hideCamFromPos = getEyePosition()
        hideCamBlendTimer = 0f
        hideCamBlending = true
        activeHideSpot = spot
        playerMode = PlayerMode.HIDING
        yawDeg = spot.hideLookYawDeg
        pitchDeg = 0f
        audioEngine.playHideToggle()
    }

    fun exitHiding() {
        synchronized(lock) {
            val spot = activeHideSpot ?: return
            hideCamFromPos = getEyePosition()
            hideCamBlendTimer = 0f
            hideCamBlending = true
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
        audioEngine.playNoiseClatter(label = prop.label, sourcePos = prop.pos)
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
            audioEngine.updateSpatialListener(
                pos = getEyePosition(),
                yawDeg = yawDeg,
                isOutdoors = playerPos.z < -8.0f || playerPos.z > 9.5f,
                lineOfSightFn = ::hasLineOfSight
            )
            if (isEscaped) {
                toastMessage = null
                toastTimerSec = 0f
                return
            }

            if (isBalconyCutscene) {
                toastMessage = null
                toastTimerSec = 0f
                stepBalconyCutscene(dt, onGameOver)
                return
            }

            if (tvPlaybackState != TvPlaybackState.IDLE && tvPlaybackState != TvPlaybackState.DESTROYED) {
                toastMessage = null
                toastTimerSec = 0f
                moveInputX = 0f
                moveInputY = 0f
                stepTvSequence(dt)
                return
            }

            if (isCollapsing) {
                toastMessage = null
                toastTimerSec = 0f
                collapseTimer += dt
                val dragOffset = if (wasPulledFromHiding) 0.42f else 0f
                val hPos = haseebController.snapshot.position
                val toH = hPos - playerPos
                val targetYaw = Math.toDegrees(atan2(-toH.x.toDouble(), -toH.z.toDouble())).toFloat()
                var diff = targetYaw - yawDeg
                while (diff > 180f) diff -= 360f
                while (diff < -180f) diff += 360f

                // After hiding pull-out finishes on Day 1, transition straight into eye-contact plea
                if (day1PleaPendingAfterDrag && collapseTimer >= dragOffset) {
                    day1PleaPendingAfterDrag = false
                    startDay1PleaSequence()
                }

                if (isDay1PleaActive) {
                    day1PleaTimer += dt
                    val grabT = (day1PleaTimer / 0.48f).coerceIn(0f, 1f)
                    val grabEase = grabT * grabT * (3f - 2f * grabT)
                    playerPos = Vec3(
                        catchStartPos.x + (catchTargetPos.x - catchStartPos.x) * grabEase,
                        catchStartPos.y + (catchTargetPos.y - catchStartPos.y) * grabEase,
                        catchStartPos.z + (catchTargetPos.z - catchStartPos.z) * grabEase
                    )
                    eyeHeight = catchStartEyeHeight + (1.62f - catchStartEyeHeight) * grabEase
                    val eyeToHaseebY = (hPos.y + 1.62f) - (playerPos.y + eyeHeight)
                    val horizDist = sqrt(toH.x * toH.x + toH.z * toH.z).coerceAtLeast(0.05f)
                    val targetPitch = Math.toDegrees(atan2(eyeToHaseebY.toDouble(), horizDist.toDouble())).toFloat().coerceIn(-35f, 35f)
                    yawDeg = (yawDeg + diff * (dt * (8f + grabEase * 10f)).coerceAtMost(1f) + 360f) % 360f
                    pitchDeg += (targetPitch - pitchDeg) * (dt * (8f + grabEase * 10f)).coerceAtMost(1f)
                    cameraRollDeg = sin(grabT * PI).toFloat() * 5.0f
                    knockoutFlashAlpha = 0f
                    haseebController.onTick(dt, playerPos, false, false) {}

                    val minPleaSec = 0.25f
                    val audioDone = day1PleaAudioCompleted && day1PleaTimer >= minPleaSec
                    val timedOut = day1PleaTimer >= day1PleaDurationSec + 0.35f
                    if (audioDone || timedOut) {
                        isDay1PleaActive = false
                        day1PleaSubtitle = null
                        day1PleaFinishedToSwing = true
                        collapseTimer = dragOffset
                        audioEngine.stopForgivePleaImmediate()
                        haseebController.releaseCatchStareToSwing()
                        audioEngine.playKnockoutCatch(sourcePos = hPos)
                    }
                    return
                }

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
                    // Phase 3: Collapse onto the hardwood floor & black out completely before day transition
                    else -> {
                        val elapsedP3 = (collapseTimer - dragOffset - 0.62f).coerceAtLeast(0f)
                        val fallT = (elapsedP3 / 0.85f).coerceIn(0f, 1f)
                        val smoothFall = fallT * fallT * (3f - 2f * fallT)
                        val blackT = ((elapsedP3 - 0.45f) / 0.55f).coerceIn(0f, 1f)
                        eyeHeight = 1.36f - smoothFall * 1.12f
                        cameraRollDeg = 36f + smoothFall * 36f
                        pitchDeg = -10f - smoothFall * 14f
                        knockoutFlashAlpha = maxOf(0.56f + fallT * 0.36f, 0.72f + blackT * 0.28f).coerceIn(0f, 1.0f)
                        if (!jumpscareCutTriggered && knockoutFlashAlpha >= 0.92f) {
                            jumpscareCutTriggered = true
                            audioEngine.stopJumpscareScreamImmediate()
                        }
                    }
                }

                haseebController.onTick(dt, playerPos, false, false) {}

                if (collapseTimer >= 2.05f + dragOffset) {
                    if (!jumpscareCutTriggered) {
                        jumpscareCutTriggered = true
                        audioEngine.stopJumpscareScreamImmediate()
                    }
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
            if (toastTimerSec > 0f) {
                toastTimerSec = (toastTimerSec - dt).coerceAtLeast(0f)
                if (toastTimerSec <= 0f) {
                    toastMessage = null
                }
            }
            noiseLevel = (noiseLevel - dt * 0.26f).coerceAtLeast(0f)
            if (hideCamBlending) {
                hideCamBlendTimer += dt
                if (hideCamBlendTimer >= hideCamBlendDuration) {
                    hideCamBlending = false
                }
            }

            if (isWakingUp) {
                val wakeDt = dtRaw.coerceIn(0.001f, 0.16f)
                wakeTimer += wakeDt
                if (wakeTimer >= 2.85f && !wakeUpBedAudioPlayed) {
                    wakeUpBedAudioPlayed = true
                    audioEngine.playWakeUpFromBed()
                }
                val revealElapsed = (wakeTimer - 2.85f).coerceAtLeast(0f)
                val standFrac = ((wakeTimer - 3.05f) / 1.66f).coerceIn(0f, 1f)
                val smooth = standFrac * standFrac * (3f - 2f * standFrac)
                val sway = sin(standFrac * PI * 2.0).toFloat() * (1f - standFrac)
                eyeHeight = 0.92f + smooth * (1.65f - 0.92f)
                cameraRollDeg = 22f * (1f - smooth) + sway * 4.5f
                pitchDeg = 20f * (1f - smooth) - sin(standFrac * PI).toFloat() * 5.0f
                yawDeg = (world.spawnYawDeg + sway * 9.0f + 360f) % 360f
                wakeEyelidOpen = when {
                    revealElapsed <= 0f -> 0f
                    revealElapsed < 0.34f -> {
                        val t = revealElapsed / 0.34f
                        t * t * (3f - 2f * t) * 0.44f
                    }
                    revealElapsed < 0.50f -> {
                        val t = (revealElapsed - 0.34f) / 0.16f
                        0.44f - t * 0.36f
                    }
                    revealElapsed < 0.94f -> {
                        val t = (revealElapsed - 0.50f) / 0.44f
                        val st = t * t * (3f - 2f * t)
                        0.08f + st * 0.70f
                    }
                    revealElapsed < 1.10f -> {
                        val t = (revealElapsed - 0.94f) / 0.16f
                        0.78f - t * 0.42f
                    }
                    revealElapsed < 1.68f -> {
                        val t = (revealElapsed - 1.10f) / 0.58f
                        val st = t * t * (3f - 2f * t)
                        0.36f + st * 0.64f
                    }
                    else -> 1f
                }.coerceIn(0f, 1f)
                if (wakeTimer >= 4.75f) {
                    isWakingUp = false
                    wakeEyelidOpen = 1f
                    cameraRollDeg = 0f
                    pitchDeg = 0f
                    yawDeg = world.spawnYawDeg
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
                if (modFly) {
                    trappedTimer = 0f
                    val speedMult = if (modSpeedBoost) 2.0f else 1.0f
                    val flySpeed = 4.9f * speedMult
                    val lookDir = getLookDirection()
                    val yawRad = Math.toRadians(yawDeg.toDouble())
                    val rx = cos(yawRad).toFloat()
                    val rz = (-sin(yawRad)).toFloat()

                    val wishX = rx * moveInputX + lookDir.x * moveInputY
                    val wishY = lookDir.y * moveInputY + flyVerticalInput
                    val wishZ = rz * moveInputX + lookDir.z * moveInputY
                    val horizLen = sqrt(wishX * wishX + wishZ * wishZ)
                    val horizScale = if (horizLen > 1f) 1f / horizLen else 1f
                    val dx = wishX * horizScale * flySpeed * dt
                    val dy = wishY.coerceIn(-1.25f, 1.25f) * flySpeed * dt
                    val dz = wishZ * horizScale * flySpeed * dt

                    if (modNoClip) {
                        val nextY = (playerPos.y + dy).coerceIn(-6.5f, 12.0f)
                        playerPos = Vec3(playerPos.x + dx, nextY, playerPos.z + dz)
                    } else {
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
                        val nextY = (playerPos.y + dy).coerceIn(-3.5f, 9.5f)
                        playerPos = Vec3(nextX, nextY, nextZ)
                    }
                    playerVelX = dx / dt
                    playerVelZ = dz / dt
                } else {
                    if (trappedTimer > 0f && !modGhostMode && !modNoClip) {
                        playerVelX = 0f
                        playerVelZ = 0f
                        trappedTimer = (trappedTimer - dt).coerceAtLeast(0f)
                        if (trappedTimer <= 0f) {
                            audioEngine.playUnlock()
                        }
                    } else {
                        trappedTimer = 0f
                        // Balanced horror pace (~0.72x slower): deliberate walking & tense adrenaline sprint
                        val speedMult = if (modSpeedBoost) 1.9f else 1.0f
                        val speed = when {
                            playerMode == PlayerMode.CROUCHING -> 1.35f
                            isChasedByHaseeb -> 3.25f
                            else -> 2.35f
                        } * speedMult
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
                                    if (!crouching && !modGhostMode) {
                                        val stepIntensity = if (isChasedByHaseeb) 0.62f else 0.42f
                                        emitNoise(playerPos, radius = if (isChasedByHaseeb) 6.0f else 4.2f, intensity = stepIntensity, label = "Movement")
                                    } else if (crouching && !modGhostMode) {
                                        // Faint visual meter feedback for crouch steps without alerting Haseeb
                                        noiseLevel = maxOf(noiseLevel, 0.14f)
                                    }
                                }
                            }
                        } else {
                            playerVelX = 0f
                            playerVelZ = 0f
                        }
                    }
                    if (!modNoClip && !modGhostMode) {
                        checkPropBumps(dt)
                    }
                }
            } else {
                playerVelX = 0f
                playerVelZ = 0f
            }

            stepThrownItems(dt)
            animateEntities(dt)

            if (!(isWakingUp && wakeTimer < 2.85f)) {
                // Haseeb sets bear traps himself at smart choke points (never affecting Haseeb)
                val maxTraps = when (difficulty) {
                    DifficultyLevel.HARD -> 5
                    DifficultyLevel.NORMAL -> 3
                    DifficultyLevel.EASY -> 2
                    else -> 0
                }
                if (!modFreezeHaseeb &&
                    haseebSnapshot.isActive &&
                    (haseebSnapshot.aiState == HaseebAiState.PATROL || haseebSnapshot.aiState == HaseebAiState.INVESTIGATING_NOISE) &&
                    maxTraps > 0 &&
                    world.bearTraps.size < maxTraps
                ) {
                    haseebTrapDropTimer -= dt
                    if (haseebTrapDropTimer <= 0f) {
                        val hp = haseebSnapshot.position
                        var matchedChoke: Vec3? = null
                        for (spot in trapChokeSpots) {
                            if (abs(spot.y - hp.y) < 0.45f &&
                                hp.horizontalDistTo(spot) < 1.65f &&
                                spot.horizontalDistTo(playerPos) > 3.2f
                            ) {
                                var tooClose = false
                                for (existing in world.bearTraps) {
                                    if (abs(existing.pos.y - spot.y) < 0.8f && existing.pos.horizontalDistTo(spot) < 2.5f) {
                                        tooClose = true
                                        break
                                    }
                                }
                                var blockedByProp = false
                                for (box in world.wallAndPropColliders) {
                                    if (spot.x in (box.minX - 0.30f)..(box.maxX + 0.30f) &&
                                        spot.z in (box.minZ - 0.30f)..(box.maxZ + 0.30f) &&
                                        box.overlapsY(spot.y + 0.05f, spot.y + 1.2f)
                                    ) {
                                        blockedByProp = true
                                        break
                                    }
                                }
                                if (!tooClose && !blockedByProp) {
                                    matchedChoke = spot
                                    break
                                }
                            }
                        }
                        if (matchedChoke != null) {
                            val trapSpot = matchedChoke
                            haseebTrapDropTimer = when (difficulty) {
                                DifficultyLevel.HARD -> 14f
                                DifficultyLevel.NORMAL -> 18f
                                else -> 24f
                            }
                            haseebController.startPlacingTrap(
                                durationSec = 2.0f,
                                targetPos = trapSpot
                            ) {
                                if (world.bearTraps.size < maxTraps) {
                                    world.bearTraps.add(
                                        BearTrapEntity(
                                            id = "trap_haseeb_${System.nanoTime()}",
                                            pos = trapSpot,
                                            setterGraceSec = 0f
                                        )
                                    )
                                    audioEngine.playBearTrapDrop(
                                        distance = trapSpot.horizontalDistTo(playerPos),
                                        sourcePos = trapSpot
                                    )
                                }
                            }
                        } else {
                            // Retry shortly when passing a choke point
                            haseebTrapDropTimer = 1.8f
                        }
                    }
                }

                if (!modFreezeHaseeb) {
                    haseebController.onTick(
                        dt = dt,
                        playerPos = playerPos,
                        isPlayerHidden = playerMode == PlayerMode.HIDING || modGhostMode,
                        isPlayerCrouching = playerMode == PlayerMode.CROUCHING
                    ) {
                        if (modGhostMode) return@onTick
                        // Stop ambient horror voices/noises immediately so catch audio never overlaps
                        audioEngine.stopAllAmbientHorrorAudio()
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
                            catchStartPos = playerPos
                            catchStartEyeHeight = eyeHeight
                            val hPos = haseebController.snapshot.position
                            val sep = playerPos - hPos
                            val dist = sep.horizontalDistTo(Vec3(0f, 0f, 0f))
                            val desiredDist = if (currentDay == 1 && !day1PleaPlayed) 1.18f else 1.05f
                            if (currentDay == 1 && !day1PleaPlayed) {
                                val hRad = Math.toRadians(haseebController.snapshot.yawDeg.toDouble())
                                val nx = if (dist > 0.05f) sep.x / dist else sin(hRad).toFloat()
                                val nz = if (dist > 0.05f) sep.z / dist else cos(hRad).toFloat()
                                val candX = hPos.x + nx * desiredDist
                                val candZ = hPos.z + nz * desiredDist
                                catchTargetPos = if (!collidesAt(candX, candZ, 0.30f, playerPos.y + 0.15f, playerPos.y + 1.75f)) {
                                    Vec3(candX, playerPos.y, candZ)
                                } else {
                                    playerPos
                                }
                            } else {
                                catchTargetPos = playerPos
                                if (dist < desiredDist - 0.06f && dist > 0.02f) {
                                    val push = (desiredDist - dist)
                                    moveWithCollision((sep.x / dist) * push, (sep.z / dist) * push)
                                }
                            }
                        }
                        trappedTimer = 0f
                        isWakingUp = false
                        wakeEyelidOpen = 1f
                        isCollapsing = true
                        collapseTimer = 0f
                        jumpscareCutTriggered = false
                        day1PleaFinishedToSwing = false
                        day1PleaPendingAfterDrag = false

                        if (currentDay == 1 && !day1PleaPlayed) {
                            day1PleaPlayed = true
                            haseebController.beginCatchStareHold()
                            if (wasPulledFromHiding) {
                                day1PleaPendingAfterDrag = true
                                knockoutFlashAlpha = 0.25f
                            } else {
                                startDay1PleaSequence()
                            }
                        } else {
                            knockoutFlashAlpha = 0.25f
                            val screamed = audioEngine.tryPlayJumpscareScream(currentDay)
                            if (!screamed) {
                                audioEngine.playKnockoutCatch(sourcePos = haseebController.snapshot.position)
                            }
                        }
                    }
                }
            }

            // Random horror voices & spatial bg events during calm active gameplay (rare, spaced out, never overlapping)
            val haseebDist = if (haseebSnapshot.isActive) {
                val dx = haseebSnapshot.position.x - playerPos.x
                val dy = haseebSnapshot.position.y - playerPos.y
                val dz = haseebSnapshot.position.z - playerPos.z
                kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
            } else {
                Float.POSITIVE_INFINITY
            }
            audioEngine.tickRandomHorrorVoices(
                dt = dt,
                canTrigger = !isWakingUp && !isCollapsing && !isBalconyCutscene && !isDay1PleaActive && !isChasedByHaseeb,
                haseebDistance = haseebDist
            )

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
                audioEngine.stopAllSpecialHorrorAudio()
                audioEngine.playUnlock()
                onEscaped()
            }
        }
    }

    private fun startDay1PleaSequence() {
        isDay1PleaActive = true
        day1PleaSubtitle = "YOU: Haseeb, please forgive me"
        day1PleaTimer = 0f
        day1PleaAudioCompleted = false
        knockoutFlashAlpha = 0f
        if (wasPulledFromHiding) {
            catchStartPos = playerPos
            catchStartEyeHeight = eyeHeight
            val hPos = haseebController.snapshot.position
            val sep = playerPos - hPos
            val dist = sep.horizontalDistTo(Vec3(0f, 0f, 0f)).coerceAtLeast(0.05f)
            val candX = hPos.x + (sep.x / dist) * 1.18f
            val candZ = hPos.z + (sep.z / dist) * 1.18f
            catchTargetPos = if (!collidesAt(candX, candZ, 0.30f, playerPos.y + 0.15f, playerPos.y + 1.75f)) {
                Vec3(candX, playerPos.y, candZ)
            } else playerPos
        }
        haseebController.beginCatchStareHold()
        val started = audioEngine.playDay1ForgivePlea {
            day1PleaAudioCompleted = true
        }
        day1PleaDurationSec = audioEngine.getForgivePleaDurationSec().coerceAtLeast(2.4f)
        if (!started) {
            day1PleaAudioCompleted = false
        }
    }

    private fun beginBalconyCutscene(onBalconyCutsceneStarted: () -> Unit) {
        isCollapsing = false
        isDay1PleaActive = false
        day1PleaSubtitle = null
        audioEngine.stopAllSpecialHorrorAudio()
        isBalconyCutscene = true
        balconyCutsceneTimer = 0f
        balconyBloodProgress = 0f
        // Directly underneath the player's body/head on the front yard ground (player lands at 0, -0.14, 18.60)
        balconyBloodCenter = Vec3(0.08f, -0.126f, 18.50f)
        balconyFadeToBlackAlpha = 0f
        balconyShovePlayed = false
        balconyImpactPlayed = false
        balconyGroanPlayed = false
        balconyTurnPlayed = false
        playerMode = PlayerMode.STANDING
        activeHideSpot = null
        heldItem = null
        playerPos = Vec3(0f, 3.0f, 11.78f)
        eyeHeight = 1.48f
        yawDeg = 0f
        pitchDeg = 2f
        cameraRollDeg = 0f
        hideCamBlending = false
        knockoutFlashAlpha = 0.98f
        balconyCutsceneCaption = "YOU: haseeb don't do it, don't do it"
        world.doors.find { it.id == "door_balcony" }?.let {
            it.isOpen = true
            it.currentYawDeg = it.openYawDeg
        }
        haseebController.setBalconyCutscenePose(
            pos = Vec3(0f, 3.0f, 10.95f),
            yawDeg = 0f,
            armThrowDeg = -76f,
            bodyLeanDeg = 16f,
            headPitchDeg = 6f,
            walkCycle = 0f,
            poseMode = 0
        )
        audioEngine.playBalconyBegging()
        onBalconyCutsceneStarted()
    }

    private fun smoothStep01(v: Float): Float {
        val c = v.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private fun stepBalconyCutscene(dt: Float, onGameOver: () -> Unit) {
        balconyCutsceneTimer += dt
        val t = balconyCutsceneTimer
        when {
            // Phase 1 (0.0 -> 2.85s): Brutal struggle at the balcony railing — player begs Haseeb
            t < 2.85f -> {
                val fadeIn = smoothStep01(t / 0.36f)
                knockoutFlashAlpha = (0.98f * (1f - fadeIn)).coerceIn(0f, 0.98f)
                balconyFadeToBlackAlpha = 0f
                val p = (t / 2.85f).coerceIn(0f, 1f)
                // Escalating violent resistance bursts
                val burst = 0.55f + 0.45f * sin(t * 7.8f)
                val struggleYaw = sin(t * 16.5f) * 11.5f * burst + sin(t * 27.0f) * 3.8f
                val strugglePitch = 2f + sin(t * 13.0f) * 6.5f + p * 4f
                val struggleRoll = sin(t * 14.2f) * 9.5f * burst
                val tugZ = 11.78f + sin(t * 9.4f) * 0.08f + p * 0.16f
                playerPos = Vec3(sin(t * 12.1f) * 0.06f, 3.0f, tugZ)
                eyeHeight = 1.48f - abs(sin(t * 10.5f)) * 0.06f
                yawDeg = struggleYaw
                pitchDeg = strugglePitch
                cameraRollDeg = struggleRoll

                val hz = 10.95f + p * 0.30f + sin(t * 9.4f) * 0.05f
                val armAngle = -78f + sin(t * 15.0f) * 10f
                haseebController.setBalconyCutscenePose(
                    pos = Vec3(0f, 3.0f, hz),
                    yawDeg = sin(t * 12.0f) * 4.5f,
                    armThrowDeg = armAngle,
                    bodyLeanDeg = 18f + sin(t * 8.5f) * 5f,
                    headPitchDeg = 8f,
                    walkCycle = t * 5.2f,
                    poseMode = 0
                )
                balconyCutsceneCaption = "YOU: haseeb don't do it, don't do it"
            }

            // Phase 2 (2.85 -> 3.45s): Violent lunge & forceful shove over the railing
            t < 3.45f -> {
                if (!balconyShovePlayed) {
                    balconyShovePlayed = true
                    audioEngine.playKnockoutCatch()
                    balconyCutsceneCaption = null
                }
                val s = ((t - 2.85f) / 0.60f).coerceIn(0f, 1f)
                val se = smoothStep01(s)
                val hz = 11.25f + se * 0.72f
                haseebController.setBalconyCutscenePose(
                    pos = Vec3(0f, 3.0f, hz),
                    yawDeg = 0f,
                    armThrowDeg = -84f - se * 38f,
                    bodyLeanDeg = 20f + se * 20f,
                    headPitchDeg = 10f + se * 18f,
                    walkCycle = 0f,
                    poseMode = 1
                )
                // Player violently launched up and over the 4.04m balcony railing
                playerPos = Vec3(sin(s * PI).toFloat() * 0.14f, 3.0f, 11.94f + se * 0.88f)
                eyeHeight = 1.48f + sin(s * PI * 0.72).toFloat() * 0.78f
                yawDeg = sin(s * 22f) * 8f * (1f - s)
                pitchDeg = 4f - sin(s * PI).toFloat() * 16f
                cameraRollDeg = -sin(s * PI * 1.1).toFloat() * 24f
                knockoutFlashAlpha = (0.42f * (1f - s * 0.78f)).coerceIn(0f, 0.42f)
            }

            // Phase 3 (3.45 -> 4.65s): Brutal fall straight out looking back up at Haseeb
            t < 4.65f -> {
                val f = ((t - 3.45f) / 1.20f).coerceIn(0f, 1f)
                val gravity = f * f
                val zEase = 1f - (1f - f) * (1f - f) * 0.25f
                val eyeWorldY = 5.14f - gravity * 4.88f // 5.14 -> 0.26 (ground -0.14 + 0.40)
                val pz = 12.82f + (f * 0.78f + zEase * 0.22f) * 5.78f // -> 18.60f
                playerPos = Vec3(sin(f * PI).toFloat() * 0.18f, eyeWorldY - 0.40f, pz)
                eyeHeight = 0.40f
                yawDeg = sin(f * PI * 1.6).toFloat() * 7.5f * (1f - f)
                pitchDeg = -8f + smoothStep01(f) * 41f // whips upward toward +33 deg looking right at Haseeb
                cameraRollDeg = -sin(f * PI * 1.75).toFloat() * 28f * (1f - f * 0.55f)
                knockoutFlashAlpha = (0.14f * (1f - f)).coerceIn(0f, 0.14f)

                val peerEase = smoothStep01(f / 0.55f)
                haseebController.setBalconyCutscenePose(
                    pos = Vec3(0f, 3.0f, 11.97f + peerEase * 0.11f),
                    yawDeg = 0f,
                    armThrowDeg = -112f + peerEase * 44f,
                    bodyLeanDeg = 36f - peerEase * 10f,
                    headPitchDeg = 28f + peerEase * 8f,
                    walkCycle = 0f,
                    poseMode = 2
                )
            }

            // Phase 4 (4.65 -> 6.35s): Slam impact — bone fracture crunch, lying broken looking up at Haseeb
            t < 6.35f -> {
                if (!balconyImpactPlayed) {
                    balconyImpactPlayed = true
                    audioEngine.playBoneFracture()
                }
                val ip = (t - 4.65f).coerceAtLeast(0f)
                val bounce = kotlin.math.exp(-ip * 8.5f) * sin(ip * 28f)
                val impactFlash = kotlin.math.exp(-ip * 4.4f) * 0.72f
                val breathe = sin(ip * 3.1f) * 0.012f
                // Begin oozing blood right underneath us slightly before our head rolls to look down
                if (t >= 5.95f) {
                    balconyBloodProgress = ((t - 5.95f) / 3.40f).coerceIn(0f, 1f) * 0.25f
                }
                playerPos = Vec3(0f, -0.14f, 18.60f)
                eyeHeight = 0.40f + breathe + abs(bounce) * 0.07f
                yawDeg = bounce * 4.5f
                pitchDeg = 33.2f + bounce * 6.5f
                cameraRollDeg = bounce * 11f + smoothStep01(ip / 1.7f) * 4f
                knockoutFlashAlpha = (impactFlash + 0.08f).coerceIn(0f, 0.78f)
                balconyFadeToBlackAlpha = 0f

                haseebController.setBalconyCutscenePose(
                    pos = Vec3(0f, 3.0f, 12.08f),
                    yawDeg = 0f,
                    armThrowDeg = -68f,
                    bodyLeanDeg = 26f + sin(ip * 1.8f) * 1.6f,
                    headPitchDeg = 36f,
                    walkCycle = 0f,
                    poseMode = 2
                )
            }

            // Phase 5 (6.35 -> 10.05s): Head tilts right & down — YOUR blood pools directly underneath you, then groan
            t < 10.05f -> {
                val turnT = smoothStep01((t - 6.35f) / 0.90f)
                val pulse = (0.5f + 0.5f * sin((t - 6.35f) * 4.6f)).let { it * it }
                val rawPool = ((t - 5.95f) / 3.85f).coerceIn(0f, 1f)
                // Viscous spreading curve oozing straight out from underneath our own body
                balconyBloodProgress = 1f - (1f - rawPool) * (1f - rawPool) * (1f - rawPool * 0.35f)
                if (t >= 7.25f && !balconyGroanPlayed) {
                    balconyGroanPlayed = true
                    audioEngine.playBalconyGroan()
                }
                playerPos = Vec3(0f, -0.14f, 18.60f)
                eyeHeight = 0.40f + sin(t * 2.6f) * 0.010f
                // Look sharply right & down directly at the blood spreading out beneath us
                yawDeg = -28.0f * turnT
                pitchDeg = 33.2f + (-34.0f - 33.2f) * turnT
                cameraRollDeg = 4f + 58f * turnT // tilts head cleanly to the right side (+62 deg)
                knockoutFlashAlpha = (0.08f + pulse * 0.14f).coerceIn(0f, 0.24f)
                balconyFadeToBlackAlpha = 0f

                haseebController.setBalconyCutscenePose(
                    pos = Vec3(0f, 3.0f, 12.08f),
                    yawDeg = 0f,
                    armThrowDeg = -68f,
                    bodyLeanDeg = 26f,
                    headPitchDeg = 36f,
                    walkCycle = 0f,
                    poseMode = 2
                )
            }

            // Phase 6 (10.05 -> 12.75s): Look weakly back up — Haseeb turns coldly and walks back inside
            t < 12.75f -> {
                balconyBloodProgress = 1.0f
                val lookUpT = smoothStep01((t - 10.05f) / 0.85f)
                val pulse = (0.5f + 0.5f * sin(t * 3.8f)).let { it * it }
                playerPos = Vec3(0f, -0.14f, 18.60f)
                eyeHeight = 0.38f + sin(t * 2.0f) * 0.008f
                yawDeg = -28.0f * (1f - lookUpT)
                pitchDeg = -34.0f + (33.0f - (-34.0f)) * lookUpT
                cameraRollDeg = 62f + (8f - 62f) * lookUpT
                knockoutFlashAlpha = (0.10f + pulse * 0.10f).coerceIn(0f, 0.22f)
                balconyFadeToBlackAlpha = 0f

                if (t < 10.75f) {
                    val tp = smoothStep01((t - 10.25f) / 0.50f)
                    haseebController.setBalconyCutscenePose(
                        pos = Vec3(0f, 3.0f, 12.08f),
                        yawDeg = tp * 180f,
                        armThrowDeg = -68f + tp * 68f,
                        bodyLeanDeg = 26f * (1f - tp) + 5f * tp,
                        headPitchDeg = 36f * (1f - tp),
                        walkCycle = tp * 1.4f,
                        poseMode = if (tp > 0.45f) 3 else 2
                    )
                } else {
                    if (!balconyTurnPlayed) {
                        balconyTurnPlayed = true
                        audioEngine.playHaseebDisappointed()
                    }
                    val wp = ((t - 10.75f) / 2.00f).coerceIn(0f, 1f)
                    val walkZ = 12.08f - wp * 3.55f // walks calmly right back through door_balcony (z=9.5) into dark house
                    haseebController.setBalconyCutscenePose(
                        pos = Vec3(0f, 3.0f, walkZ),
                        yawDeg = 180f,
                        armThrowDeg = 0f,
                        bodyLeanDeg = 5f,
                        headPitchDeg = 0f,
                        walkCycle = wp * 13.5f,
                        poseMode = 3
                    )
                }
            }

            // Phase 7 (12.75 -> 14.20s): Vision smoothly fades to pure black before Game Over screen
            else -> {
                balconyBloodProgress = 1.0f
                val fadeT = smoothStep01((t - 12.75f) / 1.35f)
                val wp = ((t - 10.75f) / 2.50f).coerceIn(0f, 1f)
                haseebController.setBalconyCutscenePose(
                    pos = Vec3(0f, 3.0f, 12.08f - wp * 3.90f),
                    yawDeg = 180f,
                    armThrowDeg = 0f,
                    bodyLeanDeg = 5f,
                    headPitchDeg = 0f,
                    walkCycle = wp * 16.5f,
                    poseMode = 3
                )
                pitchDeg = 33.0f - fadeT * 24f
                cameraRollDeg = 8f + fadeT * 18f
                knockoutFlashAlpha = (0.12f * (1f - fadeT)).coerceIn(0f, 0.12f)
                balconyFadeToBlackAlpha = fadeT
                if (t >= 14.20f) {
                    isBalconyCutscene = false
                    balconyFadeToBlackAlpha = 1.0f
                    knockoutFlashAlpha = 0f
                    onGameOver()
                }
            }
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
        if (modNoClip) {
            val nextX = playerPos.x + dx
            val nextZ = playerPos.z + dz
            val nextY = solveFloorY(nextX, nextZ, playerPos.y)
            playerPos = Vec3(nextX, nextY, nextZ)
            return
        }
        val radius = 0.34f
        val bodyHeightOffset = if (playerMode == PlayerMode.CROUCHING) 1.05f else 1.85f
        val bodyBottom = playerPos.y + 0.15f
        val bodyTop = playerPos.y + bodyHeightOffset

        var nextX = playerPos.x + dx
        var nextZ = playerPos.z

        if (collidesAt(nextX, nextZ, radius, bodyBottom, bodyTop)) {
            nextX = playerPos.x
        } else {
            val probeYx = solveFloorY(nextX, nextZ, playerPos.y)
            if (probeYx > playerPos.y + 0.05f && collidesAt(nextX, nextZ, radius * 0.85f, probeYx + 0.20f, probeYx + bodyHeightOffset)) {
                nextX = playerPos.x
            }
        }
        nextZ = playerPos.z + dz
        if (collidesAt(nextX, nextZ, radius, bodyBottom, bodyTop)) {
            nextZ = playerPos.z
        } else {
            val probeYz = solveFloorY(nextX, nextZ, playerPos.y)
            if (probeYz > playerPos.y + 0.05f && collidesAt(nextX, nextZ, radius * 0.85f, probeYz + 0.20f, probeYz + bodyHeightOffset)) {
                nextZ = playerPos.z
            }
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

    private fun solveBestFloorBelow(x: Float, z: Float, currentY: Float): Float {
        var bestY = -100f
        for (ramp in world.stairRamps) {
            if (ramp.containsXZ(x, z)) {
                val ry = ramp.heightAtZ(z)
                if (ry <= currentY + 0.6f && ry > bestY) {
                    bestY = ry
                }
            }
        }
        for (floor in world.floorSupports) {
            if (floor.containsXZ(x, z) && floor.surfaceY <= currentY + 0.6f && floor.surfaceY > bestY) {
                bestY = floor.surfaceY
            }
        }
        if (BackyardTerrain.isInsideBackyardWalkArea(x, z) && !BackyardTerrain.isInsideShed(x, z)) {
            val ty = BackyardTerrain.heightAt(x, z)
            if (ty <= currentY + 0.6f && ty > bestY) {
                bestY = ty
            }
        }
        return if (bestY > -90f) bestY else solveFloorY(x, z, currentY)
    }

    private fun tickBearTraps(dt: Float) {
        val iter = world.bearTraps.iterator()
        while (iter.hasNext()) {
            val trap = iter.next()
            if (trap.fadeOutTimer >= 0f) {
                trap.fadeOutTimer -= dt
                if (trap.fadeOutTimer <= 0f) {
                    iter.remove()
                }
                continue
            }
            if (trap.setterGraceSec > 0f) {
                trap.setterGraceSec = (trap.setterGraceSec - dt).coerceAtLeast(0f)
            }
            if (!trap.isTriggered) {
                // Bear traps affect ONLY the player — never Haseeb
                if (!modGhostMode &&
                    !modFly &&
                    !modNoClip &&
                    playerMode != PlayerMode.HIDING &&
                    trappedTimer <= 0f &&
                    abs(trap.pos.y - playerPos.y) < 0.65f &&
                    playerPos.horizontalDistTo(trap.pos) < 0.46f
                ) {
                    trap.isTriggered = true
                    trap.trappedTarget = BearTrapTarget.PLAYER
                    trap.rearmCooldown = 0f
                    trappedTimer = maxTrapTimer
                    audioEngine.playBearTrapSnap()
                    emitNoise(trap.pos, radius = 15.5f, intensity = 0.99f, label = "Bear Trap")
                    continue
                }
            } else if (trap.trappedTarget == BearTrapTarget.PLAYER && trappedTimer <= 0f) {
                // Player just broke free — start 3-second fade-out
                trap.fadeOutTimer = BearTrapEntity.FADE_OUT_DURATION_SEC
                trap.trappedTarget = BearTrapTarget.NONE
            }
        }
    }

    private fun beginReleasedTrapFadeOut() {
        for (trap in world.bearTraps) {
            if (trap.isTriggered && trap.trappedTarget == BearTrapTarget.PLAYER && trap.fadeOutTimer < 0f) {
                trap.fadeOutTimer = BearTrapEntity.FADE_OUT_DURATION_SEC
                trap.trappedTarget = BearTrapTarget.NONE
            }
        }
    }

    fun openWellCrank() {
        synchronized(lock) {
            if (!world.well.isCranked && !isCollapsing && !isBalconyCutscene) {
                isWellCrankOpen = true
            }
        }
    }

    fun closeWellCrank() {
        synchronized(lock) {
            isWellCrankOpen = false
        }
    }

    fun crankWellDelta(progressDelta: Float): Float {
        synchronized(lock) {
            if (world.well.isCranked || progressDelta <= 0f) return world.well.crankProgress
            val prev = world.well.crankProgress
            val rawNext = (prev + progressDelta).coerceIn(0f, 1f)
            val next = if (rawNext >= 0.995f) 1f else rawNext
            world.well.crankProgress = next
            wellCrankCreakCooldown -= progressDelta
            if (wellCrankCreakCooldown <= 0f && next < 1f) {
                wellCrankCreakCooldown = 0.24f
                audioEngine.playWellCrankTick()
                emitNoise(world.well.bucketItemSpot, radius = 8.5f, intensity = 0.56f, label = "Well")
            }
            if (next >= 1f) {
                world.well.isCranked = true
                isWellCrankOpen = false
                audioEngine.playUnlock(world.well.bucketItemSpot)
                emitNoise(world.well.bucketItemSpot, radius = 9.0f, intensity = 0.68f, label = "Well")
            }
            return next
        }
    }

    private fun handleLockInteract(lockId: EscapeLockId) {
        when (lockId) {
            EscapeLockId.FRONT_PADLOCK -> {
                if (heldItem == ItemType.PADLOCK_KEY && !frontLocks.padlockUnlocked) {
                    frontLocks = frontLocks.copy(padlockUnlocked = true)
                    audioEngine.playUnlock()
                    emitNoise(Vec3(0.52f, 0.92f, 9.28f), radius = 7.0f, intensity = 0.55f, label = "Padlock")
                } else if (!frontLocks.padlockUnlocked) {
                    audioEngine.playLockedRattle()
                }
            }
            EscapeLockId.FRONT_PLANK -> {
                if (heldItem == ItemType.CROWBAR && !frontLocks.plankRemoved) {
                    frontLocks = frontLocks.copy(plankRemoved = true)
                    audioEngine.playUnlock()
                    emitNoise(Vec3(0f, 1.25f, 9.32f), radius = 11.0f, intensity = 0.9f, label = "Wooden Plank")
                } else if (!frontLocks.plankRemoved) {
                    audioEngine.playLockedRattle()
                }
            }
            EscapeLockId.FRONT_KEYPAD -> {
                if (heldItem == ItemType.FUSE && !frontLocks.powerRestored) {
                    frontLocks = frontLocks.copy(powerRestored = true)
                    heldItem = null
                    heldItemCharges = 0
                    audioEngine.playShortCircuitSparks()
                    emitNoise(world.keypadAnchor, radius = 7.5f, intensity = 0.6f, label = "Keypad")
                    updateRaycastTarget()
                } else if (!frontLocks.powerRestored) {
                    audioEngine.playLockedRattle()
                }
            }
            EscapeLockId.BACKYARD_LATCH -> {
                if (heldItem == ItemType.WRENCH && !backyardLocks.wrenchUnbolted) {
                    backyardLocks = backyardLocks.copy(wrenchUnbolted = true)
                    audioEngine.playUnlock()
                    emitNoise(world.backyardGateAnchor, radius = 9.5f, intensity = 0.80f, label = "Steel Latch")
                } else if (!backyardLocks.wrenchUnbolted) {
                    audioEngine.playLockedRattle()
                }
            }
            EscapeLockId.BACKYARD_PADLOCK -> {
                if (heldItem == ItemType.GATE_KEY && !backyardLocks.gateKeyUnlocked) {
                    backyardLocks = backyardLocks.copy(gateKeyUnlocked = true)
                    audioEngine.playUnlock()
                    emitNoise(world.backyardGateAnchor, radius = 6.5f, intensity = 0.50f, label = "Gate Padlock")
                } else if (!backyardLocks.gateKeyUnlocked) {
                    audioEngine.playLockedRattle()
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
        for (rug in world.rugTops) {
            if (rug.containsXZ(x, z) && rug.surfaceY <= curY + 0.25f && rug.surfaceY > bestY) {
                bestY = rug.surfaceY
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
            curY >= -0.5f
        ) {
            val centerTerrainY = BackyardTerrain.heightAt(x, z)
            var terrainY = centerTerrainY
            for ((ox, oz) in listOf(-0.12f to 0f, 0.12f to 0f, 0f to -0.12f, 0f to 0.12f)) {
                val sampleH = BackyardTerrain.heightAt(x + ox, z + oz)
                if (sampleH > terrainY && sampleH - centerTerrainY < 0.08f) {
                    terrainY = sampleH
                }
            }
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
                    val bouncePos = Vec3(nextX, nextY, nextZ)
                    audioEngine.playDropItem(item.type, lightImpact = true, sourcePos = bouncePos)
                    emitNoise(bouncePos, radius = 7.5f, intensity = 0.65f, label = "Ricochet")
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
                val airborneMinY = supportY + maxOf(
                    spec.restContactRadius,
                    -spec.computeOrientedMinY(item.pitchDeg, item.rollDeg) + 0.003f
                )
                val timedOut = item.ageSec > 2.25f

                if (!item.isGroundedRolling) {
                    val horizSq = vx * vx + vz * vz
                    val travelYaw = if (horizSq > 0.02f) {
                        (Math.toDegrees(atan2(vx.toDouble(), vz.toDouble())).toFloat() + 360f) % 360f
                    } else {
                        item.yawDeg
                    }
                    if (spec.staysFlat) {
                        val flightPitch = (-vy * 3.5f).coerceIn(-18f, 18f)
                        item.yawDeg = stepAngleToward(item.yawDeg, travelYaw, subDt * 240f)
                        item.pitchDeg = stepAngleToward(item.pitchDeg, flightPitch, subDt * 200f)
                        item.rollDeg = stepAngleToward(item.rollDeg, 0f, subDt * 200f)
                    } else {
                        val targetYaw = if (spec.rolliness > 0.35f && spec.tippedPitchDeg != 0f) {
                            (travelYaw + 90f) % 360f
                        } else {
                            travelYaw
                        }
                        val targetPitch = spec.tippedPitchDeg * item.sideSign
                        val targetRoll = spec.tippedRollDeg * item.sideSign
                        item.yawDeg = stepAngleToward(item.yawDeg, targetYaw, subDt * 340f)
                        item.pitchDeg = stepAngleToward(item.pitchDeg, targetPitch, subDt * 380f)
                        item.rollDeg = stepAngleToward(item.rollDeg, targetRoll, subDt * 320f)
                        if (spec.rolliness > 0.35f) {
                            item.barrelSpinDeg = ((item.barrelSpinDeg + subDt * 220f * item.sideSign) % 360f + 360f) % 360f
                        }
                    }

                    if ((nextY <= airborneMinY && vy <= 0f) || timedOut) {
                        val hitFloorPos = Vec3(nextX, airborneMinY, nextZ)
                        if (!item.bounced) {
                            item.bounced = true
                            audioEngine.playDropItem(item.type, lightImpact = false, sourcePos = hitFloorPos)
                            emitNoise(
                                hitFloorPos,
                                radius = if (item.type.isDecorProp) 14.5f else 13.0f,
                                intensity = if (item.type.isDecorProp) 0.96f else 0.92f,
                                label = "Thrown ${item.type.displayName}"
                            )
                        }

                        val bounceVy = (-vy * spec.bounciness).coerceAtMost(2.5f)
                        if (!timedOut && bounceVy > 0.80f && item.bounceCount < 3) {
                            item.bounceCount++
                            nextY = airborneMinY + 0.005f
                            vy = bounceVy
                            val horizKeep = 0.58f + spec.rolliness * 0.24f
                            vx *= horizKeep
                            vz *= horizKeep
                            if (item.bounceCount == 1 && !item.type.isDecorProp) {
                                audioEngine.playDropItem(item.type, lightImpact = true, sourcePos = hitFloorPos)
                            }
                        } else {
                            // Transition to smooth grounded rolling / sliding
                            item.isGroundedRolling = true
                            nextY = floorCenterY
                            vy = 0f
                            val horizRetention = 0.62f + spec.rolliness * 0.28f
                            vx *= horizRetention
                            vz *= horizRetention
                            val targetPitch = if (spec.staysFlat) 0f else spec.tippedPitchDeg * item.sideSign
                            val targetRoll = if (spec.staysFlat) 0f else spec.tippedRollDeg * item.sideSign
                            item.pitchDeg = stepAngleToward(item.pitchDeg, targetPitch, 55f)
                            item.rollDeg = stepAngleToward(item.rollDeg, targetRoll, 55f)
                            if (!spec.staysFlat && spec.rolliness > 0.35f && spec.tippedPitchDeg != 0f) {
                                val landYaw = if (horizSq > 0.002f) (travelYaw + 90f) % 360f else item.yawDeg
                                item.yawDeg = stepAngleToward(item.yawDeg, landYaw, 95f)
                            } else if (spec.staysFlat || spec.rolliness <= 0.35f) {
                                item.barrelSpinDeg = 0f
                            }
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
                        val targetPitch = if (spec.staysFlat) 0f else spec.tippedPitchDeg * item.sideSign
                        val targetRoll = if (spec.staysFlat) 0f else spec.tippedRollDeg * item.sideSign
                        item.pitchDeg = stepAngleToward(item.pitchDeg, targetPitch, subDt * 640f)
                        item.rollDeg = stepAngleToward(item.rollDeg, targetRoll, subDt * 640f)

                        val horizSpeedBefore = sqrt(vx * vx + vz * vz)
                        if (horizSpeedBefore > 0.001f) {
                            val stepDist = horizSpeedBefore * subDt
                            val travelYaw = (Math.toDegrees(atan2(vx.toDouble(), vz.toDouble())).toFloat() + 360f) % 360f
                            // Align cylinder axis perpendicular to motion when rolling freely
                            val desiredYaw = if (!spec.staysFlat && spec.rolliness > 0.35f && spec.tippedPitchDeg != 0f) {
                                (travelYaw + 90f) % 360f
                            } else {
                                travelYaw
                            }
                            item.yawDeg = stepAngleToward(item.yawDeg, desiredYaw, subDt * 520f)
                            if (!spec.staysFlat && spec.rolliness > 0.35f) {
                                val rEff = spec.restContactRadius.coerceAtLeast(0.03f)
                                val deltaSpin = (stepDist / rEff) * radToDeg * item.sideSign * spec.rolliness
                                item.barrelSpinDeg = ((item.barrelSpinDeg + deltaSpin) % 360f + 360f) % 360f
                            } else {
                                item.barrelSpinDeg = 0f
                            }
                        }
                        // Shape-dependent surface friction: vases/lamps/cans roll smoothly, tools skid briefly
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
                        radius = maxOf(spec.projRadius, spec.settleRadius),
                        restContactRadius = spec.restContactRadius,
                        bounceWall = 0.25f
                    )
                    val finalX = finalCol[0]
                    val finalZ = finalCol[1]
                    val finalSupportY = solveProjectileSupportY(finalX, finalZ, nextY)
                    val landPos = Vec3(finalX, finalSupportY + spec.restContactRadius, finalZ)

                    val restPitch = if (spec.staysFlat) 0f else spec.tippedPitchDeg * item.sideSign
                    val restRoll = if (spec.staysFlat) 0f else spec.tippedRollDeg * item.sideSign
                    val restYaw = ((item.yawDeg % 360f) + 360f) % 360f
                    val restSpin = if (!spec.staysFlat && spec.rolliness > 0.35f) {
                        ((item.barrelSpinDeg % 360f) + 360f) % 360f
                    } else 0f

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
                            restRollDeg = restRoll,
                            restSpinDeg = restSpin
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

    private fun stepAngleToward(current: Float, target: Float, maxDelta: Float): Float {
        var diff = ((target - current + 540f) % 360f) - 180f
        if (diff > maxDelta) diff = maxDelta
        if (diff < -maxDelta) diff = -maxDelta
        return ((current + diff) % 360f + 360f) % 360f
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
            val swingRate = if (door.isOpen) 8f else 9f
            door.currentYawDeg += (targetYaw - door.currentYawDeg) * (dt * swingRate).coerceAtMost(1f)
            if (!door.isOpen && abs(door.currentYawDeg - door.closedYawDeg) <= 1.5f) {
                door.currentYawDeg = door.closedYawDeg
                if (prevClosedDelta > 1.5f) {
                    val dist = playerPos.horizontalDistTo(door.hingePos) +
                        abs(playerPos.y - door.hingePos.y) * 1.4f
                    audioEngine.playDoorCloseImpact(distance = dist, sourcePos = door.hingePos)
                }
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
        // Well cranking is strictly player-driven via the crank wheel / hold button (~4 seconds)
        if (isWellCrankOpen && (playerPos.horizontalDistTo(world.well.bucketItemSpot) > 3.6f || isCollapsing || isBalconyCutscene)) {
            isWellCrankOpen = false
        }
    }

    fun getEyePosition(): Vec3 {
        val targetEye = when {
            playerMode == PlayerMode.HIDING && activeHideSpot != null -> activeHideSpot!!.hideCameraPos
            isWakingUp -> {
                val standFrac = ((wakeTimer - 3.15f) / 1.56f).coerceIn(0f, 1f)
                val smooth = standFrac * standFrac * (3f - 2f * standFrac)
                val bedPillowX = -10.42f
                val bedPillowZ = 2.30f
                val camX = bedPillowX + smooth * (playerPos.x - bedPillowX)
                val camZ = bedPillowZ + smooth * (playerPos.z - bedPillowZ)
                val liftArc = sin(smooth * Math.PI).toFloat() * 0.08f
                Vec3(camX, playerPos.y + eyeHeight + liftArc, camZ)
            }
            else -> {
                val bobOffset = if (playerMode == PlayerMode.STANDING && !isCollapsing && !isBalconyCutscene) sin(walkBobPhase) * 0.028f else 0f
                Vec3(playerPos.x, playerPos.y + eyeHeight + bobOffset, playerPos.z)
            }
        }
        if (hideCamBlending && !isCollapsing && !isWakingUp && !isBalconyCutscene) {
            val rawT = (hideCamBlendTimer / hideCamBlendDuration).coerceIn(0f, 1f)
            val smooth = rawT * rawT * (3f - 2f * rawT)
            return Vec3(
                hideCamFromPos.x + (targetEye.x - hideCamFromPos.x) * smooth,
                hideCamFromPos.y + (targetEye.y - hideCamFromPos.y) * smooth,
                hideCamFromPos.z + (targetEye.z - hideCamFromPos.z) * smooth
            )
        }
        return targetEye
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
                if (containerId == "well_bucket" && (!world.well.isCranked || world.well.crankProgress < 0.85f)) continue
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

        // Escape door individual locks & keypad (prioritized over generic door slab hitboxes)
        if (!frontLocks.padlockUnlocked) {
            val frontPadlockBox = Aabb(0.34f, 0.72f, 9.14f, 0.70f, 1.16f, 9.48f)
            frontPadlockBox.rayIntersect(origin, dir, bestDist)?.let { hit ->
                if (hit < bestDist && !isTargetOccluded(origin, dir, hit, Vec3(0.52f, 0.92f, 9.28f), excludeDoorId = "door_front_exit")) {
                    bestDist = hit
                    bestTarget = InteractTarget.LockTarget(EscapeLockId.FRONT_PADLOCK, "Padlock (Front Door Padlock Key)", true)
                }
            }
        }
        if (!frontLocks.plankRemoved) {
            val plankBox = Aabb(-0.88f, 1.08f, 9.20f, 0.88f, 1.42f, 9.48f)
            plankBox.rayIntersect(origin, dir, bestDist)?.let { hit ->
                if (hit < bestDist && !isTargetOccluded(origin, dir, hit, Vec3(0f, 1.25f, 9.32f), excludeDoorId = "door_front_exit")) {
                    bestDist = hit
                    bestTarget = InteractTarget.LockTarget(EscapeLockId.FRONT_PLANK, "Wooden Plank (Crowbar)", true)
                }
            }
        }
        val keypadBox = Aabb(0.80f, 1.28f, 9.20f, 1.12f, 1.64f, 9.52f)
        keypadBox.rayIntersect(origin, dir, bestDist)?.let { hit ->
            if (hit < bestDist && !isTargetOccluded(origin, dir, hit, world.keypadAnchor, excludeDoorId = "door_front_exit")) {
                bestDist = hit
                val (prompt, act) = when {
                    !frontLocks.powerRestored -> "Keypad (Power Fuse)" to true
                    !frontLocks.alarmWireCut -> "Keypad (Cutting Pliers)" to false
                    else -> "Keypad (Active)" to false
                }
                bestTarget = InteractTarget.LockTarget(EscapeLockId.FRONT_KEYPAD, prompt, act)
            }
        }
        val gateA = world.backyardGateAnchor
        if (!backyardLocks.wrenchUnbolted) {
            val latchBox = Aabb(gateA.x - 0.62f, gateA.y + 1.08f, gateA.z - 0.08f, gateA.x + 0.62f, gateA.y + 1.32f, gateA.z + 0.24f)
            latchBox.rayIntersect(origin, dir, bestDist)?.let { hit ->
                if (hit < bestDist && !isTargetOccluded(origin, dir, hit, Vec3(gateA.x, gateA.y + 1.20f, gateA.z + 0.08f), excludeDoorId = "door_backyard_gate")) {
                    bestDist = hit
                    bestTarget = InteractTarget.LockTarget(EscapeLockId.BACKYARD_LATCH, "Steel Latch (Wrench)", true)
                }
            }
        }
        if (!backyardLocks.gateKeyUnlocked) {
            val gatePadlockBox = Aabb(gateA.x + 0.50f, gateA.y + 0.78f, gateA.z - 0.04f, gateA.x + 0.86f, gateA.y + 1.16f, gateA.z + 0.26f)
            gatePadlockBox.rayIntersect(origin, dir, bestDist)?.let { hit ->
                if (hit < bestDist && !isTargetOccluded(origin, dir, hit, Vec3(gateA.x + 0.68f, gateA.y + 0.96f, gateA.z + 0.12f), excludeDoorId = "door_backyard_gate")) {
                    bestDist = hit
                    bestTarget = InteractTarget.LockTarget(EscapeLockId.BACKYARD_PADLOCK, "Gate Padlock (Backyard Gate Key)", true)
                }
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

        val wireHitBox = Aabb(0.78f, 1.04f, 9.18f, 1.14f, 1.28f, 9.50f)
        wireHitBox.rayIntersect(origin, dir, bestDist)?.let { hit ->
            if (hit < bestDist && !isTargetOccluded(origin, dir, hit, world.alarmWireAnchor)) {
                bestDist = hit
                val (prompt, act) = when {
                    frontLocks.alarmWireCut -> "Security Wire (Cut)" to false
                    heldItem == ItemType.CUTTING_PLIERS -> "Security Wire (Cutting Pliers)" to true
                    else -> "Security Wire (Cutting Pliers)" to true
                }
                bestTarget = InteractTarget.AlarmWireTarget(prompt, act)
            }
        }

        val wellHitBox = if (world.well.isCranked) {
            Aabb(5.40f, 1.78f, -14.70f, 6.62f, 2.35f, -14.30f)
        } else {
            world.well.interactBox
        }
        wellHitBox.rayIntersect(origin, dir, bestDist)?.let { hit ->
            if (hit < bestDist && !isTargetOccluded(origin, dir, hit, world.well.bucketItemSpot)) {
                bestDist = hit
                val (prompt, act) = if (world.well.isCranked) {
                    "Well (Raised)" to false
                } else {
                    "Crank Well" to true
                }
                bestTarget = InteractTarget.WellTarget(prompt, act)
            }
        }

        world.masterTv.interactBox.rayIntersect(origin, dir, bestDist)?.let { hit ->
            if (hit < bestDist && !isTargetOccluded(origin, dir, hit, world.masterTv.anchor)) {
                bestDist = hit
                val (prompt, act) = when {
                    tvDestroyed || tvPlaybackState == TvPlaybackState.DESTROYED -> "TV (Destroyed)" to false
                    tvPlaybackState != TvPlaybackState.IDLE -> "Playing Tape..." to false
                    heldItem == ItemType.VHS_TAPE -> "Insert TAPE\"haseeb's background\"" to true
                    else -> "Play TV" to true
                }
                bestTarget = InteractTarget.TvTarget(prompt, act)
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
                heldItem == ItemType.PADLOCK_KEY && !frontLocks.padlockUnlocked -> "Unlock Padlock (Front Door Padlock Key)" to true
                heldItem == ItemType.CROWBAR && !frontLocks.plankRemoved -> "Pry Off Wooden Plank (Crowbar)" to true
                else -> "Front Exit Sealed (${frontLocks.unlockedCount}/4)" to true
            }
            DoorLockType.BACKYARD_GATE -> when {
                backyardLocks.allUnlocked -> (if (door.isOpen) "Close Backyard Gate" else "Open Backyard Gate!") to true
                heldItem == ItemType.WRENCH && !backyardLocks.wrenchUnbolted -> "Unbolt Steel Latch (Wrench)" to true
                heldItem == ItemType.GATE_KEY && !backyardLocks.gateKeyUnlocked -> "Unlock Gate Padlock (Backyard Gate Key)" to true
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
                        it.restYawDeg, it.restPitchDeg, it.restRollDeg, it.restSpinDeg
                    )
                },
                bearTraps = world.bearTraps.map { SavedTrapState(it.id, it.pos, it.isTriggered, it.rearmCooldown, it.trappedTarget, it.fadeOutTimer) },
                knockedPropIds = world.noiseProps.filter { it.isKnockedOver }.map { it.id },
                haseebPos = hSnap.position,
                haseebYawDeg = hSnap.yawDeg,
                haseebState = hSnap.aiState,
                haseebStunRemainingSec = hSnap.stunRemainingSec,
                tvDestroyed = tvDestroyed ||
                    tvPlaybackState == TvPlaybackState.FADING_FROM_VIDEO ||
                    tvPlaybackState == TvPlaybackState.BLASTING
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
                        restRollDeg = saved.restRollDeg,
                        restSpinDeg = saved.restSpinDeg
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
                        trappedTarget = saved.trappedTarget,
                        fadeOutTimer = saved.fadeOutTimer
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
            hideCamBlending = false
            hideCamBlendTimer = 0f
            isFlashlightOn = darkMode && snap.isFlashlightOn
            heldItem = snap.heldItem
            heldItemCharges = snap.heldItemCharges
            taserCooldownSec = snap.taserCooldownSec
            stunFlashAlpha = 0f
            toastMessage = null
            toastTimerSec = 0f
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
            isWellCrankOpen = false
            wellCrankCreakCooldown = 0f
            isWakingUp = false
            wakeEyelidOpen = 1f
            cameraRollDeg = 0f
            eyeHeight = if (playerMode == PlayerMode.CROUCHING) 0.88f else 1.65f
            isBalconyCutscene = false
            balconyCutsceneTimer = 0f
            balconyCutsceneCaption = null
            balconyBloodProgress = 0f
            balconyFadeToBlackAlpha = 0f
            balconyShovePlayed = false
            balconyImpactPlayed = false
            balconyGroanPlayed = false
            balconyTurnPlayed = false
            knockoutFlashAlpha = 0f
            tvDestroyed = snap.tvDestroyed
            tvPlaybackState = if (snap.tvDestroyed) TvPlaybackState.DESTROYED else TvPlaybackState.IDLE
            tvStateTimer = 0f
            tvFadeToBlackAlpha = 0f
            tvBlastProgress = 0f
            tvFadeInActive = false
            tvFadeInTimer = 0f
            tvBlastSoundPlayed = snap.tvDestroyed
            cameraShakeYawDeg = 0f
            cameraShakePitchDeg = 0f
            cameraShakeRollDeg = 0f
            isEscaped = false
            stepDistanceAcc = 0f
            flyVerticalInput = 0f
            modNoClip = false
            modFly = false
            modGhostMode = false
            modFreezeHaseeb = false
            modSpeedBoost = false
            modFullbright = false

            audioEngine.updateSpatialListener(
                pos = getEyePosition(),
                yawDeg = yawDeg,
                isOutdoors = playerPos.z < -8.0f || playerPos.z > 9.5f,
                lineOfSightFn = ::hasLineOfSight
            )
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
    val restRollDeg: Float = 0f,
    val restSpinDeg: Float = 0f
)

data class SavedTrapState(
    val id: String,
    val pos: Vec3,
    val isTriggered: Boolean,
    val rearmCooldown: Float,
    val trappedTarget: BearTrapTarget,
    val fadeOutTimer: Float = -1f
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
    val haseebStunRemainingSec: Float,
    val tvDestroyed: Boolean = false
)
