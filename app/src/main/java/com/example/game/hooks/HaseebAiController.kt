package com.example.game.hooks

import com.example.game.model.Aabb
import com.example.game.model.DifficultyLevel
import com.example.game.model.DoorEntity
import com.example.game.model.DoorGeometryHelper
import com.example.game.model.DoorLockType
import com.example.game.model.NoiseEvent
import com.example.game.model.Vec3
import com.example.game.model.WaypointNode
import com.example.game.world.FloorSupport
import com.example.game.world.StairRamp
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class HaseebAiController(
    private val audioEngine: GameAudioEngine
) : HaseebController {

    private var waypoints: List<WaypointNode> = emptyList()
    private var doors: List<DoorEntity> = emptyList()
    private var colliders: List<Aabb> = emptyList()
    private var floorSupports: List<FloorSupport> = emptyList()
    private var stairRamps: List<StairRamp> = emptyList()
    private var lineOfSightFn: (Vec3, Vec3) -> Boolean = { _, _ -> false }

    override var snapshot: HaseebSnapshot = HaseebSnapshot()
        private set

    private var difficulty = DifficultyLevel.NORMAL
    private var pos = Vec3(0f, 0f, 4.8f)
    private var yawDeg = 180f
    private var walkCycle = 0f
    private var state = HaseebAiState.PATROL
    private var stateTimer = 0f
    private var stuckTimer = 0f
    private var aiClock = 0f

    private var currentPath: List<Int> = emptyList()
    private var pathIndex = 0
    private var prevWaypointId: Int = -1
    private var targetWorldPos: Vec3? = null
    private var lastSeenPlayerPos: Vec3? = null
    private var lostSightTimer = 0f
    private var currentDay = 1
    private var wasPlayerHiddenLastTick = false
    private var sawPlayerEnterHide = false
    private var sawHideSpotPos: Vec3? = null
    private var caughtTriggered = false
    private var stunRemainingSec = 0f
    private var stunSourceLabel = ""
    private var haseebStepAcc = 0f

    // Obstacle-aware routing & anti-stall memory
    private var noiseRerouteCooldown = 0f
    private var patrolPauseTimer = 0f
    private var patrolLookPhase = 0f
    private val recentGoals = ArrayDeque<Int>(6)
    private val penalizedEdges = HashMap<Long, Float>()

    private val rng = Random(System.currentTimeMillis())

    override fun configureWorld(
        waypoints: List<WaypointNode>,
        doors: List<DoorEntity>,
        colliders: List<Aabb>,
        floorSupports: List<FloorSupport>,
        stairRamps: List<StairRamp>,
        hasLineOfSightFn: (Vec3, Vec3) -> Boolean
    ) {
        this.waypoints = waypoints
        this.doors = doors
        this.colliders = colliders
        this.floorSupports = floorSupports
        this.stairRamps = stairRamps
        this.lineOfSightFn = hasLineOfSightFn
    }

    override fun onGameStarted(day: Int, difficulty: DifficultyLevel) {
        this.currentDay = day
        this.difficulty = difficulty
        pos = Vec3(0.0f, 0.0f, 4.8f)
        yawDeg = 180f
        walkCycle = 0f
        state = HaseebAiState.PATROL
        stateTimer = 0f
        stuckTimer = 0f
        aiClock = 0f
        currentPath = emptyList()
        pathIndex = 0
        prevWaypointId = -1
        targetWorldPos = null
        lastSeenPlayerPos = null
        lostSightTimer = 0f
        wasPlayerHiddenLastTick = false
        sawPlayerEnterHide = false
        sawHideSpotPos = null
        caughtTriggered = false
        stunRemainingSec = 0f
        stunSourceLabel = ""
        haseebStepAcc = 0f
        noiseRerouteCooldown = 0f
        patrolPauseTimer = 0f
        patrolLookPhase = 0f
        recentGoals.clear()
        penalizedEdges.clear()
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
        updateSnapshot(playerPos = Vec3(-7.4f, 3f, 5.2f), hasLos = false)
    }

    override fun reset() {
        onGameStarted(1, difficulty)
    }

    override fun setBalconyCutscenePose(pos: Vec3, yawDeg: Float, armThrowDeg: Float) {
        this.pos = pos
        this.yawDeg = yawDeg
        this.state = HaseebAiState.BALCONY_THROW
        audioEngine.setHuntMusicActive(false)
        snapshot = HaseebSnapshot(
            isActive = true,
            position = pos,
            yawDeg = yawDeg,
            walkCycle = 0f,
            headShakeDeg = 0f,
            knockoutSwingDeg = 0f,
            armThrowDeg = armThrowDeg,
            bodyLeanDeg = 12f,
            aiState = HaseebAiState.BALCONY_THROW,
            distanceToPlayer = 1.0f,
            hasLineOfSight = true,
            alertLabel = null
        )
    }

    override fun applyStun(durationSec: Float, sourceLabel: String) {
        if (!difficulty.haseebPresent) return
        if (state == HaseebAiState.KNOCKING_OUT_PLAYER || state == HaseebAiState.BALCONY_THROW) return
        state = HaseebAiState.STUNNED
        stunRemainingSec = maxOf(stunRemainingSec, durationSec)
        stunSourceLabel = sourceLabel
        stateTimer = 0f
        patrolPauseTimer = 0f
        sawPlayerEnterHide = false
        sawHideSpotPos = null
        audioEngine.setHuntMusicActive(false)
        snapshot = snapshot.copy(
            isActive = true,
            position = pos,
            yawDeg = yawDeg,
            bodyLeanDeg = 26f,
            aiState = HaseebAiState.STUNNED,
            stunRemainingSec = stunRemainingSec,
            hasLineOfSight = false,
            alertLabel = "HASEEB STUNNED (${ceil(stunRemainingSec).toInt()}s) — RUN!"
        )
    }

    override fun restoreFromSave(
        position: Vec3,
        yawDeg: Float,
        aiState: HaseebAiState,
        stunRemainingSec: Float
    ) {
        if (!difficulty.haseebPresent) return
        this.pos = position
        this.yawDeg = yawDeg
        this.state = when (aiState) {
            HaseebAiState.KNOCKING_OUT_PLAYER,
            HaseebAiState.BALCONY_THROW,
            HaseebAiState.WAITING_AT_HIDE -> HaseebAiState.PATROL
            else -> aiState
        }
        this.stunRemainingSec = if (this.state == HaseebAiState.STUNNED) stunRemainingSec.coerceAtLeast(0.5f) else 0f
        this.caughtTriggered = false
        if (this.state == HaseebAiState.PATROL) {
            pickRandomPatrolPath()
        }
        updateSnapshot(playerPos = pos, hasLos = false)
    }

    override fun onNoiseEmitted(event: NoiseEvent) {
        if (!difficulty.haseebPresent) return
        if (state == HaseebAiState.KNOCKING_OUT_PLAYER ||
            state == HaseebAiState.BALCONY_THROW ||
            state == HaseebAiState.WAITING_AT_HIDE ||
            state == HaseebAiState.STUNNED ||
            state == HaseebAiState.CHASING
        ) return

        val dist = pos.horizontalDistTo(event.position) + abs(pos.y - event.position.y) * 1.6f
        val hearRange = event.radius * 1.45f
        if (dist <= hearRange) {
            if (state == HaseebAiState.INVESTIGATING_NOISE &&
                noiseRerouteCooldown > 0f &&
                event.intensity < 0.65f
            ) {
                targetWorldPos = event.position
                return
            }

            state = HaseebAiState.INVESTIGATING_NOISE
            patrolPauseTimer = 0f
            targetWorldPos = event.position
            routeToWorldPos(event.position)
            noiseRerouteCooldown = 1.15f
            stateTimer = 0f
            stuckTimer = 0f
            snapshot = snapshot.copy(
                aiState = HaseebAiState.INVESTIGATING_NOISE,
                alertLabel = "Haseeb heard something..."
            )
            if (event.intensity >= 0.55f) {
                audioEngine.playHaseebAlert()
            }
        }
    }

    override fun onTick(
        dt: Float,
        playerPos: Vec3,
        isPlayerHidden: Boolean,
        isPlayerCrouching: Boolean,
        onPlayerCaught: () -> Unit
    ) {
        if (!difficulty.haseebPresent || waypoints.isEmpty()) return

        aiClock += dt
        if (noiseRerouteCooldown > 0f) {
            noiseRerouteCooldown = (noiseRerouteCooldown - dt).coerceAtLeast(0f)
        }

        if (state == HaseebAiState.KNOCKING_OUT_PLAYER) {
            stateTimer += dt
            val punchAngle = when {
                stateTimer < 0.30f -> -118f * (stateTimer / 0.30f)
                stateTimer < 0.58f -> {
                    val swing = ((stateTimer - 0.30f) / 0.28f).coerceIn(0f, 1f)
                    -118f + swing * 208f
                }
                else -> 90f
            }
            val lean = when {
                stateTimer < 0.30f -> 10f
                stateTimer < 0.62f -> 26f
                else -> 14f
            }
            val toPlayer = playerPos - pos
            val targetYaw = Math.toDegrees(atan2(toPlayer.x.toDouble(), toPlayer.z.toDouble())).toFloat()
            yawDeg = smoothAngleToward(yawDeg, targetYaw, 380f * dt)

            snapshot = snapshot.copy(
                isActive = true,
                position = pos,
                yawDeg = yawDeg,
                knockoutSwingDeg = punchAngle,
                headShakeDeg = 0f,
                bodyLeanDeg = lean,
                aiState = HaseebAiState.KNOCKING_OUT_PLAYER,
                alertLabel = "KNOCKED UNCONSCIOUS!"
            )
            return
        }

        if (state == HaseebAiState.BALCONY_THROW) return

        if (state == HaseebAiState.STUNNED) {
            stunRemainingSec = (stunRemainingSec - dt).coerceAtLeast(0f)
            audioEngine.setHuntMusicActive(false)
            if (stunRemainingSec <= 0f) {
                state = HaseebAiState.DISAPPOINTED_SEARCH
                stateTimer = 1.0f
                stuckTimer = 0f
                patrolPauseTimer = 0f
                updateSnapshot(playerPos, hasLos = false)
                return
            }
            snapshot = HaseebSnapshot(
                isActive = true,
                position = pos,
                yawDeg = yawDeg,
                walkCycle = walkCycle,
                headShakeDeg = sin(aiClock * 11.5f) * 20f,
                knockoutSwingDeg = 0f,
                armThrowDeg = 0f,
                bodyLeanDeg = 26f,
                aiState = HaseebAiState.STUNNED,
                distanceToPlayer = pos.horizontalDistTo(playerPos),
                hasLineOfSight = false,
                stunRemainingSec = stunRemainingSec,
                alertLabel = "HASEEB STUNNED (${ceil(stunRemainingSec).toInt()}s) — RUN!"
            )
            return
        }

        // Handle waiting right beside the bed/wardrobe before pulling the player out!
        if (state == HaseebAiState.WAITING_AT_HIDE) {
            stateTimer += dt
            val hideTarget = sawHideSpotPos ?: playerPos
            val toHide = hideTarget - pos
            if (toHide.horizontalDistTo(Vec3(0f, 0f, 0f)) > 0.05f) {
                val targetYaw = Math.toDegrees(atan2(toHide.x.toDouble(), toHide.z.toDouble())).toFloat()
                yawDeg = smoothAngleToward(yawDeg, targetYaw, 260f * dt)
            }
            audioEngine.setHuntMusicActive(true)

            if (!isPlayerHidden || stateTimer >= 1.20f) {
                triggerCatch(playerPos, onPlayerCaught)
                return
            }

            snapshot = HaseebSnapshot(
                isActive = true,
                position = pos,
                yawDeg = yawDeg,
                walkCycle = walkCycle,
                headShakeDeg = sin(stateTimer * 4.8f) * 14f,
                knockoutSwingDeg = 0f,
                armThrowDeg = 0f,
                bodyLeanDeg = 28f,
                aiState = HaseebAiState.WAITING_AT_HIDE,
                distanceToPlayer = pos.horizontalDistTo(playerPos),
                hasLineOfSight = true,
                alertLabel = "HASEEB PEERS AT YOUR HIDING SPOT..."
            )
            return
        }

        val haseebEye = Vec3(pos.x, pos.y + 1.58f, pos.z)
        val haseebChest = Vec3(pos.x, pos.y + 1.08f, pos.z)
        val playerEye = Vec3(playerPos.x, playerPos.y + if (isPlayerCrouching) 0.85f else 1.52f, playerPos.z)
        val playerChest = Vec3(playerPos.x, playerPos.y + if (isPlayerCrouching) 0.55f else 1.05f, playerPos.z)

        val distToPlayer = pos.horizontalDistTo(playerPos)
        val yDiff = abs(pos.y - playerPos.y)

        // Strict forward FOV cone (110 degrees total = +-55 degrees). Never sees behind!
        val toPlayer = playerPos - pos
        val inFrontFov = if (distToPlayer < 0.08f) {
            false
        } else {
            val angleToPlayer = Math.toDegrees(atan2(toPlayer.x.toDouble(), toPlayer.z.toDouble())).toFloat()
            var diff = angleToPlayer - yawDeg
            while (diff > 180f) diff -= 360f
            while (diff < -180f) diff += 360f
            abs(diff) <= 55f
        }

        val directGeomLos = distToPlayer < 14.5f &&
            yDiff < 1.85f &&
            inFrontFov &&
            lineOfSightFn(haseebEye, playerEye) &&
            lineOfSightFn(haseebChest, playerChest)

        val canSeePlayer = directGeomLos && !isPlayerHidden

        // Detect if Haseeb directly watched the player hide under a bed or inside a wardrobe
        if (!wasPlayerHiddenLastTick && isPlayerHidden) {
            sawPlayerEnterHide = directGeomLos && distToPlayer < 13.5f && yDiff < 1.85f
            if (sawPlayerEnterHide) {
                sawHideSpotPos = playerPos
                if (state != HaseebAiState.CHASING) {
                    audioEngine.playHaseebAlert()
                    stateTimer = 0f
                }
                patrolPauseTimer = 0f
                state = HaseebAiState.CHASING
                lastSeenPlayerPos = playerPos
                lostSightTimer = 0f
                routeToWorldPos(playerPos)
                audioEngine.setHuntMusicActive(true)
            } else {
                sawHideSpotPos = null
            }
        }
        if (!isPlayerHidden) {
            sawPlayerEnterHide = false
            sawHideSpotPos = null
        }
        wasPlayerHiddenLastTick = isPlayerHidden

        // State Transitions
        if (canSeePlayer) {
            if (state != HaseebAiState.CHASING) {
                audioEngine.playHaseebAlert()
                stateTimer = 0f
                routeToWorldPos(playerPos)
            }
            patrolPauseTimer = 0f
            state = HaseebAiState.CHASING
            lastSeenPlayerPos = playerPos
            lostSightTimer = 0f
            audioEngine.setHuntMusicActive(true)
        } else if (state == HaseebAiState.CHASING) {
            if (isPlayerHidden && sawPlayerEnterHide) {
                val hideTarget = sawHideSpotPos ?: playerPos
                val distToHide = pos.horizontalDistTo(hideTarget)
                if ((distToHide < 2.25f || distToPlayer < 2.35f) && yDiff < 1.5f) {
                    // Wait beside the bed/wardrobe peering underneath before pulling player out!
                    state = HaseebAiState.WAITING_AT_HIDE
                    stateTimer = 0f
                    return
                }
                lostSightTimer += dt
                if (lostSightTimer > 12.0f) {
                    sawPlayerEnterHide = false
                    sawHideSpotPos = null
                    enterDisappointedSearch()
                }
            } else {
                lostSightTimer += dt
                if (isPlayerHidden) {
                    val lastPos = lastSeenPlayerPos ?: playerPos
                    if (pos.horizontalDistTo(lastPos) < 1.35f || lostSightTimer > 2.4f) {
                        enterDisappointedSearch()
                    }
                } else if (lostSightTimer > 3.6f) {
                    enterDisappointedSearch()
                }
            }
        }

        val dayBonus = (currentDay - 1) * 0.05f
        val patrolSpeed = difficulty.patrolSpeed + dayBonus
        val investigateSpeed = (difficulty.patrolSpeed + difficulty.chaseSpeed) * 0.5f + dayBonus
        val chaseSpeed = difficulty.chaseSpeed + dayBonus

        openNearbyUnlockedDoors()
        val prevWalkCycle = walkCycle

        when (state) {
            HaseebAiState.PATROL -> {
                audioEngine.setHuntMusicActive(false)
                if (patrolPauseTimer > 0f) {
                    patrolPauseTimer -= dt
                    patrolLookPhase += dt * 2.2f
                    if (patrolPauseTimer <= 0f) {
                        pickRandomPatrolPath()
                    }
                } else {
                    followCurrentPath(dt, patrolSpeed) {
                        patrolPauseTimer = 0.65f + rng.nextFloat() * 0.60f
                        patrolLookPhase = 0f
                    }
                }
            }

            HaseebAiState.INVESTIGATING_NOISE -> {
                audioEngine.setHuntMusicActive(false)
                val tPos = targetWorldPos
                if (tPos != null && pos.horizontalDistTo(tPos) < 1.15f && abs(pos.y - tPos.y) < 1.2f) {
                    enterDisappointedSearch()
                } else {
                    followCurrentPath(dt, investigateSpeed) {
                        enterDisappointedSearch()
                    }
                }
            }

            HaseebAiState.CHASING -> {
                val target = when {
                    canSeePlayer -> playerPos
                    isPlayerHidden && sawPlayerEnterHide -> sawHideSpotPos ?: lastSeenPlayerPos ?: playerPos
                    else -> lastSeenPlayerPos ?: playerPos
                }
                if (canSeePlayer && yDiff < 1.4f && distToPlayer < 1.28f) {
                    triggerCatch(playerPos, onPlayerCaught)
                    return
                }
                if (yDiff < 0.75f && distToPlayer < 6.0f && hasClearWalkSegment(pos, target)) {
                    moveToward(target, chaseSpeed, dt, maxTurnRateDeg = 270f)
                } else {
                    if (currentPath.isEmpty() || stateTimer <= 0f) {
                        routeToWorldPos(target)
                        stateTimer = 0.65f
                    }
                    stateTimer -= dt
                    followCurrentPath(dt, chaseSpeed, maxTurnRateDeg = 250f) {
                        if (hasClearWalkSegment(pos, target)) {
                            moveToward(target, chaseSpeed, dt, maxTurnRateDeg = 270f)
                        } else {
                            routeToWorldPos(target)
                        }
                    }
                }
            }

            HaseebAiState.DISAPPOINTED_SEARCH -> {
                audioEngine.setHuntMusicActive(false)
                stateTimer += dt
                if (stateTimer >= 2.5f) {
                    state = HaseebAiState.PATROL
                    stateTimer = 0f
                    stuckTimer = 0f
                    patrolPauseTimer = 0f
                    pickRandomPatrolPath()
                }
            }

            HaseebAiState.WAITING_AT_HIDE,
            HaseebAiState.STUNNED,
            HaseebAiState.KNOCKING_OUT_PLAYER,
            HaseebAiState.BALCONY_THROW -> Unit
        }

        val movedThisTick = (walkCycle - prevWalkCycle) / 5.0f
        if (movedThisTick > 0.001f) {
            haseebStepAcc += movedThisTick
            if (haseebStepAcc >= 0.78f) {
                haseebStepAcc = 0f
                val stepDist = pos.horizontalDistTo(playerPos) + abs(pos.y - playerPos.y) * 1.4f
                audioEngine.playHaseebFootstep(stepDist, chasing = state == HaseebAiState.CHASING)
            }
        }

        updateSnapshot(playerPos, canSeePlayer)
    }

    /**
     * Checks 3 parallel swept body rays (center, -0.22m left shoulder, +0.22m right shoulder) at
     * both shin height (+0.38m: tables, sofas, tubs, guardrails, beds) AND chest height (+1.15m: walls,
     * closed locked doors, bookcases) so Haseeb truly respects walls and furniture!
     */
    private fun hasClearWalkSegment(from: Vec3, to: Vec3): Boolean {
        if (abs(from.y - to.y) > 0.75f) return false
        val dx = to.x - from.x
        val dz = to.z - from.z
        val dist = sqrt(dx * dx + dz * dz)
        if (dist < 0.15f) return true
        val dirX = dx / dist
        val dirZ = dz / dist
        val perpX = -dirZ
        val perpZ = dirX

        val centerFrom = Vec3(from.x, from.y + 1.15f, from.z)
        val centerTo = Vec3(to.x, to.y + 1.15f, to.z)
        if (!lineOfSightFn(centerFrom, centerTo)) return false

        val trimDist = (dist - 0.10f).coerceAtLeast(0.05f)
        val dir3d = Vec3(dirX, (to.y - from.y) / dist, dirZ).normalized()
        val offsets = floatArrayOf(0f, -0.22f, 0.22f)
        val heights = floatArrayOf(0.38f, 1.15f)

        for (lat in offsets) {
            val ox = from.x + perpX * lat + dirX * 0.08f
            val oz = from.z + perpZ * lat + dirZ * 0.08f
            for (h in heights) {
                val rayOrigin = Vec3(ox, from.y + h, oz)
                for (box in colliders) {
                    if (box.rayIntersect(rayOrigin, dir3d, trimDist) != null) return false
                }
                for (door in doors) {
                    val lockedAndClosed = door.lockType != DoorLockType.NONE && !door.isUnlocked
                    val swungOpen = abs(door.currentYawDeg - door.closedYawDeg) >= 24f
                    if (lockedAndClosed || swungOpen) {
                        if (DoorGeometryHelper.rayIntersectOriented(door, rayOrigin, dir3d, trimDist, door.currentYawDeg) != null) {
                            return false
                        }
                    }
                }
            }
        }
        return true
    }

    private fun enterDisappointedSearch() {
        state = HaseebAiState.DISAPPOINTED_SEARCH
        stateTimer = 0f
        stuckTimer = 0f
        patrolPauseTimer = 0f
        audioEngine.setHuntMusicActive(false)
        audioEngine.playHaseebDisappointed()
    }

    private fun triggerCatch(playerPos: Vec3, onPlayerCaught: () -> Unit) {
        if (caughtTriggered) return
        caughtTriggered = true
        state = HaseebAiState.KNOCKING_OUT_PLAYER
        stateTimer = 0f
        val toPlayer = playerPos - pos
        yawDeg = Math.toDegrees(atan2(toPlayer.x.toDouble(), toPlayer.z.toDouble())).toFloat()
        audioEngine.setHuntMusicActive(false)
        audioEngine.playKnockoutCatch()
        onPlayerCaught()
    }

    private fun followCurrentPath(
        dt: Float,
        speed: Float,
        maxTurnRateDeg: Float = 205f,
        onArrived: () -> Unit
    ) {
        if (currentPath.isEmpty() || pathIndex >= currentPath.size) {
            onArrived()
            return
        }
        val wp = waypoints[currentPath[pathIndex]]
        val distXZ = pos.horizontalDistTo(wp.pos)
        val dy = abs(pos.y - wp.pos.y)

        // Obstacle-verified lookahead: only skip ahead if body-swept corridor is genuinely clear!
        if (pathIndex + 1 < currentPath.size && distXZ < 1.35f && dy < 0.65f) {
            val nextWp = waypoints[currentPath[pathIndex + 1]]
            if (hasClearWalkSegment(pos, nextWp.pos)) {
                prevWaypointId = currentPath[pathIndex]
                pathIndex++
            }
        }

        val activeWpId = currentPath[pathIndex]
        val activeWp = waypoints[activeWpId]
        val activeDistXZ = pos.horizontalDistTo(activeWp.pos)
        val activeDy = abs(pos.y - activeWp.pos.y)
        if (activeDistXZ < 0.44f && activeDy < 0.85f) {
            stuckTimer = 0f
            prevWaypointId = activeWpId
            pathIndex++
            if (pathIndex >= currentPath.size) {
                onArrived()
            }
            return
        }

        val moved = moveToward(activeWp.pos, speed, dt, maxTurnRateDeg)
        if (moved < speed * dt * 0.10f) {
            stuckTimer += dt
            if (stuckTimer > 0.65f) {
                stuckTimer = 0f
                // Penalize stalled edge temporarily & re-plan around the blockage!
                if (prevWaypointId >= 0) {
                    penalizeEdge(prevWaypointId, activeWpId, durationSec = 8.0f)
                }
                val finalGoal = currentPath.lastOrNull()
                if (state == HaseebAiState.PATROL && finalGoal != null && finalGoal != activeWpId) {
                    val startId = findNearestWaypoint(pos)
                    val newPath = shortestPath(startId, finalGoal)
                    if (newPath.isNotEmpty() && newPath.first() != activeWpId) {
                        currentPath = newPath
                        pathIndex = 0
                        return
                    }
                }
                onArrived()
            }
        } else {
            stuckTimer = 0f
        }
    }

    private fun moveToward(target: Vec3, speed: Float, dt: Float, maxTurnRateDeg: Float = 205f): Float {
        val dx = target.x - pos.x
        val dz = target.z - pos.z
        val distXZ = sqrt(dx * dx + dz * dz)
        if (distXZ < 0.02f) return 0f

        val desiredYaw = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
        yawDeg = smoothAngleToward(yawDeg, desiredYaw, maxTurnRateDeg * dt)

        var yawDiff = abs(desiredYaw - yawDeg)
        while (yawDiff > 180f) yawDiff -= 360f
        val turnSpeedFactor = if (abs(yawDiff) > 78f) 0.45f else 1.0f

        val step = minOf(speed * turnSpeedFactor * dt, distXZ)
        val dirX = dx / distXZ
        val dirZ = dz / distXZ

        val radius = 0.26f
        val bodyBottom = pos.y + 0.16f
        val bodyTop = pos.y + 1.80f

        var nextX = pos.x + dirX * step
        var nextZ = pos.z
        if (collidesAt(nextX, nextZ, radius, bodyBottom, bodyTop)) {
            nextX = pos.x
        }
        nextZ = pos.z + dirZ * step
        if (collidesAt(nextX, nextZ, radius, bodyBottom, bodyTop)) {
            nextZ = pos.z
        }

        // Smooth wall-corner steering if straight + axis slide stalled!
        var movedDist = sqrt((nextX - pos.x) * (nextX - pos.x) + (nextZ - pos.z) * (nextZ - pos.z))
        if (movedDist < step * 0.25f) {
            val baseAngle = atan2(dirZ.toDouble(), dirX.toDouble())
            val probeOffsets = doubleArrayOf(0.55, -0.55, 1.05, -1.05, 1.45, -1.45)
            for (angOff in probeOffsets) {
                val a = baseAngle + angOff
                val candX = pos.x + cos(a).toFloat() * step * 0.90f
                val candZ = pos.z + sin(a).toFloat() * step * 0.90f
                if (!collidesAt(candX, candZ, radius, bodyBottom, bodyTop)) {
                    val candY = solveFloorY(candX, candZ, pos.y)
                    if (abs(candY - pos.y) <= 0.85f) {
                        nextX = candX
                        nextZ = candZ
                        movedDist = sqrt((nextX - pos.x) * (nextX - pos.x) + (nextZ - pos.z) * (nextZ - pos.z))
                        break
                    }
                }
            }
        }

        val floorY = solveFloorY(nextX, nextZ, pos.y)
        val targetYDiff = target.y - pos.y
        val nextY = if (floorSupports.isEmpty() && stairRamps.isEmpty()) {
            pos.y + (targetYDiff * (step / maxOf(0.25f, distXZ))).coerceIn(-0.4f, 0.4f)
        } else {
            floorY
        }

        pos = Vec3(nextX, nextY, nextZ)
        walkCycle += movedDist * 5.0f
        return movedDist
    }

    private fun smoothAngleToward(current: Float, target: Float, maxDelta: Float): Float {
        var diff = target - current
        while (diff > 180f) diff -= 360f
        while (diff < -180f) diff += 360f
        val step = diff.coerceIn(-maxDelta, maxDelta)
        return (current + step + 360f) % 360f
    }

    private fun collidesAt(x: Float, z: Float, radius: Float, bottomY: Float, topY: Float): Boolean {
        for (box in colliders) {
            if (!box.overlapsY(bottomY, topY)) continue
            val closestX = x.coerceIn(box.minX, box.maxX)
            val closestZ = z.coerceIn(box.minZ, box.maxZ)
            val distSq = (x - closestX) * (x - closestX) + (z - closestZ) * (z - closestZ)
            if (distSq < radius * radius) return true
        }
        for (door in doors) {
            val lockedAndClosed = door.lockType != DoorLockType.NONE && !door.isUnlocked
            val swungOpen = abs(door.currentYawDeg - door.closedYawDeg) >= 24f
            if (lockedAndClosed || swungOpen) {
                if (DoorGeometryHelper.collidesCircle(door, x, z, radius, bottomY, topY, door.currentYawDeg)) {
                    return true
                }
            }
        }
        return false
    }

    private fun solveFloorY(x: Float, z: Float, currentY: Float): Float {
        for (ramp in stairRamps) {
            if (ramp.containsXZ(x, z)) {
                val rampY = ramp.heightAtZ(z)
                if (abs(rampY - currentY) <= 1.25f) return rampY
            }
        }
        var bestY = currentY
        var bestDiff = Float.MAX_VALUE
        for (floor in floorSupports) {
            if (floor.containsXZ(x, z)) {
                val diff = abs(floor.surfaceY - currentY)
                if (diff < 1.2f && diff < bestDiff) {
                    bestDiff = diff
                    bestY = floor.surfaceY
                }
            }
        }
        return bestY
    }

    private fun openNearbyUnlockedDoors() {
        for (door in doors) {
            if (door.lockType != DoorLockType.NONE || door.isOpen) continue
            if (abs(pos.y - door.hingePos.y) >= 1.4f) continue
            val rad = Math.toRadians(door.closedYawDeg.toDouble())
            val midX = door.hingePos.x + door.width * 0.5f * cos(rad).toFloat()
            val midZ = door.hingePos.z - door.width * 0.5f * sin(rad).toFloat()
            val midPos = Vec3(midX, door.hingePos.y, midZ)
            if (pos.horizontalDistTo(door.hingePos) < 2.25f || pos.horizontalDistTo(midPos) < 2.15f) {
                door.isOpen = true
                audioEngine.playDoorCreak(true)
            }
        }
    }

    private fun pickRandomPatrolPath() {
        if (waypoints.isEmpty()) return
        val startId = findNearestWaypoint(pos)
        prevWaypointId = startId
        val candidates = waypoints.filter { wp ->
            wp.id != startId && wp.id !in recentGoals
        }.ifEmpty {
            waypoints.filter { it.id != startId }
        }.ifEmpty {
            waypoints
        }

        val picked = if (candidates.size > 3) {
            val weighted = candidates.sortedByDescending { wp ->
                wp.pos.horizontalDistTo(pos) + abs(wp.pos.y - pos.y) * 1.5f
            }
            val topSlice = weighted.take(maxOf(3, weighted.size * 2 / 3))
            topSlice[rng.nextInt(topSlice.size)]
        } else {
            candidates[rng.nextInt(candidates.size)]
        }

        if (recentGoals.size >= 5) recentGoals.removeFirst()
        recentGoals.addLast(picked.id)

        currentPath = shortestPath(startId, picked.id)
        pathIndex = 0
    }

    private fun routeToWorldPos(target: Vec3) {
        if (waypoints.isEmpty()) return
        val startId = findNearestWaypoint(pos)
        prevWaypointId = startId
        val goalId = findNearestWaypoint(target)
        currentPath = shortestPath(startId, goalId)
        pathIndex = 0
    }

    private fun findNearestWaypoint(p: Vec3): Int {
        var bestVisibleId = -1
        var bestVisibleScore = Float.MAX_VALUE
        var bestFallbackId = 0
        var bestFallbackScore = Float.MAX_VALUE

        for (wp in waypoints) {
            val yGap = abs(wp.pos.y - p.y)
            val d = wp.pos.horizontalDistTo(p) + yGap * 3.2f
            if (d < bestFallbackScore) {
                bestFallbackScore = d
                bestFallbackId = wp.id
            }
            if (yGap < 0.9f && d < bestVisibleScore && hasClearWalkSegment(p, wp.pos)) {
                bestVisibleScore = d
                bestVisibleId = wp.id
            }
        }
        return if (bestVisibleId >= 0) bestVisibleId else bestFallbackId
    }

    private fun edgeKey(a: Int, b: Int): Long {
        val lo = minOf(a, b).toLong()
        val hi = maxOf(a, b).toLong()
        return (lo shl 32) or (hi and 0xffffffffL)
    }

    private fun penalizeEdge(a: Int, b: Int, durationSec: Float) {
        penalizedEdges[edgeKey(a, b)] = aiClock + durationSec
    }

    /**
     * Distance-weighted Dijkstra / A* shortest path over the verified waypoint graph,
     * respecting temporary edge penalties if a narrow passage was recently congested.
     */
    private fun shortestPath(startId: Int, goalId: Int): List<Int> {
        if (startId == goalId) return listOf(goalId)
        val n = waypoints.size
        val dist = FloatArray(n) { Float.MAX_VALUE }
        val parent = IntArray(n) { -1 }
        val visited = BooleanArray(n)

        data class NodeCost(val id: Int, val fCost: Float) : Comparable<NodeCost> {
            override fun compareTo(other: NodeCost): Int = fCost.compareTo(other.fCost)
        }

        val pq = PriorityQueue<NodeCost>()
        val goalPos = waypoints[goalId].pos
        dist[startId] = 0f
        pq.add(NodeCost(startId, waypoints[startId].pos.horizontalDistTo(goalPos)))

        while (pq.isNotEmpty()) {
            val cur = pq.poll()!!.id
            if (visited[cur]) continue
            visited[cur] = true
            if (cur == goalId) break

            val curWp = waypoints[cur]
            for (next in curWp.neighbors) {
                if (next !in waypoints.indices || visited[next]) continue
                val nextWp = waypoints[next]
                val baseStep = curWp.pos.horizontalDistTo(nextWp.pos) + abs(curWp.pos.y - nextWp.pos.y) * 1.4f
                val penaltyUntil = penalizedEdges[edgeKey(cur, next)] ?: 0f
                val penalty = if (aiClock < penaltyUntil) 35.0f else 0f
                val candDist = dist[cur] + baseStep + penalty
                if (candDist < dist[next]) {
                    dist[next] = candDist
                    parent[next] = cur
                    val h = nextWp.pos.horizontalDistTo(goalPos)
                    pq.add(NodeCost(next, candDist + h))
                }
            }
        }

        if (parent[goalId] == -1) return listOf(goalId)
        val result = ArrayList<Int>()
        var trace = goalId
        while (trace != -1 && trace != startId) {
            result.add(trace)
            trace = parent[trace]
        }
        result.reverse()
        return result
    }

    private fun updateSnapshot(playerPos: Vec3, hasLos: Boolean) {
        val dist = pos.horizontalDistTo(playerPos) + abs(pos.y - playerPos.y) * 1.4f
        val headShake = when {
            state == HaseebAiState.DISAPPOINTED_SEARCH -> sin(stateTimer * 8.5f) * 38f
            state == HaseebAiState.STUNNED -> sin(aiClock * 11.5f) * 20f
            state == HaseebAiState.PATROL && patrolPauseTimer > 0f -> sin(patrolLookPhase) * 24f
            else -> 0f
        }
        val lean = when (state) {
            HaseebAiState.STUNNED -> 26f
            HaseebAiState.CHASING -> 11f
            else -> 5f
        }
        val banner = when (state) {
            HaseebAiState.CHASING -> if (sawPlayerEnterHide) "HASEEB SAW YOU HIDE!" else "HASEEB SEES YOU — RUN & HIDE!"
            HaseebAiState.WAITING_AT_HIDE -> "HASEEB PEERS AT YOUR HIDING SPOT..."
            HaseebAiState.STUNNED -> "HASEEB STUNNED (${ceil(stunRemainingSec).toInt()}s) — RUN!"
            HaseebAiState.INVESTIGATING_NOISE -> "Haseeb heard something..."
            HaseebAiState.DISAPPOINTED_SEARCH -> "Haseeb couldn't find you..."
            HaseebAiState.KNOCKING_OUT_PLAYER -> "KNOCKED UNCONSCIOUS!"
            HaseebAiState.PATROL, HaseebAiState.BALCONY_THROW -> null
        }
        snapshot = HaseebSnapshot(
            isActive = difficulty.haseebPresent,
            position = pos,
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
            alertLabel = banner
        )
    }
}
