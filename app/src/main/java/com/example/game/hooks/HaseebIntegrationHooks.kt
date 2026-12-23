package com.example.game.hooks

import com.example.game.model.Aabb
import com.example.game.model.DifficultyLevel
import com.example.game.model.DoorEntity
import com.example.game.model.HideSpotEntity
import com.example.game.model.NoiseEvent
import com.example.game.model.Vec3
import com.example.game.model.WaypointNode
import com.example.game.world.FloorSupport
import com.example.game.world.StairRamp

enum class HaseebAiState {
    PATROL,
    INVESTIGATING_NOISE,
    CHASING,
    WAITING_AT_HIDE,
    DISAPPOINTED_SEARCH,
    STUNNED,
    KNOCKING_OUT_PLAYER,
    BALCONY_THROW,
    PLACING_TRAP,
    DEAD_GONE
}

data class HaseebSnapshot(
    val isActive: Boolean = true,
    val position: Vec3 = Vec3(0f, 0f, 3.5f),
    val yawDeg: Float = 180f,
    val walkCycle: Float = 0f,
    val headShakeDeg: Float = 0f,
    val knockoutSwingDeg: Float = 0f,
    val armThrowDeg: Float = 0f,
    val bodyLeanDeg: Float = 0f,
    val aiState: HaseebAiState = HaseebAiState.PATROL,
    val distanceToPlayer: Float = 15f,
    val hasLineOfSight: Boolean = false,
    val alertLabel: String? = null,
    val stunRemainingSec: Float = 0f,
    val headTwitchDeg: Float = 0f,
    val doorPushBlend: Float = 0f,
    val lungeBlend: Float = 0f,
    val crouchPeerBlend: Float = 0f,
    val trapPlaceBlend: Float = 0f,
    val stareHold: Boolean = false,
    val grabBlend: Float = 0f,
    val blindRemainingSec: Float = 0f,
    val stunIsTaser: Boolean = false,
    val isRagdollDead: Boolean = false,
    val ragdollBlend: Float = 0f,
    val bodyAlpha: Float = 1f,
    val goneRemainingSec: Float = 0f,
    val balconyHeadPitchDeg: Float = 0f,
    val balconyWalkCycle: Float = 0f,
    val balconyPoseMode: Int = 0
)

interface HaseebController {
    val snapshot: HaseebSnapshot

    fun configureWorld(
        waypoints: List<WaypointNode>,
        doors: List<DoorEntity>,
        colliders: List<Aabb> = emptyList(),
        characterBarriers: List<Aabb> = emptyList(),
        floorSupports: List<FloorSupport> = emptyList(),
        stairRamps: List<StairRamp> = emptyList(),
        losBlockingBoxes: List<Aabb> = emptyList(),
        hideSpots: List<HideSpotEntity> = emptyList(),
        hasLineOfSightFn: (Vec3, Vec3) -> Boolean
    )

    fun onGameStarted(day: Int, difficulty: DifficultyLevel = DifficultyLevel.NORMAL)
    fun onNoiseEmitted(event: NoiseEvent)
    fun onTick(
        dt: Float,
        playerPos: Vec3,
        isPlayerHidden: Boolean,
        isPlayerCrouching: Boolean,
        onPlayerCaught: () -> Unit
    )
    fun applyStun(
        durationSec: Float,
        sourceLabel: String,
        isTaser: Boolean = false,
        goneDurationSec: Float = 0f
    ) {}
    fun startPlacingTrap(
        durationSec: Float = 2.0f,
        targetPos: Vec3? = null,
        onPlaceImpact: () -> Unit = {}
    ) {}
    fun restoreFromSave(position: Vec3, yawDeg: Float, aiState: HaseebAiState, stunRemainingSec: Float) {}
    fun setBalconyCutscenePose(
        pos: Vec3,
        yawDeg: Float,
        armThrowDeg: Float,
        bodyLeanDeg: Float = 12f,
        headPitchDeg: Float = 0f,
        walkCycle: Float = 0f,
        poseMode: Int = 0
    )
    fun beginCatchStareHold() {}
    fun releaseCatchStareToSwing() {}
    fun reset()
}
