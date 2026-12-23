package com.example.game.hooks

import com.example.game.model.Aabb
import com.example.game.model.DifficultyLevel
import com.example.game.model.DoorEntity
import com.example.game.model.DoorLockType
import com.example.game.model.HideSpotEntity
import com.example.game.model.NoiseEvent
import com.example.game.model.Vec3
import com.example.game.model.WaypointNode
import com.example.game.world.BackyardTerrain
import com.example.game.world.FloorSupport
import com.example.game.world.HouseLayoutBuilder
import com.example.game.world.StairRamp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Granny-inspired relentless 3D AI controller for Haseeb:
 * - True 3D pitch-aware 3-point vision (head/chest/shin) across multi-floor stairwells & guardrails
 * - Close-proximity 2.1m rear/side body sense when player is not crouching silently
 * - Preallocated primitive-buffer 3D multi-start/multi-goal A* + funnel string-pulling & hysteresis
 * - Continuous wall-slide normal projection + tangent obstacle steering + doorway centering
 * - Timestamped sound-urgency hierarchy, momentum LKP extrapolation, hide-spot peering, patrol door closing
 */
class HaseebAiController(
    private val audioEngine: GameAudioEngine
) : HaseebController {

    private companion object {
        const val RAD_TO_DEG = (180.0 / Math.PI).toFloat()
        const val DEG_TO_RAD = (Math.PI / 180.0).toFloat()

        const val HASEEB_RADIUS = 0.26f
        const val HASEEB_EYE_HEIGHT = 1.55f
        const val HASEEB_BODY_BOTTOM = 0.16f
        const val HASEEB_BODY_TOP = 1.80f

        const val ARRIVAL_XZ = 0.42f
        const val ARRIVAL_Y = 0.65f
        const val CHASE_REPLAN_INTERVAL = 0.65f
        const val CHASE_SWITCH_HYSTERESIS_M = 0.90f
        const val PROGRESS_WINDOW_SEC = 0.95f
        const val PROGRESS_MIN_DISPLACEMENT = 0.25f
        const val EDGE_PENALTY_DURATION = 6.0f
        const val EDGE_PENALTY_COST = 12.0f

        const val MAX_PENALTIES = 64
        const val HIST_CAP = 32
        const val PEPPER_BLIND_DURATION_SEC = 10.0f
        const val RAGDOLL_COLLAPSE_SEC = 0.55f
        const val DEAD_BODY_STAY_SEC = 10.0f
        const val DEAD_BODY_FADE_SEC = 1.5f
    }

    private var waypoints: List<WaypointNode> = emptyList()
    private var doors: List<DoorEntity> = emptyList()
    private var colliders: List<Aabb> = emptyList()
    private var characterBarriers: List<Aabb> = emptyList()
    private var floorSupports: List<FloorSupport> = emptyList()
    private var stairRamps: List<StairRamp> = emptyList()
    private var losBlockingBoxes: List<Aabb> = emptyList()
    private var hideSpots: List<HideSpotEntity> = emptyList()
    private var lineOfSightFn: (Vec3, Vec3) -> Boolean = { _, _ -> false }

    // Flattened SoA waypoint & hide-spot caches (allocated only in configureWorld)
    private var wpCount = 0
    private var wpX = FloatArray(0)
    private var wpY = FloatArray(0)
    private var wpZ = FloatArray(0)
    private var wpNeighbors: Array<IntArray> = emptyArray()

    // Preallocated A* / Heap / Path buffers (zero allocations per tick or replan)
    private var astarG = FloatArray(0)
    private var astarF = FloatArray(0)
    private var astarParent = IntArray(0)
    private var astarClosed = BooleanArray(0)
    private var astarInOpen = BooleanArray(0)
    private var heapIds = IntArray(0)
    private var heapPos = IntArray(0)
    private var heapSize = 0
    private var rawPath = IntArray(0)
    private var rawPathLen = 0
    private var smoothPath = IntArray(0)
    private var smoothPathLen = 0
    private var candSmoothPath = IntArray(0)
    private var candSmoothPathLen = 0
    private var patrolCandidates = IntArray(0)
    private var respawnCandidates = IntArray(0)

    private val startCandIds = IntArray(3)
    private val startCandCosts = FloatArray(3)
    private var startCandCount = 0
    private val goalCandIds = IntArray(3)
    private val goalCandEndCosts = FloatArray(3)
    private var goalCandCount = 0
    private val steerAnglesDeg = floatArrayOf(0f, 35f, -35f, 65f, -65f, 88f, -88f)

    private var hideCount = 0
    private var hideSpotX = FloatArray(0)
    private var hideSpotY = FloatArray(0)
    private var hideSpotZ = FloatArray(0)

    // Preallocated directed edge penalty table
    private val penFrom = IntArray(MAX_PENALTIES)
    private val penTo = IntArray(MAX_PENALTIES)
    private val penUntil = FloatArray(MAX_PENALTIES)
    private var penWriteIdx = 0

    // Preallocated 0.75s sliding progress history ring buffer
    private val histTime = FloatArray(HIST_CAP)
    private val histX = FloatArray(HIST_CAP)
    private val histY = FloatArray(HIST_CAP)
    private val histZ = FloatArray(HIST_CAP)
    private var histHead = 0
    private var histCount = 0
    private var lastHistSampleTime = -10f
    private var progTargetX = 0f
    private var progTargetY = 0f
    private var progTargetZ = 0f

    // Preallocated recent goals circular buffer
    private val recentGoals = IntArray(6)
    private var recentGoalCount = 0
    private var recentGoalWriteIdx = 0

    // Preallocated swept body-check scratch constants
    private val latOffsets = floatArrayOf(0f, -0.22f, 0.22f)
    private val bodyHeights = floatArrayOf(0.38f, 1.15f)

    override var snapshot: HaseebSnapshot = HaseebSnapshot()
        private set

    private var difficulty = DifficultyLevel.NORMAL
    private var currentDay = 1
    private var posX = -1.5f
    private var posY = -3.0f
    private var posZ = -2.5f
    private var yawDeg = 35f
    private var walkCycle = 0f
    private var state = HaseebAiState.PATROL
    private var stateTimer = 0f
    private var chaseReplanTimer = 0f
    private var aiClock = 0f

    private var pathIndex = 0
    private var prevWaypointId = -1
    private var goalWaypointId = -1

    private var hasTargetWorldPos = false
    private var targetWorldX = 0f
    private var targetWorldY = 0f
    private var targetWorldZ = 0f

    private var hasLastSeen = false
    private var lastSeenX = 0f
    private var lastSeenY = 0f
    private var lastSeenZ = 0f
    private var lastGoalPlayerWp = -1
    private var lostSightTimer = 0f
    private var directPursuitLockSec = 0f
    private var chasePathGoalX = 0f
    private var chasePathGoalY = 0f
    private var chasePathGoalZ = 0f
    private var isTurningSharply = false
    private var steerSideBias = 1f
    private var steerSideBiasTimer = 0f

    // Player tracking & velocity estimation for doorway/stairway momentum projection
    private var hasLastPlayerPos = false
    private var lastPlayerX = 0f
    private var lastPlayerY = 0f
    private var lastPlayerZ = 0f
    private var playerVelX = 0f
    private var playerVelY = 0f
    private var playerVelZ = 0f

    // Hiding state
    private var wasPlayerHiddenLastTick = false
    private var sawPlayerEnterHide = false
    private var heardHideNotSeen = false
    private var hasHideSpotPos = false
    private var hideTargetX = 0f
    private var hideTargetY = 0f
    private var hideTargetZ = 0f

    // Tunnel watch / opposite-portal patrol state (prevents omniscient tracking inside crouch tunnel)
    private var wasPlayerInTunnelLastTick = false
    private var tunnelWatchActive = false
    private var tunnelWatchPhase = 0 // 0=none, 1=pausing 3..4s, 2=walking patrol speed to opposite end
    private var tunnelWaitTimer = 0f
    private var tunnelTargetX = 0f
    private var tunnelTargetY = 0f
    private var tunnelTargetZ = 0f
    private var recentLosTimer = 99f

    // Sound urgency tracking
    private var activeNoiseUrgency = 0f
    private var activeNoiseTimestamp = -10f
    private var isFirstDayPatrolLoop = true

    // Patrol & door closing state
    private var patrolPauseTimer = 0f
    private var patrolLookPhase = 0f
    private var doorCloseCooldown = 0f
    private var doorReopenGuard = FloatArray(0)
    private var doorToggleCooldown = FloatArray(0)
    private var doorOpenedSide = FloatArray(0)
    private var disappointedLookYaw = 0f
    private var hasDisappointedLook = false

    // Trap placement state
    private var trapPlaceTimer = 0f
    private var trapPlaceDuration = 2.0f
    private var trapPlaceImpactFired = false
    private var trapPlaceReturnState = HaseebAiState.PATROL
    private var trapPlaceBlend = 0f
    private var trapPlaceCallback: (() -> Unit)? = null
    private var hasTrapPlaceTarget = false
    private var trapPlaceTargetX = 0f
    private var trapPlaceTargetZ = 0f

    // Catch, stun, blind & taser ragdoll-death state
    private var caughtTriggered = false
    private var holdBeforeKnockoutSwing = false
    private var stunRemainingSec = 0f
    private var stunIsTaser = false
    private var pendingTaserDeath = false
    private var pendingGoneDurationSec = 0f
    private var blindRemainingSec = 0f
    private var isRagdollDead = false
    private var ragdollElapsedSec = 0f
    private var ragdollBlend = 0f
    private var bodyAlpha = 1f
    private var goneRemainingSec = 0f
    private var haseebStepAcc = 0f

    // Expressive animation states
    private var twitchTimer = 1.6f
    private var headTwitchDeg = 0f
    private var doorPushTimer = 0f
    private var lungeTimer = 0f
    private var crouchPeerBlend = 0f
    private var prevAnimState = HaseebAiState.PATROL

    private val rng = Random(System.currentTimeMillis())

    override fun configureWorld(
        waypoints: List<WaypointNode>,
        doors: List<DoorEntity>,
        colliders: List<Aabb>,
        characterBarriers: List<Aabb>,
        floorSupports: List<FloorSupport>,
        stairRamps: List<StairRamp>,
        losBlockingBoxes: List<Aabb>,
        hideSpots: List<HideSpotEntity>,
        hasLineOfSightFn: (Vec3, Vec3) -> Boolean
    ) {
        this.waypoints = waypoints
        this.doors = doors
        this.doorReopenGuard = FloatArray(doors.size)
        this.doorToggleCooldown = FloatArray(doors.size)
        this.doorOpenedSide = FloatArray(doors.size)
        this.colliders = colliders
        this.characterBarriers = characterBarriers
        this.floorSupports = floorSupports
        this.stairRamps = stairRamps
        this.losBlockingBoxes = losBlockingBoxes
        this.hideSpots = hideSpots
        this.lineOfSightFn = hasLineOfSightFn

        val n = waypoints.size
        wpCount = n
        wpX = FloatArray(n)
        wpY = FloatArray(n)
        wpZ = FloatArray(n)
        wpNeighbors = Array(n) { i -> waypoints[i].neighbors.toIntArray() }
        for (i in 0 until n) {
            val p = waypoints[i].pos
            wpX[i] = p.x
            wpY[i] = p.y
            wpZ[i] = p.z
        }

        if (astarG.size != n) {
            astarG = FloatArray(n)
            astarF = FloatArray(n)
            astarParent = IntArray(n)
            astarClosed = BooleanArray(n)
            astarInOpen = BooleanArray(n)
            heapIds = IntArray(n)
            heapPos = IntArray(n)
            rawPath = IntArray(n + 8)
            smoothPath = IntArray(n + 8)
            candSmoothPath = IntArray(n + 8)
            patrolCandidates = IntArray(n)
            respawnCandidates = IntArray(n)
        }

        val m = hideSpots.size
        hideCount = m
        hideSpotX = FloatArray(m)
        hideSpotY = FloatArray(m)
        hideSpotZ = FloatArray(m)
        for (i in 0 until m) {
            val e = hideSpots[i].exitPos
            hideSpotX[i] = e.x
            hideSpotY[i] = e.y
            hideSpotZ[i] = e.z
        }
    }

    override fun onGameStarted(day: Int, difficulty: DifficultyLevel) {
        this.currentDay = day
        this.difficulty = difficulty
        posX = -1.5f
        posY = -3.0f
        posZ = -2.5f
        yawDeg = 35f
        walkCycle = 0f
        state = HaseebAiState.PATROL
        stateTimer = 0f
        chaseReplanTimer = 0f
        aiClock = 0f

        smoothPathLen = 0
        rawPathLen = 0
        candSmoothPathLen = 0
        pathIndex = 0
        prevWaypointId = -1
        goalWaypointId = -1

        hasTargetWorldPos = false
        hasLastSeen = false
        lastGoalPlayerWp = -1
        lostSightTimer = 0f
        directPursuitLockSec = 0f
        chasePathGoalX = 0f
        chasePathGoalY = 0f
        chasePathGoalZ = 0f
        isTurningSharply = false
        steerSideBias = 1f
        steerSideBiasTimer = 0f
        hasLastPlayerPos = false
        playerVelX = 0f
        playerVelY = 0f
        playerVelZ = 0f

        wasPlayerHiddenLastTick = false
        sawPlayerEnterHide = false
        heardHideNotSeen = false
        hasHideSpotPos = false
        wasPlayerInTunnelLastTick = false
        tunnelWatchActive = false
        tunnelWatchPhase = 0
        tunnelWaitTimer = 0f
        recentLosTimer = 99f

        activeNoiseUrgency = 0f
        activeNoiseTimestamp = -10f
        isFirstDayPatrolLoop = true

        patrolPauseTimer = 0f
        patrolLookPhase = 0f
        doorCloseCooldown = 0f
        for (i in doorReopenGuard.indices) {
            doorReopenGuard[i] = 0f
        }
        for (i in doorToggleCooldown.indices) {
            doorToggleCooldown[i] = 0f
        }
        for (i in doorOpenedSide.indices) {
            doorOpenedSide[i] = 0f
        }
        trapPlaceTimer = 0f
        trapPlaceImpactFired = false
        trapPlaceReturnState = HaseebAiState.PATROL
        trapPlaceBlend = 0f
        trapPlaceCallback = null
        hasTrapPlaceTarget = false
        hasDisappointedLook = false

        caughtTriggered = false
        holdBeforeKnockoutSwing = false
        stunRemainingSec = 0f
        stunIsTaser = false
        pendingTaserDeath = false
        pendingGoneDurationSec = 0f
        blindRemainingSec = 0f
        isRagdollDead = false
        ragdollElapsedSec = 0f
        ragdollBlend = 0f
        bodyAlpha = 1f
        goneRemainingSec = 0f
        haseebStepAcc = 0f

        twitchTimer = 1.6f
        headTwitchDeg = 0f
        doorPushTimer = 0f
        lungeTimer = 0f
        crouchPeerBlend = 0f
        prevAnimState = HaseebAiState.PATROL

        recentGoalCount = 0
        recentGoalWriteIdx = 0
        clearPenalties()
        resetProgressWindow()
        audioEngine.setHuntMusicActive(false)

        if (!difficulty.haseebPresent) {
            snapshot = HaseebSnapshot(
                isActive = false,
                position = Vec3(0f, -20f, 0f),
                yawDeg = 0f,
                aiState = HaseebAiState.PATROL,
                distanceToPlayer = 99f,
                hasLineOfSight = false,
                alertLabel = null
            )
            return
        }

        pickRandomPatrolPath()
        updateSnapshot(-7.4f, 3f, 5.2f, hasLos = false)
    }

    override fun beginCatchStareHold() {
        holdBeforeKnockoutSwing = true
        stateTimer = 0f
        snapshot = snapshot.copy(
            isActive = true,
            position = Vec3(posX, posY, posZ),
            yawDeg = yawDeg,
            knockoutSwingDeg = 0f,
            headShakeDeg = 0f,
            bodyLeanDeg = 6f,
            aiState = HaseebAiState.KNOCKING_OUT_PLAYER,
            alertLabel = null,
            stareHold = true,
            grabBlend = 0f
        )
    }

    override fun releaseCatchStareToSwing() {
        holdBeforeKnockoutSwing = false
        stateTimer = 0f
    }

    override fun reset() {
        onGameStarted(1, difficulty)
    }

    override fun setBalconyCutscenePose(
        pos: Vec3,
        yawDeg: Float,
        armThrowDeg: Float,
        bodyLeanDeg: Float,
        headPitchDeg: Float,
        walkCycle: Float,
        poseMode: Int
    ) {
        this.posX = pos.x
        this.posY = pos.y
        this.posZ = pos.z
        this.yawDeg = yawDeg
        this.state = HaseebAiState.BALCONY_THROW
        audioEngine.setHuntMusicActive(false)
        snapshot = HaseebSnapshot(
            isActive = true,
            position = pos,
            yawDeg = yawDeg,
            walkCycle = walkCycle,
            headShakeDeg = 0f,
            knockoutSwingDeg = 0f,
            armThrowDeg = armThrowDeg,
            bodyLeanDeg = bodyLeanDeg,
            aiState = HaseebAiState.BALCONY_THROW,
            distanceToPlayer = 1.0f,
            hasLineOfSight = true,
            alertLabel = null,
            balconyHeadPitchDeg = headPitchDeg,
            balconyWalkCycle = walkCycle,
            balconyPoseMode = poseMode
        )
    }

    override fun applyStun(
        durationSec: Float,
        sourceLabel: String,
        isTaser: Boolean,
        goneDurationSec: Float
    ) {
        if (!difficulty.haseebPresent) return
        if (state == HaseebAiState.KNOCKING_OUT_PLAYER ||
            state == HaseebAiState.BALCONY_THROW ||
            state == HaseebAiState.DEAD_GONE ||
            isRagdollDead
        ) return
        state = HaseebAiState.STUNNED
        if (isTaser) {
            stunIsTaser = true
            pendingTaserDeath = true
            pendingGoneDurationSec = if (goneDurationSec > 0f) {
                goneDurationSec
            } else {
                when (difficulty) {
                    DifficultyLevel.EASY -> 60f
                    DifficultyLevel.NORMAL -> 30f
                    DifficultyLevel.HARD -> 15f
                    DifficultyLevel.PRACTICE -> 30f
                }
            }
            stunRemainingSec = durationSec.coerceAtLeast(0.5f)
            blindRemainingSec = 0f
        } else {
            if (!pendingTaserDeath) {
                stunIsTaser = false
            }
            stunRemainingSec = maxOf(stunRemainingSec, durationSec)
        }
        stateTimer = 0f
        patrolPauseTimer = 0f
        sawPlayerEnterHide = false
        heardHideNotSeen = false
        hasHideSpotPos = false
        activeNoiseUrgency = 0f
        trapPlaceTimer = 0f
        trapPlaceBlend = 0f
        trapPlaceCallback = null
        hasTrapPlaceTarget = false
        tunnelWatchActive = false
        tunnelWatchPhase = 0
        tunnelWaitTimer = 0f
        audioEngine.setHuntMusicActive(false)
        snapshot = snapshot.copy(
            isActive = true,
            position = Vec3(posX, posY, posZ),
            yawDeg = yawDeg,
            bodyLeanDeg = if (stunIsTaser) 26f else 18f,
            aiState = HaseebAiState.STUNNED,
            stunRemainingSec = stunRemainingSec,
            stunIsTaser = stunIsTaser,
            blindRemainingSec = blindRemainingSec,
            isRagdollDead = false,
            ragdollBlend = 0f,
            bodyAlpha = 1f,
            goneRemainingSec = 0f,
            hasLineOfSight = false,
            alertLabel = "HASEEB STUNNED (${ceil(stunRemainingSec).toInt()}s) — RUN!",
            trapPlaceBlend = 0f
        )
    }

    override fun startPlacingTrap(
        durationSec: Float,
        targetPos: Vec3?,
        onPlaceImpact: () -> Unit
    ) {
        if (!difficulty.haseebPresent) return
        if (state != HaseebAiState.PATROL && state != HaseebAiState.INVESTIGATING_NOISE) return
        trapPlaceReturnState = state
        state = HaseebAiState.PLACING_TRAP
        trapPlaceDuration = durationSec.coerceIn(1.2f, 3.0f)
        trapPlaceTimer = 0f
        trapPlaceImpactFired = false
        trapPlaceBlend = 0f
        trapPlaceCallback = onPlaceImpact
        if (targetPos != null) {
            hasTrapPlaceTarget = true
            trapPlaceTargetX = targetPos.x
            trapPlaceTargetZ = targetPos.z
        } else {
            hasTrapPlaceTarget = false
        }
        patrolPauseTimer = 0f
        resetProgressWindow()
        updateSnapshot(
            if (hasLastPlayerPos) lastPlayerX else posX,
            if (hasLastPlayerPos) lastPlayerY else posY,
            if (hasLastPlayerPos) lastPlayerZ else posZ,
            hasLos = false
        )
    }

    override fun restoreFromSave(
        position: Vec3,
        yawDeg: Float,
        aiState: HaseebAiState,
        stunRemainingSec: Float
    ) {
        if (!difficulty.haseebPresent) return
        this.posX = position.x
        this.posY = position.y
        this.posZ = position.z
        this.yawDeg = yawDeg
        this.state = when (aiState) {
            HaseebAiState.KNOCKING_OUT_PLAYER,
            HaseebAiState.BALCONY_THROW,
            HaseebAiState.WAITING_AT_HIDE,
            HaseebAiState.PLACING_TRAP,
            HaseebAiState.DEAD_GONE -> HaseebAiState.PATROL
            else -> aiState
        }
        this.stunRemainingSec = if (this.state == HaseebAiState.STUNNED) stunRemainingSec.coerceAtLeast(0.5f) else 0f
        this.stunIsTaser = false
        this.pendingTaserDeath = false
        this.pendingGoneDurationSec = 0f
        this.blindRemainingSec = 0f
        this.isRagdollDead = false
        this.ragdollElapsedSec = 0f
        this.ragdollBlend = 0f
        this.bodyAlpha = 1f
        this.goneRemainingSec = 0f
        this.caughtTriggered = false
        this.holdBeforeKnockoutSwing = false
        this.isFirstDayPatrolLoop = false
        this.twitchTimer = 1.6f
        this.headTwitchDeg = 0f
        this.doorPushTimer = 0f
        this.lungeTimer = 0f
        this.crouchPeerBlend = 0f
        this.trapPlaceTimer = 0f
        this.trapPlaceBlend = 0f
        this.trapPlaceCallback = null
        this.hasTrapPlaceTarget = false
        this.prevAnimState = this.state
        this.directPursuitLockSec = 0f
        this.isTurningSharply = false
        this.steerSideBiasTimer = 0f
        this.wasPlayerInTunnelLastTick = false
        this.tunnelWatchActive = false
        this.tunnelWatchPhase = 0
        this.tunnelWaitTimer = 0f
        this.recentLosTimer = 99f
        resetProgressWindow()
        if (this.state == HaseebAiState.PATROL) {
            pickRandomPatrolPath()
        }
        updateSnapshot(posX, posY, posZ, hasLos = false)
    }

    override fun onNoiseEmitted(event: NoiseEvent) {
        if (!difficulty.haseebPresent || wpCount == 0) return
        if (state == HaseebAiState.KNOCKING_OUT_PLAYER ||
            state == HaseebAiState.BALCONY_THROW ||
            state == HaseebAiState.WAITING_AT_HIDE ||
            state == HaseebAiState.STUNNED ||
            state == HaseebAiState.DEAD_GONE ||
            isRagdollDead
        ) return

        // While blinded by pepper spray, Haseeb cannot hear the player moving or footsteps
        if (blindRemainingSec > 0f && (
                event.sourceLabel.equals("Movement", ignoreCase = true) ||
                    event.sourceLabel.contains("Footstep", ignoreCase = true)
                )
        ) return

        val hearingMult = when (difficulty) {
            DifficultyLevel.EASY -> 0.85f
            DifficultyLevel.NORMAL -> 1.0f
            DifficultyLevel.HARD -> 1.25f
            DifficultyLevel.PRACTICE -> 0f
        }
        val evPos = event.position
        val dx = posX - evPos.x
        val dz = posZ - evPos.z
        val dist = sqrt(dx * dx + dz * dz) + abs(posY - evPos.y) * 1.55f
        val isUnlimitedRangeNoise = event.intensity >= 0.72f ||
            event.sourceLabel.startsWith("Thrown", ignoreCase = true) ||
            event.sourceLabel.startsWith("Dropped", ignoreCase = true) ||
            event.sourceLabel.startsWith("Swapped", ignoreCase = true) ||
            event.sourceLabel.contains("Drop", ignoreCase = true) ||
            event.sourceLabel.contains("Trap", ignoreCase = true)
        val hearRange = event.radius * 1.45f * hearingMult
        if (!isUnlimitedRangeNoise && dist > hearRange) return

        // If player is currently hidden and makes noise right at their hiding spot, expose it
        // (while blinded, Haseeb only investigates the noise position rather than locking onto the player)
        if (blindRemainingSec <= 0f && wasPlayerHiddenLastTick && hasLastPlayerPos) {
            val pdx = evPos.x - lastPlayerX
            val pdz = evPos.z - lastPlayerZ
            if (pdx * pdx + pdz * pdz <= 4.84f && abs(evPos.y - lastPlayerY) <= 1.8f) {
                sawPlayerEnterHide = true
                heardHideNotSeen = true
                hasHideSpotPos = true
                hideTargetX = lastPlayerX
                hideTargetY = lastPlayerY
                hideTargetZ = lastPlayerZ
                state = HaseebAiState.CHASING
                patrolPauseTimer = 0f
                hasLastSeen = true
                lastSeenX = lastPlayerX
                lastSeenY = lastPlayerY
                lastSeenZ = lastPlayerZ
                lostSightTimer = 0f
                routeToCoords(lastPlayerX, lastPlayerY, lastPlayerZ)
                audioEngine.setHuntMusicActive(true)
                audioEngine.playHaseebAlert(sourcePos = Vec3(posX, posY, posZ))
                return
            }
        }

        // During CHASING without live sight, a loud noise (>= 0.72) snaps LKP toward the sound
        if (state == HaseebAiState.CHASING) {
            if (lostSightTimer > 0.30f && event.intensity >= 0.72f) {
                hasLastSeen = true
                lastSeenX = evPos.x
                lastSeenY = evPos.y
                lastSeenZ = evPos.z
                lostSightTimer = 0f
                routeToCoords(evPos.x, evPos.y, evPos.z)
                chaseReplanTimer = CHASE_REPLAN_INTERVAL
                audioEngine.playHaseebAlert(sourcePos = Vec3(posX, posY, posZ))
            }
            return
        }

        // Timestamped urgency hierarchy: higher intensity/urgency immediately overrides & cancels pause
        val age = (aiClock - activeNoiseTimestamp).coerceAtLeast(0f)
        val effectiveActiveUrgency = (activeNoiseUrgency - age * 0.08f).coerceAtLeast(0f)
        val newUrgency = event.intensity
        if (state == HaseebAiState.INVESTIGATING_NOISE && newUrgency < effectiveActiveUrgency - 0.05f) {
            return
        }

        if (state == HaseebAiState.PLACING_TRAP) {
            trapPlaceTimer = 0f
            trapPlaceBlend = 0f
            trapPlaceCallback = null
            hasTrapPlaceTarget = false
        }
        state = HaseebAiState.INVESTIGATING_NOISE
        tunnelWatchActive = false
        tunnelWatchPhase = 0
        tunnelWaitTimer = 0f
        patrolPauseTimer = 0f
        hasDisappointedLook = false
        activeNoiseUrgency = newUrgency
        activeNoiseTimestamp = aiClock
        hasTargetWorldPos = true
        targetWorldX = evPos.x
        targetWorldY = evPos.y
        targetWorldZ = evPos.z
        routeToCoords(evPos.x, evPos.y, evPos.z)
        stateTimer = 0f
        resetProgressWindow()
        snapshot = snapshot.copy(
            aiState = HaseebAiState.INVESTIGATING_NOISE,
            alertLabel = "Haseeb heard something..."
        )
        if (event.intensity >= 0.55f) {
            audioEngine.playHaseebAlert(sourcePos = Vec3(posX, posY, posZ))
        }
    }

    override fun onTick(
        dt: Float,
        playerPos: Vec3,
        isPlayerHidden: Boolean,
        isPlayerCrouching: Boolean,
        onPlayerCaught: () -> Unit
    ) {
        if (!difficulty.haseebPresent || wpCount == 0) return

        aiClock += dt
        if (doorCloseCooldown > 0f) {
            doorCloseCooldown = (doorCloseCooldown - dt).coerceAtLeast(0f)
        }
        for (i in doorReopenGuard.indices) {
            if (doorReopenGuard[i] > 0f) {
                doorReopenGuard[i] = (doorReopenGuard[i] - dt).coerceAtLeast(0f)
            }
        }
        for (i in doorToggleCooldown.indices) {
            if (doorToggleCooldown[i] > 0f) {
                doorToggleCooldown[i] = (doorToggleCooldown[i] - dt).coerceAtLeast(0f)
            }
        }
        if (doorPushTimer > 0f) {
            doorPushTimer = (doorPushTimer - dt).coerceAtLeast(0f)
        }
        if (lungeTimer > 0f) {
            lungeTimer = (lungeTimer - dt).coerceAtLeast(0f)
        }
        if (steerSideBiasTimer > 0f) {
            steerSideBiasTimer = (steerSideBiasTimer - dt).coerceAtLeast(0f)
        }

        // Track player velocity cleanly without allocations
        if (hasLastPlayerPos && dt > 1e-4f) {
            val invDt = 1f / dt
            val instVx = ((playerPos.x - lastPlayerX) * invDt).coerceIn(-6f, 6f)
            val instVy = ((playerPos.y - lastPlayerY) * invDt).coerceIn(-4f, 4f)
            val instVz = ((playerPos.z - lastPlayerZ) * invDt).coerceIn(-6f, 6f)
            val blend = (dt * 6f).coerceAtMost(1f)
            playerVelX += (instVx - playerVelX) * blend
            playerVelY += (instVy - playerVelY) * blend
            playerVelZ += (instVz - playerVelZ) * blend
        }
        lastPlayerX = playerPos.x
        lastPlayerY = playerPos.y
        lastPlayerZ = playerPos.z
        hasLastPlayerPos = true

        if (state == HaseebAiState.KNOCKING_OUT_PLAYER) {
            val targetYaw = atan2((playerPos.x - posX).toDouble(), (playerPos.z - posZ).toDouble()).toFloat() * RAD_TO_DEG
            yawDeg = smoothAngleToward(yawDeg, targetYaw, 380f * dt)

            if (holdBeforeKnockoutSwing) {
                stateTimer += dt
                val gRaw = (stateTimer / 0.50f).coerceIn(0f, 1f)
                val grabEase = gRaw * gRaw * (3f - 2f * gRaw)
                snapshot = snapshot.copy(
                    isActive = true,
                    position = Vec3(posX, posY, posZ),
                    yawDeg = yawDeg,
                    knockoutSwingDeg = 0f,
                    headShakeDeg = 0f,
                    bodyLeanDeg = 6f + grabEase * 6f,
                    aiState = HaseebAiState.KNOCKING_OUT_PLAYER,
                    alertLabel = null,
                    stareHold = true,
                    grabBlend = grabEase
                )
                return
            }

            stateTimer += dt
            val punchAngle = when {
                stateTimer < 0.28f -> -118f * (stateTimer / 0.28f)
                stateTimer < 0.52f -> {
                    val swing = ((stateTimer - 0.28f) / 0.24f).coerceIn(0f, 1f)
                    // Fast ease-in whip for the nailed barrel impact
                    val eased = swing * swing * (2.2f - 1.2f * swing)
                    -118f + eased * 208f
                }
                else -> 90f
            }
            val lean = when {
                stateTimer < 0.30f -> 10f
                stateTimer < 0.62f -> 26f
                else -> 14f
            }

            snapshot = snapshot.copy(
                isActive = true,
                position = Vec3(posX, posY, posZ),
                yawDeg = yawDeg,
                knockoutSwingDeg = punchAngle,
                headShakeDeg = 0f,
                bodyLeanDeg = lean,
                aiState = HaseebAiState.KNOCKING_OUT_PLAYER,
                alertLabel = "KNOCKED UNCONSCIOUS!",
                stareHold = false
            )
            return
        }

        if (state == HaseebAiState.BALCONY_THROW) return

        if (state == HaseebAiState.DEAD_GONE || isRagdollDead) {
            audioEngine.setHuntMusicActive(false)
            ragdollElapsedSec += dt
            goneRemainingSec = (goneRemainingSec - dt).coerceAtLeast(0f)
            val collapseT = (ragdollElapsedSec / RAGDOLL_COLLAPSE_SEC).coerceIn(0f, 1f)
            ragdollBlend = collapseT * collapseT * (3f - 2f * collapseT)
            bodyAlpha = if (ragdollElapsedSec <= DEAD_BODY_STAY_SEC) {
                1.0f
            } else {
                (1.0f - (ragdollElapsedSec - DEAD_BODY_STAY_SEC) / DEAD_BODY_FADE_SEC).coerceIn(0f, 1f)
            }
            if (goneRemainingSec <= 0f) {
                respawnAfterTaser(playerPos.x, playerPos.y, playerPos.z)
                return
            }
            snapshot = HaseebSnapshot(
                isActive = true,
                position = Vec3(posX, posY, posZ),
                yawDeg = yawDeg,
                walkCycle = walkCycle,
                headShakeDeg = 0f,
                knockoutSwingDeg = 0f,
                armThrowDeg = 0f,
                bodyLeanDeg = 0f,
                aiState = HaseebAiState.DEAD_GONE,
                distanceToPlayer = dist3dWeighted(posX, posY, posZ, playerPos.x, playerPos.y, playerPos.z),
                hasLineOfSight = false,
                alertLabel = null,
                stunRemainingSec = 0f,
                blindRemainingSec = 0f,
                stunIsTaser = false,
                isRagdollDead = true,
                ragdollBlend = ragdollBlend,
                bodyAlpha = bodyAlpha,
                goneRemainingSec = goneRemainingSec
            )
            return
        }

        if (state == HaseebAiState.STUNNED) {
            stunRemainingSec = (stunRemainingSec - dt).coerceAtLeast(0f)
            audioEngine.setHuntMusicActive(false)
            if (stunRemainingSec <= 0f) {
                if (pendingTaserDeath) {
                    pendingTaserDeath = false
                    stunIsTaser = false
                    isRagdollDead = true
                    ragdollElapsedSec = 0f
                    ragdollBlend = 0f
                    bodyAlpha = 1f
                    goneRemainingSec = pendingGoneDurationSec
                    pendingGoneDurationSec = 0f
                    blindRemainingSec = 0f
                    state = HaseebAiState.DEAD_GONE
                    stateTimer = 0f
                    hasLastSeen = false
                    lostSightTimer = 0f
                    activeNoiseUrgency = 0f
                    snapshot = HaseebSnapshot(
                        isActive = true,
                        position = Vec3(posX, posY, posZ),
                        yawDeg = yawDeg,
                        walkCycle = walkCycle,
                        headShakeDeg = 0f,
                        knockoutSwingDeg = 0f,
                        armThrowDeg = 0f,
                        bodyLeanDeg = 0f,
                        aiState = HaseebAiState.DEAD_GONE,
                        distanceToPlayer = dist3dWeighted(posX, posY, posZ, playerPos.x, playerPos.y, playerPos.z),
                        hasLineOfSight = false,
                        alertLabel = null,
                        stunRemainingSec = 0f,
                        blindRemainingSec = 0f,
                        stunIsTaser = false,
                        isRagdollDead = true,
                        ragdollBlend = 0f,
                        bodyAlpha = 1f,
                        goneRemainingSec = goneRemainingSec
                    )
                    return
                } else {
                    stunIsTaser = false
                    blindRemainingSec = PEPPER_BLIND_DURATION_SEC
                    enterDisappointedSearch(playerPos.x, playerPos.y, playerPos.z, playSound = false)
                    stateTimer = 1.0f
                    updateSnapshot(playerPos.x, playerPos.y, playerPos.z, hasLos = false)
                    return
                }
            }
            snapshot = HaseebSnapshot(
                isActive = true,
                position = Vec3(posX, posY, posZ),
                yawDeg = yawDeg,
                walkCycle = walkCycle,
                headShakeDeg = if (stunIsTaser) sin(aiClock * 11.5f) * 20f else sin(aiClock * 8.5f) * 24f,
                knockoutSwingDeg = 0f,
                armThrowDeg = 0f,
                bodyLeanDeg = if (stunIsTaser) 26f else 18f,
                aiState = HaseebAiState.STUNNED,
                distanceToPlayer = dist3dWeighted(posX, posY, posZ, playerPos.x, playerPos.y, playerPos.z),
                hasLineOfSight = false,
                stunRemainingSec = stunRemainingSec,
                stunIsTaser = stunIsTaser,
                blindRemainingSec = 0f,
                isRagdollDead = false,
                ragdollBlend = 0f,
                bodyAlpha = 1f,
                goneRemainingSec = 0f,
                alertLabel = "HASEEB STUNNED (${ceil(stunRemainingSec).toInt()}s) — RUN!"
            )
            return
        }

        if (blindRemainingSec > 0f) {
            blindRemainingSec = (blindRemainingSec - dt).coerceAtLeast(0f)
        }

        if (state == HaseebAiState.WAITING_AT_HIDE) {
            stateTimer += dt
            crouchPeerBlend = (crouchPeerBlend + dt * 4.5f).coerceAtMost(1f)
            prevAnimState = HaseebAiState.WAITING_AT_HIDE
            val hx = if (hasHideSpotPos) hideTargetX else playerPos.x
            val hz = if (hasHideSpotPos) hideTargetZ else playerPos.z
            val dx = hx - posX
            val dz = hz - posZ
            if (dx * dx + dz * dz > 0.0025f) {
                val targetYaw = atan2(dx.toDouble(), dz.toDouble()).toFloat() * RAD_TO_DEG
                yawDeg = smoothAngleToward(yawDeg, targetYaw, 280f * dt)
            }
            audioEngine.setHuntMusicActive(true)

            if (!isPlayerHidden || stateTimer >= 2.70f) {
                triggerCatch(playerPos.x, playerPos.z, onPlayerCaught)
                return
            }

            snapshot = HaseebSnapshot(
                isActive = true,
                position = Vec3(posX, posY, posZ),
                yawDeg = yawDeg,
                walkCycle = walkCycle,
                headShakeDeg = sin(stateTimer * 4.8f) * 14f,
                knockoutSwingDeg = 0f,
                armThrowDeg = 0f,
                bodyLeanDeg = 28f,
                aiState = HaseebAiState.WAITING_AT_HIDE,
                distanceToPlayer = dist3dWeighted(posX, posY, posZ, playerPos.x, playerPos.y, playerPos.z),
                hasLineOfSight = true,
                alertLabel = "HASEEB PEERS AT YOUR HIDING SPOT...",
                crouchPeerBlend = crouchPeerBlend
            )
            return
        }

        // ---------------------------------------------------------------------
        // 1. TRUE 3D PITCH-AWARE MULTI-ELEVATION VISION + PROXIMITY BODY SENSE
        // ---------------------------------------------------------------------
        val px = playerPos.x
        val py = playerPos.y
        val pz = playerPos.z
        val horizDx = px - posX
        val horizDz = pz - posZ
        val horizDist = sqrt(horizDx * horizDx + horizDz * horizDz)
        val baseYDiff = abs(py - posY)

        val eyeX = posX
        val eyeY = posY + HASEEB_EYE_HEIGHT
        val eyeZ = posZ

        val headY = py + (if (isPlayerCrouching) 0.88f else 1.65f)
        val chestY = py + (if (isPlayerCrouching) 0.55f else 1.00f)
        val shinY = py + 0.35f

        val maxVisionRange = when (difficulty) {
            DifficultyLevel.EASY -> 13.5f
            DifficultyLevel.NORMAL -> 16.0f
            DifficultyLevel.HARD -> 18.5f
            DifficultyLevel.PRACTICE -> 0f
        }
        val isAlertedState = state == HaseebAiState.CHASING ||
            state == HaseebAiState.INVESTIGATING_NOISE ||
            state == HaseebAiState.DISAPPOINTED_SEARCH
        // Strictly forward-facing visual field of view (never behind his head)
        val maxHalfYawDeg = if (isAlertedState) 72f else 56f

        val inFrontFov = if (horizDist < 0.06f) {
            false
        } else {
            val angleToPlayer = atan2(horizDx.toDouble(), horizDz.toDouble()).toFloat() * RAD_TO_DEG
            abs(normalizeAngleDelta(angleToPlayer - yawDeg)) <= maxHalfYawDeg
        }

        val coneVision = inFrontFov &&
            baseYDiff <= 4.2f &&
            (canSeeSample(eyeX, eyeY, eyeZ, px, headY, pz, horizDist, maxVisionRange) ||
                canSeeSample(eyeX, eyeY, eyeZ, px, chestY, pz, horizDist, maxVisionRange) ||
                canSeeSample(eyeX, eyeY, eyeZ, px, shinY, pz, horizDist, maxVisionRange))

        val playerInTunnel = isInsideTunnel(px, py, pz)
        val haseebInTunnel = isInsideTunnel(posX, posY, posZ)
        val tunnelOccluded = playerInTunnel && (
            (!haseebInTunnel && (tunnelWatchActive || horizDist > 2.6f)) ||
                (haseebInTunnel && horizDist > 3.2f)
            )
        val isBlind = blindRemainingSec > 0f
        val canSeePlayer = !isBlind && coneVision && !isPlayerHidden && !tunnelOccluded

        // If Haseeb sees the player enter the crouch tunnel, pause 3–4 seconds then walk at patrol speed to the opposite end
        if (!isBlind && !wasPlayerInTunnelLastTick && playerInTunnel && !haseebInTunnel) {
            val sawEnterTunnel = (state == HaseebAiState.CHASING && recentLosTimer < 0.50f) ||
                (coneVision && horizDist < 13.5f)
            if (sawEnterTunnel) {
                tunnelWatchActive = true
                tunnelWatchPhase = 1
                tunnelWaitTimer = 3.0f + rng.nextFloat()
                if (py < -1.5f) {
                    // Entered from Basement -> walk around to Tool Shed side
                    tunnelTargetX = -6.75f
                    tunnelTargetY = 0.0f
                    tunnelTargetZ = -15.2f
                } else {
                    // Entered from Tool Shed -> walk around to Basement side
                    tunnelTargetX = -1.5f
                    tunnelTargetY = -3.0f
                    tunnelTargetZ = -7.3f
                }
                state = HaseebAiState.PATROL
                patrolPauseTimer = 0f
                hasLastSeen = false
                lostSightTimer = 0f
                sawPlayerEnterHide = false
                heardHideNotSeen = false
                hasHideSpotPos = false
                hasDisappointedLook = false
                resetProgressWindow()
                audioEngine.setHuntMusicActive(false)
            }
        }
        wasPlayerInTunnelLastTick = playerInTunnel
        if (canSeePlayer) {
            recentLosTimer = 0f
        } else {
            recentLosTimer += dt
        }

        // Detect hiding transition:
        // - If Haseeb directly SAW the player duck into a hiding spot (coneVision), he locks on (CHASING -> WAITING_AT_HIDE)
        // - If Haseeb only HEARD a nearby hide door/bed rustle on the same floor with NO wall in between, he turns & investigates the sound instead of wall-hacking!
        if (!wasPlayerHiddenLastTick && isPlayerHidden) {
            val sawDirectHide = !isBlind && coneVision && horizDist < 14.5f && baseYDiff <= 4.2f
            val heardHideUnobstructed = !sawDirectHide &&
                horizDist <= 4.5f &&
                baseYDiff <= 1.8f &&
                hasClear3dRay(eyeX, eyeY, eyeZ, px, chestY, pz, unlockedDoorsBlock = true)
            sawPlayerEnterHide = sawDirectHide
            heardHideNotSeen = false
            if (sawPlayerEnterHide) {
                hasHideSpotPos = true
                hideTargetX = px
                hideTargetY = py
                hideTargetZ = pz
                if (state != HaseebAiState.CHASING) {
                    audioEngine.playHaseebAlert(sourcePos = Vec3(posX, posY, posZ))
                    stateTimer = 0f
                }
                patrolPauseTimer = 0f
                state = HaseebAiState.CHASING
                hasLastSeen = true
                lastSeenX = px
                lastSeenY = py
                lastSeenZ = pz
                lostSightTimer = 0f
                routeToCoords(px, py, pz)
                chaseReplanTimer = CHASE_REPLAN_INTERVAL
                audioEngine.setHuntMusicActive(true)
            } else {
                hasHideSpotPos = false
                if (heardHideUnobstructed && state != HaseebAiState.CHASING) {
                    activeNoiseUrgency = maxOf(activeNoiseUrgency, 0.72f)
                    patrolPauseTimer = 0f
                    state = HaseebAiState.INVESTIGATING_NOISE
                    stateTimer = 0f
                    hasTargetWorldPos = true
                    targetWorldX = px
                    targetWorldY = py
                    targetWorldZ = pz
                    routeToCoords(px, py, pz)
                }
            }
        }
        if (!isPlayerHidden) {
            sawPlayerEnterHide = false
            heardHideNotSeen = false
            hasHideSpotPos = false
        }
        wasPlayerHiddenLastTick = isPlayerHidden

        // ---------------------------------------------------------------------
        // 2. STATE TRANSITIONS
        // ---------------------------------------------------------------------
        if (canSeePlayer) {
            tunnelWatchActive = false
            tunnelWatchPhase = 0
            tunnelWaitTimer = 0f
            val enteringChase = state != HaseebAiState.CHASING
            if (enteringChase) {
                audioEngine.playHaseebAlert(sourcePos = Vec3(posX, posY, posZ))
                stateTimer = 0f
                chaseReplanTimer = 0f
            }
            if (state == HaseebAiState.PLACING_TRAP) {
                trapPlaceTimer = 0f
                trapPlaceBlend = 0f
                trapPlaceCallback = null
                hasTrapPlaceTarget = false
            }
            patrolPauseTimer = 0f
            hasDisappointedLook = false
            state = HaseebAiState.CHASING
            hasLastSeen = true
            lastSeenX = px
            lastSeenY = py
            lastSeenZ = pz
            lostSightTimer = 0f
            audioEngine.setHuntMusicActive(true)
            if (enteringChase) {
                routeToCoords(px, py, pz)
                chaseReplanTimer = CHASE_REPLAN_INTERVAL
            }
        } else if (state == HaseebAiState.CHASING) {
            // Right on the tick LOS breaks, project LKP briefly along player velocity through doorways/stairs
            if (lostSightTimer == 0f && !isPlayerHidden) {
                val speedSq = playerVelX * playerVelX + playerVelZ * playerVelZ
                if (speedSq > 0.25f) {
                    val projX = lastSeenX + playerVelX * 0.42f
                    val projY = lastSeenY + playerVelY * 0.35f
                    val projZ = lastSeenZ + playerVelZ * 0.42f
                    if (hasClearWalkSegment(lastSeenX, lastSeenY, lastSeenZ, projX, projY, projZ)) {
                        lastSeenX = projX
                        lastSeenY = projY
                        lastSeenZ = projZ
                    }
                }
                routeToCoords(lastSeenX, lastSeenY, lastSeenZ)
                chaseReplanTimer = CHASE_REPLAN_INTERVAL
            }

            if (isPlayerHidden && sawPlayerEnterHide) {
                val htx = if (hasHideSpotPos) hideTargetX else px
                val htz = if (hasHideSpotPos) hideTargetZ else pz
                val hdx = htx - posX
                val hdz = htz - posZ
                val distToHide = sqrt(hdx * hdx + hdz * hdz)
                if (distToHide < 1.30f && baseYDiff < 1.4f) {
                    state = HaseebAiState.WAITING_AT_HIDE
                    stateTimer = 0f
                    return
                }
                lostSightTimer += dt
                if (lostSightTimer > 12.0f) {
                    sawPlayerEnterHide = false
                    heardHideNotSeen = false
                    hasHideSpotPos = false
                    enterDisappointedSearch(px, py, pz)
                }
            } else {
                lostSightTimer += dt
                val lx = if (hasLastSeen) lastSeenX else px
                val ly = if (hasLastSeen) lastSeenY else py
                val lz = if (hasLastSeen) lastSeenZ else pz
                val ldx = lx - posX
                val ldz = lz - posZ
                val distToLkp = sqrt(ldx * ldx + ldz * ldz)
                if (isPlayerHidden) {
                    if ((distToLkp < 1.35f && abs(ly - posY) < 1.4f) || lostSightTimer > 2.4f) {
                        enterDisappointedSearch(px, py, pz)
                    }
                } else {
                    val maxLostTime = when (difficulty) {
                        DifficultyLevel.EASY -> 3.0f
                        DifficultyLevel.NORMAL -> 3.6f
                        DifficultyLevel.HARD -> 4.4f
                        DifficultyLevel.PRACTICE -> 2.0f
                    }
                    if ((distToLkp < 1.05f && abs(ly - posY) < 1.4f && lostSightTimer > 0.6f) ||
                        lostSightTimer > maxLostTime
                    ) {
                        enterDisappointedSearch(px, py, pz)
                    }
                }
            }
        }

        // ---------------------------------------------------------------------
        // 3. MOVEMENT & BEHAVIOR EXECUTION
        // ---------------------------------------------------------------------
        val dayBonus = (currentDay - 1) * 0.05f
        val patrolSpeed = difficulty.patrolSpeed + dayBonus
        val investigateSpeed = (difficulty.patrolSpeed + difficulty.chaseSpeed) * 0.5f + dayBonus
        val chaseSpeed = difficulty.chaseSpeed + dayBonus
        val chaseTurnRate = when (difficulty) {
            DifficultyLevel.EASY -> 240f
            DifficultyLevel.NORMAL -> 290f
            DifficultyLevel.HARD -> 340f
            DifficultyLevel.PRACTICE -> 240f
        }

        if (state != HaseebAiState.PLACING_TRAP &&
            state != HaseebAiState.DISAPPOINTED_SEARCH &&
            !(state == HaseebAiState.PATROL && patrolPauseTimer > 0f)
        ) {
            openNearbyUnlockedDoors()
        }
        val prevWalkCycle = walkCycle

        when (state) {
            HaseebAiState.PATROL -> {
                audioEngine.setHuntMusicActive(false)
                maybeClosePassedPatrolDoor()
                if (tunnelWatchActive) {
                    if (tunnelWatchPhase == 1) {
                        tunnelWaitTimer -= dt
                        patrolLookPhase += dt * 1.8f
                        if (tunnelWaitTimer <= 0f) {
                            tunnelWatchPhase = 2
                            routeToCoords(tunnelTargetX, tunnelTargetY, tunnelTargetZ)
                        }
                    } else if (tunnelWatchPhase == 2) {
                        val tdx = tunnelTargetX - posX
                        val tdz = tunnelTargetZ - posZ
                        val distToPortal = sqrt(tdx * tdx + tdz * tdz)
                        if (distToPortal < 1.25f && abs(tunnelTargetY - posY) < 1.2f) {
                            tunnelWatchActive = false
                            tunnelWatchPhase = 0
                            enterDisappointedSearch(px, py, pz)
                        } else {
                            followCurrentPath(dt, patrolSpeed, maxTurnRateDeg = 215f) {
                                tunnelWatchActive = false
                                tunnelWatchPhase = 0
                                enterDisappointedSearch(px, py, pz)
                            }
                        }
                    }
                } else if (patrolPauseTimer > 0f) {
                    patrolPauseTimer -= dt
                    patrolLookPhase += dt * 2.4f
                    if (patrolPauseTimer <= 0f) {
                        isFirstDayPatrolLoop = false
                        pickRandomPatrolPath()
                    }
                } else {
                    followCurrentPath(dt, patrolSpeed, maxTurnRateDeg = 215f) {
                        isFirstDayPatrolLoop = false
                        patrolPauseTimer = when (difficulty) {
                            DifficultyLevel.EASY -> 1.0f + rng.nextFloat() * 0.6f
                            DifficultyLevel.NORMAL -> 0.60f + rng.nextFloat() * 0.50f
                            DifficultyLevel.HARD -> 0.35f + rng.nextFloat() * 0.35f
                            DifficultyLevel.PRACTICE -> 0.8f
                        }
                        patrolLookPhase = 0f
                    }
                }
            }

            HaseebAiState.INVESTIGATING_NOISE -> {
                audioEngine.setHuntMusicActive(false)
                maybeClosePassedPatrolDoor()
                if (hasTargetWorldPos) {
                    val tdx = targetWorldX - posX
                    val tdz = targetWorldZ - posZ
                    if (sqrt(tdx * tdx + tdz * tdz) < 1.15f && abs(targetWorldY - posY) < 1.2f) {
                        activeNoiseUrgency = 0f
                        enterDisappointedSearch(px, py, pz)
                    } else {
                        followCurrentPath(dt, investigateSpeed, maxTurnRateDeg = 240f) {
                            activeNoiseUrgency = 0f
                            enterDisappointedSearch(px, py, pz)
                        }
                    }
                } else {
                    followCurrentPath(dt, investigateSpeed, maxTurnRateDeg = 240f) {
                        activeNoiseUrgency = 0f
                        enterDisappointedSearch(px, py, pz)
                    }
                }
            }

            HaseebAiState.CHASING -> {
                maybeClosePassedPatrolDoor()
                val tx: Float
                val ty: Float
                val tz: Float
                when {
                    canSeePlayer -> {
                        tx = px; ty = py; tz = pz
                    }
                    isPlayerHidden && sawPlayerEnterHide && hasHideSpotPos -> {
                        tx = hideTargetX; ty = hideTargetY; tz = hideTargetZ
                    }
                    hasLastSeen -> {
                        tx = lastSeenX; ty = lastSeenY; tz = lastSeenZ
                    }
                    else -> {
                        tx = px; ty = py; tz = pz
                    }
                }

                if (canSeePlayer && baseYDiff < 1.45f && horizDist < 1.28f) {
                    triggerCatch(px, pz, onPlayerCaught)
                    return
                }

                val tdx = tx - posX
                val tdz = tz - posZ
                val targetHoriz = sqrt(tdx * tdx + tdz * tdz)
                val sameFloorOrRampChase = abs(ty - posY) < 0.75f || onSameStairRamp(posX, posZ, tx, tz)
                val clearDirectWalk = targetHoriz < 7.5f &&
                    sameFloorOrRampChase &&
                    hasClearWalkSegment(posX, posY, posZ, tx, ty, tz)

                if (clearDirectWalk) {
                    directPursuitLockSec = 0.35f
                } else if (directPursuitLockSec > 0f) {
                    if (targetHoriz >= 8.0f ||
                        !sameFloorOrRampChase ||
                        !hasClear3dRay(posX, posY + 1.15f, posZ, tx, ty + 1.15f, tz, unlockedDoorsBlock = false)
                    ) {
                        directPursuitLockSec = 0f
                    } else {
                        directPursuitLockSec = (directPursuitLockSec - dt).coerceAtLeast(0f)
                    }
                }

                if (clearDirectWalk || directPursuitLockSec > 0f) {
                    moveDirectWithObstacleSteer(tx, ty, tz, chaseSpeed, dt, maxTurnRateDeg = chaseTurnRate)
                    monitorProgressWindow(tx, ty, tz, dt, isDirectPursuit = true)
                    chaseReplanTimer = 0f
                } else {
                    chaseReplanTimer -= dt
                    val targetFloorChanged = abs(ty - chasePathGoalY) > 1.2f
                    if (smoothPathLen == 0 ||
                        pathIndex >= smoothPathLen ||
                        chaseReplanTimer <= 0f ||
                        targetFloorChanged
                    ) {
                        val useHysteresis = smoothPathLen > 0 && pathIndex < smoothPathLen
                        routeToCoords(tx, ty, tz, allowHysteresis = useHysteresis)
                        chaseReplanTimer = CHASE_REPLAN_INTERVAL
                    }
                    if (smoothPathLen <= 1 &&
                        abs(ty - posY) < 0.75f &&
                        targetHoriz < 6.5f &&
                        hasClear3dRay(posX, posY + 1.15f, posZ, tx, ty + 1.15f, tz, unlockedDoorsBlock = false)
                    ) {
                        moveDirectWithObstacleSteer(tx, ty, tz, chaseSpeed, dt, maxTurnRateDeg = chaseTurnRate)
                        monitorProgressWindow(tx, ty, tz, dt, isDirectPursuit = true)
                    } else {
                        followCurrentPath(dt, chaseSpeed, maxTurnRateDeg = chaseTurnRate) {
                            if (hasClearWalkSegment(posX, posY, posZ, tx, ty, tz)) {
                                moveToward(tx, ty, tz, chaseSpeed, dt, maxTurnRateDeg = chaseTurnRate)
                            } else {
                                moveDirectWithObstacleSteer(tx, ty, tz, chaseSpeed, dt, maxTurnRateDeg = chaseTurnRate)
                            }
                        }
                    }
                }
            }

            HaseebAiState.DISAPPOINTED_SEARCH -> {
                audioEngine.setHuntMusicActive(false)
                stateTimer += dt
                if (hasDisappointedLook) {
                    // Subtle suspicious scan toward nearest hiding spot + left/right room sweep
                    val sweepYaw = disappointedLookYaw + sin(stateTimer * 2.4f) * 32f
                    yawDeg = smoothAngleToward(yawDeg, sweepYaw, 150f * dt)
                }
                val searchDuration = when (difficulty) {
                    DifficultyLevel.HARD -> 2.1f
                    else -> 2.5f
                }
                if (stateTimer >= searchDuration) {
                    state = HaseebAiState.PATROL
                    stateTimer = 0f
                    patrolPauseTimer = 0f
                    hasDisappointedLook = false
                    resetProgressWindow()
                    pickRandomPatrolPath()
                }
            }

            HaseebAiState.PLACING_TRAP -> {
                audioEngine.setHuntMusicActive(false)
                trapPlaceTimer += dt
                val p = (trapPlaceTimer / trapPlaceDuration).coerceIn(0f, 1f)
                // Smooth kneel down (0..0.35), hold low while setting jaws (0.35..0.65), stand back up (0.65..1.0)
                trapPlaceBlend = when {
                    p < 0.35f -> {
                        val t = p / 0.35f
                        t * t * (3f - 2f * t)
                    }
                    p < 0.65f -> 1f
                    else -> {
                        val t = ((1f - p) / 0.35f).coerceIn(0f, 1f)
                        t * t * (3f - 2f * t)
                    }
                }
                if (hasTrapPlaceTarget) {
                    val tdx = trapPlaceTargetX - posX
                    val tdz = trapPlaceTargetZ - posZ
                    if (tdx * tdx + tdz * tdz > 0.01f) {
                        val targetYaw = atan2(tdx.toDouble(), tdz.toDouble()).toFloat() * RAD_TO_DEG
                        yawDeg = smoothAngleToward(yawDeg, targetYaw, 260f * dt)
                    }
                }
                if (!trapPlaceImpactFired && p >= 0.48f) {
                    trapPlaceImpactFired = true
                    val cb = trapPlaceCallback
                    trapPlaceCallback = null
                    cb?.invoke()
                }
                if (p >= 1f) {
                    state = trapPlaceReturnState
                    trapPlaceTimer = 0f
                    trapPlaceBlend = 0f
                    trapPlaceCallback = null
                    hasTrapPlaceTarget = false
                    resetProgressWindow()
                }
            }

            HaseebAiState.WAITING_AT_HIDE,
            HaseebAiState.STUNNED,
            HaseebAiState.KNOCKING_OUT_PLAYER,
            HaseebAiState.BALCONY_THROW,
            HaseebAiState.DEAD_GONE -> Unit
        }

        val movedThisTick = (walkCycle - prevWalkCycle) / 5.0f
        if (movedThisTick > 0.001f) {
            haseebStepAcc += movedThisTick
            if (haseebStepAcc >= 1.02f) {
                haseebStepAcc = 0f
                val stepDist = dist3dWeighted(posX, posY, posZ, px, py, pz)
                val hPos = Vec3(posX, posY, posZ)
                audioEngine.playHaseebFootstep(
                    stepDist,
                    chasing = state == HaseebAiState.CHASING,
                    surface = HouseLayoutBuilder.getFootstepSurface(hPos),
                    sourcePos = hPos
                )
            }
        }

        if (state == HaseebAiState.CHASING && prevAnimState != HaseebAiState.CHASING) {
            lungeTimer = 0.55f
        }
        prevAnimState = state

        crouchPeerBlend = (crouchPeerBlend - dt * 4.0f).coerceAtLeast(0f)

        val inTwitchState = (state == HaseebAiState.PATROL && patrolPauseTimer > 0f) ||
            state == HaseebAiState.DISAPPOINTED_SEARCH
        if (inTwitchState) {
            twitchTimer -= dt
            if (twitchTimer <= 0f) {
                headTwitchDeg = if (rng.nextBoolean()) 16f else -16f
                twitchTimer = 0.45f + rng.nextFloat() * 0.90f
            }
        }
        headTwitchDeg *= maxOf(0f, 1f - dt * 10f)

        updateSnapshot(px, py, pz, canSeePlayer)
    }

    // =========================================================================
    // TRUE 3D VISION & ZERO-ALLOCATION RAYCASTING
    // =========================================================================

    private fun canSeeSample(
        eyeX: Float, eyeY: Float, eyeZ: Float,
        tx: Float, ty: Float, tz: Float,
        horizDist: Float,
        maxVisionRange: Float
    ): Boolean {
        val dy = ty - eyeY
        if (abs(dy) > 4.2f) return false
        val dx = tx - eyeX
        val dz = tz - eyeZ
        val dist3d = sqrt(dx * dx + dy * dy + dz * dz)
        if (dist3d > maxVisionRange) return false
        val pitchDeg = atan2(abs(dy).toDouble(), maxOf(0.08f, horizDist).toDouble()).toFloat() * RAD_TO_DEG
        if (pitchDeg > 65f) return false
        return hasClear3dRay(eyeX, eyeY, eyeZ, tx, ty, tz, unlockedDoorsBlock = true)
    }

    private fun hasClear3dRay(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        unlockedDoorsBlock: Boolean = true
    ): Boolean {
        if (losBlockingBoxes.isEmpty()) {
            return lineOfSightFn(Vec3(x0, y0, z0), Vec3(x1, y1, z1))
        }
        val dx = x1 - x0
        val dy = y1 - y0
        val dz = z1 - z0
        val dist = sqrt(dx * dx + dy * dy + dz * dz)
        if (dist < 0.08f) return true
        val invDist = 1f / dist
        val dirX = dx * invDist
        val dirY = dy * invDist
        val dirZ = dz * invDist

        for (i in losBlockingBoxes.indices) {
            if (rayIntersectsAabb(x0, y0, z0, dirX, dirY, dirZ, dist, losBlockingBoxes[i])) {
                return false
            }
        }
        for (i in doors.indices) {
            val d = doors[i]
            val isLocked = d.lockType != DoorLockType.NONE && !d.isUnlocked
            if (!unlockedDoorsBlock && !isLocked) continue
            if (rayIntersectsOrientedDoor(d, x0, y0, z0, dirX, dirY, dirZ, dist, d.currentYawDeg)) {
                return false
            }
        }
        return true
    }

    private fun rayIntersectsAabb(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        maxDist: Float,
        box: Aabb
    ): Boolean {
        var tMin = 0f
        var tMax = maxDist

        // X slab
        if (abs(dx) < 1e-6f) {
            if (ox < box.minX || ox > box.maxX) return false
        } else {
            val inv = 1f / dx
            var t1 = (box.minX - ox) * inv
            var t2 = (box.maxX - ox) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            if (t1 > tMin) tMin = t1
            if (t2 < tMax) tMax = t2
            if (tMin > tMax) return false
        }

        // Y slab
        if (abs(dy) < 1e-6f) {
            if (oy < box.minY || oy > box.maxY) return false
        } else {
            val inv = 1f / dy
            var t1 = (box.minY - oy) * inv
            var t2 = (box.maxY - oy) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            if (t1 > tMin) tMin = t1
            if (t2 < tMax) tMax = t2
            if (tMin > tMax) return false
        }

        // Z slab
        if (abs(dz) < 1e-6f) {
            if (oz < box.minZ || oz > box.maxZ) return false
        } else {
            val inv = 1f / dz
            var t1 = (box.minZ - oz) * inv
            var t2 = (box.maxZ - oz) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            if (t1 > tMin) tMin = t1
            if (t2 < tMax) tMax = t2
            if (tMin > tMax) return false
        }

        return tMin in 0f..maxDist
    }

    private fun rayIntersectsOrientedDoor(
        door: DoorEntity,
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        maxDist: Float,
        panelYawDeg: Float
    ): Boolean {
        val rad = panelYawDeg * DEG_TO_RAD
        val ux = cos(rad)
        val uz = -sin(rad)
        val vx = -uz
        val vz = ux

        val rx = ox - door.hingePos.x
        val rz = oz - door.hingePos.z
        val lox = rx * ux + rz * uz
        val loy = oy - door.hingePos.y
        val loz = rx * vx + rz * vz

        val ldx = dx * ux + dz * uz
        val ldy = dy
        val ldz = dx * vx + dz * vz

        val halfT = maxOf(0.05f, door.thickness * 0.5f)
        var tMin = 0f
        var tMax = maxDist

        // Local X (-0.04 .. width + 0.04)
        if (abs(ldx) < 1e-6f) {
            if (lox < -0.04f || lox > door.width + 0.04f) return false
        } else {
            val inv = 1f / ldx
            var t1 = (-0.04f - lox) * inv
            var t2 = (door.width + 0.04f - lox) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            if (t1 > tMin) tMin = t1
            if (t2 < tMax) tMax = t2
            if (tMin > tMax) return false
        }

        // Local Y (0 .. height)
        if (abs(ldy) < 1e-6f) {
            if (loy < 0f || loy > door.height) return false
        } else {
            val inv = 1f / ldy
            var t1 = (0f - loy) * inv
            var t2 = (door.height - loy) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            if (t1 > tMin) tMin = t1
            if (t2 < tMax) tMax = t2
            if (tMin > tMax) return false
        }

        // Local Z (-halfT .. halfT)
        if (abs(ldz) < 1e-6f) {
            if (loz < -halfT || loz > halfT) return false
        } else {
            val inv = 1f / ldz
            var t1 = (-halfT - loz) * inv
            var t2 = (halfT - loz) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            if (t1 > tMin) tMin = t1
            if (t2 < tMax) tMax = t2
            if (tMin > tMax) return false
        }

        return tMin in 0f..maxDist
    }

    // =========================================================================
    // ELEVATION- & STAIR-AWARE WALKABILITY + SUPPORT CONTINUITY
    // =========================================================================

    private fun onSameStairRamp(x0: Float, z0: Float, x1: Float, z1: Float): Boolean {
        for (i in stairRamps.indices) {
            val r = stairRamps[i]
            if (r.containsXZ(x0, z0) && r.containsXZ(x1, z1)) return true
        }
        return false
    }

    private fun hasFloorOrStairSupportAt(x: Float, y: Float, z: Float, tolerance: Float): Boolean {
        for (i in stairRamps.indices) {
            val r = stairRamps[i]
            if (r.containsXZ(x, z) && abs(r.heightAtZ(z) - y) <= tolerance) return true
        }
        for (i in floorSupports.indices) {
            val f = floorSupports[i]
            if (f.containsXZ(x, z) && abs(f.surfaceY - y) <= tolerance) return true
        }
        return false
    }

    private fun hasClearWalkSegment(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float
    ): Boolean {
        val dx = x1 - x0
        val dy = y1 - y0
        val dz = z1 - z0
        val distXZ = sqrt(dx * dx + dz * dz)
        val absDy = abs(dy)

        if (distXZ < 0.12f && absDy < 0.75f) return true

        val hasFloors = floorSupports.isNotEmpty() || stairRamps.isNotEmpty()
        if (!hasFloors) {
            if (absDy > 3.5f) return false
        } else if (absDy > 0.75f) {
            // Must follow a valid StairRamp slope smoothly without dropping into stairwell void
            if (absDy > 3.25f) return false
            var sharedRamp = false
            for (i in stairRamps.indices) {
                val r = stairRamps[i]
                val margin = 0.45f
                if (x0 in (r.minX - margin)..(r.maxX + margin) &&
                    z0 in (r.containMinZ - margin)..(r.containMaxZ + margin) &&
                    x1 in (r.minX - margin)..(r.maxX + margin) &&
                    z1 in (r.containMinZ - margin)..(r.containMaxZ + margin)
                ) {
                    sharedRamp = true
                    break
                }
            }
            if (!sharedRamp) return false
            // Verify intermediate samples stay close to stair/landing surface
            for (s in 1..3) {
                val t = s * 0.25f
                if (!hasFloorOrStairSupportAt(x0 + dx * t, y0 + dy * t, z0 + dz * t, 0.58f)) {
                    return false
                }
            }
        } else if (distXZ > 0.75f) {
            // Flat floor: prevent cutting across open Foyer/Basement stairwell voids
            val steps = if (distXZ > 3.2f) 4 else 2
            val inv = 1f / (steps + 1)
            for (s in 1..steps) {
                val t = s * inv
                if (!hasFloorOrStairSupportAt(x0 + dx * t, y0 + dy * t, z0 + dz * t, 0.62f)) {
                    return false
                }
            }
        }

        // Check eye/chest sightline (walls & floor slabs; unlocked/swinging doors handled for AI routing)
        if (!hasClear3dRay(x0, y0 + 1.15f, z0, x1, y1 + 1.15f, z1, unlockedDoorsBlock = false)) return false

        if (distXZ < 0.12f) return true
        val dirX = dx / distXZ
        val dirZ = dz / distXZ
        val perpX = -dirZ
        val perpZ = dirX
        val dist3d = sqrt(dx * dx + dy * dy + dz * dz)
        val trimDist = (dist3d - 0.10f).coerceAtLeast(0.05f)
        val dir3X = dx / dist3d
        val dir3Y = dy / dist3d
        val dir3Z = dz / dist3d

        for (li in latOffsets.indices) {
            val lat = latOffsets[li]
            val ox = x0 + perpX * lat + dirX * 0.08f
            val oz = z0 + perpZ * lat + dirZ * 0.08f
            for (hi in bodyHeights.indices) {
                val oy = y0 + bodyHeights[hi]
                for (bi in colliders.indices) {
                    if (rayIntersectsAabb(ox, oy, oz, dir3X, dir3Y, dir3Z, trimDist, colliders[bi])) {
                        return false
                    }
                }
                for (bi in characterBarriers.indices) {
                    if (rayIntersectsAabb(ox, oy, oz, dir3X, dir3Y, dir3Z, trimDist, characterBarriers[bi])) {
                        return false
                    }
                }
                for (di in doors.indices) {
                    val door = doors[di]
                    val isLocked = door.lockType != DoorLockType.NONE && !door.isUnlocked
                    val isSwungOpen = door.isOpen &&
                        abs(door.currentYawDeg - door.closedYawDeg) >= 20f &&
                        abs(door.currentYawDeg - door.openYawDeg) <= 5f
                    if (isLocked || isSwungOpen) {
                        if (rayIntersectsOrientedDoor(door, ox, oy, oz, dir3X, dir3Y, dir3Z, trimDist, door.currentYawDeg)) {
                            return false
                        }
                    }
                }
            }
        }
        return true
    }

    private fun isInsideTunnel(x: Float, y: Float, z: Float): Boolean {
        if (x in -8.35f..-5.95f && z in -6.55f..-5.25f && y < -1.20f) return true
        if (x in -8.35f..-7.05f && z in -9.25f..-6.45f && y < -1.20f) return true
        if (x in -8.35f..-7.05f && z in -12.05f..-9.20f && y < -0.40f) return true
        if (x in -8.35f..-7.05f && z in -14.15f..-12.05f && y < 0.35f) return true
        return false
    }

    private fun isDoorBlockingForAi(door: DoorEntity): Boolean {
        if (door.lockType != DoorLockType.NONE && !door.isUnlocked) return true
        // Allow an unlocked door to pass while opening so swinging doors never push Haseeb backward into oscillation
        if (door.isOpen && (abs(door.currentYawDeg - door.closedYawDeg) < 20f || abs(door.currentYawDeg - door.openYawDeg) > 5f)) {
            return false
        }
        return true
    }

    // =========================================================================
    // CONTINUOUS WALL-SLIDE MOVEMENT & DOORWAY CENTERING (ZERO ALLOCATIONS)
    // =========================================================================

    private fun moveToward(
        tx: Float, ty: Float, tz: Float,
        speed: Float,
        dt: Float,
        maxTurnRateDeg: Float = 215f
    ): Float {
        val rawDx = tx - posX
        val rawDz = tz - posZ
        val distXZ = sqrt(rawDx * rawDx + rawDz * rawDz)
        if (distXZ < 0.02f) return 0f

        var dirX = rawDx / distXZ
        var dirZ = rawDz / distXZ

        // Automatic doorway centering when approaching unlocked/open doors within 1.2m
        if (distXZ > 0.35f) {
            for (i in doors.indices) {
                val door = doors[i]
                if (door.lockType != DoorLockType.NONE && !door.isUnlocked) continue
                if (abs(posY - door.hingePos.y) >= 1.2f) continue
                val cRad = door.closedYawDeg * DEG_TO_RAD
                val midX = door.hingePos.x + door.width * 0.5f * cos(cRad)
                val midZ = door.hingePos.z - door.width * 0.5f * sin(cRad)
                val toDoorX = midX - posX
                val toDoorZ = midZ - posZ
                val dDoorSq = toDoorX * toDoorX + toDoorZ * toDoorZ
                if (dDoorSq in 0.02f..1.44f) {
                    val dDoor = sqrt(dDoorSq)
                    val dotHeading = (toDoorX * dirX + toDoorZ * dirZ) / dDoor
                    if (dotHeading > 0.25f) {
                        val ndx = toDoorX / dDoor
                        val ndz = toDoorZ / dDoor
                        val weight = ((1.2f - dDoor) / 1.2f).coerceIn(0f, 0.55f)
                        val bx = dirX * (1f - weight) + ndx * weight
                        val bz = dirZ * (1f - weight) + ndz * weight
                        val bLen = sqrt(bx * bx + bz * bz)
                        if (bLen > 1e-4f) {
                            dirX = bx / bLen
                            dirZ = bz / bLen
                        }
                        break
                    }
                }
            }
        }

        val desiredYaw = atan2(dirX.toDouble(), dirZ.toDouble()).toFloat() * RAD_TO_DEG
        yawDeg = smoothAngleToward(yawDeg, desiredYaw, maxTurnRateDeg * dt)

        val yawDiff = abs(normalizeAngleDelta(desiredYaw - yawDeg))
        isTurningSharply = yawDiff > 65f
        val turnSpeedFactor = if (yawDiff > 95f) 0.55f else 1.0f

        val step = minOf(speed * turnSpeedFactor * dt, distXZ)
        val oldX = posX
        val oldZ = posZ
        var candX = oldX + dirX * step
        var candZ = oldZ + dirZ * step

        val bodyBottom = posY + HASEEB_BODY_BOTTOM
        val bodyTop = posY + HASEEB_BODY_TOP

        // 2-pass continuous wall-slide projection against AABBs, railing barriers & doors
        for (pass in 0 until 2) {
            fun resolveAabbList(list: List<Aabb>) {
                for (i in list.indices) {
                    val box = list[i]
                    if (!box.overlapsY(bodyBottom, bodyTop)) continue
                    val cx = candX.coerceIn(box.minX, box.maxX)
                    val cz = candZ.coerceIn(box.minZ, box.maxZ)
                    val ox = candX - cx
                    val oz = candZ - cz
                    val dSq = ox * ox + oz * oz
                    if (dSq < HASEEB_RADIUS * HASEEB_RADIUS) {
                        val nx: Float
                        val nz: Float
                        val pen: Float
                        if (dSq > 1e-8f) {
                            val d = sqrt(dSq)
                            nx = ox / d
                            nz = oz / d
                            pen = HASEEB_RADIUS - d
                        } else {
                            val dLeft = abs(candX - box.minX)
                            val dRight = abs(box.maxX - candX)
                            val dNorth = abs(candZ - box.minZ)
                            val dSouth = abs(box.maxZ - candZ)
                            val m = minOf(minOf(dLeft, dRight), minOf(dNorth, dSouth))
                            when (m) {
                                dLeft -> { nx = -1f; nz = 0f; pen = HASEEB_RADIUS + dLeft }
                                dRight -> { nx = 1f; nz = 0f; pen = HASEEB_RADIUS + dRight }
                                dNorth -> { nx = 0f; nz = -1f; pen = HASEEB_RADIUS + dNorth }
                                else -> { nx = 0f; nz = 1f; pen = HASEEB_RADIUS + dSouth }
                            }
                        }
                        candX += nx * (pen + 0.002f)
                        candZ += nz * (pen + 0.002f)
                    }
                }
            }
            resolveAabbList(colliders)
            resolveAabbList(characterBarriers)

            for (i in doors.indices) {
                val door = doors[i]
                if (!isDoorBlockingForAi(door)) continue
                if (bodyTop <= door.hingePos.y + 0.05f || bodyBottom >= door.hingePos.y + door.height - 0.05f) continue

                val rad = door.currentYawDeg * DEG_TO_RAD
                val p0x = door.hingePos.x
                val p0z = door.hingePos.z
                val segX = door.width * cos(rad)
                val segZ = -door.width * sin(rad)
                val segLenSq = segX * segX + segZ * segZ
                val t = if (segLenSq > 1e-6f) {
                    (((candX - p0x) * segX + (candZ - p0z) * segZ) / segLenSq).coerceIn(0f, 1f)
                } else 0f
                val cx = p0x + segX * t
                val cz = p0z + segZ * t
                val ox = candX - cx
                val oz = candZ - cz
                val dSq = ox * ox + oz * oz
                val combinedR = HASEEB_RADIUS + maxOf(0.045f, door.thickness * 0.5f)
                if (dSq < combinedR * combinedR) {
                    val nx: Float
                    val nz: Float
                    val pen: Float
                    if (dSq > 1e-8f) {
                        val d = sqrt(dSq)
                        nx = ox / d
                        nz = oz / d
                        pen = combinedR - d
                    } else {
                        val inv = 1f / maxOf(0.01f, sqrt(segLenSq))
                        nx = -segZ * inv
                        nz = segX * inv
                        pen = combinedR
                    }
                    candX += nx * (pen + 0.002f)
                    candZ += nz * (pen + 0.002f)
                }
            }
        }

        // Guard against tight wedges or stepping off an unguarded drop
        if (collidesAt(candX, candZ, HASEEB_RADIUS, bodyBottom, bodyTop)) {
            val tryX = oldX + dirX * step
            val tryZ = oldZ + dirZ * step
            when {
                !collidesAt(tryX, oldZ, HASEEB_RADIUS, bodyBottom, bodyTop) -> {
                    candX = tryX; candZ = oldZ
                }
                !collidesAt(oldX, tryZ, HASEEB_RADIUS, bodyBottom, bodyTop) -> {
                    candX = oldX; candZ = tryZ
                }
                else -> {
                    candX = oldX; candZ = oldZ
                }
            }
        }

        val targetYDiff = ty - posY
        val nextY = if (floorSupports.isEmpty() && stairRamps.isEmpty()) {
            posY + (targetYDiff * (step / maxOf(0.25f, distXZ))).coerceIn(-0.4f, 0.4f)
        } else {
            val solved = solveFloorY(candX, candZ, posY)
            if (abs(solved - posY) > 0.85f) {
                // Prevent walking off an upper floor ledge without stairs
                candX = oldX
                candZ = oldZ
                posY
            } else {
                solved
            }
        }

        val movedX = candX - oldX
        val movedZ = candZ - oldZ
        val movedDist = sqrt(movedX * movedX + movedZ * movedZ)
        posX = candX
        posY = nextY
        posZ = candZ
        walkCycle += movedDist * 5.0f
        return movedDist
    }

    private fun collidesAt(x: Float, z: Float, radius: Float, bottomY: Float, topY: Float): Boolean {
        for (i in colliders.indices) {
            val box = colliders[i]
            if (!box.overlapsY(bottomY, topY)) continue
            val cx = x.coerceIn(box.minX, box.maxX)
            val cz = z.coerceIn(box.minZ, box.maxZ)
            val dx = x - cx
            val dz = z - cz
            if (dx * dx + dz * dz < radius * radius) return true
        }
        for (i in characterBarriers.indices) {
            val box = characterBarriers[i]
            if (!box.overlapsY(bottomY, topY)) continue
            val cx = x.coerceIn(box.minX, box.maxX)
            val cz = z.coerceIn(box.minZ, box.maxZ)
            val dx = x - cx
            val dz = z - cz
            if (dx * dx + dz * dz < radius * radius) return true
        }
        for (i in doors.indices) {
            val door = doors[i]
            if (!isDoorBlockingForAi(door)) continue
            if (topY <= door.hingePos.y + 0.05f || bottomY >= door.hingePos.y + door.height - 0.05f) continue

            val rad = door.currentYawDeg * DEG_TO_RAD
            val p0x = door.hingePos.x
            val p0z = door.hingePos.z
            val segX = door.width * cos(rad)
            val segZ = -door.width * sin(rad)
            val segLenSq = segX * segX + segZ * segZ
            val t = if (segLenSq > 1e-6f) {
                (((x - p0x) * segX + (z - p0z) * segZ) / segLenSq).coerceIn(0f, 1f)
            } else 0f
            val cx = p0x + segX * t
            val cz = p0z + segZ * t
            val dx = x - cx
            val dz = z - cz
            val comb = radius + maxOf(0.045f, door.thickness * 0.5f)
            if (dx * dx + dz * dz < comb * comb) return true
        }
        return false
    }

    private fun solveFloorY(x: Float, z: Float, currentY: Float): Float {
        for (i in stairRamps.indices) {
            val ramp = stairRamps[i]
            if (ramp.containsXZ(x, z)) {
                val rampY = ramp.heightAtZ(z)
                if (abs(rampY - currentY) <= 1.25f) return rampY
            }
        }
        var bestY = currentY
        var bestDiff = Float.MAX_VALUE
        for (i in floorSupports.indices) {
            val floor = floorSupports[i]
            if (floor.containsXZ(x, z)) {
                val diff = abs(floor.surfaceY - currentY)
                if (diff < 1.2f && diff < bestDiff) {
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

    /**
     * Moves toward (tx, ty, tz) while tangentially steering around localized props/trees/well
     * when straight-line pursuit is clipped by a narrow trunk or prop collider.
     */
    private fun moveDirectWithObstacleSteer(
        tx: Float, ty: Float, tz: Float,
        speed: Float,
        dt: Float,
        maxTurnRateDeg: Float = 260f
    ): Float {
        val rawDx = tx - posX
        val rawDz = tz - posZ
        val distXZ = sqrt(rawDx * rawDx + rawDz * rawDz)
        if (distXZ < 0.03f) return 0f

        val baseDirX = rawDx / distXZ
        val baseDirZ = rawDz / distXZ

        // Fast path: short straight probe is completely clear
        val straightDist = minOf(0.85f, distXZ)
        val probeX0 = posX + baseDirX * straightDist
        val probeZ0 = posZ + baseDirZ * straightDist
        if (!collidesAt(posX + baseDirX * minOf(0.40f, distXZ), posZ + baseDirZ * minOf(0.40f, distXZ),
                HASEEB_RADIUS, posY + HASEEB_BODY_BOTTOM, posY + HASEEB_BODY_TOP) &&
            hasClearWalkSegment(posX, posY, posZ, probeX0, posY, probeZ0)
        ) {
            return moveToward(tx, ty, tz, speed, dt, maxTurnRateDeg)
        }

        val yawRad = yawDeg * DEG_TO_RAD
        val curFwdX = sin(yawRad)
        val curFwdZ = cos(yawRad)

        var bestSteerDeg = 0f
        var bestScore = -Float.MAX_VALUE
        var foundSteer = false

        val hasFloors = floorSupports.isNotEmpty() || stairRamps.isNotEmpty()
        val bodyBottom = posY + HASEEB_BODY_BOTTOM
        val bodyTop = posY + HASEEB_BODY_TOP

        for (i in steerAnglesDeg.indices) {
            val angleDeg = steerAnglesDeg[i]
            val angRad = angleDeg * DEG_TO_RAD
            val cosA = cos(angRad)
            val sinA = sin(angRad)
            val candDirX = baseDirX * cosA - baseDirZ * sinA
            val candDirZ = baseDirX * sinA + baseDirZ * cosA

            val checkDist = minOf(0.75f, maxOf(0.45f, distXZ))
            val checkX = posX + candDirX * checkDist
            val checkZ = posZ + candDirZ * checkDist
            val nearX = posX + candDirX * 0.34f
            val nearZ = posZ + candDirZ * 0.34f

            if (collidesAt(nearX, nearZ, HASEEB_RADIUS, bodyBottom, bodyTop)) continue
            if (collidesAt(checkX, checkZ, HASEEB_RADIUS, bodyBottom, bodyTop)) continue
            if (hasFloors && abs(solveFloorY(checkX, checkZ, posY) - posY) > 0.72f) continue

            val dotTarget = candDirX * baseDirX + candDirZ * baseDirZ
            val dotHeading = candDirX * curFwdX + candDirZ * curFwdZ
            val biasBonus = if (steerSideBiasTimer > 0f && angleDeg * steerSideBias > 0f) 0.22f else 0f
            val score = dotTarget + dotHeading * 0.32f + biasBonus
            if (score > bestScore) {
                bestScore = score
                bestSteerDeg = angleDeg
                foundSteer = true
            }
        }

        if (foundSteer && abs(bestSteerDeg) > 1f) {
            steerSideBias = if (bestSteerDeg > 0f) 1f else -1f
            steerSideBiasTimer = 0.65f
            val angRad = bestSteerDeg * DEG_TO_RAD
            val cosA = cos(angRad)
            val sinA = sin(angRad)
            val steerDirX = baseDirX * cosA - baseDirZ * sinA
            val steerDirZ = baseDirX * sinA + baseDirZ * cosA
            val steerHorizon = maxOf(1.6f, minOf(2.4f, distXZ))
            return moveToward(
                posX + steerDirX * steerHorizon,
                ty,
                posZ + steerDirZ * steerHorizon,
                speed,
                dt,
                maxTurnRateDeg
            )
        }
        return moveToward(tx, ty, tz, speed, dt, maxTurnRateDeg)
    }

    // =========================================================================
    // PATH FOLLOWING & SLIDING 0.75s PROGRESS WINDOW
    // =========================================================================

    private fun followCurrentPath(
        dt: Float,
        speed: Float,
        maxTurnRateDeg: Float = 215f,
        onArrived: () -> Unit
    ) {
        if (smoothPathLen == 0 || pathIndex >= smoothPathLen) {
            onArrived()
            return
        }

        // Dynamic string-pull lookahead along current path
        if (pathIndex + 1 < smoothPathLen) {
            val curId = smoothPath[pathIndex]
            val curDx = wpX[curId] - posX
            val curDz = wpZ[curId] - posZ
            val curDistXZ = sqrt(curDx * curDx + curDz * curDz)
            if (curDistXZ < 1.45f && abs(wpY[curId] - posY) < 0.75f) {
                val nextId = smoothPath[pathIndex + 1]
                // Never skip an intermediate doorway-approach waypoint (prevents clipping swinging door leaves like door_basement)
                if (!isNearAnyUnlockedDoorSwing(wpX[curId], wpY[curId], wpZ[curId]) &&
                    hasClearWalkSegment(posX, posY, posZ, wpX[nextId], wpY[nextId], wpZ[nextId])
                ) {
                    prevWaypointId = curId
                    pathIndex++
                    resetProgressWindow()
                }
            }
        }

        val activeWpId = smoothPath[pathIndex]
        val ax = wpX[activeWpId]
        val ay = wpY[activeWpId]
        val az = wpZ[activeWpId]

        val dx = ax - posX
        val dz = az - posZ
        val activeDistXZ = sqrt(dx * dx + dz * dz)
        val activeDy = abs(ay - posY)

        if (activeDistXZ <= ARRIVAL_XZ && activeDy <= ARRIVAL_Y) {
            resetProgressWindow()
            prevWaypointId = activeWpId
            pathIndex++
            if (pathIndex >= smoothPathLen) {
                onArrived()
            }
            return
        }

        moveToward(ax, ay, az, speed, dt, maxTurnRateDeg)

        if (monitorProgressWindow(ax, ay, az, dt, isDirectPursuit = false)) {
            if (prevWaypointId >= 0) {
                penalizeDirectedEdge(prevWaypointId, activeWpId, EDGE_PENALTY_DURATION)
            }
            val finalGoal = if (goalWaypointId >= 0) goalWaypointId else smoothPath[smoothPathLen - 1]
            val startId = findNearestReachableWaypoint(posX, posY, posZ)
            if (startId != finalGoal) {
                computePath(startId, finalGoal)
                if (smoothPathLen > pathIndex && smoothPath[pathIndex] != activeWpId) {
                    return
                }
            }
            if (state == HaseebAiState.PATROL) {
                pickRandomPatrolPath()
            } else if (state != HaseebAiState.CHASING) {
                onArrived()
            }
        }
    }

    private fun resetProgressWindow() {
        histHead = 0
        histCount = 0
        lastHistSampleTime = -10f
    }

    /**
     * Tracks net displacement toward (tx, ty, tz) over a sliding 0.75s window.
     * Returns true if displacement toward the active target dropped below 0.25m.
     */
    private fun monitorProgressWindow(
        tx: Float, ty: Float, tz: Float,
        dt: Float,
        isDirectPursuit: Boolean
    ): Boolean {
        if (isTurningSharply) {
            resetProgressWindow()
            return false
        }

        val td = abs(tx - progTargetX) + abs(ty - progTargetY) + abs(tz - progTargetZ)
        if (td > 0.65f && !isDirectPursuit) {
            resetProgressWindow()
        }
        progTargetX = tx
        progTargetY = ty
        progTargetZ = tz

        if (aiClock - lastHistSampleTime >= 0.05f || histCount == 0) {
            histTime[histHead] = aiClock
            histX[histHead] = posX
            histY[histHead] = posY
            histZ[histHead] = posZ
            histHead = (histHead + 1) % HIST_CAP
            if (histCount < HIST_CAP) histCount++
            lastHistSampleTime = aiClock
        }

        if (histCount < 4) return false

        // Find sample closest to aiClock - PROGRESS_WINDOW_SEC
        val targetAge = aiClock - PROGRESS_WINDOW_SEC
        var refIdx = -1
        for (i in 0 until histCount) {
            val idx = (histHead - histCount + i + HIST_CAP) % HIST_CAP
            if (histTime[idx] <= targetAge) {
                refIdx = idx
            } else {
                break
            }
        }
        if (refIdx < 0) return false

        val ox = histX[refIdx]
        val oy = histY[refIdx]
        val oz = histZ[refIdx]
        val dOld = dist3dWeighted(ox, oy, oz, tx, ty, tz)
        val dNow = dist3dWeighted(posX, posY, posZ, tx, ty, tz)
        val progressTowardTarget = dOld - dNow

        for (i in doors.indices) {
            val door = doors[i]
            if (door.lockType != DoorLockType.NONE && !door.isUnlocked) continue
            if (abs(posY - door.hingePos.y) >= 1.2f) continue
            val targetYaw = if (door.isOpen) door.openYawDeg else door.closedYawDeg
            if (abs(targetYaw - door.currentYawDeg) <= 10f) continue
            val cRad = door.closedYawDeg * DEG_TO_RAD
            val midX = door.hingePos.x + door.width * 0.5f * cos(cRad)
            val midZ = door.hingePos.z - door.width * 0.5f * sin(cRad)
            val dx = posX - midX
            val dz = posZ - midZ
            if (dx * dx + dz * dz < 1.65f * 1.65f) {
                resetProgressWindow()
                return false
            }
        }

        if (progressTowardTarget < PROGRESS_MIN_DISPLACEMENT) {
            resetProgressWindow()
            return true
        }
        return false
    }

    // =========================================================================
    // DOOR INTERACTIONS (OPEN AHEAD & PATROL CLOSE BEHIND)
    // =========================================================================

    private fun isNearAnyUnlockedDoorSwing(x: Float, y: Float, z: Float): Boolean {
        for (i in doors.indices) {
            val door = doors[i]
            if (door.lockType != DoorLockType.NONE && !door.isUnlocked) continue
            if (abs(y - door.hingePos.y) >= 1.25f) continue
            val rad = door.closedYawDeg * DEG_TO_RAD
            val midX = door.hingePos.x + door.width * 0.5f * cos(rad)
            val midZ = door.hingePos.z - door.width * 0.5f * sin(rad)
            val dx = x - midX
            val dz = z - midZ
            val guardR = maxOf(1.65f, door.width + 0.55f)
            if (dx * dx + dz * dz < guardR * guardR) return true
        }
        return false
    }

    private fun openNearbyUnlockedDoors() {
        val fwdX = sin(yawDeg * DEG_TO_RAD)
        val fwdZ = cos(yawDeg * DEG_TO_RAD)
        for (i in doors.indices) {
            val door = doors[i]
            if ((door.lockType != DoorLockType.NONE && !door.isUnlocked) || door.isOpen) continue
            if (abs(posY - door.hingePos.y) >= 1.4f) continue
            if (i < doorToggleCooldown.size && doorToggleCooldown[i] > 0f) continue

            val rad = door.closedYawDeg * DEG_TO_RAD
            val dirX = cos(rad)
            val dirZ = -sin(rad)
            val nX = sin(rad)
            val nZ = cos(rad)
            val midX = door.hingePos.x + door.width * 0.5f * dirX
            val midZ = door.hingePos.z + door.width * 0.5f * dirZ
            val toMidX = midX - posX
            val toMidZ = midZ - posZ
            val mdSq = toMidX * toMidX + toMidZ * toMidZ
            val hdx = door.hingePos.x - posX
            val hdz = door.hingePos.z - posZ
            val hdSq = hdx * hdx + hdz * hdz
            if (hdSq >= 2.15f * 2.15f && mdSq >= 2.05f * 2.05f) continue

            val relX = posX - door.hingePos.x
            val relZ = posZ - door.hingePos.z
            val alongProj = relX * dirX + relZ * dirZ
            val perpDist = relX * nX + relZ * nZ
            // Skip doors Haseeb is merely walking past alongside the adjacent wall
            if (alongProj < -0.35f || alongProj > door.width + 0.35f) continue
            if (abs(perpDist) > 2.10f) continue

            val md = sqrt(maxOf(1e-6f, mdSq))
            val dotFwd = (toMidX * fwdX + toMidZ * fwdZ) / md
            val recentlyClosedByMe = i < doorReopenGuard.size && doorReopenGuard[i] > 0f
            // Strongly prevent reopening a door Haseeb just closed unless chasing directly back through it
            if (recentlyClosedByMe && (state != HaseebAiState.CHASING || dotFwd < 0.50f)) continue
            if (dotFwd < 0.12f && abs(perpDist) > 0.85f) continue
            if (md > 0.95f && dotFwd < -0.10f) continue

            door.isOpen = true
            doorPushTimer = 0.55f
            if (i < doorReopenGuard.size) doorReopenGuard[i] = 0f
            if (i < doorToggleCooldown.size) doorToggleCooldown[i] = 0.70f
            if (i < doorOpenedSide.size) doorOpenedSide[i] = if (perpDist >= 0f) 1f else -1f
            val dist = if (hasLastPlayerPos) dist3dWeighted(posX, posY, posZ, lastPlayerX, lastPlayerY, lastPlayerZ) else 0f
            audioEngine.playDoorCreak(true, distance = dist, sourcePos = door.hingePos)
        }
    }

    private fun maybeClosePassedPatrolDoor() {
        if (doorCloseCooldown > 0f) return
        val fwdX = sin(yawDeg * DEG_TO_RAD)
        val fwdZ = cos(yawDeg * DEG_TO_RAD)
        val minPerp = if (state == HaseebAiState.CHASING) 1.55f else 1.30f
        val minDist = if (state == HaseebAiState.CHASING) 1.65f else 1.45f
        val minDot = if (state == HaseebAiState.CHASING) -0.45f else -0.30f
        for (i in doors.indices) {
            val door = doors[i]
            if (door.lockType != DoorLockType.NONE || !door.isOpen) continue
            if (abs(posY - door.hingePos.y) >= 1.25f) continue
            if (i < doorToggleCooldown.size && doorToggleCooldown[i] > 0f) continue
            // Wait until the door finishes opening so it never snaps shut mid-swing in front of Haseeb
            val midOpening = abs(door.currentYawDeg - door.openYawDeg) > 18f &&
                abs(door.currentYawDeg - door.closedYawDeg) > 2f
            if (midOpening) continue

            val rad = door.closedYawDeg * DEG_TO_RAD
            val dirX = cos(rad)
            val dirZ = -sin(rad)
            val nX = sin(rad)
            val nZ = cos(rad)
            val midX = door.hingePos.x + door.width * 0.5f * dirX
            val midZ = door.hingePos.z + door.width * 0.5f * dirZ
            val toDoorX = midX - posX
            val toDoorZ = midZ - posZ
            val dSq = toDoorX * toDoorX + toDoorZ * toDoorZ
            if (dSq in (minDist * minDist)..(3.60f * 3.60f)) {
                val d = sqrt(dSq)
                val dotFwd = (toDoorX * fwdX + toDoorZ * fwdZ) / d
                if (dotFwd >= minDot) continue

                val relX = posX - door.hingePos.x
                val relZ = posZ - door.hingePos.z
                val perpDist = relX * nX + relZ * nZ
                if (abs(perpDist) < minPerp) continue

                // If Haseeb opened this door, require either crossing to the opposite side or walking far away
                val openedSide = if (i < doorOpenedSide.size) doorOpenedSide[i] else 0f
                val crossedOpposite = openedSide == 0f || (perpDist * openedSide < 0f)
                if (!crossedOpposite && d < 2.65f) continue

                // Ensure closing leaf will not sweep across Haseeb's body
                val openRad = door.currentYawDeg * DEG_TO_RAD
                val segX = door.width * cos(openRad)
                val segZ = -door.width * sin(openRad)
                val segLenSq = segX * segX + segZ * segZ
                val tLeaf = if (segLenSq > 1e-6f) {
                    (((posX - door.hingePos.x) * segX + (posZ - door.hingePos.z) * segZ) / segLenSq).coerceIn(0f, 1f)
                } else 0f
                val lx = door.hingePos.x + segX * tLeaf
                val lz = door.hingePos.z + segZ * tLeaf
                val ldx = posX - lx
                val ldz = posZ - lz
                val leafClear = HASEEB_RADIUS + 0.45f
                if (ldx * ldx + ldz * ldz < leafClear * leafClear) continue

                if (state == HaseebAiState.CHASING && hasLastPlayerPos && abs(lastPlayerY - door.hingePos.y) < 1.3f) {
                    val pdx = lastPlayerX - midX
                    val pdz = lastPlayerZ - midZ
                    if (pdx * pdx + pdz * pdz < 1.2f * 1.2f) continue
                }
                door.isOpen = false
                if (i < doorReopenGuard.size) doorReopenGuard[i] = 3.5f
                if (i < doorToggleCooldown.size) doorToggleCooldown[i] = 1.2f
                if (i < doorOpenedSide.size) doorOpenedSide[i] = 0f
                doorCloseCooldown = 0.40f
                val dist = if (hasLastPlayerPos) dist3dWeighted(posX, posY, posZ, lastPlayerX, lastPlayerY, lastPlayerZ) else 0f
                audioEngine.playDoorCreak(false, distance = dist, sourcePos = door.hingePos)
                return
            }
        }
    }

    // =========================================================================
    // ZERO-ALLOCATION 3D EUCLIDEAN A* + FUNNEL STRING-PULLING
    // =========================================================================

    private fun pickRandomPatrolPath() {
        if (wpCount == 0) return
        val startId = findNearestReachableWaypoint(posX, posY, posZ)
        prevWaypointId = startId

        // Group main-floor waypoints into 3 balanced floor tiers:
        // Tier 0 = Basement (y < -2.2), Tier 1 = Ground Floor & Exterior (-0.8..0.8), Tier 2 = 2nd Floor (y > 2.2)
        // Skip stair ramp midpoints (y ~ +/-1.5) as terminal patrol destinations unless graph is custom/flat.
        var activeTiersMask = 0
        var activeTierCount = 0
        for (tier in 0..2) {
            var hasNonRecent = false
            var hasAny = false
            for (i in 0 until wpCount) {
                if (i == startId || !isWaypointDoorPassable(i)) continue
                val y = wpY[i]
                val matchesTier = when (tier) {
                    0 -> y < -2.2f
                    1 -> y in -0.8f..0.8f
                    else -> y > 2.2f
                }
                if (!matchesTier) continue
                hasAny = true
                var isRecent = false
                for (r in 0 until recentGoalCount) {
                    if (recentGoals[r] == i) {
                        isRecent = true
                        break
                    }
                }
                if (!isRecent) {
                    hasNonRecent = true
                    break
                }
            }
            if (hasAny) {
                activeTiersMask = activeTiersMask or (1 shl tier)
                activeTierCount++
            }
            if (hasNonRecent) {
                activeTiersMask = activeTiersMask or (1 shl (tier + 4))
            }
        }

        var candCount = 0
        if (activeTierCount > 0) {
            // Equal 1/3 probability across Basement, Ground Floor, and 2nd Floor
            var pickSlot = rng.nextInt(activeTierCount)
            var chosenTier = 0
            for (tier in 0..2) {
                if ((activeTiersMask and (1 shl tier)) != 0) {
                    if (pickSlot == 0) {
                        chosenTier = tier
                        break
                    }
                    pickSlot--
                }
            }
            val requireNonRecent = (activeTiersMask and (1 shl (chosenTier + 4))) != 0
            for (i in 0 until wpCount) {
                if (i == startId || !isWaypointDoorPassable(i)) continue
                val y = wpY[i]
                val matchesTier = when (chosenTier) {
                    0 -> y < -2.2f
                    1 -> y in -0.8f..0.8f
                    else -> y > 2.2f
                }
                if (!matchesTier) continue
                if (requireNonRecent) {
                    var isRecent = false
                    for (r in 0 until recentGoalCount) {
                        if (recentGoals[r] == i) {
                            isRecent = true
                            break
                        }
                    }
                    if (isRecent) continue
                }
                patrolCandidates[candCount++] = i
            }
        } else {
            // Fallback for custom single-height or artificial unit-test graphs
            for (i in 0 until wpCount) {
                if (i == startId || !isWaypointDoorPassable(i)) continue
                var isRecent = false
                for (r in 0 until recentGoalCount) {
                    if (recentGoals[r] == i) {
                        isRecent = true
                        break
                    }
                }
                if (!isRecent) patrolCandidates[candCount++] = i
            }
            if (candCount == 0) {
                for (i in 0 until wpCount) {
                    if (i != startId && isWaypointDoorPassable(i)) {
                        patrolCandidates[candCount++] = i
                    }
                }
            }
        }

        val goalId = if (candCount > 0) {
            patrolCandidates[rng.nextInt(candCount)]
        } else {
            startId
        }

        recentGoals[recentGoalWriteIdx] = goalId
        recentGoalWriteIdx = (recentGoalWriteIdx + 1) % recentGoals.size
        if (recentGoalCount < recentGoals.size) recentGoalCount++

        computePath(startId, goalId)
    }

    private fun routeToCoords(tx: Float, ty: Float, tz: Float, allowHysteresis: Boolean = false) {
        if (wpCount == 0) return

        val prevStartIdx = pathIndex
        val candCost = computeMultiSeedPath(tx, ty, tz, writeToCandidate = allowHysteresis)

        if (!allowHysteresis) {
            chasePathGoalX = tx
            chasePathGoalY = ty
            chasePathGoalZ = tz
            return
        }

        val targetMovedDx = tx - chasePathGoalX
        val targetMovedDz = tz - chasePathGoalZ
        val targetMovedSq = targetMovedDx * targetMovedDx + targetMovedDz * targetMovedDz
        val floorChanged = abs(ty - chasePathGoalY) > 1.2f
        val curRemaining = remainingSmoothPathDistance(tx, ty, tz)

        val shouldSwitch = curRemaining >= Float.MAX_VALUE * 0.5f ||
            candSmoothPathLen == 0 ||
            candCost + CHASE_SWITCH_HYSTERESIS_M < curRemaining ||
            ((floorChanged || targetMovedSq >= 1.21f) && candCost < curRemaining + 0.35f)

        if (shouldSwitch) {
            for (i in 0 until candSmoothPathLen) {
                smoothPath[i] = candSmoothPath[i]
            }
            smoothPathLen = candSmoothPathLen
            pathIndex = skipLeadingReachable(smoothPath, smoothPathLen)
            if (smoothPathLen > 0) {
                goalWaypointId = smoothPath[smoothPathLen - 1]
                prevWaypointId = smoothPath[pathIndex]
            }
            chasePathGoalX = tx
            chasePathGoalY = ty
            chasePathGoalZ = tz
            lastGoalPlayerWp = goalWaypointId
        } else {
            pathIndex = prevStartIdx
        }
    }

    private fun remainingSmoothPathDistance(tx: Float, ty: Float, tz: Float): Float {
        if (smoothPathLen == 0 || pathIndex >= smoothPathLen) return Float.MAX_VALUE
        val firstWp = smoothPath[pathIndex]
        if (!isWaypointDoorPassable(firstWp)) return Float.MAX_VALUE
        var total = dist3dWeighted(posX, posY, posZ, wpX[firstWp], wpY[firstWp], wpZ[firstWp])
        var i = pathIndex
        while (i + 1 < smoothPathLen) {
            val u = smoothPath[i]
            val v = smoothPath[i + 1]
            if (!isWaypointDoorPassable(v) || isLockedDoorBetween(u, v)) return Float.MAX_VALUE
            total += dist3dWeighted(wpX[u], wpY[u], wpZ[u], wpX[v], wpY[v], wpZ[v])
            i++
        }
        val lastWp = smoothPath[smoothPathLen - 1]
        total += dist3dWeighted(wpX[lastWp], wpY[lastWp], wpZ[lastWp], tx, ty, tz)
        return total
    }

    private fun skipLeadingReachable(pathArr: IntArray, len: Int): Int {
        var bestStartIdx = 0
        val maxProbe = minOf(len - 1, 4)
        var k = maxProbe
        while (k >= 1) {
            val nid = pathArr[k]
            if (hasClearWalkSegment(posX, posY, posZ, wpX[nid], wpY[nid], wpZ[nid])) {
                bestStartIdx = k
                break
            }
            k--
        }
        return bestStartIdx
    }

    private fun collectWaypointCandidates(
        px: Float, py: Float, pz: Float,
        outIds: IntArray,
        outCosts: FloatArray,
        isStart: Boolean
    ): Int {
        var count = 0
        val yawRad = yawDeg * DEG_TO_RAD
        val fwdX = sin(yawRad)
        val fwdZ = cos(yawRad)

        fun tryInsert(id: Int, cost: Float) {
            var pos = -1
            for (k in 0 until count) {
                if (cost < outCosts[k]) {
                    pos = k
                    break
                }
            }
            if (pos == -1) {
                if (count < outIds.size) {
                    outIds[count] = id
                    outCosts[count] = cost
                    count++
                }
            } else {
                val end = minOf(count, outIds.size - 1)
                var j = end
                while (j > pos) {
                    outIds[j] = outIds[j - 1]
                    outCosts[j] = outCosts[j - 1]
                    j--
                }
                outIds[pos] = id
                outCosts[pos] = cost
                if (count < outIds.size) count++
            }
        }

        // Pass 1: Clear walk-segment waypoints (best accuracy; no wall-clipping start/goal)
        for (i in 0 until wpCount) {
            if (!isWaypointDoorPassable(i)) continue
            val wx = wpX[i]
            val wy = wpY[i]
            val wz = wpZ[i]
            val dx = wx - px
            val dy = wy - py
            val dz = wz - pz
            val baseCost = sqrt(dx * dx + dy * dy * 1.35f + dz * dz)
            if (baseCost > 16f && abs(dy) > 3.5f) continue
            val clear = if (isStart) {
                hasClearWalkSegment(px, py, pz, wx, wy, wz)
            } else {
                hasClearWalkSegment(wx, wy, wz, px, py, pz)
            }
            if (!clear) continue
            var rankedCost = if (isStart) baseCost else baseCost * 1.15f
            if (isStart && baseCost > 0.65f) {
                val inv = 1f / maxOf(0.1f, sqrt(dx * dx + dz * dz))
                val dot = dx * inv * fwdX + dz * inv * fwdZ
                if (dot < -0.17f) {
                    // Turning backward behind Haseeb costs ~1.65m compared to continuing forward
                    rankedCost += 1.65f
                }
            }
            tryInsert(i, rankedCost)
        }
        if (count > 0) return count

        // Pass 2: Clear 3D sightline fallback on close floor range
        for (i in 0 until wpCount) {
            if (!isWaypointDoorPassable(i)) continue
            val wx = wpX[i]
            val wy = wpY[i]
            val wz = wpZ[i]
            val dx = wx - px
            val dy = wy - py
            val dz = wz - pz
            if (abs(dy) > 2.2f) continue
            val rayOk = hasClear3dRay(px, py + 1.15f, pz, wx, wy + 1.15f, wz, unlockedDoorsBlock = false)
            if (rayOk) {
                val baseCost = sqrt(dx * dx + dy * dy * 1.35f + dz * dz)
                tryInsert(i, baseCost)
            }
        }
        if (count > 0) return count

        // Pass 3: Closest waypoint heavily favoring matching floor
        var bestId = 0
        var bestScore = Float.MAX_VALUE
        for (i in 0 until wpCount) {
            if (!isWaypointDoorPassable(i)) continue
            val dx = wpX[i] - px
            val dy = wpY[i] - py
            val dz = wpZ[i] - pz
            val s = sqrt(dx * dx + dz * dz) + abs(dy) * 4.5f
            if (s < bestScore) {
                bestScore = s
                bestId = i
            }
        }
        outIds[0] = bestId
        outCosts[0] = bestScore
        return 1
    }

    private fun multiGoalHeuristic(nodeId: Int): Float {
        var minH = Float.MAX_VALUE
        for (g in 0 until goalCandCount) {
            val gid = goalCandIds[g]
            val h = heuristic3d(nodeId, gid) + goalCandEndCosts[g]
            if (h < minH) minH = h
        }
        return if (minH == Float.MAX_VALUE) 0f else minH
    }

    private fun computeMultiSeedPath(tx: Float, ty: Float, tz: Float, writeToCandidate: Boolean): Float {
        startCandCount = collectWaypointCandidates(posX, posY, posZ, startCandIds, startCandCosts, isStart = true)
        goalCandCount = collectWaypointCandidates(tx, ty, tz, goalCandIds, goalCandEndCosts, isStart = false)
        prevWaypointId = startCandIds[0]

        val n = wpCount
        for (i in 0 until n) {
            astarG[i] = Float.MAX_VALUE
            astarF[i] = Float.MAX_VALUE
            astarParent[i] = -1
            astarClosed[i] = false
            astarInOpen[i] = false
            heapPos[i] = -1
        }
        heapSize = 0

        for (s in 0 until startCandCount) {
            val sid = startCandIds[s]
            val g0 = startCandCosts[s]
            if (g0 < astarG[sid]) {
                astarG[sid] = g0
                astarF[sid] = g0 + multiGoalHeuristic(sid)
                astarParent[sid] = -1
                if (astarInOpen[sid]) heapSiftUp(heapPos[sid]) else heapPush(sid)
            }
        }

        var bestGoalId = -1
        var bestTotalScore = Float.MAX_VALUE

        while (heapSize > 0) {
            val cur = heapPop()
            if (astarF[cur] >= bestTotalScore) break
            astarClosed[cur] = true

            for (gi in 0 until goalCandCount) {
                if (cur == goalCandIds[gi]) {
                    val total = astarG[cur] + goalCandEndCosts[gi]
                    if (total < bestTotalScore) {
                        bestTotalScore = total
                        bestGoalId = cur
                    }
                }
            }

            val nbrs = wpNeighbors[cur]
            for (ni in nbrs.indices) {
                val next = nbrs[ni]
                if (next < 0 || next >= n || astarClosed[next]) continue
                if (!isWaypointDoorPassable(next)) continue
                if (isLockedDoorBetween(cur, next)) continue

                val dx = wpX[next] - wpX[cur]
                val dy = wpY[next] - wpY[cur]
                val dz = wpZ[next] - wpZ[cur]
                val edgeCost = sqrt(dx * dx + dy * dy * 1.35f + dz * dz) + getDirectedPenalty(cur, next)
                val candG = astarG[cur] + edgeCost
                if (candG < astarG[next]) {
                    astarParent[next] = cur
                    astarG[next] = candG
                    astarF[next] = candG + multiGoalHeuristic(next)
                    if (astarInOpen[next]) {
                        heapSiftUp(heapPos[next])
                    } else {
                        heapPush(next)
                    }
                }
            }
        }

        val targetArr = if (writeToCandidate) candSmoothPath else smoothPath
        if (bestGoalId == -1) {
            val fallbackGoal = goalCandIds[0]
            targetArr[0] = fallbackGoal
            if (writeToCandidate) {
                candSmoothPathLen = 1
            } else {
                goalWaypointId = fallbackGoal
                smoothPathLen = 1
                pathIndex = 0
            }
            return dist3dWeighted(posX, posY, posZ, tx, ty, tz) + 25f
        }

        // Reconstruct rawPath [winningStartId .. bestGoalId]
        rawPathLen = 0
        var trace = bestGoalId
        while (trace != -1 && rawPathLen < rawPath.size) {
            rawPath[rawPathLen++] = trace
            trace = astarParent[trace]
        }
        var l = 0
        var r = rawPathLen - 1
        while (l < r) {
            val tmp = rawPath[l]
            rawPath[l] = rawPath[r]
            rawPath[r] = tmp
            l++
            r--
        }

        // Funnel string-pulling
        var outLen = 0
        if (rawPathLen <= 2) {
            for (i in 0 until rawPathLen) targetArr[i] = rawPath[i]
            outLen = rawPathLen
        } else {
            var anchor = 0
            targetArr[outLen++] = rawPath[0]
            while (anchor < rawPathLen - 1 && outLen < targetArr.size) {
                val au = rawPath[anchor]
                var jumped = anchor + 1
                var probe = rawPathLen - 1
                while (probe >= anchor + 2) {
                    val bv = rawPath[probe]
                    if (hasClearWalkSegment(wpX[au], wpY[au], wpZ[au], wpX[bv], wpY[bv], wpZ[bv])) {
                        jumped = probe
                        break
                    }
                    probe--
                }
                anchor = jumped
                targetArr[outLen++] = rawPath[anchor]
            }
        }

        val startIdx = skipLeadingReachable(targetArr, outLen)
        if (writeToCandidate) {
            candSmoothPathLen = outLen
        } else {
            goalWaypointId = bestGoalId
            smoothPathLen = outLen
            pathIndex = startIdx
            lastGoalPlayerWp = bestGoalId
        }

        val firstWp = targetArr[startIdx]
        var totalCost = dist3dWeighted(posX, posY, posZ, wpX[firstWp], wpY[firstWp], wpZ[firstWp])
        var idx = startIdx
        while (idx + 1 < outLen) {
            val u = targetArr[idx]
            val v = targetArr[idx + 1]
            totalCost += dist3dWeighted(wpX[u], wpY[u], wpZ[u], wpX[v], wpY[v], wpZ[v])
            idx++
        }
        val endWp = targetArr[outLen - 1]
        totalCost += dist3dWeighted(wpX[endWp], wpY[endWp], wpZ[endWp], tx, ty, tz)
        return totalCost
    }

    private fun findNearestReachableWaypoint(px: Float, py: Float, pz: Float): Int {
        var bestWalkId = -1
        var bestWalkScore = Float.MAX_VALUE
        var bestRayId = -1
        var bestRayScore = Float.MAX_VALUE
        var bestFallbackId = 0
        var bestFallbackScore = Float.MAX_VALUE

        for (i in 0 until wpCount) {
            if (!isWaypointDoorPassable(i)) continue
            val wx = wpX[i]
            val wy = wpY[i]
            val wz = wpZ[i]
            val dx = wx - px
            val dy = wy - py
            val dz = wz - pz
            val score = sqrt(dx * dx + dy * dy * 1.35f + dz * dz)

            val fallbackScore = sqrt(dx * dx + dz * dz) + abs(dy) * 4.5f
            if (fallbackScore < bestFallbackScore) {
                bestFallbackScore = fallbackScore
                bestFallbackId = i
            }

            if (score < bestWalkScore && hasClearWalkSegment(px, py, pz, wx, wy, wz)) {
                bestWalkScore = score
                bestWalkId = i
            } else if (bestWalkId < 0 && abs(dy) <= 2.2f && score < bestRayScore &&
                hasClear3dRay(px, py + 1.15f, pz, wx, wy + 1.15f, wz, unlockedDoorsBlock = false)
            ) {
                bestRayScore = score
                bestRayId = i
            }
        }

        return when {
            bestWalkId >= 0 -> bestWalkId
            bestRayId >= 0 -> bestRayId
            else -> bestFallbackId
        }
    }

    private fun isWaypointDoorPassable(wpId: Int): Boolean {
        // Do not patrol outside locked exterior doors (Front Porch node 38, Backyard Gate outside node 84)
        if (wpId == 38) {
            for (i in doors.indices) {
                val d = doors[i]
                if (d.lockType == DoorLockType.FRONT_EXIT && !d.isUnlocked) return false
            }
        } else if (wpId == 84) {
            for (i in doors.indices) {
                val d = doors[i]
                if (d.lockType == DoorLockType.BACKYARD_GATE && !d.isUnlocked) return false
            }
        }
        return true
    }

    private fun isLockedDoorBetween(u: Int, v: Int): Boolean {
        for (i in doors.indices) {
            val door = doors[i]
            if (door.lockType == DoorLockType.NONE || door.isUnlocked) continue
            if (abs(wpY[u] - door.hingePos.y) > 1.4f && abs(wpY[v] - door.hingePos.y) > 1.4f) continue
            val dx = wpX[v] - wpX[u]
            val dy = wpY[v] - wpY[u]
            val dz = wpZ[v] - wpZ[u]
            val dist = sqrt(dx * dx + dy * dy + dz * dz)
            if (dist < 0.05f) continue
            val inv = 1f / dist
            if (rayIntersectsOrientedDoor(door, wpX[u], wpY[u] + 1.0f, wpZ[u], dx * inv, dy * inv, dz * inv, dist, door.currentYawDeg)) {
                return true
            }
        }
        return false
    }

    private fun clearPenalties() {
        for (i in 0 until MAX_PENALTIES) {
            penFrom[i] = -1
            penTo[i] = -1
            penUntil[i] = 0f
        }
        penWriteIdx = 0
    }

    private fun penalizeDirectedEdge(u: Int, v: Int, durationSec: Float) {
        val until = aiClock + durationSec
        for (i in 0 until MAX_PENALTIES) {
            if (penFrom[i] == u && penTo[i] == v) {
                penUntil[i] = until
                return
            }
        }
        penFrom[penWriteIdx] = u
        penTo[penWriteIdx] = v
        penUntil[penWriteIdx] = until
        penWriteIdx = (penWriteIdx + 1) % MAX_PENALTIES
    }

    private fun getDirectedPenalty(u: Int, v: Int): Float {
        for (i in 0 until MAX_PENALTIES) {
            if (penFrom[i] == u && penTo[i] == v && aiClock < penUntil[i]) {
                return EDGE_PENALTY_COST
            }
        }
        return 0f
    }

    private fun heuristic3d(a: Int, b: Int): Float {
        val dx = wpX[b] - wpX[a]
        val dy = wpY[b] - wpY[a]
        val dz = wpZ[b] - wpZ[a]
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    private fun computePath(startId: Int, goalId: Int) {
        goalWaypointId = goalId
        if (wpCount == 0) {
            smoothPathLen = 0
            pathIndex = 0
            return
        }
        if (startId == goalId) {
            smoothPath[0] = goalId
            smoothPathLen = 1
            pathIndex = 0
            return
        }

        val n = wpCount
        for (i in 0 until n) {
            astarG[i] = Float.MAX_VALUE
            astarF[i] = Float.MAX_VALUE
            astarParent[i] = -1
            astarClosed[i] = false
            astarInOpen[i] = false
            heapPos[i] = -1
        }
        heapSize = 0

        astarG[startId] = 0f
        astarF[startId] = heuristic3d(startId, goalId)
        heapPush(startId)

        while (heapSize > 0) {
            val cur = heapPop()
            if (cur == goalId) break
            astarClosed[cur] = true

            val nbrs = wpNeighbors[cur]
            for (ni in nbrs.indices) {
                val next = nbrs[ni]
                if (next < 0 || next >= n || astarClosed[next]) continue
                if (isLockedDoorBetween(cur, next)) continue

                val dx = wpX[next] - wpX[cur]
                val dy = wpY[next] - wpY[cur]
                val dz = wpZ[next] - wpZ[cur]
                val edgeCost = sqrt(dx * dx + dy * dy * 1.35f + dz * dz) + getDirectedPenalty(cur, next)
                val candG = astarG[cur] + edgeCost
                if (candG < astarG[next]) {
                    astarParent[next] = cur
                    astarG[next] = candG
                    astarF[next] = candG + heuristic3d(next, goalId)
                    if (astarInOpen[next]) {
                        heapSiftUp(heapPos[next])
                    } else {
                        heapPush(next)
                    }
                }
            }
        }

        if (astarParent[goalId] == -1) {
            smoothPath[0] = goalId
            smoothPathLen = 1
            pathIndex = 0
            return
        }

        // Reconstruct rawPath [startId .. goalId]
        rawPathLen = 0
        var trace = goalId
        while (trace != -1 && rawPathLen < rawPath.size) {
            rawPath[rawPathLen++] = trace
            if (trace == startId) break
            trace = astarParent[trace]
        }
        // Reverse rawPath in place
        var l = 0
        var r = rawPathLen - 1
        while (l < r) {
            val tmp = rawPath[l]
            rawPath[l] = rawPath[r]
            rawPath[r] = tmp
            l++
            r--
        }

        // Funnel / LOS String-Pulling across rawPath
        if (rawPathLen <= 2) {
            for (i in 0 until rawPathLen) smoothPath[i] = rawPath[i]
            smoothPathLen = rawPathLen
        } else {
            smoothPathLen = 0
            var anchor = 0
            smoothPath[smoothPathLen++] = rawPath[0]
            while (anchor < rawPathLen - 1 && smoothPathLen < smoothPath.size) {
                val au = rawPath[anchor]
                var jumped = anchor + 1
                var probe = rawPathLen - 1
                while (probe >= anchor + 2) {
                    val bv = rawPath[probe]
                    if (hasClearWalkSegment(wpX[au], wpY[au], wpZ[au], wpX[bv], wpY[bv], wpZ[bv])) {
                        jumped = probe
                        break
                    }
                    probe--
                }
                anchor = jumped
                smoothPath[smoothPathLen++] = rawPath[anchor]
            }
        }

        // Skip leading nodes already cleanly reachable from current (posX, posY, posZ)
        var bestStartIdx = 0
        val maxProbe = minOf(smoothPathLen - 1, 4)
        var k = maxProbe
        while (k >= 1) {
            val nid = smoothPath[k]
            if (hasClearWalkSegment(posX, posY, posZ, wpX[nid], wpY[nid], wpZ[nid])) {
                bestStartIdx = k
                break
            }
            k--
        }
        pathIndex = bestStartIdx
    }

    private fun heapPush(nodeId: Int) {
        val idx = heapSize++
        heapIds[idx] = nodeId
        heapPos[nodeId] = idx
        astarInOpen[nodeId] = true
        heapSiftUp(idx)
    }

    private fun heapPop(): Int {
        val top = heapIds[0]
        astarInOpen[top] = false
        heapPos[top] = -1
        heapSize--
        if (heapSize > 0) {
            val last = heapIds[heapSize]
            heapIds[0] = last
            heapPos[last] = 0
            heapSiftDown(0)
        }
        return top
    }

    private fun heapSiftUp(startIdx: Int) {
        var idx = startIdx
        val id = heapIds[idx]
        val key = astarF[id]
        while (idx > 0) {
            val parentIdx = (idx - 1) ushr 1
            val parentId = heapIds[parentIdx]
            if (key >= astarF[parentId]) break
            heapIds[idx] = parentId
            heapPos[parentId] = idx
            idx = parentIdx
        }
        heapIds[idx] = id
        heapPos[id] = idx
    }

    private fun heapSiftDown(startIdx: Int) {
        var idx = startIdx
        val id = heapIds[idx]
        val key = astarF[id]
        val half = heapSize ushr 1
        while (idx < half) {
            var childIdx = (idx shl 1) + 1
            var childId = heapIds[childIdx]
            var childKey = astarF[childId]
            val rightIdx = childIdx + 1
            if (rightIdx < heapSize) {
                val rightId = heapIds[rightIdx]
                val rightKey = astarF[rightId]
                if (rightKey < childKey) {
                    childIdx = rightIdx
                    childId = rightId
                    childKey = rightKey
                }
            }
            if (key <= childKey) break
            heapIds[idx] = childId
            heapPos[childId] = idx
            idx = childIdx
        }
        heapIds[idx] = id
        heapPos[id] = idx
    }

    // =========================================================================
    // ROOM SWEEP, CATCH & SNAPSHOT HELPERS
    // =========================================================================

    private fun enterDisappointedSearch(px: Float, py: Float, pz: Float, playSound: Boolean = true) {
        state = HaseebAiState.DISAPPOINTED_SEARCH
        stateTimer = 0f
        patrolPauseTimer = 0f
        resetProgressWindow()
        audioEngine.setHuntMusicActive(false)
        if (playSound) {
            audioEngine.playHaseebDisappointed(sourcePos = Vec3(posX, posY, posZ))
        }

        // Aim room scan briefly toward nearest hide spot in current room (without cheating)
        hasDisappointedLook = false
        var bestDist = 4.6f
        for (i in 0 until hideCount) {
            if (abs(hideSpotY[i] - posY) > 1.3f) continue
            val dx = hideSpotX[i] - posX
            val dz = hideSpotZ[i] - posZ
            val d = sqrt(dx * dx + dz * dz)
            if (d in 0.4f..bestDist) {
                bestDist = d
                disappointedLookYaw = atan2(dx.toDouble(), dz.toDouble()).toFloat() * RAD_TO_DEG
                hasDisappointedLook = true
            }
        }
        if (!hasDisappointedLook) {
            disappointedLookYaw = yawDeg
            hasDisappointedLook = true
        }
        updateSnapshot(px, py, pz, hasLos = false)
    }

    private fun respawnAfterTaser(px: Float, py: Float, pz: Float) {
        var farIndoorCount = 0
        var anyIndoorCount = 0
        var farthestIdx = 0
        var farthestScore = -1f

        for (i in 0 until wpCount) {
            val x = wpX[i]
            val y = wpY[i]
            val z = wpZ[i]
            val dx = x - px
            val dz = z - pz
            val hDist = sqrt(dx * dx + dz * dz)
            val weighted = hDist + abs(y - py) * 1.4f
            if (weighted > farthestScore) {
                farthestScore = weighted
                farthestIdx = i
            }
            if (!isWaypointDoorPassable(i)) continue
            val isMainFloor = y < -2.2f || (y in -0.8f..0.8f) || y > 2.2f
            val isIndoor = x in -10.5f..10.5f && z in -8.5f..9.2f
            if (isMainFloor && isIndoor) {
                anyIndoorCount++
                if (hDist >= 9.0f || weighted >= 10.5f) {
                    respawnCandidates[farIndoorCount++] = i
                }
            }
        }

        val chosenIdx = when {
            farIndoorCount > 0 -> respawnCandidates[rng.nextInt(farIndoorCount)]
            anyIndoorCount > 0 -> {
                var fallbackCount = 0
                for (i in 0 until wpCount) {
                    if (!isWaypointDoorPassable(i)) continue
                    val x = wpX[i]
                    val y = wpY[i]
                    val z = wpZ[i]
                    val isMainFloor = y < -2.2f || (y in -0.8f..0.8f) || y > 2.2f
                    val isIndoor = x in -10.5f..10.5f && z in -8.5f..9.2f
                    if (!isMainFloor || !isIndoor) continue
                    val weighted = dist3dWeighted(x, y, z, px, py, pz)
                    if (weighted >= farthestScore * 0.55f) {
                        respawnCandidates[fallbackCount++] = i
                    }
                }
                if (fallbackCount > 0) respawnCandidates[rng.nextInt(fallbackCount)] else farthestIdx
            }
            else -> farthestIdx
        }

        if (wpCount > 0) {
            posX = wpX[chosenIdx]
            posY = wpY[chosenIdx]
            posZ = wpZ[chosenIdx]
        }
        yawDeg = rng.nextFloat() * 360f
        walkCycle = 0f
        state = HaseebAiState.PATROL
        stateTimer = 0f
        chaseReplanTimer = 0f
        patrolPauseTimer = 0f
        patrolLookPhase = 0f
        hasTargetWorldPos = false
        hasLastSeen = false
        lastGoalPlayerWp = -1
        lostSightTimer = 0f
        directPursuitLockSec = 0f
        activeNoiseUrgency = 0f
        sawPlayerEnterHide = false
        heardHideNotSeen = false
        hasHideSpotPos = false
        hasDisappointedLook = false
        tunnelWatchActive = false
        tunnelWatchPhase = 0
        tunnelWaitTimer = 0f
        caughtTriggered = false
        holdBeforeKnockoutSwing = false
        stunRemainingSec = 0f
        stunIsTaser = false
        pendingTaserDeath = false
        pendingGoneDurationSec = 0f
        blindRemainingSec = 0f
        isRagdollDead = false
        ragdollElapsedSec = 0f
        ragdollBlend = 0f
        bodyAlpha = 1f
        goneRemainingSec = 0f
        prevAnimState = HaseebAiState.PATROL
        resetProgressWindow()
        audioEngine.setHuntMusicActive(false)
        pickRandomPatrolPath()
        // Silent respawn: intentionally emit NO alert or toast message
        updateSnapshot(px, py, pz, hasLos = false)
    }

    private fun triggerCatch(px: Float, pz: Float, onPlayerCaught: () -> Unit) {
        if (caughtTriggered) return
        caughtTriggered = true
        tunnelWatchActive = false
        tunnelWatchPhase = 0
        tunnelWaitTimer = 0f
        state = HaseebAiState.KNOCKING_OUT_PLAYER
        stateTimer = 0f
        yawDeg = atan2((px - posX).toDouble(), (pz - posZ).toDouble()).toFloat() * RAD_TO_DEG
        audioEngine.setHuntMusicActive(false)
        onPlayerCaught()
    }

    private fun dist3dWeighted(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float
    ): Float {
        val dx = x1 - x0
        val dz = z1 - z0
        return sqrt(dx * dx + dz * dz) + abs(y1 - y0) * 1.4f
    }

    private fun normalizeAngleDelta(rawDelta: Float): Float {
        var d = rawDelta
        while (d > 180f) d -= 360f
        while (d < -180f) d += 360f
        return d
    }

    private fun smoothAngleToward(current: Float, target: Float, maxDelta: Float): Float {
        val diff = normalizeAngleDelta(target - current)
        val step = diff.coerceIn(-maxDelta, maxDelta)
        return (current + step + 360f) % 360f
    }

    private fun updateSnapshot(px: Float, py: Float, pz: Float, hasLos: Boolean) {
        val dist = dist3dWeighted(posX, posY, posZ, px, py, pz)
        val headShake = when {
            state == HaseebAiState.DISAPPOINTED_SEARCH -> sin(stateTimer * 8.5f) * 38f
            state == HaseebAiState.STUNNED -> sin(aiClock * 11.5f) * 20f
            state == HaseebAiState.PATROL && patrolPauseTimer > 0f -> sin(patrolLookPhase) * 24f
            else -> 0f
        }
        val lean = when (state) {
            HaseebAiState.STUNNED -> 26f
            HaseebAiState.CHASING -> 11f
            HaseebAiState.PLACING_TRAP -> 8f
            HaseebAiState.DEAD_GONE -> 0f
            else -> 5f
        }
        val banner = when (state) {
            HaseebAiState.CHASING -> when {
                heardHideNotSeen -> "HASEEB HEARD YOU HIDE!"
                sawPlayerEnterHide -> "HASEEB SAW YOU HIDE!"
                else -> "HASEEB SEES YOU — RUN & HIDE!"
            }
            HaseebAiState.WAITING_AT_HIDE -> "HASEEB PEERS AT YOUR HIDING SPOT..."
            HaseebAiState.STUNNED -> "HASEEB STUNNED (${ceil(stunRemainingSec).toInt()}s) — RUN!"
            HaseebAiState.INVESTIGATING_NOISE -> "Haseeb heard something..."
            HaseebAiState.DISAPPOINTED_SEARCH -> "Haseeb couldn't find you..."
            HaseebAiState.KNOCKING_OUT_PLAYER -> "KNOCKED UNCONSCIOUS!"
            HaseebAiState.PATROL,
            HaseebAiState.BALCONY_THROW,
            HaseebAiState.PLACING_TRAP,
            HaseebAiState.DEAD_GONE -> null
        }
        snapshot = HaseebSnapshot(
            isActive = difficulty.haseebPresent,
            position = Vec3(posX, posY, posZ),
            yawDeg = yawDeg,
            walkCycle = walkCycle,
            headShakeDeg = headShake,
            knockoutSwingDeg = 0f,
            armThrowDeg = 0f,
            bodyLeanDeg = lean,
            aiState = state,
            distanceToPlayer = dist,
            hasLineOfSight = hasLos,
            stunRemainingSec = stunRemainingSec,
            alertLabel = banner,
            headTwitchDeg = headTwitchDeg,
            doorPushBlend = (doorPushTimer / 0.55f).coerceIn(0f, 1f),
            lungeBlend = (lungeTimer / 0.55f).coerceIn(0f, 1f),
            crouchPeerBlend = crouchPeerBlend,
            trapPlaceBlend = trapPlaceBlend,
            stareHold = holdBeforeKnockoutSwing && state == HaseebAiState.KNOCKING_OUT_PLAYER,
            blindRemainingSec = blindRemainingSec,
            stunIsTaser = stunIsTaser,
            isRagdollDead = isRagdollDead,
            ragdollBlend = ragdollBlend,
            bodyAlpha = bodyAlpha,
            goneRemainingSec = goneRemainingSec
        )
    }
}
