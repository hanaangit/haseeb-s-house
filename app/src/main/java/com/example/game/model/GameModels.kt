package com.example.game.model

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float
) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)

    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    fun lengthSq() = x * x + y * y + z * z
    fun length() = sqrt(lengthSq())
    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-5f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, -1f)
    }

    fun horizontalDistTo(o: Vec3): Float {
        val dx = x - o.x
        val dz = z - o.z
        return sqrt(dx * dx + dz * dz)
    }
}

data class Aabb(
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float
) {
    fun containsXZ(x: Float, z: Float, margin: Float = 0f): Boolean {
        return x >= minX - margin && x <= maxX + margin &&
            z >= minZ - margin && z <= maxZ + margin
    }

    fun overlapsY(bottomY: Float, topY: Float): Boolean {
        return topY > minY + 0.05f && bottomY < maxY - 0.05f
    }

    fun rayIntersect(origin: Vec3, dir: Vec3, maxDist: Float): Float? {
        var tMin = 0f
        var tMax = maxDist

        fun slab(o: Float, d: Float, bMin: Float, bMax: Float): Boolean {
            if (abs(d) < 1e-6f) {
                return o >= bMin && o <= bMax
            }
            var t1 = (bMin - o) / d
            var t2 = (bMax - o) / d
            if (t1 > t2) {
                val tmp = t1
                t1 = t2
                t2 = tmp
            }
            tMin = maxOf(tMin, t1)
            tMax = minOf(tMax, t2)
            return tMin <= tMax
        }

        if (!slab(origin.x, dir.x, minX, maxX)) return null
        if (!slab(origin.y, dir.y, minY, maxY)) return null
        if (!slab(origin.z, dir.z, minZ, maxZ)) return null
        return if (tMin in 0f..maxDist) tMin else null
    }
}

enum class TargetFps(val hz: Int, val label: String) {
    FPS_60(60, "60 FPS"),
    FPS_90(90, "90 FPS")
}

enum class DifficultyLevel(
    val label: String,
    val subtitle: String,
    val patrolSpeed: Float,
    val chaseSpeed: Float,
    val haseebPresent: Boolean
) {
    PRACTICE(
        label = "Practice",
        subtitle = "Haseeb isn't home — explore & learn the house freely",
        patrolSpeed = 0f,
        chaseSpeed = 0f,
        haseebPresent = false
    ),
    EASY(
        label = "Easy",
        subtitle = "Haseeb walks slowly",
        patrolSpeed = 0.98f,
        chaseSpeed = 1.70f,
        haseebPresent = true
    ),
    NORMAL(
        label = "Normal",
        subtitle = "Haseeb is slightly slower than you",
        patrolSpeed = 1.30f,
        chaseSpeed = 2.12f,
        haseebPresent = true
    ),
    HARD(
        label = "Hard",
        subtitle = "Haseeb moves relentlessly — sprint to survive!",
        patrolSpeed = 1.69f,
        chaseSpeed = 2.48f,
        haseebPresent = true
    )
}

enum class ItemType(
    val displayName: String,
    val shortHint: String,
    val colorRgb: Triple<Float, Float, Float>,
    val isDefenseTool: Boolean = false,
    val maxCharges: Int = 1,
    val isDecorProp: Boolean = false,
    val breakChanceOnThrow: Float = 0f
) {
    PADLOCK_KEY(
        displayName = "Padlock Key",
        shortHint = "Unlocks the heavy brass padlock on the Front Door.",
        colorRgb = Triple(0.95f, 0.78f, 0.22f)
    ),
    CROWBAR(
        displayName = "Crowbar",
        shortHint = "Pries off wooden plank barricades on the Front Door.",
        colorRgb = Triple(0.84f, 0.24f, 0.20f)
    ),
    FUSE(
        displayName = "Power Fuse",
        shortHint = "Insert into the Basement Breaker Box to power the front lock.",
        colorRgb = Triple(0.32f, 0.84f, 0.96f)
    ),
    SAFE_KEY(
        displayName = "Safe Key",
        shortHint = "Opens the Iron Safe in the Ground Floor Study.",
        colorRgb = Triple(0.84f, 0.86f, 0.92f)
    ),
    CUTTING_PLIERS(
        displayName = "Cutting Pliers",
        shortHint = "Snips the live red security wire by the Front Exit Door.",
        colorRgb = Triple(0.96f, 0.50f, 0.16f)
    ),
    GATE_KEY(
        displayName = "Gate Key",
        shortHint = "Unlocks the heavy iron padlock on the Backyard Gate.",
        colorRgb = Triple(0.46f, 0.86f, 0.56f)
    ),
    WRENCH(
        displayName = "Heavy Wrench",
        shortHint = "Unbolts the steel latch on the Backyard Gate.",
        colorRgb = Triple(0.68f, 0.74f, 0.82f)
    ),
    PEPPER_SPRAY(
        displayName = "Pepper Spray",
        shortHint = "3-charge close-range spray that blinds & stuns Haseeb.",
        colorRgb = Triple(0.94f, 0.34f, 0.14f),
        isDefenseTool = true,
        maxCharges = 3
    ),
    SHOCK_TASER(
        displayName = "Shock Taser",
        shortHint = "Rechargeable stun tool that incapacitates Haseeb on hit.",
        colorRgb = Triple(0.24f, 0.78f, 0.98f),
        isDefenseTool = true,
        maxCharges = 1
    ),
    TABLE_LAMP(
        displayName = "Table Lamp",
        shortHint = "Heavy manor lamp. Throw to lure Haseeb (1-in-10 shatter chance).",
        colorRgb = Triple(0.94f, 0.84f, 0.56f),
        isDecorProp = true,
        breakChanceOnThrow = 0.10f
    ),
    CERAMIC_VASE(
        displayName = "Ceramic Vase",
        shortHint = "Fragile porcelain vase. Throw to lure Haseeb (1-in-10 shatter chance).",
        colorRgb = Triple(0.82f, 0.44f, 0.36f),
        isDecorProp = true,
        breakChanceOnThrow = 0.10f
    ),
    METAL_KETTLE(
        displayName = "Copper Kettle",
        shortHint = "Noisy kitchen kettle. Throw to distract Haseeb (1-in-10 break chance).",
        colorRgb = Triple(0.76f, 0.46f, 0.28f),
        isDecorProp = true,
        breakChanceOnThrow = 0.10f
    ),
    VINTAGE_RADIO(
        displayName = "Vintage Radio",
        shortHint = "Antique wooden radio. Throw to crash and lure Haseeb.",
        colorRgb = Triple(0.62f, 0.40f, 0.24f),
        isDecorProp = true,
        breakChanceOnThrow = 0.10f
    ),
    HARDCOVER_BOOK(
        displayName = "Leather Tome",
        shortHint = "Heavy bound volume. Throw to create a loud thud.",
        colorRgb = Triple(0.56f, 0.20f, 0.18f),
        isDecorProp = true,
        breakChanceOnThrow = 0.10f
    ),
    BRASS_CANDLESTICK(
        displayName = "Brass Candlestick",
        shortHint = "Solid brass taper holder. Rings loudly when thrown.",
        colorRgb = Triple(0.88f, 0.72f, 0.28f),
        isDecorProp = true,
        breakChanceOnThrow = 0.10f
    ),
    ALARM_CLOCK(
        displayName = "Alarm Clock",
        shortHint = "Twin-bell bedside clock. Throw to ring & lure Haseeb.",
        colorRgb = Triple(0.78f, 0.78f, 0.82f),
        isDecorProp = true,
        breakChanceOnThrow = 0.10f
    ),
    PORCELAIN_MUG(
        displayName = "Porcelain Mug",
        shortHint = "Glazed ceramic mug. Clatters or shatters when thrown.",
        colorRgb = Triple(0.90f, 0.88f, 0.84f),
        isDecorProp = true,
        breakChanceOnThrow = 0.10f
    )
}

data class ItemPhysicsSpec(
    val centerLocalY: Float,
    val projRadius: Float,
    val restContactRadius: Float,
    val bounciness: Float,
    val rolliness: Float,
    val tippedPitchDeg: Float,
    val tippedRollDeg: Float,
    val staysFlat: Boolean = false
)

fun ItemType.physicsSpec(): ItemPhysicsSpec = when (this) {
    ItemType.PADLOCK_KEY,
    ItemType.SAFE_KEY,
    ItemType.GATE_KEY -> ItemPhysicsSpec(
        centerLocalY = 0.144f, projRadius = 0.070f, restContactRadius = 0.020f,
        bounciness = 0.24f, rolliness = 0.15f, tippedPitchDeg = 90f, tippedRollDeg = 0f
    )
    ItemType.CROWBAR -> ItemPhysicsSpec(
        centerLocalY = 0.224f, projRadius = 0.085f, restContactRadius = 0.024f,
        bounciness = 0.22f, rolliness = 0.18f, tippedPitchDeg = 0f, tippedRollDeg = 90f
    )
    ItemType.WRENCH -> ItemPhysicsSpec(
        centerLocalY = 0.188f, projRadius = 0.080f, restContactRadius = 0.022f,
        bounciness = 0.24f, rolliness = 0.16f, tippedPitchDeg = 90f, tippedRollDeg = 0f
    )
    ItemType.FUSE -> ItemPhysicsSpec(
        centerLocalY = 0.122f, projRadius = 0.068f, restContactRadius = 0.056f,
        bounciness = 0.32f, rolliness = 0.72f, tippedPitchDeg = 90f, tippedRollDeg = 0f
    )
    ItemType.CUTTING_PLIERS -> ItemPhysicsSpec(
        centerLocalY = 0.152f, projRadius = 0.072f, restContactRadius = 0.020f,
        bounciness = 0.22f, rolliness = 0.15f, tippedPitchDeg = 90f, tippedRollDeg = 0f
    )
    ItemType.PEPPER_SPRAY -> ItemPhysicsSpec(
        centerLocalY = 0.125f, projRadius = 0.065f, restContactRadius = 0.046f,
        bounciness = 0.34f, rolliness = 0.78f, tippedPitchDeg = 90f, tippedRollDeg = 0f
    )
    ItemType.SHOCK_TASER -> ItemPhysicsSpec(
        centerLocalY = 0.092f, projRadius = 0.075f, restContactRadius = 0.036f,
        bounciness = 0.25f, rolliness = 0.22f, tippedPitchDeg = 0f, tippedRollDeg = 90f
    )
    ItemType.TABLE_LAMP -> ItemPhysicsSpec(
        centerLocalY = 0.185f, projRadius = 0.115f, restContactRadius = 0.112f,
        bounciness = 0.26f, rolliness = 0.48f, tippedPitchDeg = 84f, tippedRollDeg = 0f
    )
    ItemType.CERAMIC_VASE -> ItemPhysicsSpec(
        centerLocalY = 0.161f, projRadius = 0.115f, restContactRadius = 0.112f,
        bounciness = 0.30f, rolliness = 0.78f, tippedPitchDeg = 86f, tippedRollDeg = 0f
    )
    ItemType.METAL_KETTLE -> ItemPhysicsSpec(
        centerLocalY = 0.112f, projRadius = 0.105f, restContactRadius = 0.096f,
        bounciness = 0.30f, rolliness = 0.62f, tippedPitchDeg = 84f, tippedRollDeg = 0f
    )
    ItemType.VINTAGE_RADIO -> ItemPhysicsSpec(
        centerLocalY = 0.092f, projRadius = 0.095f, restContactRadius = 0.070f,
        bounciness = 0.22f, rolliness = 0.20f, tippedPitchDeg = 88f, tippedRollDeg = 0f
    )
    ItemType.HARDCOVER_BOOK -> ItemPhysicsSpec(
        centerLocalY = 0.022f, projRadius = 0.080f, restContactRadius = 0.004f,
        bounciness = 0.18f, rolliness = 0.24f, tippedPitchDeg = 0f, tippedRollDeg = 0f, staysFlat = true
    )
    ItemType.BRASS_CANDLESTICK -> ItemPhysicsSpec(
        centerLocalY = 0.152f, projRadius = 0.075f, restContactRadius = 0.056f,
        bounciness = 0.28f, rolliness = 0.56f, tippedPitchDeg = 84f, tippedRollDeg = 0f
    )
    ItemType.ALARM_CLOCK -> ItemPhysicsSpec(
        centerLocalY = 0.094f, projRadius = 0.075f, restContactRadius = 0.036f,
        bounciness = 0.28f, rolliness = 0.34f, tippedPitchDeg = 86f, tippedRollDeg = 0f
    )
    ItemType.PORCELAIN_MUG -> ItemPhysicsSpec(
        centerLocalY = 0.058f, projRadius = 0.068f, restContactRadius = 0.056f,
        bounciness = 0.26f, rolliness = 0.72f, tippedPitchDeg = 90f, tippedRollDeg = 0f
    )
}

data class WorldItem(
    val id: String,
    val type: ItemType,
    var position: Vec3,
    var isCollected: Boolean = false,
    var containerId: String? = null,
    var bobPhase: Float = 0f,
    var chargesRemaining: Int = type.maxCharges,
    var restYawDeg: Float = 0f,
    var restPitchDeg: Float = 0f,
    var restRollDeg: Float = 0f
)

data class ThrownItemEntity(
    val id: String,
    val type: ItemType,
    var pos: Vec3,
    var vel: Vec3,
    var spinDeg: Float = 0f,
    var chargesRemaining: Int = type.maxCharges,
    var ageSec: Float = 0f,
    var bounced: Boolean = false,
    var yawDeg: Float = 0f,
    var pitchDeg: Float = 0f,
    var rollDeg: Float = 0f,
    var barrelSpinDeg: Float = 0f,
    var sideSign: Float = 1f,
    var bounceCount: Int = 0,
    var isGroundedRolling: Boolean = false,
    var hasCheckedBreak: Boolean = false
)

enum class DoorLockType {
    NONE,
    FRONT_EXIT,
    SAFE_DOOR,
    BACKYARD_GATE
}

data class DoorEntity(
    val id: String,
    val label: String,
    val hingePos: Vec3,
    val width: Float,
    val height: Float,
    val thickness: Float,
    val closedYawDeg: Float,
    val openYawDeg: Float,
    var currentYawDeg: Float = closedYawDeg,
    var isOpen: Boolean = false,
    val lockType: DoorLockType = DoorLockType.NONE,
    var isUnlocked: Boolean = (lockType == DoorLockType.NONE),
    val woodColor: Triple<Float, Float, Float> = Triple(0.90f, 0.72f, 0.60f),
    var slamActive: Boolean = false
)

object DoorGeometryHelper {
    fun leafEndpoints(door: DoorEntity, yawDeg: Float = door.currentYawDeg): Pair<Vec3, Vec3> {
        val rad = Math.toRadians(yawDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val end = Vec3(
            door.hingePos.x + door.width * cosA,
            door.hingePos.y,
            door.hingePos.z - door.width * sinA
        )
        return door.hingePos to end
    }

    fun boundingAabb(door: DoorEntity, yawDeg: Float = door.currentYawDeg): Aabb {
        val (p0, p1) = leafEndpoints(door, yawDeg)
        val pad = maxOf(0.08f, door.thickness * 0.5f)
        return Aabb(
            minOf(p0.x, p1.x) - pad, door.hingePos.y, minOf(p0.z, p1.z) - pad,
            maxOf(p0.x, p1.x) + pad, door.hingePos.y + door.height, maxOf(p0.z, p1.z) + pad
        )
    }

    fun collidesCircle(
        door: DoorEntity,
        x: Float,
        z: Float,
        radius: Float,
        bottomY: Float,
        topY: Float,
        yawDeg: Float = door.currentYawDeg
    ): Boolean {
        if (topY <= door.hingePos.y + 0.05f || bottomY >= door.hingePos.y + door.height - 0.05f) {
            return false
        }
        val (p0, p1) = leafEndpoints(door, yawDeg)
        val segX = p1.x - p0.x
        val segZ = p1.z - p0.z
        val segLenSq = segX * segX + segZ * segZ
        val t = if (segLenSq > 1e-6f) {
            (((x - p0.x) * segX + (z - p0.z) * segZ) / segLenSq).coerceIn(0f, 1f)
        } else 0f
        val closestX = p0.x + segX * t
        val closestZ = p0.z + segZ * t
        val dx = x - closestX
        val dz = z - closestZ
        val combinedRadius = radius + maxOf(0.045f, door.thickness * 0.5f)
        return (dx * dx + dz * dz) < (combinedRadius * combinedRadius)
    }

    /**
     * Exact ray intersection against the oriented door panel in local door space.
     */
    fun rayIntersectOriented(
        door: DoorEntity,
        origin: Vec3,
        dir: Vec3,
        maxDist: Float,
        yawDeg: Float = door.currentYawDeg
    ): Float? {
        val rad = Math.toRadians(yawDeg.toDouble())
        val ux = cos(rad).toFloat()
        val uz = -sin(rad).toFloat()
        val vx = -uz
        val vz = ux

        val ox = origin.x - door.hingePos.x
        val oz = origin.z - door.hingePos.z
        val localOrigin = Vec3(
            ox * ux + oz * uz,
            origin.y - door.hingePos.y,
            ox * vx + oz * vz
        )
        val localDir = Vec3(
            dir.x * ux + dir.z * uz,
            dir.y,
            dir.x * vx + dir.z * vz
        )
        val halfT = maxOf(0.05f, door.thickness * 0.5f)
        val localBox = Aabb(-0.04f, 0f, -halfT, door.width + 0.04f, door.height, halfT)
        return localBox.rayIntersect(localOrigin, localDir, maxDist)
    }
}

data class DrawerEntity(
    val id: String,
    val label: String,
    val basePos: Vec3,
    val width: Float,
    val height: Float,
    val depth: Float,
    val slideDir: Vec3,
    val maxSlide: Float = 0.44f,
    var currentSlide: Float = 0f,
    var isOpen: Boolean = false,
    val woodColor: Triple<Float, Float, Float> = Triple(0.88f, 0.72f, 0.60f)
)

enum class HideSpotType {
    BED,
    WARDROBE
}

data class HideSpotEntity(
    val id: String,
    val label: String,
    val type: HideSpotType,
    val interactBox: Aabb,
    val hideCameraPos: Vec3,
    val hideLookYawDeg: Float,
    val exitPos: Vec3
)

data class NoisePropEntity(
    val id: String,
    val label: String,
    var pos: Vec3,
    val radius: Float = 0.24f,
    val height: Float = 0.46f,
    var isKnockedOver: Boolean = false,
    var tiltAngle: Float = 0f,
    val color: Triple<Float, Float, Float>,
    var velX: Float = 0f,
    var velZ: Float = 0f,
    var knockYawDeg: Float = 0f
)

enum class BearTrapTarget {
    NONE,
    PLAYER,
    HASEEB
}

data class BearTrapEntity(
    val id: String,
    val pos: Vec3,
    var isTriggered: Boolean = false,
    var rearmCooldown: Float = 0f,
    var trappedTarget: BearTrapTarget = BearTrapTarget.NONE,
    var setterGraceSec: Float = 0f
)

data class WellEntity(
    val interactBox: Aabb,
    val bucketItemSpot: Vec3,
    var isCranked: Boolean = false,
    var crankProgress: Float = if (isCranked) 1f else 0f
)

data class FrontExitLocks(
    val padlockUnlocked: Boolean = false,
    val plankRemoved: Boolean = false,
    val powerRestored: Boolean = false,
    val alarmWireCut: Boolean = false
) {
    val allUnlocked: Boolean get() = padlockUnlocked && plankRemoved && powerRestored && alarmWireCut
    val unlockedCount: Int
        get() = (if (padlockUnlocked) 1 else 0) +
            (if (plankRemoved) 1 else 0) +
            (if (powerRestored) 1 else 0) +
            (if (alarmWireCut) 1 else 0)
}

data class BackyardGateLocks(
    val wrenchUnbolted: Boolean = false,
    val gateKeyUnlocked: Boolean = false
) {
    val allUnlocked: Boolean get() = wrenchUnbolted && gateKeyUnlocked
    val unlockedCount: Int
        get() = (if (wrenchUnbolted) 1 else 0) + (if (gateKeyUnlocked) 1 else 0)
}

data class NoiseEvent(
    val id: Long,
    val position: Vec3,
    val radius: Float,
    val intensity: Float,
    val sourceLabel: String
)

data class WaypointNode(
    val id: Int,
    val pos: Vec3,
    val neighbors: List<Int>
)

enum class RoomLightZone(val index: Int, val label: String) {
    FOYER_LIVING(0, "Foyer & Living Room"),
    KITCHEN_STUDY(1, "Kitchen & Study"),
    BATH_NORTH_HALL(2, "Bath & North Hall"),
    UPPER_HALL(3, "Upper Hallway"),
    MASTER_NURSERY(4, "Master & Nursery"),
    GUEST_ATTIC(5, "Guest & Attic"),
    BASEMENT(6, "Dark Cellar"),
    BACKYARD(7, "Backyard Grounds")
}

data class LightSwitchEntity(
    val id: String,
    val label: String,
    val zone: RoomLightZone,
    val pos: Vec3,
    val interactBox: Aabb,
    val facingSignX: Float,
    val facingSignZ: Float,
    var isOn: Boolean = true,
    var flickerTimer: Float = 0f
)

enum class FxParticleKind {
    DUST_MOTE,
    RAIN_STREAK,
    ELECTRIC_SPARK,
    CERAMIC_SHARD,
    PEPPER_MIST,
    WOOD_DUST
}

class FxParticle {
    var active: Boolean = false
    var kind: FxParticleKind = FxParticleKind.DUST_MOTE
    var x: Float = 0f
    var y: Float = 0f
    var z: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var vz: Float = 0f
    var life: Float = 0f
    var maxLife: Float = 1f
    var size: Float = 0.03f
    var r: Float = 1f
    var g: Float = 1f
    var b: Float = 1f
    var alpha: Float = 1f
}

class FootprintDecal {
    var active: Boolean = false
    var x: Float = 0f
    var y: Float = 0f
    var z: Float = 0f
    var yawDeg: Float = 0f
    var life: Float = 0f
    var maxLife: Float = 14f
    var isLeft: Boolean = true
    var r: Float = 0.25f
    var g: Float = 0.20f
    var b: Float = 0.16f
}

enum class GameScreenState {
    STARTUP_LOADING,
    TITLE,
    INTRO_VIDEO,
    LOADING,
    PLAYING,
    PAUSED,
    CAUGHT_COLLAPSE,
    DAY5_BALCONY_CUTSCENE,
    GAME_OVER,
    ESCAPED
}

enum class PlayerMode {
    STANDING,
    CROUCHING,
    HIDING
}

data class HudUiState(
    val screenState: GameScreenState = GameScreenState.STARTUP_LOADING,
    val difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
    val darkMode: Boolean = false,
    val targetFps: TargetFps = TargetFps.FPS_60,
    val maxDisplayHz: Int = 60,
    val currentDay: Int = 1,
    val maxDays: Int = 5,
    val elapsedSeconds: Int = 0,
    val playerMode: PlayerMode = PlayerMode.STANDING,
    val isFlashlightOn: Boolean = false,
    val heldItem: ItemType? = null,
    val heldItemCharges: Int = 0,
    val taserCooldownSec: Float = 0f,
    val taserMaxCooldownSec: Float = 12f,
    val noiseLevel: Float = 0f,
    val currentRoomName: String = "Master Bedroom",
    val currentFloorName: String = "2nd Floor",
    val interactPrompt: String? = null,
    val canInteract: Boolean = false,
    val toastMessage: String? = null,
    val frontLocks: FrontExitLocks = FrontExitLocks(),
    val backyardLocks: BackyardGateLocks = BackyardGateLocks(),
    val doorsOpenedCount: Int = 0,
    val drawersSearchedCount: Int = 0,
    val isChasedByHaseeb: Boolean = false,
    val isAdrenalineSprinting: Boolean = false,
    val haseebStunnedSec: Float = 0f,
    val isTrappedInBearTrap: Boolean = false,
    val bearTrapEscapeProgress: Float = 0f,
    val wasPulledFromHiding: Boolean = false,
    val haseebAlertBanner: String? = null,
    val knockoutFlashAlpha: Float = 0f,
    val stunFlashAlpha: Float = 0f,
    val isWakingUp: Boolean = false,
    val wakeEyelidOpen: Float = 1f,
    val balconyCutsceneCaption: String? = null,
    val escapeRouteLabel: String = "Front Exit",
    val hasSavedRun: Boolean = false,
    val savedRunSummary: String? = null,
    val hasWatchedIntro: Boolean = false,
    val loadingProgress: Float = 0.08f,
    val loadingPhaseLabel: String = "Kindling manor lanterns...",
    val loadingTip: String = "",
    val startupLettersCount: Int = 0,
    val startupShowEnjoy: Boolean = false,
    val isMenuGlFirstFrameReady: Boolean = false,
    val mountGameplayViewport: Boolean = false,
    val isGlFirstFrameReady: Boolean = false,
    val lookSensitivity: Float = 1.0f,
    val sfxVolume: Float = 0.95f,
    val musicVolume: Float = 0.92f,
    val stormWeatherEnabled: Boolean = true,
    val volumetricFxEnabled: Boolean = true,
    val dynamicBlackoutsEnabled: Boolean = true,
    val vhsFilterEnabled: Boolean = false,
    val tensionLevel: Float = 0f,
    val heartbeatPulse: Float = 0f,
    val lightningFlashAlpha: Float = 0f,
    val isPowerBlackout: Boolean = false,
    val showEscapeChecklist: Boolean = false,
    val showSettingsDialog: Boolean = false,
    val showHowToPlayDialog: Boolean = false
)
