package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.hooks.GameAudioEngine
import com.example.game.hooks.HaseebAiController
import com.example.game.hooks.HaseebAiState
import com.example.game.model.Aabb
import com.example.game.model.DifficultyLevel
import com.example.game.model.GameScreenState
import com.example.game.model.HudUiState
import com.example.game.model.ItemType
import com.example.game.model.NoiseEvent
import com.example.game.model.PlayerMode
import com.example.game.model.TargetFps
import com.example.game.model.TvPlaybackState
import com.example.game.model.Vec3
import com.example.game.model.WaypointNode
import com.example.game.model.physicsSpec
import com.example.game.render.MeshShapes
import com.example.game.render.ObjMeshLoader
import com.example.game.render.TextureAtlasBuilder
import com.example.game.world.BackyardTerrain
import com.example.game.world.FootstepSurface
import com.example.game.world.HouseEngine
import com.example.game.world.HouseLayoutBuilder
import com.example.ui.GameViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class HouseEngineTest {

    @Test
    fun builtHouseContainsAllRequiredEscapeItemsBackyardTrapsAndGuardrails() {
        val world = HouseLayoutBuilder.build(seed = 42L)
        val itemTypes = world.items.map { it.type }.toSet()

        assertTrue(ItemType.SAFE_KEY in itemTypes)
        assertTrue(ItemType.PADLOCK_KEY in itemTypes)
        assertTrue(ItemType.CROWBAR in itemTypes)
        assertTrue(ItemType.FUSE in itemTypes)
        assertTrue(ItemType.CUTTING_PLIERS in itemTypes)
        assertTrue("Should have connected AI waypoints including Backyard", world.waypoints.size >= 28)
        assertTrue("Should have hiding spots (beds & wardrobes)", world.hideSpots.size >= 4)
        assertTrue("Should have searchable drawers including Shed drawer", world.drawers.size >= 6)
        assertTrue("Should have searchable openable cabinets", world.cabinets.size >= 8)
        assertTrue("Zero bear traps should spawn at game start", world.bearTraps.isEmpty())

        // Verify 2nd-floor Foyer stairwell has both East (-1.11) and West (-2.89) guardrail colliders
        val hasEastGuard = world.wallAndPropColliders.any { it.containsXZ(-1.11f, 1.0f) && it.maxY >= 3.9f }
        val hasWestGuard = world.wallAndPropColliders.any { it.containsXZ(-2.89f, 1.0f) && it.maxY >= 3.9f }
        assertTrue("2nd floor stairwell must have East guardrail collider", hasEastGuard)
        assertTrue("2nd floor stairwell must have West guardrail collider", hasWestGuard)
    }

    @Test
    fun stairRampsAllowClimbingBothUpAndDownSmoothlyWithoutGettingStuck() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 123L)

        // Wait for black Day screen + wake-up animation to finish
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        // Open Basement door so Basement climb can exit seamlessly onto Ground Floor
        engine.world.doors.find { it.id == "door_basement" }?.let {
            it.isOpen = true
            it.currentYawDeg = it.openYawDeg
        }

        // 1. Walk UP Basement stairs (-3.0m -> 0.0m) along X=2.04, Z=-6.4..-0.4
        val startBasementMethod = engine.javaClass.getDeclaredMethod(
            "moveWithCollision",
            Float::class.javaPrimitiveType,
            Float::class.javaPrimitiveType
        )
        startBasementMethod.isAccessible = true

        // Place player cleanly at Basement stair approach using reflection on playerPos setter
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        posField.set(engine, Vec3(2.04f, -3.0f, -6.5f))

        repeat(150) {
            startBasementMethod.invoke(engine, 0f, 0.045f)
        }
        assertTrue(
            "Player must climb ALL the way back up Basement stairs to Ground Floor (y=${engine.playerPos.y}, z=${engine.playerPos.z})",
            engine.playerPos.y >= -0.05f && engine.playerPos.z >= -0.8f
        )

        // 2. Walk UP Foyer stairs (0.0m -> 3.0m) along X=-2.0, Z=3.4..-2.0
        posField.set(engine, Vec3(-2.0f, 0.0f, 3.4f))
        repeat(140) {
            startBasementMethod.invoke(engine, 0f, -0.042f)
        }
        assertTrue(
            "Player must climb ALL the way up Foyer stairs to 2nd Floor (y=${engine.playerPos.y}, z=${engine.playerPos.z})",
            engine.playerPos.y >= 2.95f && engine.playerPos.z <= -1.7f
        )

        audio.release()
    }

    @Test
    fun roomDetectionMapsAllFloorsAndBackyardAccurately() {
        assertEquals("Master Bedroom" to "2nd Floor", HouseLayoutBuilder.getRoomAndFloorName(Vec3(-5.5f, 3.0f, 5.0f)))
        assertEquals("Main Hall" to "Ground Floor", HouseLayoutBuilder.getRoomAndFloorName(Vec3(0.0f, 0.0f, 5.0f)))
        assertEquals("Dark Cellar" to "Basement", HouseLayoutBuilder.getRoomAndFloorName(Vec3(-2.0f, -3.0f, -2.0f)))
        assertEquals("Front Porch" to "Outside", HouseLayoutBuilder.getRoomAndFloorName(Vec3(0.0f, 0.0f, 11.0f)))
        assertEquals("Upper Balcony" to "2nd Floor", HouseLayoutBuilder.getRoomAndFloorName(Vec3(0.0f, 3.0f, 11.0f)))
        assertEquals("Backyard" to "Outside", HouseLayoutBuilder.getRoomAndFloorName(Vec3(1.0f, 0.0f, -14.0f)))
        assertEquals("Tool Shed" to "Backyard", HouseLayoutBuilder.getRoomAndFloorName(Vec3(-8.0f, 0.0f, -15.2f)))
    }

    @Test
    fun haseebReactsToSoundChasesOnSightAndGetsDisappointedWhenPlayerHidesOutOfSight() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val world = HouseLayoutBuilder.build(seed = 7L)
        val haseeb = HaseebAiController(audio)
        haseeb.configureWorld(
            waypoints = world.waypoints,
            doors = world.doors,
            colliders = world.wallAndPropColliders,
            floorSupports = world.floorSupports,
            stairRamps = world.stairRamps
        ) { _, _ -> true }
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)
        haseeb.restoreFromSave(Vec3(0f, 0f, 4.8f), yawDeg = 180f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)

        haseeb.onNoiseEmitted(NoiseEvent(1L, Vec3(1.0f, 0.0f, 2.5f), radius = 10f, intensity = 0.9f, sourceLabel = "Vase"))
        assertEquals(HaseebAiState.INVESTIGATING_NOISE, haseeb.snapshot.aiState)

        haseeb.onTick(0.05f, playerPos = Vec3(0.0f, 0.0f, 1.5f), isPlayerHidden = false, isPlayerCrouching = false) {}
        assertEquals(HaseebAiState.CHASING, haseeb.snapshot.aiState)

        haseeb.configureWorld(
            waypoints = world.waypoints,
            doors = world.doors,
            colliders = world.wallAndPropColliders,
            floorSupports = world.floorSupports,
            stairRamps = world.stairRamps
        ) { _, _ -> false }
        var sawDisappointed = false
        var sawHeadShake = false
        repeat(120) {
            haseeb.onTick(0.05f, playerPos = Vec3(-10.0f, 0.0f, 8.0f), isPlayerHidden = true, isPlayerCrouching = true) {}
            if (haseeb.snapshot.aiState == HaseebAiState.DISAPPOINTED_SEARCH) {
                sawDisappointed = true
                if (kotlin.math.abs(haseeb.snapshot.headShakeDeg) > 5f) {
                    sawHeadShake = true
                }
            }
        }
        assertTrue("Haseeb should enter DISAPPOINTED_SEARCH when player hides out of sight", sawDisappointed)
        assertTrue("Haseeb should shake his head in disappointment", sawHeadShake)
        assertEquals(HaseebAiState.PATROL, haseeb.snapshot.aiState)
        audio.release()
    }

    @Test
    fun haseebWaitsAtBedAndThenPullsPlayerOutWhenHeWatchesThemHide() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val openRoomWps = listOf(
            WaypointNode(0, Vec3(0f, 0f, 4.8f), listOf(1)),
            WaypointNode(1, Vec3(0f, 0f, -1.5f), listOf(0))
        )
        haseeb.configureWorld(waypoints = openRoomWps, doors = emptyList()) { _, _ -> true }
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)
        haseeb.restoreFromSave(Vec3(0f, 0f, 4.8f), yawDeg = 180f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)

        // Player is ahead in direct LOS, then crawls under a bed!
        val bedPos = Vec3(0f, 0f, -1.5f)
        haseeb.onTick(0.05f, playerPos = bedPos, isPlayerHidden = false, isPlayerCrouching = false) {}
        var caught = false
        haseeb.onTick(0.05f, playerPos = bedPos, isPlayerHidden = true, isPlayerCrouching = false) { caught = true }
        assertEquals(HaseebAiState.CHASING, haseeb.snapshot.aiState)
        assertEquals("HASEEB SAW YOU HIDE!", haseeb.snapshot.alertLabel)

        var sawWaitAtHide = false
        repeat(110) {
            if (!caught) {
                haseeb.onTick(0.05f, playerPos = bedPos, isPlayerHidden = true, isPlayerCrouching = false) { caught = true }
                if (haseeb.snapshot.aiState == HaseebAiState.WAITING_AT_HIDE) {
                    sawWaitAtHide = true
                }
            }
        }
        assertTrue("Haseeb should pause peering beside bed (WAITING_AT_HIDE) before pulling player out", sawWaitAtHide)
        assertTrue("Haseeb must catch and knock out a player he saw hiding after waiting at the bed!", caught)
        audio.release()
    }

    @Test
    fun haseebCannotSeeBehindHimselfOrThroughWalls() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val singleWp = listOf(WaypointNode(0, Vec3(0f, 0f, 4.8f), emptyList()))

        haseeb.configureWorld(singleWp, emptyList()) { _, _ -> true }
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)
        haseeb.restoreFromSave(Vec3(0f, 0f, 4.8f), yawDeg = 180f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)

        // 1. Standing 2.6m behind his back -> must NOT detect
        haseeb.onTick(0.05f, playerPos = Vec3(0.0f, 0.0f, 7.4f), isPlayerHidden = false, isPlayerCrouching = false) {}
        assertFalse("Haseeb must NOT see player behind his back", haseeb.snapshot.hasLineOfSight)
        assertEquals(HaseebAiState.PATROL, haseeb.snapshot.aiState)

        // 2. Crouching or even standing 1.4m behind his back -> must NOT see through the back of his head!
        haseeb.onTick(0.05f, playerPos = Vec3(0.0f, 0.0f, 6.2f), isPlayerHidden = false, isPlayerCrouching = true) {}
        assertFalse("Haseeb must NOT see player behind his back while crouching", haseeb.snapshot.hasLineOfSight)
        assertEquals(HaseebAiState.PATROL, haseeb.snapshot.aiState)

        haseeb.configureWorld(singleWp, emptyList()) { _, _ -> true }
        haseeb.onTick(0.05f, playerPos = Vec3(0.0f, 0.0f, 6.2f), isPlayerHidden = false, isPlayerCrouching = false) {}
        assertFalse("Haseeb must NOT see through the back of his head even at close standing range", haseeb.snapshot.hasLineOfSight)
        assertEquals(HaseebAiState.PATROL, haseeb.snapshot.aiState)

        // 3. Through walls directly in front -> must NOT detect
        haseeb.configureWorld(singleWp, emptyList()) { _, _ -> false }
        haseeb.onTick(0.05f, playerPos = Vec3(0.0f, 0.0f, 2.0f), isPlayerHidden = false, isPlayerCrouching = false) {}
        assertFalse("Haseeb must NOT see player through walls", haseeb.snapshot.hasLineOfSight)
        assertEquals(HaseebAiState.PATROL, haseeb.snapshot.aiState)

        // 4. Directly ahead in forward FOV with clear LOS -> sees & chases!
        haseeb.configureWorld(singleWp, emptyList()) { _, _ -> true }
        haseeb.onTick(0.05f, playerPos = Vec3(0.0f, 0.0f, 1.8f), isPlayerHidden = false, isPlayerCrouching = false) {}
        assertTrue("Player directly ahead in forward FOV must be spotted", haseeb.snapshot.hasLineOfSight)
        assertEquals(HaseebAiState.CHASING, haseeb.snapshot.aiState)
        audio.release()
    }

    @Test
    fun haseebCollidesWithWallsAndCannotWalkThrough() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val wall = Aabb(-3.0f, 0.0f, 2.4f, 3.0f, 2.9f, 2.8f)
        val wps = listOf(
            WaypointNode(0, Vec3(0.0f, 0.0f, 4.8f), listOf(1)),
            WaypointNode(1, Vec3(0.0f, 0.0f, 1.0f), listOf(0))
        )
        haseeb.configureWorld(
            waypoints = wps,
            doors = emptyList(),
            colliders = listOf(wall)
        ) { a, b ->
            (a.z - 2.6f) * (b.z - 2.6f) > 0f
        }
        haseeb.onGameStarted(1, DifficultyLevel.HARD)
        haseeb.restoreFromSave(Vec3(0f, 0f, 4.8f), yawDeg = 180f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)
        haseeb.onNoiseEmitted(NoiseEvent(1L, Vec3(0.0f, 0.0f, 1.0f), radius = 12f, intensity = 0.9f, sourceLabel = "Noise"))
        repeat(45) {
            haseeb.onTick(0.05f, playerPos = Vec3(-9.0f, 0.0f, -9.0f), isPlayerHidden = false, isPlayerCrouching = false) {}
        }
        assertTrue(
            "Haseeb must stop in front of wall collider instead of passing through (z=${haseeb.snapshot.position.z})",
            haseeb.snapshot.position.z >= 2.8f
        )
        audio.release()
    }

    @Test
    fun practiceModeDarkModeFpsAndLouderVolumesConfiguredCorrectly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)

        val defaultState = HudUiState()
        assertTrue("SFX volume default should be louder", defaultState.sfxVolume >= 0.90f)
        assertTrue("Music volume default should be louder", defaultState.musicVolume >= 0.90f)
        assertEquals(listOf(60, 90), TargetFps.entries.map { it.hz })

        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 10L)
        assertFalse("Practice mode should leave Haseeb away from house", engine.haseebSnapshot.isActive)
        assertFalse("Bright mode disables flashlight by default", engine.isFlashlightOn)
        engine.toggleFlashlight()
        assertFalse("Flashlight remains off when Dark Mode is disabled", engine.isFlashlightOn)

        engine.newGame(difficulty = DifficultyLevel.HARD, darkMode = true, seed = 10L)
        assertTrue("Hard mode activates Haseeb", engine.haseebSnapshot.isActive)
        assertTrue("Dark mode turns flashlight on", engine.isFlashlightOn)

        assertTrue(DifficultyLevel.EASY.chaseSpeed < DifficultyLevel.NORMAL.chaseSpeed)
        assertTrue(DifficultyLevel.NORMAL.chaseSpeed < DifficultyLevel.HARD.chaseSpeed)
        audio.release()
    }

    @Test
    fun wakeUpAnimationAndWidenedHallwayWorkProperly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)

        assertEquals("Upper Hallway" to "2nd Floor", HouseLayoutBuilder.getRoomAndFloorName(Vec3(0.0f, 3.0f, 6.0f)))
        assertEquals("Upper Hallway" to "2nd Floor", HouseLayoutBuilder.getRoomAndFloorName(Vec3(-4.0f, 3.0f, 5.0f)))
        assertEquals("Master Bedroom" to "2nd Floor", HouseLayoutBuilder.getRoomAndFloorName(Vec3(-7.4f, 3.0f, 5.2f)))

        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false, seed = 99L)
        assertTrue("Wake-up animation should start active on spawn", engine.isWakingUp)
        assertEquals("Screen should begin fully black on Day 1", 0.0f, engine.wakeEyelidOpen, 0.01f)
        assertTrue("Player camera should start lying on the Master Bedroom bed", engine.getEyePosition().x < -10.0f)

        val lockedYaw = engine.yawDeg
        val startPos = engine.playerPos
        engine.addLookDelta(40f, -30f, 1.0f)
        assertEquals("Look should be locked while waking up", lockedYaw, engine.yawDeg, 0.001f)
        engine.moveInputX = 1f
        engine.moveInputY = 1f
        engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        assertEquals("Player should not walk before standing up", startPos.x, engine.playerPos.x, 0.001f)
        engine.moveInputX = 0f
        engine.moveInputY = 0f

        // After 2.50s (50 steps * 0.05s), Day 1 black screen is still holding cleanly
        repeat(50) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertTrue("Day 1 black screen should still be holding at ~2.5s", engine.isWakingUp)
        assertEquals("Screen should remain fully black during ~2.85s Day 1 hold", 0.0f, engine.wakeEyelidOpen, 0.01f)

        // Finish remaining ~2.50s (5.05s total > 4.75s)
        repeat(50) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        assertFalse("Wake-up animation should finish cleanly after ~4.75s", engine.isWakingUp)
        assertEquals(1.0f, engine.wakeEyelidOpen, 0.01f)
        assertEquals(1.65f, engine.eyeHeight, 0.03f)
        assertTrue("Standing camera should end beside the bed", engine.getEyePosition().x > -8.6f)
        engine.addLookDelta(35f, 0f, 1.0f)
        assertTrue("Look should unlock once standing", engine.yawDeg != lockedYaw)

        // Verify Day 2 after collapse also holds the ~3s black screen before waking up
        val nextDayMethod = engine.javaClass.getDeclaredMethod("startNextDayAfterCollapse")
        nextDayMethod.isAccessible = true
        nextDayMethod.invoke(engine)
        assertEquals(2, engine.currentDay)
        assertTrue("Day 2 should start with wake-up/black screen active", engine.isWakingUp)
        assertEquals("Day 2 should start on full black screen", 0.0f, engine.wakeEyelidOpen, 0.01f)
        repeat(50) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertTrue("Day 2 black screen should still be holding at ~2.5s", engine.isWakingUp)
        assertEquals("Day 2 should stay black during ~2.85s hold", 0.0f, engine.wakeEyelidOpen, 0.01f)
        repeat(50) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertFalse("Day 2 wake-up should finish after ~4.75s", engine.isWakingUp)
        audio.release()
    }

    @Test
    fun grannyMechanicsBearTrapWellAndAlarmWireWorkCorrectly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 55L)

        // Well cranking starts false and advances via manual crankWellDelta
        assertFalse(engine.world.well.isCranked)
        engine.openWellCrank()
        assertTrue(engine.isWellCrankOpen)
        engine.crankWellDelta(1.0f)
        assertTrue(engine.world.well.isCranked)
        assertFalse(engine.isWellCrankOpen)

        assertTrue("FrontExitLocks requires all 4 seals including alarmWireCut", !engine.frontLocks.allUnlocked)
        audio.release()
    }

    @Test
    fun raycastClipsAtWallsAndDoorLeafCollisionFollowsSwungAngle() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 77L)

        // Advance wake-up
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        // Verify DoorGeometryHelper collision responds to swung-open door yaw
        val foyerDoor = engine.world.doors.first { it.lockType == com.example.game.model.DoorLockType.NONE }
        val (p0, p1) = com.example.game.model.DoorGeometryHelper.leafEndpoints(foyerDoor, foyerDoor.openYawDeg)
        val midX = (p0.x + p1.x) * 0.5f
        val midZ = (p0.z + p1.z) * 0.5f
        assertTrue(
            "Swung-open door leaf must collide at its rotated panel midpoint",
            com.example.game.model.DoorGeometryHelper.collidesCircle(
                foyerDoor, midX, midZ, 0.30f,
                foyerDoor.hingePos.y + 0.1f, foyerDoor.hingePos.y + 1.5f,
                foyerDoor.openYawDeg
            )
        )

        // Put a floor item on the far side of a solid wall (Master Bedroom north wall around Z=3.3)
        engine.world.items.add(
            com.example.game.model.WorldItem(
                id = "wall_test_item",
                type = ItemType.GATE_KEY,
                position = Vec3(-5.0f, 3.05f, 2.7f),
                isCollected = false
            )
        )
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        posField.set(engine, Vec3(-5.0f, 3.0f, 3.9f))
        val yawField = engine.javaClass.getDeclaredField("yawDeg")
        yawField.isAccessible = true
        yawField.setFloat(engine, 0f)
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true
        pitchField.setFloat(engine, -30f)

        val raycastMethod = engine.javaClass.getDeclaredMethod("updateRaycastTarget")
        raycastMethod.isAccessible = true
        raycastMethod.invoke(engine)
        val target = engine.currentTarget
        assertFalse(
            "Player must NOT target an item occluded behind a solid wall",
            target is com.example.game.world.InteractTarget.ItemTarget && target.item.id == "wall_test_item"
        )
        audio.release()
    }

    @Test
    fun bearTrapIgnoresHaseebHoldsPlayerLongerAndFadesOutInThreeSeconds() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false, seed = 88L)

        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        assertTrue("No bear traps should spawn automatically at start", engine.world.bearTraps.isEmpty())

        val trap = com.example.game.model.BearTrapEntity("trap_test", Vec3(0.1f, 0.0f, 1.5f))
        engine.world.bearTraps.add(trap)

        // Haseeb walks right onto the trap — must NOT trigger or stun Haseeb
        haseeb.restoreFromSave(
            position = Vec3(trap.pos.x, trap.pos.y, trap.pos.z),
            yawDeg = 0f,
            aiState = HaseebAiState.PATROL,
            stunRemainingSec = 0f
        )
        engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        assertFalse("Bear trap must NOT trigger on Haseeb", trap.isTriggered)
        assertEquals(HaseebAiState.PATROL, engine.haseebSnapshot.aiState)

        // Move Haseeb away, step player into trap
        haseeb.restoreFromSave(
            position = Vec3(7.0f, 0.0f, -4.0f),
            yawDeg = 0f,
            aiState = HaseebAiState.PATROL,
            stunRemainingSec = 0f
        )
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        posField.set(engine, Vec3(trap.pos.x, trap.pos.y, trap.pos.z))
        engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})

        assertTrue("Armed bear trap must catch player", trap.isTriggered)
        assertTrue("Player must be held longer than 4.5s", engine.trappedTimer > 4.5f)

        // Release player via repeated pry mashes -> trap starts 3s fade-out
        var guard = 0
        while (engine.isTrappedInBearTrap && guard < 30) {
            engine.interact()
            guard++
        }
        assertFalse("Player should escape bear trap by prying", engine.isTrappedInBearTrap)
        assertTrue("Trap must begin ~3s fade-out after release", trap.fadeOutTimer in 2.5f..3.01f)

        // Still present halfway through fade-out
        repeat(30) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertTrue("Trap should still be fading at 1.5s", engine.world.bearTraps.contains(trap))

        // Gone after 3 seconds total
        repeat(36) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertFalse("Trap must be removed after 3s fade-out completes", engine.world.bearTraps.contains(trap))
        audio.release()
    }

    @Test
    fun throwItemDefenseToolsBackyardGateAndSaveRoundTripWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false, seed = 101L)

        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        // 1. Pepper Spray (3 charges) stuns Haseeb when in front & clear LOS
        val heldField = engine.javaClass.getDeclaredField("heldItem")
        heldField.isAccessible = true
        val chargesField = engine.javaClass.getDeclaredField("heldItemCharges")
        chargesField.isAccessible = true
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val yawField = engine.javaClass.getDeclaredField("yawDeg")
        yawField.isAccessible = true
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true

        posField.set(engine, Vec3(0f, 0f, 3.0f))
        yawField.setFloat(engine, 0f)
        pitchField.setFloat(engine, 0f)
        haseeb.restoreFromSave(
            position = Vec3(0f, 0f, 0.8f),
            yawDeg = 0f,
            aiState = HaseebAiState.PATROL,
            stunRemainingSec = 0f
        )

        heldField.set(engine, ItemType.PEPPER_SPRAY)
        chargesField.setInt(engine, 3)
        assertTrue(engine.useHeldDefenseTool())
        assertEquals(2, engine.heldItemCharges)
        assertEquals(HaseebAiState.STUNNED, engine.haseebSnapshot.aiState)

        // 2. Shock Taser applies stun and enters recharge cooldown
        heldField.set(engine, ItemType.SHOCK_TASER)
        chargesField.setInt(engine, 1)
        assertTrue(engine.useHeldDefenseTool())
        assertTrue(engine.taserCooldownSec > 10f)
        assertFalse("Shock Taser cannot fire again while recharging", engine.useHeldDefenseTool())

        // 3. Throw held item launches projectile & lands back in world.items
        val itemsBefore = engine.world.items.size
        heldField.set(engine, ItemType.WRENCH)
        chargesField.setInt(engine, 1)
        assertTrue(engine.throwHeldItem())
        assertEquals(1, engine.thrownItems.size)
        assertEquals(null, engine.heldItem)
        repeat(60) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertEquals("Thrown projectile must land cleanly back into world items", 0, engine.thrownItems.size)
        assertEquals(itemsBefore + 1, engine.world.items.size)

        // 4. Backyard Gate secondary escape route (Heavy Wrench + Gate Key -> escape)
        val gateDoor = engine.world.doors.first { it.lockType == com.example.game.model.DoorLockType.BACKYARD_GATE }
        val handleDoorMethod = engine.javaClass.getDeclaredMethod("handleDoorInteract", com.example.game.model.DoorEntity::class.java)
        handleDoorMethod.isAccessible = true

        heldField.set(engine, ItemType.WRENCH)
        handleDoorMethod.invoke(engine, gateDoor)
        assertTrue(engine.backyardLocks.wrenchUnbolted)
        assertFalse(engine.backyardLocks.allUnlocked)

        heldField.set(engine, ItemType.GATE_KEY)
        handleDoorMethod.invoke(engine, gateDoor)
        assertTrue(engine.backyardLocks.allUnlocked)

        // 5. Save & Restore round-trip via RunSaveStore before crossing gate
        val store = com.example.ui.RunSaveStore(context)
        val snap = engine.exportRunSnapshot()
        store.save(snap)
        val loaded = store.load()
        assertTrue("RunSaveStore must load saved snapshot cleanly", loaded != null)
        assertEquals(snap.currentDay, loaded!!.currentDay)
        assertEquals(snap.backyardLocks, loaded.backyardLocks)
        assertTrue(store.summaryLabel()?.contains("Gate 2/2") == true)

        val restoreEngine = HouseEngine(audio, HaseebAiController(audio))
        restoreEngine.restoreFromRunSnapshot(loaded)
        assertEquals(snap.backyardLocks, restoreEngine.backyardLocks)

        // Cross Backyard Gate escape zone on restoreEngine -> triggers escape!
        val restorePosField = restoreEngine.javaClass.getDeclaredField("playerPos")
        restorePosField.isAccessible = true
        restorePosField.set(restoreEngine, Vec3(0f, 0f, -19.2f))
        var escaped = false
        restoreEngine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = { escaped = true })
        assertTrue("Crossing unlocked Backyard Gate must trigger victory", escaped)
        assertEquals("Backyard Gate", restoreEngine.escapeRouteLabel)

        store.clear()
        audio.release()
    }

    @Test
    fun introVideoPlaysOnceOnFirstEnterHouseAndReplayReturnsToTitle() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = app.getSharedPreferences("haseeb_house_prefs", Context.MODE_PRIVATE)
        prefs.edit().remove("has_watched_intro").commit()

        val vm = GameViewModel(app)
        assertFalse(vm.uiState.value.hasWatchedIntro)
        assertEquals(GameScreenState.STARTUP_LOADING, vm.uiState.value.screenState)
        vm.finishStartupLoadingImmediately()
        assertEquals(GameScreenState.TITLE, vm.uiState.value.screenState)

        // First tap on Enter the House -> plays intro video once; Replay Intro stays hidden until intro finishes
        vm.onEnterHouseClicked()
        assertEquals(GameScreenState.INTRO_VIDEO, vm.uiState.value.screenState)
        assertFalse(vm.uiState.value.hasWatchedIntro)
        assertFalse(prefs.getBoolean("has_watched_intro", false))

        // Finishing or skipping first-time intro persists has_watched_intro and unlocks Replay Intro
        vm.onIntroCompletedOrSkipped()
        assertEquals(GameScreenState.LOADING, vm.uiState.value.screenState)
        assertTrue(vm.uiState.value.hasWatchedIntro)
        assertTrue(prefs.getBoolean("has_watched_intro", false))

        // Returning to title and tapping Enter the House again skips intro forever
        vm.returnToTitle()
        assertEquals(GameScreenState.TITLE, vm.uiState.value.screenState)
        vm.onEnterHouseClicked()
        assertEquals(GameScreenState.LOADING, vm.uiState.value.screenState)

        // Rewatching from main menu opens INTRO_VIDEO and returns back to TITLE afterward
        vm.returnToTitle()
        vm.onWatchIntroAgainClicked()
        assertEquals(GameScreenState.INTRO_VIDEO, vm.uiState.value.screenState)
        vm.onIntroCompletedOrSkipped()
        assertEquals(GameScreenState.TITLE, vm.uiState.value.screenState)

        prefs.edit().remove("has_watched_intro").commit()
        vm.audioEngine.release()
    }

    @Test
    fun stairMultiElevationVisionDetectsPlayerAcrossFoyerAndBasementStairs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val world = HouseLayoutBuilder.build(seed = 19L)
        val haseeb = HaseebAiController(audio)
        haseeb.configureWorld(
            waypoints = world.waypoints,
            doors = world.doors,
            colliders = world.wallAndPropColliders,
            floorSupports = world.floorSupports,
            stairRamps = world.stairRamps,
            losBlockingBoxes = world.losBlockingBoxes,
            hideSpots = world.hideSpots
        ) { _, _ -> true }
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)

        // 1. Foyer Stairs: Haseeb at bottom (-2.0, 0.0, 3.6) facing -Z, player at top (-2.0, 3.0, -2.0) (3.0m delta!)
        haseeb.restoreFromSave(Vec3(-2.0f, 0.0f, 3.6f), yawDeg = 180f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)
        haseeb.onTick(0.05f, playerPos = Vec3(-2.0f, 3.0f, -2.0f), isPlayerHidden = false, isPlayerCrouching = false) {}
        assertTrue("Haseeb must see player up Foyer stairs across 3.0m elevation", haseeb.snapshot.hasLineOfSight)
        assertEquals(HaseebAiState.CHASING, haseeb.snapshot.aiState)

        // 2. Basement Stairs: Open basement door, Haseeb at bottom (2.04, -3.0, -6.5) facing +Z, player at top (2.04, 0.0, 0.4)
        world.doors.find { it.id == "door_basement" }?.let {
            it.isOpen = true
            it.currentYawDeg = it.openYawDeg
        }
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)
        haseeb.restoreFromSave(Vec3(2.04f, -3.0f, -6.5f), yawDeg = 0f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)
        haseeb.onTick(0.05f, playerPos = Vec3(2.04f, 0.0f, 0.4f), isPlayerHidden = false, isPlayerCrouching = false) {}
        assertTrue("Haseeb must see player at top of Basement stairs across 3.0m elevation", haseeb.snapshot.hasLineOfSight)
        assertEquals(HaseebAiState.CHASING, haseeb.snapshot.aiState)
        audio.release()
    }

    @Test
    fun waypointGraphIsSymmetricObstacleFreeAndRoutesUpstairsWithoutDetours() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val world = HouseLayoutBuilder.build(seed = 23L)
        val wps = world.waypoints

        assertTrue("Expanded waypoint graph must have at least 80 nodes", wps.size >= 80)
        for (i in wps.indices) {
            assertEquals("Waypoint id must equal list index", i, wps[i].id)
            val p = wps[i].pos
            // Node must not sit inside any solid collider
            val bottomY = p.y + 0.16f
            val topY = p.y + 1.80f
            val hitCollider = world.wallAndPropColliders.any { box ->
                if (!box.overlapsY(bottomY, topY)) false
                else {
                    val cx = p.x.coerceIn(box.minX, box.maxX)
                    val cz = p.z.coerceIn(box.minZ, box.maxZ)
                    (p.x - cx) * (p.x - cx) + (p.z - cz) * (p.z - cz) < 0.24f * 0.24f
                }
            }
            assertFalse("Waypoint $i at $p must not clip any collider", hitCollider)
            for (nbr in wps[i].neighbors) {
                assertTrue("Edge $i -> $nbr must be symmetric", i in wps[nbr].neighbors)
            }
        }

        // Test upstairs noise pursuit from Foyer (0, 0, 4.8) to Master Bedroom (-7.0, 3.0, 5.3)
        val haseeb = HaseebAiController(audio)
        haseeb.configureWorld(
            waypoints = wps,
            doors = world.doors,
            colliders = world.wallAndPropColliders,
            floorSupports = world.floorSupports,
            stairRamps = world.stairRamps,
            losBlockingBoxes = world.losBlockingBoxes,
            hideSpots = world.hideSpots
        ) { _, _ -> true }
        haseeb.onGameStarted(1, DifficultyLevel.HARD)
        haseeb.restoreFromSave(Vec3(0f, 0f, 4.8f), yawDeg = 180f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)

        haseeb.onNoiseEmitted(NoiseEvent(99L, Vec3(-7.0f, 3.0f, 5.3f), radius = 22f, intensity = 0.98f, sourceLabel = "Alarm"))
        assertEquals(HaseebAiState.INVESTIGATING_NOISE, haseeb.snapshot.aiState)

        // Simulate pursuit toward 2nd floor Master Bedroom (player safely far away on Backyard Balcony/outside or hidden)
        var reachedMasterBedroom = false
        repeat(260) {
            haseeb.onTick(0.05f, playerPos = Vec3(0f, 0f, -15f), isPlayerHidden = true, isPlayerCrouching = true) {}
            if (haseeb.snapshot.position.y >= 2.8f && haseeb.snapshot.position.x < -4.8f) {
                reachedMasterBedroom = true
            }
        }
        assertTrue(
            "Haseeb must climb upstairs to 2nd floor Master Bedroom cleanly (final pos=${haseeb.snapshot.position})",
            reachedMasterBedroom
        )
        audio.release()
    }

    @Test
    fun noiseUrgencyOverrideAndCloseHideToggleDetectionWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val world = HouseLayoutBuilder.build(seed = 31L)
        val haseeb = HaseebAiController(audio)
        haseeb.configureWorld(
            waypoints = world.waypoints,
            doors = world.doors,
            colliders = world.wallAndPropColliders,
            floorSupports = world.floorSupports,
            stairRamps = world.stairRamps,
            losBlockingBoxes = world.losBlockingBoxes,
            hideSpots = world.hideSpots
        ) { _, _ -> true }
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)
        haseeb.restoreFromSave(Vec3(0f, 0f, 4.8f), yawDeg = 180f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)

        // Low-urgency footstep followed immediately by high-urgency Bear Trap crash -> overrides!
        haseeb.onNoiseEmitted(NoiseEvent(1L, Vec3(1.5f, 0f, 5.3f), radius = 8f, intensity = 0.25f, sourceLabel = "Step"))
        assertEquals(HaseebAiState.INVESTIGATING_NOISE, haseeb.snapshot.aiState)
        haseeb.onNoiseEmitted(NoiseEvent(2L, Vec3(-6.0f, 0f, 5.3f), radius = 14f, intensity = 0.96f, sourceLabel = "Vase"))
        assertEquals(HaseebAiState.INVESTIGATING_NOISE, haseeb.snapshot.aiState)

        // Player hides cleanly unobstructed near Haseeb (3.4m behind) -> investigates noise instead of psychic wall-hack!
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)
        haseeb.restoreFromSave(Vec3(0f, 0f, 4.8f), yawDeg = 180f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)
        val hideSpotPos = Vec3(0.0f, 0.0f, 8.2f)
        haseeb.onTick(0.05f, playerPos = hideSpotPos, isPlayerHidden = false, isPlayerCrouching = true) {}
        assertEquals(HaseebAiState.PATROL, haseeb.snapshot.aiState)

        haseeb.onTick(0.05f, playerPos = hideSpotPos, isPlayerHidden = true, isPlayerCrouching = true) {}
        assertEquals(HaseebAiState.INVESTIGATING_NOISE, haseeb.snapshot.aiState)

        // When separated by a real solid wall (Foyer -1.2f vs Living Room -4.2f across x=-3.2f wall at z=7.0f), hide toggle must NOT leak player location
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)
        haseeb.restoreFromSave(Vec3(-1.2f, 0f, 7.0f), yawDeg = 90f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)
        val behindWallHidePos = Vec3(-4.2f, 0.0f, 7.0f)
        haseeb.onTick(0.05f, playerPos = behindWallHidePos, isPlayerHidden = false, isPlayerCrouching = true) {}
        haseeb.onTick(0.05f, playerPos = behindWallHidePos, isPlayerHidden = true, isPlayerCrouching = true) {}
        assertEquals("Wall-occluded hide toggle must not leak player location to Haseeb", HaseebAiState.PATROL, haseeb.snapshot.aiState)
        audio.release()
    }

    @Test
    fun stuckProgressWindowPenalizesBlockedEdgeAndReroutesWithoutCircling() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        // Triangle graph where direct edge 0->1 is blocked by an unlisted dynamic barrier, forcing detour 0->2->1
        val wps = listOf(
            WaypointNode(0, Vec3(0f, 0f, 5.0f), listOf(1, 2)),
            WaypointNode(1, Vec3(0f, 0f, 0.0f), listOf(0, 2)),
            WaypointNode(2, Vec3(3.5f, 0f, 2.5f), listOf(0, 1))
        )
        val barrier = Aabb(-1.5f, 0f, 2.3f, 1.5f, 2.5f, 2.7f)
        haseeb.configureWorld(
            waypoints = wps,
            doors = emptyList(),
            colliders = listOf(barrier)
        ) { a, b ->
            // Clear ray everywhere except straight over the narrow barrier X in -1.5..1.5 across Z=2.5
            !(a.x in -1.5f..1.5f && b.x in -1.5f..1.5f && (a.z - 2.5f) * (b.z - 2.5f) <= 0f)
        }
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)
        haseeb.restoreFromSave(Vec3(0f, 0f, 5.0f), yawDeg = 180f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)
        haseeb.onNoiseEmitted(NoiseEvent(10L, Vec3(0f, 0f, 0.0f), radius = 15f, intensity = 0.95f, sourceLabel = "Crash"))

        repeat(140) {
            haseeb.onTick(0.05f, playerPos = Vec3(-9f, 0f, -9f), isPlayerHidden = true, isPlayerCrouching = true) {}
        }
        assertTrue(
            "Haseeb should slide/replan around blocked edge via node 2 and arrive past barrier (z=${haseeb.snapshot.position.z})",
            haseeb.snapshot.position.z < 2.2f
        )
        audio.release()
    }

    @Test
    fun multiMaterialBatchesPaintingsDrawersAndZeroAlertBannerWorkTogether() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 77L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        // 1. Multi-material batches include architecture, washroom cream marble/slate, oak, doors, and all 3 user paintings
        val batches = engine.world.staticBatches
        assertTrue("Static geometry must populate multi-material batches", batches.isNotEmpty())
        assertTrue("Living Room Creation of Adam batch must exist", (batches[com.example.game.render.TextureAtlasBuilder.MAT_PAINTING_ADAM]?.size ?: 0) > 0)
        assertTrue("Foyer Mona Lisa batch must exist", (batches[com.example.game.render.TextureAtlasBuilder.MAT_PAINTING_MONA]?.size ?: 0) > 0)
        assertTrue("Upper Hallway Pearl Earring batch must exist", (batches[com.example.game.render.TextureAtlasBuilder.MAT_PAINTING_PEARL]?.size ?: 0) > 0)
        assertTrue("Washroom Slate floor batch must exist", (batches[com.example.game.render.TextureAtlasBuilder.MAT_WASHROOM_SLATE]?.size ?: 0) > 0)
        assertTrue("Cream marble wall batch must exist", (batches[com.example.game.render.TextureAtlasBuilder.TILE_BATHROOM]?.size ?: 0) > 0)

        // 2. Every deep drawer must be raycast-targetable from right in front of its slide face
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val yawField = engine.javaClass.getDeclaredField("yawDeg")
        yawField.isAccessible = true
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true
        val raycastMethod = engine.javaClass.getDeclaredMethod("updateRaycastTarget")
        raycastMethod.isAccessible = true

        for (drawer in engine.world.drawers) {
            // Stand 1.15m in front of the drawer along slideDir
            val standX = drawer.basePos.x + drawer.slideDir.x * (drawer.width * 0.5f + 1.10f)
            val standZ = drawer.basePos.z + drawer.slideDir.z * (drawer.depth * 0.5f + 1.10f)
            val floorY = when {
                drawer.basePos.y < -0.5f -> -3.0f
                drawer.basePos.y >= 2.8f -> 3.0f
                else -> 0.0f
            }
            posField.set(engine, Vec3(standX, floorY, standZ))
            // Look straight toward drawer basePos
            val dx = drawer.basePos.x - standX
            val dy = drawer.basePos.y - (floorY + 1.65f)
            val dz = drawer.basePos.z - standZ
            val yaw = Math.toDegrees(kotlin.math.atan2(-dx.toDouble(), -dz.toDouble())).toFloat()
            val horiz = kotlin.math.hypot(dx.toDouble(), dz.toDouble()).toFloat()
            val pitch = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), horiz.toDouble())).toFloat()
            yawField.setFloat(engine, yaw)
            pitchField.setFloat(engine, pitch)
            raycastMethod.invoke(engine)

            val target = engine.currentTarget
            assertTrue(
                "Drawer '${drawer.id}' must be directly targetable (got $target)",
                target is com.example.game.world.InteractTarget.DrawerTarget && target.drawer.id == drawer.id
            )
        }

        // 3. HUD never exposes top Haseeb alert banners even during chase/investigation
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = GameViewModel(app)
        val syncMethod = vm.javaClass.getDeclaredMethod("syncHudNow")
        syncMethod.isAccessible = true
        syncMethod.invoke(vm)
        assertEquals(null, vm.uiState.value.haseebAlertBanner)
        vm.audioEngine.release()
        audio.release()
    }

    @Test
    fun screamPaintingWellNightViewAndDecorBatchesExist() {
        val world = HouseLayoutBuilder.build(seed = 77L)
        val batches = world.staticBatches
        assertTrue(
            "Nursery The Scream painting batch must exist",
            (batches[com.example.game.render.TextureAtlasBuilder.MAT_PAINTING_SCREAM]?.size ?: 0) > 0
        )
        assertTrue(
            "Realistic layered bed linen batch must exist",
            (batches[com.example.game.render.TextureAtlasBuilder.MAT_BED_LINEN]?.size ?: 0) > 0
        )
        assertTrue(
            "Shingled roof batch for Shed and Wishing Well must exist",
            (batches[com.example.game.render.TextureAtlasBuilder.MAT_ROOF_SHINGLE]?.size ?: 0) > 0
        )
        assertTrue(
            "Haunted pine tree bark batch for night view must exist",
            (batches[com.example.game.render.TextureAtlasBuilder.MAT_BARK_PINE]?.size ?: 0) > 0
        )
        assertTrue(
            "Realistic night sky sphere backdrop batch must exist",
            (batches[com.example.game.render.TextureAtlasBuilder.MAT_NIGHT_SKY]?.size ?: 0) > 1000
        )
    }

    @Test
    fun multiSeedRandomizationPlacesAllKeysOutsideSafeAndFillsDecor() {
        val requiredItems = setOf(
            ItemType.SAFE_KEY,
            ItemType.PADLOCK_KEY,
            ItemType.CROWBAR,
            ItemType.CUTTING_PLIERS,
            ItemType.FUSE,
            ItemType.GATE_KEY,
            ItemType.WRENCH,
            ItemType.PEPPER_SPRAY,
            ItemType.SHOCK_TASER
        )
        val padlockContainers = mutableSetOf<String?>()
        val crowbarContainers = mutableSetOf<String?>()

        for (seed in 1L..8L) {
            val world = HouseLayoutBuilder.build(seed = seed)
            val types = world.items.map { it.type }.toSet()
            for (req in requiredItems) {
                assertTrue("Seed $seed missing required item $req", req in types)
            }
            val safeKey = world.items.first { it.type == ItemType.SAFE_KEY }
            assertFalse(
                "Safe key must not spawn inside safe (seed=$seed)",
                safeKey.containerId == "door_safe"
            )
            val decorCount = world.items.count { it.type.isDecorProp }
            assertTrue("Seed $seed should have lighter curated decor clutter (found $decorCount)", decorCount in 3..14)

            padlockContainers.add(world.items.first { it.type == ItemType.PADLOCK_KEY }.containerId)
            crowbarContainers.add(world.items.first { it.type == ItemType.CROWBAR }.containerId)
        }

        assertTrue(
            "Key randomization should vary Padlock Key/Crowbar placement across seeds",
            padlockContainers.size >= 2 || crowbarContainers.size >= 2
        )
    }

    @Test
    fun haseebWalksStraightThroughBackyardDoorWithoutTweaking() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val world = HouseLayoutBuilder.build(seed = 23L)
        haseeb.configureWorld(
            waypoints = world.waypoints,
            doors = world.doors,
            colliders = world.wallAndPropColliders,
            floorSupports = world.floorSupports,
            stairRamps = world.stairRamps,
            losBlockingBoxes = world.losBlockingBoxes,
            hideSpots = world.hideSpots
        ) { _, _ -> true }
        haseeb.onGameStarted(day = 1, difficulty = DifficultyLevel.NORMAL)
        haseeb.restoreFromSave(
            position = Vec3(0f, 0f, -7.2f),
            yawDeg = 180f,
            aiState = HaseebAiState.PATROL,
            stunRemainingSec = 0f
        )

        haseeb.onNoiseEmitted(
            NoiseEvent(
                id = 101L,
                position = Vec3(1.5f, 0f, -14.5f),
                radius = 18.0f,
                intensity = 0.9f,
                sourceLabel = "Backyard Lure"
            )
        )

        val backyardDoor = world.doors.first { it.id == "door_backyard" }
        var maxHorizontalDeviation = 0f

        var openedBackyardDoor = false
        var minZReached = haseeb.snapshot.position.z
        repeat(100) {
            for (door in world.doors) {
                val targetYaw = if (door.isOpen) door.openYawDeg else door.closedYawDeg
                door.currentYawDeg += (targetYaw - door.currentYawDeg) * (0.05f * 8f).coerceAtMost(1f)
            }
            haseeb.onTick(
                dt = 0.05f,
                playerPos = Vec3(-8f, 3f, 5f),
                isPlayerHidden = true,
                isPlayerCrouching = true,
                onPlayerCaught = {}
            )
            if (backyardDoor.isOpen) openedBackyardDoor = true
            minZReached = minOf(minZReached, haseeb.snapshot.position.z)
            if (haseeb.snapshot.position.z < -8.0f) {
                maxHorizontalDeviation = maxOf(maxHorizontalDeviation, kotlin.math.abs(haseeb.snapshot.position.x))
            }
        }

        assertTrue("Haseeb must open door_backyard cleanly", openedBackyardDoor)
        assertFalse("Haseeb must close door_backyard behind him after passing through", backyardDoor.isOpen)
        assertTrue(
            "Haseeb must walk straight out into the backyard without tweaking in the doorway (minZ=$minZReached, curPos=${haseeb.snapshot.position})",
            minZReached < -13.5f
        )
        assertTrue(
            "Haseeb path into backyard should stay smooth without wide lateral detouring (max |x|=$maxHorizontalDeviation)",
            maxHorizontalDeviation < 4.5f
        )
        audio.release()
    }

    @Test
    fun haseebCollidesWithOpenDoorLeafAndCannotWalkThroughIt() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        // Open door whose leaf sits along x = -0.75 from z = -9.0 to z = -10.5
        val openDoor = com.example.game.model.DoorEntity(
            id = "door_open_test",
            label = "Test Open Door",
            hingePos = Vec3(-0.75f, 0f, -9.0f),
            width = 1.5f,
            height = 2.285f,
            thickness = 0.08f,
            closedYawDeg = 0f,
            openYawDeg = 90f,
            currentYawDeg = 90f,
            isOpen = true
        )
        val wps = listOf(
            WaypointNode(0, Vec3(0.25f, 0f, -9.75f), listOf(1)),
            WaypointNode(1, Vec3(-1.8f, 0f, -9.75f), listOf(0))
        )
        haseeb.configureWorld(
            waypoints = wps,
            doors = listOf(openDoor),
            colliders = emptyList()
        ) { _, _ -> true }
        haseeb.onGameStarted(day = 1, difficulty = DifficultyLevel.HARD)
        haseeb.restoreFromSave(
            position = Vec3(0.25f, 0f, -9.75f),
            yawDeg = -90f,
            aiState = HaseebAiState.PATROL,
            stunRemainingSec = 0f
        )
        // Lure Haseeb straight into the broadside of the open door leaf
        haseeb.onNoiseEmitted(NoiseEvent(1L, Vec3(-1.8f, 0f, -9.75f), radius = 10f, intensity = 0.9f, sourceLabel = "LeafTest"))
        repeat(45) {
            haseeb.onTick(0.05f, playerPos = Vec3(5f, 0f, 5f), isPlayerHidden = true, isPlayerCrouching = true) {}
        }
        assertTrue(
            "Haseeb must NOT pass through the open door panel (x=${haseeb.snapshot.position.x})",
            haseeb.snapshot.position.x > -0.60f || haseeb.snapshot.position.z < -10.5f || haseeb.snapshot.position.z > -8.95f
        )
        assertTrue(
            "Haseeb must stay outside the open door panel thickness when approaching directly",
            kotlin.math.abs(haseeb.snapshot.position.x - (-0.75f)) >= 0.25f ||
                haseeb.snapshot.position.z !in -10.45f..-9.05f
        )
        audio.release()
    }

    @Test
    fun wishingWellCrankProgressAndDecorThrowShatterWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 42L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        // 1. Well crank progress advances manually (4 seconds at 0.25/sec)
        engine.openWellCrank()
        repeat(80) {
            engine.crankWellDelta(0.05f / 4.0f)
        }
        assertTrue(
            "Well crankProgress should reach 1f after 4.0s manual cranking (got ${engine.world.well.crankProgress})",
            engine.world.well.crankProgress >= 0.99f && engine.world.well.isCranked
        )

        // 2. Decor props must never shatter on impact (breakChanceOnThrow == 0f across all items)
        for (type in ItemType.entries) {
            assertEquals("${type.name} must never shatter on throw", 0f, type.breakChanceOnThrow, 0.0001f)
        }

        val propRngField = engine.javaClass.getDeclaredField("propRng")
        propRngField.isAccessible = true
        propRngField.set(engine, kotlin.random.Random(42L))

        val heldField = engine.javaClass.getDeclaredField("heldItem")
        heldField.isAccessible = true
        val heldChargesField = engine.javaClass.getDeclaredField("heldItemCharges")
        heldChargesField.isAccessible = true
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true

        posField.set(engine, Vec3(0f, 0f, -2.5f))
        pitchField.setFloat(engine, -25f)

        var intactCount = 0
        var shatteredCount = 0
        repeat(45) {
            val countBefore = engine.world.items.size
            heldField.set(engine, ItemType.TABLE_LAMP)
            heldChargesField.setInt(engine, 1)
            assertTrue(engine.throwHeldItem())
            repeat(50) {
                engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
            }
            val countAfter = engine.world.items.size
            assertTrue("Thrown item should have settled cleanly", engine.thrownItems.isEmpty())
            if (countAfter == countBefore) {
                shatteredCount++
            } else if (countAfter == countBefore + 1) {
                intactCount++
            }
        }
        assertEquals("All 45 thrown lamps must land intact (intactCount=$intactCount)", 45, intactCount)
        assertEquals("Zero thrown lamps should shatter (shatteredCount=$shatteredCount)", 0, shatteredCount)

        // Ensure standard tools like WRENCH never shatter
        val beforeWrench = engine.world.items.size
        heldField.set(engine, ItemType.WRENCH)
        heldChargesField.setInt(engine, 1)
        assertTrue(engine.throwHeldItem())
        repeat(50) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertEquals("Standard tool WRENCH must never shatter on throw", beforeWrench + 1, engine.world.items.size)
        assertEquals(null, engine.toastMessage)

        audio.release()
    }

    @Test
    fun starryNightAndNightWatchPlacedWithoutEmptyFrames() {
        val world = HouseLayoutBuilder.build(seed = 99L)
        val batches = world.staticBatches
        assertTrue(
            "Starry Night painting batch must exist in Study",
            (batches[com.example.game.render.TextureAtlasBuilder.MAT_PAINTING_STARRY]?.size ?: 0) > 0
        )
        assertTrue(
            "The Night Watch painting batch must exist in Master Bedroom",
            (batches[com.example.game.render.TextureAtlasBuilder.MAT_PAINTING_NIGHT_WATCH]?.size ?: 0) > 0
        )
        assertEquals(
            "Generic empty/placeholder TILE_PAINTING batches must all be removed",
            0,
            batches[com.example.game.render.TextureAtlasBuilder.TILE_PAINTING]?.size ?: 0
        )
    }

    @Test
    fun thrownItemsFromStandingEyeLevelLandOnFloorAndNeverStickInAir() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 101L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        val heldField = engine.javaClass.getDeclaredField("heldItem")
        heldField.isAccessible = true
        val heldChargesField = engine.javaClass.getDeclaredField("heldItemCharges")
        heldChargesField.isAccessible = true
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val yawField = engine.javaClass.getDeclaredField("yawDeg")
        yawField.isAccessible = true
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true

        // 1. Throw horizontally from 1st floor foyer (eye at y ~ 1.65m)
        posField.set(engine, Vec3(0f, 0f, -1.5f))
        yawField.setFloat(engine, 180f)
        pitchField.setFloat(engine, 0f)
        heldField.set(engine, ItemType.WRENCH)
        heldChargesField.setInt(engine, 1)
        assertTrue(engine.throwHeldItem())
        repeat(60) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertTrue("Thrown item should settle after flight", engine.thrownItems.isEmpty())
        val landed1f = engine.world.items.last()
        assertTrue(
            "1F thrown item must drop to floor/furniture (< 0.95m), got y=${landed1f.position.y}",
            landed1f.position.y in 0.0f..0.95f
        )

        // 2. Throw horizontally from 2nd floor Master Bedroom (eye at y ~ 4.65m)
        posField.set(engine, Vec3(-6.0f, 3.0f, 3.5f))
        yawField.setFloat(engine, 0f)
        pitchField.setFloat(engine, 0f)
        heldField.set(engine, ItemType.PADLOCK_KEY)
        heldChargesField.setInt(engine, 1)
        assertTrue(engine.throwHeldItem())
        repeat(60) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertTrue("2F thrown item should settle after flight", engine.thrownItems.isEmpty())
        val landed2f = engine.world.items.last()
        assertTrue(
            "2F thrown item must drop to 2F floor/furniture (3.0m..4.15m), got y=${landed2f.position.y}",
            landed2f.position.y in 3.0f..4.15f
        )
        audio.release()
    }

    @Test
    fun hidingCameraRemainsStrictlyHorizontalAndNoHintToastsAppear() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false, seed = 55L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        val hideSpot = engine.world.hideSpots.first()
        val enterHidingMethod = engine.javaClass.getDeclaredMethod(
            "enterHiding",
            com.example.game.model.HideSpotEntity::class.java
        )
        enterHidingMethod.isAccessible = true
        enterHidingMethod.invoke(engine, hideSpot)

        assertEquals(com.example.game.model.PlayerMode.HIDING, engine.playerMode)
        val startYaw = engine.yawDeg
        engine.addLookDelta(dx = 45f, dy = 140f, sensitivity = 1.0f)
        assertEquals("Pitch must remain strictly horizontal (0f) while hiding", 0f, engine.pitchDeg, 0.001f)
        assertTrue("Horizontal yaw should still turn while hiding", engine.yawDeg != startYaw)

        engine.addLookDelta(dx = -20f, dy = -180f, sensitivity = 1.0f)
        assertEquals("Pitch must remain strictly 0f on upward drag while hiding", 0f, engine.pitchDeg, 0.001f)
        assertEquals(null, engine.toastMessage)

        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = GameViewModel(app)
        assertEquals("", vm.uiState.value.loadingTip)
        assertEquals(null, vm.uiState.value.toastMessage)
        assertEquals(null, vm.uiState.value.haseebAlertBanner)
        vm.audioEngine.release()
        audio.release()
    }

    @Test
    fun footstepSurfaceMappingAndSoundPoolPlaybackWork() {
        assertEquals(com.example.game.world.FootstepSurface.WOOD, HouseLayoutBuilder.getFootstepSurface(Vec3(0f, 0f, 5f)))
        assertEquals(com.example.game.world.FootstepSurface.WOOD, HouseLayoutBuilder.getFootstepSurface(Vec3(-7.4f, 3f, 5.2f)))
        assertEquals(com.example.game.world.FootstepSurface.STONE, HouseLayoutBuilder.getFootstepSurface(Vec3(-7f, 0f, -4f)))
        assertEquals(com.example.game.world.FootstepSurface.STONE, HouseLayoutBuilder.getFootstepSurface(Vec3(6f, 0f, 5f)))
        assertEquals(com.example.game.world.FootstepSurface.STONE, HouseLayoutBuilder.getFootstepSurface(Vec3(0f, -3f, -2f)))
        assertEquals(com.example.game.world.FootstepSurface.STONE, HouseLayoutBuilder.getFootstepSurface(Vec3(0f, 0f, 11f)))
        assertEquals(com.example.game.world.FootstepSurface.STONE, HouseLayoutBuilder.getFootstepSurface(Vec3(0f, 3f, 11f)))
        assertEquals(com.example.game.world.FootstepSurface.GRAVEL, HouseLayoutBuilder.getFootstepSurface(Vec3(1f, 0f, -14f)))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        for (surface in com.example.game.world.FootstepSurface.entries) {
            audio.playFootstep(crouching = false, sprinting = false, surface = surface)
            audio.playHaseebFootstep(distance = 4.5f, chasing = true, surface = surface)
        }
        audio.release()
    }

    @Test
    fun allNewSfxMethodsAndMaterialDropRoutingWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)

        audio.playUiClick()
        audio.playDayShowing()
        audio.playWakeUpFromBed()
        audio.playDoorCreak(opening = true, distance = 0f)
        audio.playDoorCreak(opening = false, distance = 8.5f)
        audio.playDoorCloseImpact(distance = 0f)
        audio.playDoorCloseImpact(distance = 7.5f)
        audio.playDrawerSlide(opening = true)
        audio.playCabinetOpen(isSmall = true, opening = true)
        audio.playCabinetOpen(isSmall = false, opening = true)
        audio.playShortCircuitSparks()
        audio.playTaserZap()
        audio.playBearTrapDrop(distance = 2.0f)
        audio.playBearTrapSnap(distance = 1.0f)
        audio.playCeramicShatter()

        for (itemType in ItemType.entries) {
            audio.playDropItem(itemType = itemType, lightImpact = false)
            audio.playDropItem(itemType = itemType, lightImpact = true)
            audio.playNoiseClatter(itemType = itemType)
        }
        audio.playNoiseClatter(label = "Ceramic Vase")
        audio.playNoiseClatter(label = "Table Lamp")
        audio.stopWakeAndDayCues()
        audio.release()
    }

    @Test
    fun closingDoorSwingsAndSnapsFlushToFrame() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 42L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        val door = engine.world.doors.first { it.lockType == com.example.game.model.DoorLockType.NONE }

        door.isOpen = true
        door.currentYawDeg = door.openYawDeg
        assertTrue(kotlin.math.abs(door.currentYawDeg - door.closedYawDeg) > 10f)

        door.isOpen = false
        for (i in 0 until 60) {
            engine.step(1f / 60f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertEquals(door.closedYawDeg, door.currentYawDeg, 0.001f)
        audio.release()
    }

    @Test
    fun grannyBatMeshHasValidStrideAndGeometry() {
        val batVerts = com.example.game.render.HaseebCharacterMesh.buildGrannyBat()
        assertTrue(batVerts.isNotEmpty())
        assertEquals(0, batVerts.size % 11)
        assertTrue(batVerts.size / 11 > 100)
    }

    @Test
    fun thrownLampTipsOverAndBalancedSpeedsSaveRestPose() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 42L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        // Balance check: Normal chase is slightly slower than player walk (2.35); Hard chase is a tiny bit faster than chased sprint (3.25)
        assertTrue(DifficultyLevel.NORMAL.chaseSpeed < 2.35f)
        assertTrue(DifficultyLevel.HARD.chaseSpeed > 3.25f && DifficultyLevel.HARD.chaseSpeed <= 3.50f)

        val propRngField = engine.javaClass.getDeclaredField("propRng")
        propRngField.isAccessible = true
        propRngField.set(engine, kotlin.random.Random(7L))

        val heldField = engine.javaClass.getDeclaredField("heldItem")
        heldField.isAccessible = true
        val chargesField = engine.javaClass.getDeclaredField("heldItemCharges")
        chargesField.isAccessible = true
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val yawField = engine.javaClass.getDeclaredField("yawDeg")
        yawField.isAccessible = true
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true

        // Throw a TABLE_LAMP across open foyer and verify it lands tipped on its side, rolls, and saves restSpinDeg
        var landedLamp: com.example.game.model.WorldItem? = null
        var sawLampRoll = false
        val throwOrigin = Vec3(0f, 0f, 4.5f)
        repeat(10) {
            if (landedLamp == null) {
                posField.set(engine, throwOrigin)
                yawField.setFloat(engine, 180f)
                pitchField.setFloat(engine, -8f)
                val before = engine.world.items.size
                heldField.set(engine, ItemType.TABLE_LAMP)
                chargesField.setInt(engine, 1)
                assertTrue(engine.throwHeldItem())
                repeat(80) {
                    engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
                    val active = engine.thrownItems.firstOrNull()
                    if (active != null && active.isGroundedRolling && kotlin.math.abs(active.barrelSpinDeg) > 1f) {
                        sawLampRoll = true
                    }
                }
                if (engine.world.items.size == before + 1) {
                    landedLamp = engine.world.items.last()
                }
            }
        }
        assertTrue("Thrown TABLE_LAMP should settle intact on at least one throw", landedLamp != null)
        assertTrue("Thrown TABLE_LAMP must roll smoothly along the floor instead of sliding", sawLampRoll)
        val lamp = landedLamp!!
        assertTrue(
            "Thrown TABLE_LAMP must tip over on its side (|restPitchDeg| >= 75, got ${lamp.restPitchDeg})",
            kotlin.math.abs(lamp.restPitchDeg) >= 75f
        )
        assertTrue(
            "Settled TABLE_LAMP must preserve non-zero roll spin (restSpinDeg=${lamp.restSpinDeg})",
            kotlin.math.abs(lamp.restSpinDeg) > 1f
        )
        val horizDist = kotlin.math.hypot((lamp.position.x - throwOrigin.x).toDouble(), (lamp.position.z - throwOrigin.z).toDouble())
        assertTrue(
            "Reduced throw power should keep horizontal flight compact (< 5.5m, got $horizDist)",
            horizDist < 5.5
        )

        // Verify RunSaveStore preserves rest pose angles cleanly
        val store = com.example.ui.RunSaveStore(context)
        val snap = engine.exportRunSnapshot()
        store.save(snap)
        val loaded = store.load()
        val restoredLamp = loaded!!.items.first { it.id == lamp.id }
        assertEquals(lamp.restYawDeg, restoredLamp.restYawDeg, 0.01f)
        assertEquals(lamp.restPitchDeg, restoredLamp.restPitchDeg, 0.01f)
        assertEquals(lamp.restRollDeg, restoredLamp.restRollDeg, 0.01f)
        assertEquals(lamp.restSpinDeg, restoredLamp.restSpinDeg, 0.01f)

        store.clear()
        audio.release()
    }

    @Test
    fun startupAhtmgVoiceAndRevealStateWork() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = GameViewModel(app)
        assertEquals(GameScreenState.STARTUP_LOADING, vm.uiState.value.screenState)
        assertEquals(0, vm.uiState.value.startupLettersCount)
        assertFalse(vm.uiState.value.startupShowEnjoy)

        vm.audioEngine.playStartupAhtmgVoice()
        vm.audioEngine.pauseStartupAhtmgVoice()
        vm.audioEngine.resumeStartupAhtmgVoice()
        vm.audioEngine.getStartupVoicePositionMs()

        vm.finishStartupLoadingImmediately()
        assertEquals(GameScreenState.TITLE, vm.uiState.value.screenState)
        assertEquals(5, vm.uiState.value.startupLettersCount)
        assertTrue(vm.uiState.value.startupShowEnjoy)
        assertTrue(vm.audioEngine.isStartupVoiceCompleted())
        assertFalse(vm.audioEngine.isStartupBgActive())
        vm.audioEngine.release()
    }

    @Test
    fun haseebSpawnsInBasementAndPatrolsAllThreeFloorsEqually() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val world = HouseLayoutBuilder.build(seed = 42L)
        haseeb.configureWorld(
            waypoints = world.waypoints,
            doors = world.doors,
            colliders = world.wallAndPropColliders,
            characterBarriers = world.characterBarrierColliders,
            floorSupports = world.floorSupports,
            stairRamps = world.stairRamps,
            losBlockingBoxes = world.losBlockingBoxes,
            hideSpots = world.hideSpots
        ) { _, _ -> true }
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)

        // 1. Spawns in Basement Dark Cellar
        assertEquals(-3.0f, haseeb.snapshot.position.y, 0.05f)
        assertEquals("Dark Cellar" to "Basement", HouseLayoutBuilder.getRoomAndFloorName(haseeb.snapshot.position))

        // 2. Over 300 patrol picks, Basement, Ground, and 2nd Floor each get ~1/3 share
        val pickMethod = haseeb.javaClass.getDeclaredMethod("pickRandomPatrolPath")
        pickMethod.isAccessible = true
        val goalField = haseeb.javaClass.getDeclaredField("goalWaypointId")
        goalField.isAccessible = true

        var basementPicks = 0
        var groundPicks = 0
        var upperPicks = 0
        repeat(300) {
            pickMethod.invoke(haseeb)
            val goalId = goalField.getInt(haseeb)
            val y = world.waypoints[goalId].pos.y
            when {
                y < -2.2f -> basementPicks++
                y > 2.2f -> upperPicks++
                else -> groundPicks++
            }
        }
        assertTrue("Basement patrol share should be balanced (got $basementPicks/300)", basementPicks in 65..140)
        assertTrue("Ground patrol share should be balanced (got $groundPicks/300)", groundPicks in 65..140)
        assertTrue("2nd floor patrol share should be balanced (got $upperPicks/300)", upperPicks in 65..140)
        audio.release()
    }

    @Test
    fun stairAndBalconyRailingGapsPassThrowsAndSightlinesWhileBlockingPlayers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 77L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        val collidesMethod = engine.javaClass.getDeclaredMethod(
            "collidesAt",
            Float::class.javaPrimitiveType,
            Float::class.javaPrimitiveType,
            Float::class.javaPrimitiveType,
            Float::class.javaPrimitiveType,
            Float::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType
        )
        collidesMethod.isAccessible = true

        // Foyer 2F East guardrail gap at z=1.25 (between balusters at 0.7 and 1.8)
        assertTrue(
            "Walking player must be blocked by 2F guardrail barrier",
            collidesMethod.invoke(engine, -1.11f, 1.25f, 0.34f, 3.15f, 4.85f, true) as Boolean
        )
        assertFalse(
            "Thrown projectile radius must pass cleanly through open 2F railing gap",
            collidesMethod.invoke(engine, -1.11f, 1.25f, 0.08f, 3.35f, 3.55f, false) as Boolean
        )
        assertTrue(
            "Line of sight must pass cleanly through open 2F railing gap",
            engine.hasLineOfSight(Vec3(-0.2f, 3.45f, 1.25f), Vec3(-2.0f, 3.45f, 1.25f))
        )

        // Basement 1F balustrade gap at x=1.11, z=-3.4 (between balusters at -3.9 and -2.9)
        assertTrue(
            "Walking player must be blocked by Ground-floor Basement guardrail",
            collidesMethod.invoke(engine, 1.11f, -3.40f, 0.34f, 0.15f, 1.85f, true) as Boolean
        )
        assertFalse(
            "Thrown projectile must pass cleanly through open Basement balustrade gap",
            collidesMethod.invoke(engine, 1.11f, -3.40f, 0.08f, 0.35f, 0.55f, false) as Boolean
        )

        // Physically throw a wrench through the 2F railing gap into the foyer stairwell below
        val heldField = engine.javaClass.getDeclaredField("heldItem")
        heldField.isAccessible = true
        val chargesField = engine.javaClass.getDeclaredField("heldItemCharges")
        chargesField.isAccessible = true
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val yawField = engine.javaClass.getDeclaredField("yawDeg")
        yawField.isAccessible = true
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true

        posField.set(engine, Vec3(-0.45f, 3.0f, 1.25f))
        yawField.setFloat(engine, 90f) // looking -X straight through East 2F railing at x=-1.11
        pitchField.setFloat(engine, -28f)
        heldField.set(engine, ItemType.WRENCH)
        chargesField.setInt(engine, 1)
        assertTrue(engine.throwHeldItem())
        repeat(60) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        val landed = engine.world.items.last()
        assertTrue(
            "Item thrown through open 2F railing gap must cross x=-1.11 (landed x=${landed.position.x})",
            landed.position.x < -1.25f
        )
        audio.release()
    }

    @Test
    fun thrownItemsInheritVelocityBounceRollAndDontStickInWalls() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 42L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        val heldField = engine.javaClass.getDeclaredField("heldItem")
        heldField.isAccessible = true
        val chargesField = engine.javaClass.getDeclaredField("heldItemCharges")
        chargesField.isAccessible = true
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val yawField = engine.javaClass.getDeclaredField("yawDeg")
        yawField.isAccessible = true
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true
        val propRngField = engine.javaClass.getDeclaredField("propRng")
        propRngField.isAccessible = true

        // 1. Round TABLE_LAMP bounces and rolls smoothly along the ground before settling
        propRngField.set(engine, kotlin.random.Random(100L))
        posField.set(engine, Vec3(0f, 0f, 5.2f))
        yawField.setFloat(engine, 180f) // +Z? Wait yaw=180 faces +Z toward porch/foyer or wait: -sin(180)=0, -cos(180)=+1 -> +Z! Let's throw toward -Z (yaw=0 -> z=5.2 -> 0)
        yawField.setFloat(engine, 0f)
        pitchField.setFloat(engine, -10f)
        heldField.set(engine, ItemType.TABLE_LAMP)
        chargesField.setInt(engine, 1)
        assertTrue(engine.throwHeldItem())

        var sawGroundedRoll = false
        var rollStartZ = 0f
        var rollEndZ = 0f
        repeat(60) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
            val active = engine.thrownItems.firstOrNull()
            if (active != null && active.isGroundedRolling) {
                if (!sawGroundedRoll) {
                    sawGroundedRoll = true
                    rollStartZ = active.pos.z
                }
                rollEndZ = active.pos.z
            }
        }
        assertTrue("Thrown lamp must enter grounded rolling phase", sawGroundedRoll)
        assertTrue(
            "Rolling lamp must travel noticeably across the floor (rolled ${kotlin.math.abs(rollEndZ - rollStartZ)}m)",
            kotlin.math.abs(rollEndZ - rollStartZ) > 0.20f
        )

        // 2. Throwing straight at a solid wall ricochets cleanly without embedding inside wall AABB
        posField.set(engine, Vec3(-8.5f, 3.0f, 8.2f))
        yawField.setFloat(engine, 180f) // straight at South wall Z=9.5
        pitchField.setFloat(engine, 0f)
        heldField.set(engine, ItemType.WRENCH)
        chargesField.setInt(engine, 1)
        assertTrue(engine.throwHeldItem())
        repeat(60) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertTrue("Wall bounce throw must settle cleanly", engine.thrownItems.isEmpty())
        val wallWrench = engine.world.items.last()
        assertTrue(
            "Wall-bounced wrench must stay inside room instead of embedding in South wall (z=${wallWrench.position.z})",
            wallWrench.position.z < 9.35f
        )

        // 3. Running forward while throwing adds horizontal forward velocity
        posField.set(engine, Vec3(0f, 0f, 5.2f))
        yawField.setFloat(engine, 0f)
        pitchField.setFloat(engine, 0f)
        heldField.set(engine, ItemType.WRENCH)
        chargesField.setInt(engine, 1)
        engine.throwHeldItem()
        val stillVz = engine.thrownItems.last().vel.z
        engine.thrownItems.clear()

        engine.moveInputY = 1f
        engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        heldField.set(engine, ItemType.WRENCH)
        chargesField.setInt(engine, 1)
        engine.throwHeldItem()
        val movingVz = engine.thrownItems.last().vel.z
        engine.moveInputY = 0f
        assertTrue(
            "Moving throw (vz=$movingVz) must inherit extra forward velocity over still throw (vz=$stillVz)",
            movingVz < stillVz - 0.5f
        )
        audio.release()
    }

    @Test
    fun allBundledCc0TextureDrawablesDecodeCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val drawables = intArrayOf(
            R.drawable.tex_oak_floor,
            R.drawable.tex_wallpaper,
            R.drawable.tex_kitchen_tile,
            R.drawable.tex_cream_marble,
            R.drawable.tex_basement_stone,
            R.drawable.tex_mahogany_wood,
            R.drawable.tex_persian_rug,
            R.drawable.tex_velvet_fabric,
            R.drawable.tex_fireplace_brick,
            R.drawable.tex_plaster_ceiling,
            R.drawable.tex_brushed_metal,
            R.drawable.tex_porcelain,
            R.drawable.tex_dark_granite,
            R.drawable.tex_foliage_turf,
            R.drawable.tex_washroom_slate,
            R.drawable.tex_oak_furniture,
            R.drawable.tex_bed_linen,
            R.drawable.tex_roof_shingle,
            R.drawable.tex_pine_bark,
            R.drawable.tex_door_wood,
            R.drawable.tex_iron_gate,
            R.drawable.tex_gravel_path,
            R.drawable.tex_mud_soil
        )
        for (resId in drawables) {
            val bmp = android.graphics.BitmapFactory.decodeResource(context.resources, resId)
            assertTrue("Bundled CC0 texture resId=$resId must decode cleanly", bmp != null && bmp.width > 0 && bmp.height > 0)
            bmp?.recycle()
        }
    }

    @Test
    fun backyardTerrainBlendAndConcertinaRazorWireAreBuiltSmoothly() {
        val world = HouseLayoutBuilder.build(seed = 77L)

        // Organic terrain height modulation & flattening under foundations
        val doorApronH = BackyardTerrain.heightAt(0.0f, -9.2f)
        assertTrue("Back door apron must flatten cleanly near 0m (got $doorApronH)", kotlin.math.abs(doorApronH) < 0.01f)
        val lawnHeights = listOf(
            BackyardTerrain.heightAt(-4.2f, -12.5f),
            BackyardTerrain.heightAt(4.6f, -11.8f),
            BackyardTerrain.heightAt(8.5f, -15.5f)
        )
        assertTrue(
            "Backyard lawn should undulate naturally instead of being flat",
            lawnHeights.max() - lawnHeights.min() > 0.01f || lawnHeights.any { kotlin.math.abs(it) > 0.015f }
        )

        // Single-pass splatted terrain batch (11-float stride) + alpha blend batch (12-float stride) for rug fringes + wide 110m sky sphere
        val terrainVerts = world.staticBatches[TextureAtlasBuilder.MAT_BACKYARD_TERRAIN]
        val fringeVerts = world.blendBatches[TextureAtlasBuilder.MAT_BED_LINEN]
        val skyVerts = world.staticBatches[TextureAtlasBuilder.MAT_NIGHT_SKY]
        assertNotNull("MAT_BACKYARD_TERRAIN single-pass staticBatch must exist", terrainVerts)
        assertNotNull("Woven rug fringe blendBatch must exist", fringeVerts)
        assertNotNull("Realistic night sky sphere staticBatch must exist", skyVerts)
        assertTrue(terrainVerts!!.isNotEmpty() && terrainVerts.size % 11 == 0)
        assertTrue(fringeVerts!!.isNotEmpty() && fringeVerts.size % 12 == 0)
        assertTrue(skyVerts!!.size >= 32 * 11 * 11 && skyVerts.size % 11 == 0)

        // Military concertina razor wire atop brick walls (y > 2.65 along z=-18.5 & x=±11.5)
        val metalVerts = world.staticBatches[TextureAtlasBuilder.TILE_METAL]
        assertNotNull("TILE_METAL static batch must include razor wire", metalVerts)
        var razorWireVerticesHighWest = 0
        var razorWireVerticesHighNorth = 0
        var idx = 0
        while (idx + 10 < metalVerts!!.size) {
            val vx = metalVerts[idx]
            val vy = metalVerts[idx + 1]
            val vz = metalVerts[idx + 2]
            if (vy in 2.62f..3.35f && vz in -18.8f..-9.0f) {
                if (vx < -11.0f) razorWireVerticesHighWest++
                if (vz < -18.1f && kotlin.math.abs(vx) > 1.5f) razorWireVerticesHighNorth++
            }
            idx += 11
        }
        assertTrue("West backyard perimeter wall must carry 3D razor wire", razorWireVerticesHighWest > 200)
        assertTrue("North backyard perimeter wall must carry 3D razor wire", razorWireVerticesHighNorth > 200)
        assertTrue("Workbench static hammer anchors must be populated", world.staticPropAnchors.size >= 2)
    }

    @Test
    fun bundledObjModelsAndSculptedMeshShapesParseCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val objPaths = listOf(
            "models/crowbar.obj" to 0.45f,
            "models/adjustable_wrench.obj" to 0.375f
        )
        for ((path, h) in objPaths) {
            val verts = ObjMeshLoader.loadAsset(context, path, targetHeight = h)
            assertNotNull("OBJ asset $path must load", verts)
            assertTrue("OBJ asset $path must have >100 triangles", verts!!.size >= 11 * 300)
            assertEquals("OBJ stride must be 11 floats", 0, verts.size % 11)
        }

        val hammerGlb = com.example.game.render.GlbMeshLoader.loadAsset(context, "models/claw-hammer.glb", targetMaxDim = 0.34f)
        assertNotNull("GLB asset models/claw-hammer.glb must load", hammerGlb)
        assertTrue("claw-hammer.glb must contain triangle vertices", hammerGlb!!.vertices.size >= 11 * 300)
        assertEquals("GLB stride must be 11 floats", 0, hammerGlb.vertices.size % 11)
        assertNotNull("claw-hammer.glb embedded baseColor texture bytes must be extracted", hammerGlb.baseColorImageBytes)
        assertTrue("claw-hammer.glb baseColor JPEG must be non-empty", hammerGlb.baseColorImageBytes!!.size > 1000)

        val sculptedMeshes = listOf(
            MeshShapes.buildSculptedWoodDoorLeaf(),
            MeshShapes.buildSculptedIronGateLeaf(),
            MeshShapes.buildSculptedSafeDoorLeaf(),
            MeshShapes.buildDoorLeverHandle(),
            MeshShapes.buildShockTaser(),
            MeshShapes.buildPepperSpray(),
            MeshShapes.buildCuttingPliers(),
            MeshShapes.buildFuse(),
            MeshShapes.buildKeyMesh(0.95f, 0.78f, 0.24f),
            MeshShapes.buildTableLamp(),
            MeshShapes.buildBrassCandlestick(),
            MeshShapes.buildMetalKettle(),
            MeshShapes.buildVintageRadio(),
            MeshShapes.buildPorcelainMug()
        )
        for ((idx, mesh) in sculptedMeshes.withIndex()) {
            assertTrue("Sculpted mesh #$idx must be non-empty", mesh.isNotEmpty())
            assertEquals("Sculpted mesh #$idx stride must be 11", 0, mesh.size % 11)
        }
    }

    @Test
    fun haseebChasesSmoothlyAroundBackyardWellAndTreesWithoutFreezingOrFlipFlopping() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val world = HouseLayoutBuilder.build(seed = 55L)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false, seed = 55L)

        haseeb.configureWorld(
            waypoints = world.waypoints,
            doors = world.doors,
            colliders = world.wallAndPropColliders,
            characterBarriers = world.characterBarrierColliders,
            floorSupports = world.floorSupports,
            stairRamps = world.stairRamps,
            losBlockingBoxes = world.losBlockingBoxes,
            hideSpots = world.hideSpots
        ) { a, b -> engine.hasLineOfSight(a, b) }

        // Place Haseeb on gravel spine facing East toward Wishing Well & player standing just East-North of the Well
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)
        haseeb.restoreFromSave(Vec3(0.4f, 0.02f, -12.6f), yawDeg = 120f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)
        // Alert Haseeb right at the backyard well corner so he actively chases around it
        haseeb.onNoiseEmitted(NoiseEvent(10L, Vec3(6.8f, 0.02f, -15.6f), radius = 18f, intensity = 0.95f, sourceLabel = "Test"))

        val playerTarget = Vec3(6.8f, 0.02f, -15.6f)
        var prevPos = haseeb.snapshot.position
        var totalPathTravel = 0f
        var caught = false
        var minDist = prevPos.horizontalDistTo(playerTarget)

        repeat(240) {
            if (!caught) {
                haseeb.onTick(0.05f, playerPos = playerTarget, isPlayerHidden = false, isPlayerCrouching = false) {
                    caught = true
                }
                val cur = haseeb.snapshot.position
                val stepD = cur.horizontalDistTo(prevPos)
                totalPathTravel += stepD
                val dToTarget = cur.horizontalDistTo(playerTarget)
                if (dToTarget < minDist) minDist = dToTarget
                assertTrue(
                    "Haseeb Y (${cur.y}) must remain cleanly seated on backyard terrain",
                    cur.y in -0.15f..0.45f
                )
                prevPos = cur
            }
        }

        assertTrue(
            "Haseeb must travel smoothly around the Wishing Well instead of freezing (travel=$totalPathTravel, minDist=$minDist, caught=$caught)",
            caught || minDist < 1.65f
        )

        // Second check: player crouched behind West pine tree (-4.9, -16.8) -> Haseeb steers cleanly around tree trunk
        haseeb.restoreFromSave(Vec3(-1.4f, 0.02f, -15.6f), yawDeg = -110f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)
        haseeb.onNoiseEmitted(NoiseEvent(11L, Vec3(-4.9f, 0.02f, -16.8f), radius = 16f, intensity = 0.95f, sourceLabel = "TreeTest"))
        val treePlayer = Vec3(-4.9f, 0.02f, -16.8f)
        var caughtBehindTree = false
        var minDistTree = Float.MAX_VALUE
        repeat(180) {
            if (!caughtBehindTree) {
                haseeb.onTick(0.05f, playerPos = treePlayer, isPlayerHidden = false, isPlayerCrouching = false) {
                    caughtBehindTree = true
                }
                val d = haseeb.snapshot.position.horizontalDistTo(treePlayer)
                if (d < minDistTree) minDistTree = d
            }
        }
        assertTrue(
            "Haseeb must steer around backyard trees to reach player (minDist=$minDistTree, caught=$caughtBehindTree)",
            caughtBehindTree || minDistTree < 1.65f
        )
        audio.release()
    }

    @Test
    fun spatialAudioPanningOcclusionAndFadeControlsWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)

        // Listener at origin facing -Z (yaw = 0 -> right vector is +X)
        audio.updateSpatialListener(Vec3(0f, 1.65f, 0f), yawDeg = 0f, isOutdoors = true) { _, _ -> true }
        val (rightSrcLeft, rightSrcRight) = audio.computeSpatialGains(Vec3(5.0f, 1.65f, 0f), baseGain = 1.0f)
        assertTrue("Sound to listener's right (+X) must pan louder to right ear (L=$rightSrcLeft, R=$rightSrcRight)", rightSrcRight > rightSrcLeft * 2f)

        val (leftSrcLeft, leftSrcRight) = audio.computeSpatialGains(Vec3(-5.0f, 1.65f, 0f), baseGain = 1.0f)
        assertTrue("Sound to listener's left (-X) must pan louder to left ear (L=$leftSrcLeft, R=$leftSrcRight)", leftSrcLeft > leftSrcRight * 2f)

        // Wall occlusion attenuates spatial gain cleanly
        audio.updateSpatialListener(Vec3(0f, 1.65f, 0f), yawDeg = 0f, isOutdoors = false) { _, _ -> false }
        val (_, occludedRight) = audio.computeSpatialGains(Vec3(5.0f, 1.65f, 0f), baseGain = 1.0f)
        assertTrue("Wall occlusion must damp spatial gain ($occludedRight < $rightSrcRight)", occludedRight < rightSrcRight * 0.65f)

        // Smooth fade transitions execute safely without exceptions
        audio.startMenuMusic(inGame = false)
        audio.setHuntMusicActive(true)
        audio.setHuntMusicActive(false)
        audio.pauseAllMusic(immediate = false)
        audio.pauseAllMusic(immediate = true)
        audio.release()
    }

    @Test
    fun porcelainMugDropRestsAboveFloorAndAllFloorsHaveLampFixtures() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 42L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        val heldField = engine.javaClass.getDeclaredField("heldItem")
        heldField.isAccessible = true
        val heldChargesField = engine.javaClass.getDeclaredField("heldItemCharges")
        heldChargesField.isAccessible = true
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val yawField = engine.javaClass.getDeclaredField("yawDeg")
        yawField.isAccessible = true
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true

        // 1. Throw/drop porcelain mug in Ground Floor Foyer and verify it settles cleanly above floor
        posField.set(engine, Vec3(0.0f, 0.0f, -2.5f))
        yawField.setFloat(engine, 180f)
        pitchField.setFloat(engine, -15f)
        heldField.set(engine, ItemType.PORCELAIN_MUG)
        heldChargesField.setInt(engine, 1)
        val foyerCountBefore = engine.world.items.size
        assertTrue("Throwing porcelain mug in foyer should succeed", engine.throwHeldItem())
        repeat(80) {
            engine.step(0.025f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertTrue("Thrown mug in foyer should finish settling", engine.thrownItems.isEmpty())
        if (engine.world.items.size > foyerCountBefore) {
            val landed = engine.world.items.last()
            assertEquals(ItemType.PORCELAIN_MUG, landed.type)
            assertTrue("Dropped mug must not sink below ground floor (y=${landed.position.y})", landed.position.y >= 0.045f)
            assertTrue("Dropped mug should settle near floor surface (y=${landed.position.y})", landed.position.y <= 0.16f)
        }

        // 2. Throw/drop porcelain mug in Backyard terrain and verify it settles above terrain height
        posField.set(engine, Vec3(0.0f, 0.0f, -12.5f))
        yawField.setFloat(engine, 0f)
        pitchField.setFloat(engine, -18f)
        heldField.set(engine, ItemType.PORCELAIN_MUG)
        heldChargesField.setInt(engine, 1)
        val yardCountBefore = engine.world.items.size
        assertTrue("Throwing porcelain mug in backyard should succeed", engine.throwHeldItem())
        repeat(80) {
            engine.step(0.025f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertTrue("Thrown mug in backyard should finish settling", engine.thrownItems.isEmpty())
        if (engine.world.items.size > yardCountBefore) {
            val landed = engine.world.items.last()
            val groundY = BackyardTerrain.heightAt(landed.position.x, landed.position.z)
            assertTrue(
                "Dropped mug in backyard must rest cleanly above terrain (y=${landed.position.y}, terrain=$groundY)",
                landed.position.y >= groundY + 0.045f
            )
        }

        // 3. Verify visible lamp glow fixtures exist in Basement, 1st Floor, and 2nd Floor
        val glowVerts = engine.world.staticBatches[TextureAtlasBuilder.TILE_LAMP_GLOW]
        assertNotNull("TILE_LAMP_GLOW fixture batch must exist", glowVerts)
        var basementGlow = 0
        var groundGlow = 0
        var secondFloorGlow = 0
        var i = 0
        while (i + 10 < glowVerts!!.size) {
            val gy = glowVerts[i + 1]
            when {
                gy < -0.15f -> basementGlow++
                gy in -0.15f..2.90f -> groundGlow++
                else -> secondFloorGlow++
            }
            i += 11
        }
        assertTrue("Basement ceiling must have glowing cellar fixtures ($basementGlow)", basementGlow > 40)
        assertTrue("Ground floor must have glowing room fixtures ($groundGlow)", groundGlow > 120)
        assertTrue("Second floor must have glowing room fixtures ($secondFloorGlow)", secondFloorGlow > 120)
        audio.release()
    }

    @Test
    fun everyItemTypeRestsFlushOnFloorsAndRugsAndNewFixturesExist() {
        for (type in ItemType.entries) {
            val spec = type.physicsSpec()
            val restPitch = if (spec.staysFlat) 0f else spec.tippedPitchDeg
            val restRoll = if (spec.staysFlat) 0f else spec.tippedRollDeg
            val clearance = spec.computeOrientedMinY(restPitch, restRoll) + spec.restContactRadius
            assertTrue(
                "${type.name} resting clearance must sit flush above support (-0.002..0.008m), got $clearance",
                clearance in -0.002f..0.008f
            )
            assertTrue(
                "${type.name} settleRadius (${spec.settleRadius}) must be >= projRadius (${spec.projRadius})",
                spec.settleRadius >= spec.projRadius
            )
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 42L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        val heldField = engine.javaClass.getDeclaredField("heldItem")
        heldField.isAccessible = true
        val heldChargesField = engine.javaClass.getDeclaredField("heldItemCharges")
        heldChargesField.isAccessible = true
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val yawField = engine.javaClass.getDeclaredField("yawDeg")
        yawField.isAccessible = true
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true

        // Throw VINTAGE_RADIO onto Foyer Persian Rug (X -1.1..1.1, Z 4.0..9.2)
        posField.set(engine, Vec3(0.0f, 0.0f, 4.5f))
        yawField.setFloat(engine, 180f)
        pitchField.setFloat(engine, -32f)
        heldField.set(engine, ItemType.VINTAGE_RADIO)
        heldChargesField.setInt(engine, 1)
        assertTrue(engine.throwHeldItem())
        repeat(80) {
            engine.step(0.025f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertTrue(engine.thrownItems.isEmpty())
        val landedRadio = engine.world.items.last()
        assertEquals(ItemType.VINTAGE_RADIO, landedRadio.type)
        assertEquals(0f, landedRadio.restPitchDeg, 0.01f)
        assertEquals(0f, landedRadio.restRollDeg, 0.01f)
        assertTrue(
            "Radio landed on foyer rug must rest on top of rug (>= 0.020m), got y=${landedRadio.position.y}",
            landedRadio.position.y in 0.020f..0.035f
        )

        // Verify newly added physical lamp/sconce/lantern fixtures exist in glow geometry
        val glowVerts = engine.world.staticBatches[TextureAtlasBuilder.TILE_LAMP_GLOW]!!
        fun hasGlowNear(tx: Float, ty: Float, tz: Float): Boolean {
            var idx = 0
            while (idx + 10 < glowVerts.size) {
                val dx = glowVerts[idx] - tx
                val dy = glowVerts[idx + 1] - ty
                val dz = glowVerts[idx + 2] - tz
                if (dx * dx + dy * dy + dz * dz < 0.20f * 0.20f) return true
                idx += 11
            }
            return false
        }
        assertTrue("Foyer stairwell sconce glow must exist", hasGlowNear(-1.30f, 2.43f, 0.70f))
        assertTrue("Bathroom ceiling pendant glow must exist", hasGlowNear(-7.20f, 2.34f, -4.40f))
        assertTrue("Study East sconce glow must exist", hasGlowNear(11.24f, 2.23f, -2.35f))
        assertTrue("Upper North Hallway pendant glow must exist", hasGlowNear(0.0f, 5.58f, -4.50f))
        assertTrue("Cellar Breaker sconce glow must exist", hasGlowNear(-2.50f, -0.79f, 1.74f))
        assertTrue("Upper Balcony lantern glow must exist", hasGlowNear(0.0f, 5.65f, 9.95f))
        assertTrue("Tool Shed pendant glow must exist", hasGlowNear(-8.30f, 2.04f, -15.40f))

        audio.release()
    }

    @Test
    fun itemsFitContainersLieFlatOnSurfacesAndWishingWellBucketPicksUpAfterCrank() {
        val disallowedInDrawersAndWell = setOf(
            ItemType.CROWBAR,
            ItemType.WRENCH,
            ItemType.TABLE_LAMP,
            ItemType.VINTAGE_RADIO,
            ItemType.BRASS_CANDLESTICK,
            ItemType.METAL_KETTLE
        )
        val disallowedInSmallCupboards = setOf(
            ItemType.CROWBAR,
            ItemType.WRENCH,
            ItemType.TABLE_LAMP,
            ItemType.VINTAGE_RADIO,
            ItemType.BRASS_CANDLESTICK
        )
        val smallCupboardIds = setOf(
            "cab_master_nightstand",
            "cab_living_1",
            "cab_living_2",
            "cab_bath_vanity_l",
            "cab_bath_vanity_r"
        )
        val flatTools = setOf(
            ItemType.PADLOCK_KEY,
            ItemType.SAFE_KEY,
            ItemType.GATE_KEY,
            ItemType.CROWBAR,
            ItemType.WRENCH,
            ItemType.CUTTING_PLIERS,
            ItemType.FUSE,
            ItemType.SHOCK_TASER
        )

        for (seed in 1L..10L) {
            val world = HouseLayoutBuilder.build(seed = seed)
            val drawerIds = world.drawers.map { it.id }.toSet()
            for (item in world.items) {
                val cid = item.containerId
                if (cid != null && (cid in drawerIds || cid == "well_bucket")) {
                    assertFalse(
                        "Large item ${item.type} must not spawn inside $cid (seed=$seed)",
                        item.type in disallowedInDrawersAndWell
                    )
                }
                if (cid in smallCupboardIds) {
                    assertFalse(
                        "Oversized item ${item.type} must not spawn inside small cupboard $cid (seed=$seed)",
                        item.type in disallowedInSmallCupboards
                    )
                }
                if (item.type in flatTools) {
                    val isFlat = kotlin.math.abs(item.restPitchDeg) >= 85f || kotlin.math.abs(item.restRollDeg) >= 85f
                    assertTrue(
                        "Tool/key ${item.type} (${item.id}) must rest flat on its side rather than upright (pitch=${item.restPitchDeg}, roll=${item.restRollDeg})",
                        isFlat
                    )
                }
            }
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 42L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val yawField = engine.javaClass.getDeclaredField("yawDeg")
        yawField.isAccessible = true
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true
        val raycastMethod = engine.javaClass.getDeclaredMethod("updateRaycastTarget")
        raycastMethod.isAccessible = true

        val wellItem = engine.world.items.firstOrNull { it.containerId == "well_bucket" }
        assertNotNull("Seed 42 should spawn a small item inside the wishing well bucket", wellItem)

        // Stand beside the Wishing Well rim and look straight at the bucket spot
        val standX = 5.50f
        val standY = 0.0f
        val standZ = -13.15f
        posField.set(engine, Vec3(standX, standY, standZ))
        val bucketSpot = engine.world.well.bucketItemSpot
        val dx = bucketSpot.x - standX
        val dy = bucketSpot.y - (standY + 1.65f)
        val dz = bucketSpot.z - standZ
        val yaw = Math.toDegrees(kotlin.math.atan2(-dx.toDouble(), -dz.toDouble())).toFloat()
        val horiz = kotlin.math.hypot(dx.toDouble(), dz.toDouble()).toFloat()
        val pitch = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), horiz.toDouble())).toFloat()
        yawField.setFloat(engine, yaw)
        pitchField.setFloat(engine, pitch)

        // Before cranking, the item deep down the well must NOT be targetable
        raycastMethod.invoke(engine)
        assertFalse(
            "Well bucket item must not be targetable before cranking",
            engine.currentTarget is com.example.game.world.InteractTarget.ItemTarget
        )

        // Crank well completely -> looking at the bucket now targets the raised item cleanly
        engine.world.well.isCranked = true
        engine.world.well.crankProgress = 1.0f
        raycastMethod.invoke(engine)
        val target = engine.currentTarget
        assertTrue(
            "Once cranked, looking into the raised bucket must target its item (got $target)",
            target is com.example.game.world.InteractTarget.ItemTarget && target.item.id == wellItem!!.id
        )

        // Across multiple seeds, Iron Safe and Well MUST always hold usable escape/defense items (never empty, never decor)
        val decorTypes = setOf(
            ItemType.METAL_KETTLE, ItemType.VINTAGE_RADIO,
            ItemType.BRASS_CANDLESTICK, ItemType.PORCELAIN_MUG, ItemType.TABLE_LAMP
        )
        for (s in listOf(1L, 7L, 42L, 99L, 2025L)) {
            val w = HouseLayoutBuilder.build(seed = s)
            val sItem = w.items.firstOrNull { it.containerId == "door_safe" }
            val wItem = w.items.firstOrNull { it.containerId == "well_bucket" }
            assertNotNull("Iron Safe must not be empty (seed=$s)", sItem)
            assertNotNull("Well must not be empty (seed=$s)", wItem)
            assertFalse("Iron Safe must hold usable item, not decor (seed=$s, got=${sItem!!.type})", sItem.type in decorTypes)
            assertFalse("Well must hold usable item, not decor/mug (seed=$s, got=${wItem!!.type})", wItem.type in decorTypes)
            assertTrue(
                "SAFE_KEY must never spawn inside Safe or Well (seed=$s)",
                sItem.type != ItemType.SAFE_KEY && wItem.type != ItemType.SAFE_KEY
            )
        }

        // Verify individual escape door lock cursor labels including Front Keypad (Power Fuse) & Gate Steel Latch (Wrench)
        posField.set(engine, Vec3(0.96f, 0.0f, 8.20f))
        yawField.setFloat(engine, 180f) // look +Z toward Front Door
        pitchField.setFloat(engine, -8f)
        raycastMethod.invoke(engine)
        assertEquals("Keypad (Power Fuse)", engine.currentTarget?.prompt)

        posField.set(engine, Vec3(0.0f, 0.0f, -17.30f))
        yawField.setFloat(engine, 0f) // look -Z toward Backyard Gate
        pitchField.setFloat(engine, -20f)
        raycastMethod.invoke(engine)
        assertEquals("Steel Latch (Wrench)", engine.currentTarget?.prompt)

        audio.release()
    }

    @Test
    fun smoothCameraAndCutsceneBlackoutTransitionsWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false, seed = 42L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        // 1. Entering hiding blends eye position smoothly instead of snapping
        val hideSpot = engine.world.hideSpots.first()
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        posField.set(engine, hideSpot.exitPos)
        val standingEye = engine.getEyePosition()

        val enterHidingMethod = engine.javaClass.getDeclaredMethod(
            "enterHiding",
            com.example.game.model.HideSpotEntity::class.java
        )
        enterHidingMethod.isAccessible = true
        enterHidingMethod.invoke(engine, hideSpot)

        val immediateEye = engine.getEyePosition()
        assertEquals(standingEye.y, immediateEye.y, 0.05f)
        assertTrue(
            "Immediately after enterHiding, camera starts gliding from prior eye instead of cutting",
            immediateEye.horizontalDistTo(hideSpot.hideCameraPos) > 0.05f ||
                kotlin.math.abs(immediateEye.y - hideSpot.hideCameraPos.y) > 0.05f
        )

        repeat(8) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        val settledEye = engine.getEyePosition()
        assertEquals(hideSpot.hideCameraPos.x, settledEye.x, 0.01f)
        assertEquals(hideSpot.hideCameraPos.y, settledEye.y, 0.01f)
        assertEquals(hideSpot.hideCameraPos.z, settledEye.z, 0.01f)

        // 2. Day 5 balcony cutscene begins black (0.98f) and fades out smoothly to reveal balcony
        val beginBalcony = engine.javaClass.getDeclaredMethod("beginBalconyCutscene", Function0::class.java)
        beginBalcony.isAccessible = true
        beginBalcony.invoke(engine, {})
        assertTrue("Balcony cutscene must start from blackout fade", engine.knockoutFlashAlpha >= 0.90f)
        repeat(12) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertTrue("Balcony cutscene blackout must lift smoothly over ~0.42s", engine.knockoutFlashAlpha < 0.05f)

        audio.release()
    }

    @Test
    fun modMenuControlsNoClipFlySpawnAndCoordinatesWorkCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = GameViewModel(app)
        vm.finishStartupLoadingImmediately()
        vm.engine.newGame(difficulty = DifficultyLevel.HARD, darkMode = true, seed = 77L)
        repeat(100) {
            vm.engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        // 1. Secret key button requires 5 silent taps with no hint message
        repeat(4) {
            vm.openModMenuFromSecret()
            assertFalse("Mod Menu must stay locked before 5 taps", vm.uiState.value.showModMenu)
            assertEquals("No hint toast should appear before 5 taps", null, vm.uiState.value.toastMessage)
        }
        vm.openModMenuFromSecret()
        assertTrue(vm.uiState.value.modMenuUnlocked)
        assertTrue(vm.uiState.value.showModMenu)
        assertTrue(vm.uiState.value.showDebugCoords)
        assertEquals(vm.engine.playerPos.x, vm.uiState.value.playerPosX, 0.01f)
        assertEquals(vm.engine.playerPos.y, vm.uiState.value.playerPosY, 0.01f)
        assertEquals(vm.engine.playerPos.z, vm.uiState.value.playerPosZ, 0.01f)

        // 2. Teleport + No Clip walks straight through solid exterior wall at Z = 9.5
        vm.modTeleportTo(Vec3(0.0f, 0.0f, 8.2f), 180f)
        vm.toggleModNoClip()
        assertTrue(vm.engine.modNoClip)
        vm.engine.moveInputY = 1f
        repeat(30) {
            vm.engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        vm.engine.moveInputY = 0f
        assertTrue("NoClip must pass straight through closed Front Door / walls (z=${vm.engine.playerPos.z})", vm.engine.playerPos.z > 9.8f)

        // 3. Fly mode ascends cleanly with vertical input and lands safely when disabled
        vm.modTeleportTo(Vec3(0.0f, 0.0f, 4.5f), 0f)
        vm.toggleModFly()
        assertTrue(vm.engine.modFly)
        val startY = vm.engine.playerPos.y
        vm.setFlyVerticalInput(1f)
        repeat(20) {
            vm.engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        vm.setFlyVerticalInput(0f)
        assertTrue("Fly vertical input should raise player cleanly (y=${vm.engine.playerPos.y})", vm.engine.playerPos.y > startY + 2.0f)

        vm.toggleModFly()
        assertFalse(vm.engine.modFly)
        assertEquals(3.0f, vm.engine.playerPos.y, 0.1f)

        // Disabling Fly below the 2nd-floor slab lands cleanly on Ground Floor (0.0f)
        vm.modTeleportTo(Vec3(0.0f, 1.8f, 4.5f), 0f)
        vm.toggleModFly()
        vm.toggleModFly()
        assertEquals(0.0f, vm.engine.playerPos.y, 0.1f)

        // 4. Spawn any item (both in hand & dropped in front) + Unlock All Exits
        val itemsBefore = vm.engine.world.items.size
        vm.modSpawnItem(ItemType.CROWBAR, equipInHand = true)
        assertEquals(ItemType.CROWBAR, vm.engine.heldItem)
        vm.modSpawnItem(ItemType.GATE_KEY, equipInHand = false)
        assertEquals(itemsBefore + 1, vm.engine.world.items.size)
        assertTrue(vm.engine.world.items.last().type == ItemType.GATE_KEY)

        vm.modUnlockAllEscapes()
        assertTrue(vm.engine.frontLocks.allUnlocked)
        assertTrue(vm.engine.backyardLocks.allUnlocked)

        vm.audioEngine.release()
    }

    @Test
    fun darkModeDefaultsOnAndShaderSupportsPermanentStairLights() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = app.getSharedPreferences("haseeb_house_prefs", Context.MODE_PRIVATE)
        prefs.edit().remove("dark_mode").commit()

        val defaultState = HudUiState()
        assertTrue("HudUiState darkMode should default to true", defaultState.darkMode)
        assertTrue("HudUiState isFlashlightOn should default to true", defaultState.isFlashlightOn)

        val vm = GameViewModel(app)
        assertTrue("GameViewModel darkMode should default to true", vm.uiState.value.darkMode)
        assertTrue("GameViewModel isFlashlightOn should default to true", vm.uiState.value.isFlashlightOn)
        assertEquals(8, com.example.game.render.HouseShader.MAX_ACTIVE_LIGHTS)

        vm.audioEngine.release()
    }

    @Test
    fun detailedItemMeshesStayWithinBoundsAndCrosshairStateIsolatesPromptUpdates() {
        val meshes = listOf(
            ItemType.PADLOCK_KEY to MeshShapes.buildKeyMesh(0.95f, 0.78f, 0.22f, variant = 0),
            ItemType.SAFE_KEY to MeshShapes.buildKeyMesh(0.84f, 0.86f, 0.92f, variant = 1),
            ItemType.GATE_KEY to MeshShapes.buildKeyMesh(0.46f, 0.86f, 0.56f, variant = 2),
            ItemType.FUSE to MeshShapes.buildFuse(),
            ItemType.CUTTING_PLIERS to MeshShapes.buildCuttingPliers(),
            ItemType.PEPPER_SPRAY to MeshShapes.buildPepperSpray(),
            ItemType.SHOCK_TASER to MeshShapes.buildShockTaser(),
            ItemType.TABLE_LAMP to MeshShapes.buildTableLamp(),
            ItemType.METAL_KETTLE to MeshShapes.buildMetalKettle(),
            ItemType.VINTAGE_RADIO to MeshShapes.buildVintageRadio(),
            ItemType.BRASS_CANDLESTICK to MeshShapes.buildBrassCandlestick(),
            ItemType.PORCELAIN_MUG to MeshShapes.buildPorcelainMug(),
            ItemType.CROWBAR to MeshShapes.buildCrowbarFallback(),
            ItemType.WRENCH to MeshShapes.buildWrenchFallback()
        )
        for ((type, verts) in meshes) {
            assertTrue("${type.name} mesh must be non-empty", verts.isNotEmpty())
            assertEquals("${type.name} mesh stride must be divisible by 11", 0, verts.size % 11)
            val spec = type.physicsSpec()
            val tol = 0.015f
            var i = 0
            while (i < verts.size) {
                val x = verts[i]
                val y = verts[i + 1]
                val z = verts[i + 2]
                assertTrue("${type.name} x=$x exceeds +-halfX=${spec.halfX}", kotlin.math.abs(x) <= spec.halfX + tol)
                assertTrue("${type.name} y=$y out of [0..${spec.height}]", y >= -tol && y <= spec.height + tol)
                assertTrue("${type.name} z=$z exceeds +-halfZ=${spec.halfZ}", kotlin.math.abs(z) <= spec.halfZ + tol)
                i += 11
            }
        }

        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = GameViewModel(app)
        vm.finishStartupLoadingImmediately()
        vm.engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = true, seed = 42L)
        val lamp = vm.engine.world.items.first { it.type == ItemType.TABLE_LAMP }
        val targetField = vm.engine.javaClass.getDeclaredField("currentTarget")
        targetField.isAccessible = true
        targetField.set(vm.engine, com.example.game.world.InteractTarget.ItemTarget(lamp, "Table Lamp"))

        val syncMethod = vm.javaClass.getDeclaredMethod("syncHudNow")
        syncMethod.isAccessible = true
        syncMethod.invoke(vm)

        assertTrue("crosshairState should reflect targeted Table Lamp", vm.crosshairState.value.canInteract)
        assertTrue(
            "crosshairState prompt should name Table Lamp",
            vm.crosshairState.value.prompt?.contains("Table Lamp") == true
        )
        assertEquals(null, vm.uiState.value.interactPrompt)
        assertFalse(vm.uiState.value.canInteract)

        targetField.set(vm.engine, null)
        syncMethod.invoke(vm)
        assertFalse(vm.crosshairState.value.canInteract)
        assertEquals(null, vm.crosshairState.value.prompt)

        vm.audioEngine.release()
    }

    @Test
    fun haseebCrossesBasementDoorWithoutOpenCloseLoop() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val world = HouseLayoutBuilder.build(seed = 31L)
        val haseeb = HaseebAiController(audio)
        haseeb.configureWorld(
            waypoints = world.waypoints,
            doors = world.doors,
            colliders = world.wallAndPropColliders,
            characterBarriers = world.characterBarrierColliders,
            floorSupports = world.floorSupports,
            stairRamps = world.stairRamps,
            losBlockingBoxes = world.losBlockingBoxes,
            hideSpots = world.hideSpots
        ) { _, _ -> true }
        val basementDoor = world.doors.first { it.id == "door_basement" }

        fun stepDoors(dt: Float) {
            for (d in world.doors) {
                val targetYaw = if (d.isOpen) d.openYawDeg else d.closedYawDeg
                val rate = if (d.isOpen) 8f else 9f
                d.currentYawDeg += (targetYaw - d.currentYawDeg) * (dt * rate).coerceAtMost(1f)
                if (!d.isOpen && kotlin.math.abs(d.currentYawDeg - d.closedYawDeg) <= 1.5f) {
                    d.currentYawDeg = d.closedYawDeg
                }
            }
        }

        // 1. Walk DOWN from foyer (0.1, 0.0, 1.5) into basement (-1.5, -3.0, -7.3) with live door swing animation
        basementDoor.isOpen = false
        basementDoor.currentYawDeg = basementDoor.closedYawDeg
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)
        haseeb.restoreFromSave(Vec3(0.1f, 0.0f, 1.5f), yawDeg = 90f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)
        haseeb.onNoiseEmitted(NoiseEvent(1L, Vec3(2.04f, -3.0f, -7.3f), radius = 35f, intensity = 0.95f, sourceLabel = "Cellar"))

        var wasOpen = basementDoor.isOpen
        var togglesDown = 0
        var minYDown = haseeb.snapshot.position.y
        var closedInBasement = false
        for (tick in 0 until 340) {
            stepDoors(0.05f)
            haseeb.onTick(0.05f, playerPos = Vec3(-8f, 3f, 6f), isPlayerHidden = true, isPlayerCrouching = true) {}
            if (basementDoor.isOpen != wasOpen) {
                togglesDown++
                wasOpen = basementDoor.isOpen
            }
            val py = haseeb.snapshot.position.y
            if (py < minYDown) minYDown = py
            if (py < -2.2f && !basementDoor.isOpen) {
                closedInBasement = true
                if (tick >= 120) break
            }
            // Stop once descent investigation finishes so a random patrol back upstairs isn't counted as descent thrashing
            if (closedInBasement && haseeb.snapshot.aiState == HaseebAiState.PATROL) break
        }
        assertTrue(
            "Haseeb must descend into basement (y=${haseeb.snapshot.position.y}, minY=$minYDown, z=${haseeb.snapshot.position.z}, state=${haseeb.snapshot.aiState}, doorOpen=${basementDoor.isOpen}, toggles=$togglesDown)",
            minYDown < -2.2f
        )
        assertTrue("Basement door must not thrash open/close descending (toggles=$togglesDown)", togglesDown <= 2)
        assertTrue("Basement door must close behind Haseeb after descending (open=${basementDoor.isOpen})", closedInBasement || !basementDoor.isOpen)

        // 2. Walk UP from basement bottom (2.04, -3.0, -7.3) back to foyer (2.0, 0.0, 5.3)
        basementDoor.isOpen = false
        basementDoor.currentYawDeg = basementDoor.closedYawDeg
        haseeb.restoreFromSave(Vec3(2.04f, -3.0f, -7.3f), yawDeg = 0f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)
        haseeb.onNoiseEmitted(NoiseEvent(2L, Vec3(2.0f, 0.0f, 5.3f), radius = 35f, intensity = 0.95f, sourceLabel = "Foyer"))

        wasOpen = basementDoor.isOpen
        var togglesUp = 0
        var reachedFoyerUp = false
        var closedInFoyer = false
        for (tick in 0 until 340) {
            stepDoors(0.05f)
            haseeb.onTick(0.05f, playerPos = Vec3(-8f, 3f, 6f), isPlayerHidden = true, isPlayerCrouching = true) {}
            if (basementDoor.isOpen != wasOpen) {
                togglesUp++
                wasOpen = basementDoor.isOpen
            }
            val p = haseeb.snapshot.position
            if (p.y > -0.2f && p.z > 1.5f) {
                reachedFoyerUp = true
                if (!basementDoor.isOpen) {
                    closedInFoyer = true
                    if (tick >= 180) break
                }
            }
        }
        assertTrue(
            "Haseeb must climb back to foyer (y=${haseeb.snapshot.position.y}, z=${haseeb.snapshot.position.z}, state=${haseeb.snapshot.aiState}, doorOpen=${basementDoor.isOpen}, toggles=$togglesUp)",
            reachedFoyerUp
        )
        assertTrue("Basement door must not thrash open/close ascending (toggles=$togglesUp)", togglesUp <= 2)
        assertTrue("Basement door must close behind Haseeb after ascending (open=${basementDoor.isOpen})", closedInFoyer || !basementDoor.isOpen)

        audio.release()
    }

    @Test
    fun haseebStopsAndAnimatesWhilePlacingBearTrapThenResumes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val world = HouseLayoutBuilder.build(seed = 17L)
        val haseeb = HaseebAiController(audio)
        haseeb.configureWorld(
            waypoints = world.waypoints,
            doors = world.doors,
            colliders = world.wallAndPropColliders,
            characterBarriers = world.characterBarrierColliders,
            floorSupports = world.floorSupports,
            stairRamps = world.stairRamps,
            losBlockingBoxes = world.losBlockingBoxes,
            hideSpots = world.hideSpots
        ) { _, _ -> false }
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL)
        val startPos = Vec3(0.1f, 0.0f, 1.5f)
        haseeb.restoreFromSave(startPos, yawDeg = 0f, aiState = HaseebAiState.PATROL, stunRemainingSec = 0f)

        var placedCount = 0
        haseeb.startPlacingTrap(durationSec = 2.0f, targetPos = Vec3(0.1f, 0.0f, 2.0f)) {
            placedCount++
        }
        assertEquals(HaseebAiState.PLACING_TRAP, haseeb.snapshot.aiState)
        assertEquals(0, placedCount)

        var maxBlend = 0f
        repeat(10) { // 0.50s — kneeling down, trap not yet released
            haseeb.onTick(0.05f, playerPos = Vec3(-8f, 3f, 6f), isPlayerHidden = true, isPlayerCrouching = true) {}
            maxBlend = maxOf(maxBlend, haseeb.snapshot.trapPlaceBlend)
            assertEquals("Haseeb must stay stopped while placing trap", startPos.x, haseeb.snapshot.position.x, 0.001f)
            assertEquals("Haseeb must stay stopped while placing trap", startPos.z, haseeb.snapshot.position.z, 0.001f)
        }
        assertTrue("trapPlaceBlend should ramp up during kneel ($maxBlend)", maxBlend > 0.7f)
        assertEquals("Trap should not spawn before midpoint", 0, placedCount)

        repeat(12) { // 1.10s total — midpoint crossed, trap placed
            haseeb.onTick(0.05f, playerPos = Vec3(-8f, 3f, 6f), isPlayerHidden = true, isPlayerCrouching = true) {}
            maxBlend = maxOf(maxBlend, haseeb.snapshot.trapPlaceBlend)
            assertEquals(startPos.x, haseeb.snapshot.position.x, 0.001f)
            assertEquals(startPos.z, haseeb.snapshot.position.z, 0.001f)
        }
        assertEquals("Trap should spawn once when hands reach floor", 1, placedCount)
        assertEquals("Full kneel blend should reach 1.0", 1.0f, maxBlend, 0.01f)

        repeat(22) { // finish standing back up (~2.20s total)
            haseeb.onTick(0.05f, playerPos = Vec3(-8f, 3f, 6f), isPlayerHidden = true, isPlayerCrouching = true) {}
        }
        assertEquals("Haseeb must resume PATROL after placing trap", HaseebAiState.PATROL, haseeb.snapshot.aiState)
        assertEquals("trapPlaceBlend must return to 0 after standing", 0f, haseeb.snapshot.trapPlaceBlend, 0.001f)

        audio.release()
    }

    @Test
    fun haseebMeshPartsHaveCleanSingleLegUvsAndNoCrotchGap() {
        val parts = com.example.game.render.HaseebCharacterMesh.buildAllParts()
        fun checkUvs(name: String, arr: FloatArray) {
            assertEquals("$name stride", 0, arr.size % 11)
            var i = 0
            while (i < arr.size) {
                val u = arr[i + 6]
                val v = arr[i + 7]
                assertTrue("$name finite u", u.isFinite() && u in 0f..1f)
                assertTrue("$name finite v", v.isFinite() && v in 0f..1f)
                i += 11
            }
        }
        checkUvs("torso", parts.torso)
        checkUvs("leftThigh", parts.leftThigh)
        checkUvs("rightThigh", parts.rightThigh)
        checkUvs("leftShin", parts.leftShin)
        checkUvs("rightShin", parts.rightShin)
        checkUvs("leftLeg", parts.leftLeg)
        checkUvs("rightLeg", parts.rightLeg)

        // Verify thigh UVs stay strictly inside the single left pant leg slice (no crotch gap / rug / side logo)
        var i = 0
        while (i < parts.leftThigh.size) {
            val u = parts.leftThigh[i + 6]
            val v = parts.leftThigh[i + 7]
            assertTrue("thigh u=$u should stay inside single leg [0.505..0.595]", u in 0.505f..0.595f)
            assertTrue("thigh v=$v should stay inside clean thigh band [0.04..0.26]", v in 0.04f..0.26f)
            i += 11
        }
        // Verify shin trouser vertices (y > -0.295f) stay in the plain dark sweatpant region without stripes
        i = 0
        while (i < parts.leftShin.size) {
            val y = parts.leftShin[i + 1]
            val v = parts.leftShin[i + 7]
            if (y > -0.29f) {
                assertTrue("shin upper cloth v=$v should stay inside plain dark cloth [0.015..0.115]", v in 0.015f..0.115f)
            }
            i += 11
        }
    }

    @Test
    fun basementToShedTunnelBlocksStandingAndAllowsFullCrouchTraversal() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 42L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val moveMethod = engine.javaClass.getDeclaredMethod("moveWithCollision", Float::class.javaPrimitiveType, Float::class.javaPrimitiveType)
        moveMethod.isAccessible = true

        // 1. Standing player in Basement is BLOCKED from entering West tunnel portal (x = -6.0, z = -5.9)
        posField.set(engine, Vec3(-5.25f, -3.0f, -5.90f))
        repeat(40) { moveMethod.invoke(engine, -0.05f, 0f) }
        val blockedStandX = (posField.get(engine) as Vec3).x
        assertTrue("Standing player must be blocked at Basement tunnel lintel (got x=$blockedStandX)", blockedStandX > -6.05f)

        // 2. Crouching player enters West portal smoothly to tunnel bend (x = -7.70)
        engine.toggleCrouch()
        assertEquals(PlayerMode.CROUCHING, engine.playerMode)
        repeat(60) { moveMethod.invoke(engine, -0.05f, 0f) }
        val bendPos = posField.get(engine) as Vec3
        assertTrue("Crouching player must pass into tunnel bend (got x=${bendPos.x})", bendPos.x < -7.30f)

        // 3. Cannot stand up inside low tunnel
        engine.toggleCrouch()
        assertEquals("Player must stay crouched inside low tunnel", PlayerMode.CROUCHING, engine.playerMode)

        // 4. Center player in North crawl corridor and crawl all the way up into the Tool Shed
        posField.set(engine, Vec3(-7.70f, -3.0f, -6.00f))
        val (tunRoom, tunFloor) = HouseLayoutBuilder.getRoomAndFloorName(Vec3(-7.70f, -2.5f, -8.50f))
        assertEquals("Basement Tunnel", tunRoom)
        assertEquals("Underground", tunFloor)
        assertEquals(FootstepSurface.GRAVEL, HouseLayoutBuilder.getFootstepSurface(Vec3(-7.70f, -2.5f, -8.50f)))

        repeat(240) { moveMethod.invoke(engine, 0f, -0.05f) }
        val shedPos = posField.get(engine) as Vec3
        assertTrue("Crouching player must emerge inside Tool Shed (got z=${shedPos.z}, y=${shedPos.y})", shedPos.z < -14.20f && shedPos.y > -0.15f)

        // 5. Once inside Tool Shed open floor, player CAN stand up again
        engine.toggleCrouch()
        assertEquals(PlayerMode.STANDING, engine.playerMode)

        // 6. Standing player in Tool Shed is BLOCKED from entering hatch Southward
        posField.set(engine, Vec3(-7.70f, 0.0f, -14.95f))
        repeat(40) { moveMethod.invoke(engine, 0f, 0.05f) }
        val shedBlockedZ = (posField.get(engine) as Vec3).z
        assertTrue("Standing player must be blocked at Shed bulkhead lintel (got z=$shedBlockedZ)", shedBlockedZ < -14.20f)

        // 7. Crouching player in Tool Shed can crawl back down into the Basement
        engine.toggleCrouch()
        repeat(260) { moveMethod.invoke(engine, 0f, 0.05f) }
        val backInTunnel = posField.get(engine) as Vec3
        assertTrue("Crouching player must descend tunnel back to Basement level (got z=${backInTunnel.z}, y=${backInTunnel.y})", backInTunnel.y < -2.85f && backInTunnel.z > -9.20f)

        audio.release()
    }

    @Test
    fun backyardHatchCutoutAndSeamlessWellGeometryAreValid() {
        val world = HouseLayoutBuilder.build(seed = 42L)
        // Tunnel hatch cutout must not be covered by backyard ground slab colliders
        assertTrue(BackyardTerrain.isInsideTunnelHatch(-7.70f, -13.10f))
        val coveringGroundSlabs = world.wallAndPropColliders.filter { box ->
            box.minY < -0.1f && box.maxY in -0.01f..0.01f &&
                -7.70f in box.minX..box.maxX && -13.10f in box.minZ..box.maxZ
        }
        assertTrue("Backyard ground slab must be cut open over the Shed tunnel hatch", coveringGroundSlabs.isEmpty())

        // All 9 drawers must exist and have finite bounds with realistic dimensions
        assertEquals(9, world.drawers.size)
        for (d in world.drawers) {
            assertTrue("${d.id} width", d.width > 0.4f)
            assertTrue("${d.id} height", d.height in 0.14f..0.28f)
            assertTrue("${d.id} depth", d.depth > 0.4f)
        }
    }

    @Test
    fun horrorVoicesRespectCooldownMaxFourPerGameAndZeroOverlap() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        audio.resetHorrorEventState()

        // Initially blocked by extended startup delay buffer (45s)
        val tooEarly = audio.tickRandomHorrorVoices(dt = 1.0f, canTrigger = true) { 0.0f }
        assertEquals(null, tooEarly)

        // Advance past initial delay
        audio.tickRandomHorrorVoices(dt = 45.0f, canTrigger = true) { 1.0f }

        // Scary laugh must NOT be eligible when Haseeb is close (4.0m < 8.5m)
        // Eligible order when Haseeb is close: [mom_where, mommy_horror, woman_scream, horror_wind, i_see_you] (5 items)
        var rollIdx = 0
        val pickIdx2 = floatArrayOf(0.0f, 0.45f) // idx 2 -> woman_scream (NOT scary_laugh!)
        val closePick = audio.tickRandomHorrorVoices(dt = 0.05f, canTrigger = true, haseebDistance = 4.0f) {
            pickIdx2[rollIdx++ % pickIdx2.size]
        }
        assertEquals("woman_scream", closePick)
        assertEquals(0, audio.scaryLaughPlayCount)
        assertEquals(1, audio.womanScreamPlayCount)

        // Blocked during 55s shared quiet gap
        val blockedDuringGap = audio.tickRandomHorrorVoices(dt = 0.05f, canTrigger = true, haseebDistance = 15.0f) { 0.0f }
        assertEquals(null, blockedDuringGap)

        // Pass only 30s (still < 55s shared gap) -> still blocked
        audio.stopAllSpecialHorrorAudio()
        audio.tickRandomHorrorVoices(dt = 30.0f, canTrigger = true, haseebDistance = 15.0f) { 1.0f }
        assertEquals(null, audio.tickRandomHorrorVoices(dt = 0.05f, canTrigger = true, haseebDistance = 15.0f) { 0.0f })

        // Finish remaining shared gap -> scary_laugh IS now eligible when Haseeb is far (15.0m >= 8.5m)
        // Eligible order: [mom_where, mommy_horror, scary_laugh, horror_wind, i_see_you] (5 items) -> idx 2 = scary_laugh
        audio.tickRandomHorrorVoices(dt = 26.0f, canTrigger = true, haseebDistance = 15.0f) { 1.0f }
        rollIdx = 0
        val laughPick = audio.tickRandomHorrorVoices(dt = 0.05f, canTrigger = true, haseebDistance = 15.0f) {
            pickIdx2[rollIdx++ % pickIdx2.size]
        }
        assertEquals("scary_laugh", laughPick)
        assertEquals(1, audio.scaryLaughPlayCount)
        assertTrue(audio.getScaryLaughCooldownRemainingSec() >= 209f)

        // Trigger mom_where (idx 0) after shared gap
        audio.stopAllSpecialHorrorAudio()
        audio.tickRandomHorrorVoices(dt = 56.0f, canTrigger = true, haseebDistance = 15.0f) { 1.0f }
        val momPick = audio.tickRandomHorrorVoices(dt = 0.05f, canTrigger = true, haseebDistance = 15.0f) { 0.0f }
        assertEquals("mom_where", momPick)
        assertEquals(1, audio.momWherePlayCount)
        assertTrue(audio.getMomWhereCooldownRemainingSec() >= 209f)

        // Trigger remaining mom_where, mommy_horror (2), horror_wind (2), i_see_you (1) verifying cooldown/caps
        audio.stopAllSpecialHorrorAudio()
        audio.tickRandomHorrorVoices(dt = 211.0f, canTrigger = true, haseebDistance = 15.0f) { 1.0f }
        // mom_where is now eligible again (2nd play)
        assertEquals("mom_where", audio.tickRandomHorrorVoices(dt = 0.05f, canTrigger = true, haseebDistance = 15.0f) { 0.0f })
        assertEquals(2, audio.momWherePlayCount)

        // Drain mommy_horror (2), horror_wind (2), i_see_you (1) in list order (roll index 0)
        val expectedCounts = listOf("mommy_horror", "mommy_horror", "horror_wind", "horror_wind", "i_see_you")
        for (expected in expectedCounts) {
            audio.stopAllSpecialHorrorAudio()
            audio.tickRandomHorrorVoices(dt = 211.0f, canTrigger = true, haseebDistance = 15.0f) { 1.0f }
            val got = audio.tickRandomHorrorVoices(dt = 0.05f, canTrigger = true, haseebDistance = 15.0f) { 0.0f }
            assertEquals("Expected $expected", expected, got)
        }
        assertEquals(2, audio.momWherePlayCount)
        assertEquals(2, audio.mommyHorrorPlayCount)
        assertEquals(1, audio.scaryLaughPlayCount)
        assertEquals(1, audio.womanScreamPlayCount)
        assertEquals(2, audio.horrorWindPlayCount)
        assertEquals(1, audio.iSeeYouPlayCount)

        // Once every clip hits its per-game cap, nothing may trigger again
        audio.stopAllSpecialHorrorAudio()
        audio.tickRandomHorrorVoices(dt = 500.0f, canTrigger = true, haseebDistance = 20.0f) { 1.0f }
        assertEquals(null, audio.tickRandomHorrorVoices(dt = 0.05f, canTrigger = true, haseebDistance = 20.0f) { 0.0f })

        // Blocked while hunt music is active even after reset
        audio.resetHorrorEventState()
        assertEquals(0, audio.momWherePlayCount)
        assertEquals(0, audio.mommyHorrorPlayCount)
        assertEquals(0, audio.scaryLaughPlayCount)
        assertEquals(0, audio.womanScreamPlayCount)
        assertEquals(0, audio.horrorWindPlayCount)
        assertEquals(0, audio.iSeeYouPlayCount)
        audio.tickRandomHorrorVoices(dt = 50.0f, canTrigger = true, haseebDistance = 20.0f) { 1.0f }
        audio.setHuntMusicActive(true)
        assertEquals(null, audio.tickRandomHorrorVoices(dt = 0.05f, canTrigger = true, haseebDistance = 20.0f) { 0.0f })

        audio.release()
    }

    @Test
    fun jumpscareScreamOnlyDaysTwoToFiveWithSixtyPercentChanceAndCutsOnBlackout() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)

        // Day 1 MUST NEVER play jumpscare scream even with roll = 0.0
        assertFalse("Day 1 must never play jumpscare scream", audio.tryPlayJumpscareScream(currentDay = 1, rollOverride = 0.0f))

        // Days 2..5 play when roll < 0.60, skip when roll >= 0.60
        for (day in 2..5) {
            assertTrue("Day $day should scream at roll 0.59", audio.tryPlayJumpscareScream(currentDay = day, rollOverride = 0.59f))
            audio.stopJumpscareScreamImmediate()
            assertFalse(audio.isJumpscareScreamPlaying)
            assertFalse("Day $day must skip scream at roll 0.60", audio.tryPlayJumpscareScream(currentDay = day, rollOverride = 0.60f))
        }

        // Verify HouseEngine cuts scream at exact blackout threshold on Day 2
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false, seed = 7L)

        val dayField = engine.javaClass.getDeclaredField("currentDay")
        dayField.isAccessible = true
        dayField.setInt(engine, 2)
        val collapseField = engine.javaClass.getDeclaredField("isCollapsing")
        collapseField.isAccessible = true
        collapseField.setBoolean(engine, true)
        val timerField = engine.javaClass.getDeclaredField("collapseTimer")
        timerField.isAccessible = true
        timerField.setFloat(engine, 0.62f) // Start of Phase 3

        val screamFlagField = audio.javaClass.getDeclaredField("isJumpscareScreamPlaying")
        screamFlagField.isAccessible = true
        screamFlagField.setBoolean(audio, true)

        var cutSeenAtBlackout = false
        repeat(60) {
            if (engine.isCollapsing) {
                engine.step(0.03f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
                if (engine.knockoutFlashAlpha >= 0.92f && !audio.isJumpscareScreamPlaying) {
                    cutSeenAtBlackout = true
                }
            }
        }
        assertTrue("Jumpscare scream must cut off immediately when vision goes dark", cutSeenAtBlackout)
        assertFalse(audio.isJumpscareScreamPlaying)

        audio.release()
    }

    @Test
    fun day1CatchPlaysPleaWithSubtitleAndStareBeforeKnockoutSwing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false, seed = 19L)

        // Finish wake-up
        repeat(110) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        // Invoke Day 1 catch via Haseeb controller proximity facing player directly
        val haseebPosField = haseeb.javaClass.getDeclaredField("posX")
        val haseebPosYField = haseeb.javaClass.getDeclaredField("posY")
        val haseebPosZField = haseeb.javaClass.getDeclaredField("posZ")
        val haseebYawField = haseeb.javaClass.getDeclaredField("yawDeg")
        val haseebStateField = haseeb.javaClass.getDeclaredField("state")
        haseebPosField.isAccessible = true
        haseebPosYField.isAccessible = true
        haseebPosZField.isAccessible = true
        haseebYawField.isAccessible = true
        haseebStateField.isAccessible = true
        haseebPosField.setFloat(haseeb, engine.playerPos.x)
        haseebPosYField.setFloat(haseeb, engine.playerPos.y)
        haseebPosZField.setFloat(haseeb, engine.playerPos.z - 0.6f)
        haseebYawField.setFloat(haseeb, 0f)
        haseebStateField.set(haseeb, HaseebAiState.CHASING)

        // Step once to trigger catch
        engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})

        assertTrue("Day 1 catch must enter collapsing state", engine.isCollapsing)
        assertTrue("Day 1 catch must activate plea sequence first", engine.isDay1PleaActive)
        assertEquals("YOU: Haseeb, please forgive me", engine.day1PleaSubtitle)
        assertEquals("Knockout flash must remain clear during plea", 0f, engine.knockoutFlashAlpha, 0.001f)
        assertEquals("Haseeb must NOT swing during Day 1 plea", 0f, engine.haseebSnapshot.knockoutSwingDeg, 0.001f)

        // Simulate audio completion while plea timer > 0.25s
        val completedField = engine.javaClass.getDeclaredField("day1PleaAudioCompleted")
        completedField.isAccessible = true
        completedField.setBoolean(engine, true)
        repeat(8) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        assertFalse("Plea must end once audio completes", engine.isDay1PleaActive)
        assertEquals(null, engine.day1PleaSubtitle)
        assertTrue("After plea ends, normal knockout collapse continues", engine.isCollapsing)

        // Step until Day 2 begins
        var transitionedToDay2 = false
        repeat(80) {
            engine.step(0.05f, onDayResetCollapse = { transitionedToDay2 = true }, onGameOver = {}, onEscaped = {})
        }
        assertTrue("After knockout swing completes, game advances to Day 2", transitionedToDay2)
        assertEquals(2, engine.currentDay)
        assertFalse(engine.isDay1PleaActive)

        audio.release()
    }

    @Test
    fun chaseDucksActiveBackgroundAudioEventInsteadOfCuttingItOff() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        audio.resetHorrorEventState()

        val momPlayingField = audio.javaClass.getDeclaredField("isMomWherePlaying")
        momPlayingField.isAccessible = true
        val duckField = audio.javaClass.getDeclaredField("currentAmbientDuck")
        duckField.isAccessible = true

        momPlayingField.setBoolean(audio, true)
        assertTrue(audio.isMomAudioPlaying)
        assertEquals(1.0f, duckField.getFloat(audio), 0.001f)

        // Starting a chase must keep the active audio event alive and fade duck gain quieter
        audio.setHuntMusicActive(true)
        assertTrue("Active background audio event must NOT be cut off when chase starts", audio.isMomWherePlaying)
        Thread.sleep(600L)
        assertTrue(
            "Background audio event must duck quieter during chase (got ${duckField.getFloat(audio)})",
            duckField.getFloat(audio) <= GameAudioEngine.HUNT_AMBIENT_DUCK_GAIN + 0.05f
        )

        // Stopping the chase must fade duck gain smoothly back up to 1.0
        audio.setHuntMusicActive(false)
        assertTrue("Active background audio event must remain alive after chase stops", audio.isMomWherePlaying)
        Thread.sleep(950L)
        assertTrue(
            "Background audio event must fade back in after chase ends (got ${duckField.getFloat(audio)})",
            duckField.getFloat(audio) >= 0.95f
        )

        audio.release()
    }

    @Test
    fun pepperSprayBlindsHaseebForTenSecondsWhileHearingStillWorks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = true, seed = 4242L)
        repeat(100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        val heldField = engine.javaClass.getDeclaredField("heldItem")
        heldField.isAccessible = true
        val chargesField = engine.javaClass.getDeclaredField("heldItemCharges")
        chargesField.isAccessible = true
        val posField = engine.javaClass.getDeclaredField("playerPos")
        posField.isAccessible = true
        val yawField = engine.javaClass.getDeclaredField("yawDeg")
        yawField.isAccessible = true
        val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
        pitchField.isAccessible = true

        // Player faces Haseeb directly in open foyer
        posField.set(engine, Vec3(0f, 0f, 3.0f))
        yawField.setFloat(engine, 0f)
        pitchField.setFloat(engine, 0f)
        haseeb.restoreFromSave(
            position = Vec3(0f, 0f, 0.8f),
            yawDeg = 0f,
            aiState = HaseebAiState.PATROL,
            stunRemainingSec = 0f
        )

        heldField.set(engine, ItemType.PEPPER_SPRAY)
        chargesField.setInt(engine, 3)
        assertTrue(engine.useHeldDefenseTool())
        assertEquals(HaseebAiState.STUNNED, engine.haseebSnapshot.aiState)
        assertFalse(engine.haseebSnapshot.stunIsTaser)

        // Advance through stun animation (~4.5s) -> blindness starts at 10s
        repeat(92) {
            haseeb.onTick(0.05f, Vec3(0f, 0f, 3.0f), isPlayerHidden = false, isPlayerCrouching = false) {}
        }
        assertFalse("Pepper spray must NOT kill/ragdoll Haseeb", haseeb.snapshot.isRagdollDead)
        assertTrue(
            "Haseeb must be blind for ~10s after pepper spray stun (got ${haseeb.snapshot.blindRemainingSec})",
            haseeb.snapshot.blindRemainingSec > 9.5f && haseeb.snapshot.blindRemainingSec <= 10.0f
        )

        // Even standing directly in front of Haseeb while blind, he cannot see the player
        repeat(20) {
            haseeb.onTick(0.05f, Vec3(0f, 0f, 3.0f), isPlayerHidden = false, isPlayerCrouching = false) {}
        }
        assertFalse("Blind Haseeb must not have line of sight", haseeb.snapshot.hasLineOfSight)
        assertTrue("Blind Haseeb must not enter CHASING from sight", haseeb.snapshot.aiState != HaseebAiState.CHASING)

        // Footsteps / movement must NOT be heard while blinded by pepper spray
        haseeb.onNoiseEmitted(
            com.example.game.model.NoiseEvent(
                id = 9000L,
                position = Vec3(0.5f, 0f, 2.2f),
                radius = 12f,
                intensity = 0.62f,
                sourceLabel = "Movement"
            )
        )
        assertTrue(
            "Blind Haseeb must NOT hear player footsteps/movement (state=${haseeb.snapshot.aiState})",
            haseeb.snapshot.aiState != HaseebAiState.INVESTIGATING_NOISE &&
                haseeb.snapshot.aiState != HaseebAiState.CHASING
        )

        // Hearing non-movement loud noises still works while blind
        haseeb.onNoiseEmitted(
            com.example.game.model.NoiseEvent(
                id = 9001L,
                position = Vec3(4.0f, 0f, 1.5f),
                radius = 12f,
                intensity = 0.85f,
                sourceLabel = "Dropped Item"
            )
        )
        assertEquals(
            "Blind Haseeb must still react to noises",
            HaseebAiState.INVESTIGATING_NOISE,
            haseeb.snapshot.aiState
        )

        // Advance past remaining blindness; face player directly -> sight returns
        repeat(200) {
            haseeb.onTick(0.05f, Vec3(0f, 0f, 3.0f), isPlayerHidden = false, isPlayerCrouching = false) {}
        }
        haseeb.restoreFromSave(
            position = Vec3(0f, 0f, 0.8f),
            yawDeg = 0f,
            aiState = HaseebAiState.PATROL,
            stunRemainingSec = 0f
        )
        assertEquals(0f, haseeb.snapshot.blindRemainingSec, 0.001f)
        haseeb.onTick(0.05f, Vec3(0f, 0f, 3.0f), isPlayerHidden = false, isPlayerCrouching = false) {}
        assertEquals("Haseeb must see player again after blindness expires", HaseebAiState.CHASING, haseeb.snapshot.aiState)

        audio.release()
    }

    @Test
    fun shockTaserKillsRagdollsFadesAndRespawnsSilentlyByDifficulty() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cases = listOf(
            Triple(DifficultyLevel.EASY, 60f, "Haseeb is gone for 1 minute."),
            Triple(DifficultyLevel.NORMAL, 30f, "Haseeb is gone for 30 seconds."),
            Triple(DifficultyLevel.HARD, 15f, "Haseeb is gone for 15 seconds.")
        )

        for ((diff, expectedGoneSec, expectedMsg) in cases) {
            val audio = GameAudioEngine(context)
            val haseeb = HaseebAiController(audio)
            val engine = HouseEngine(audio, haseeb)
            engine.newGame(difficulty = diff, darkMode = true, seed = 7331L)
            repeat(100) {
                engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
            }

            val heldField = engine.javaClass.getDeclaredField("heldItem")
            heldField.isAccessible = true
            val chargesField = engine.javaClass.getDeclaredField("heldItemCharges")
            chargesField.isAccessible = true
            val posField = engine.javaClass.getDeclaredField("playerPos")
            posField.isAccessible = true
            val yawField = engine.javaClass.getDeclaredField("yawDeg")
            yawField.isAccessible = true
            val pitchField = engine.javaClass.getDeclaredField("pitchDeg")
            pitchField.isAccessible = true

            val playerSpot = Vec3(0f, 0f, 3.0f)
            posField.set(engine, playerSpot)
            yawField.setFloat(engine, 0f)
            pitchField.setFloat(engine, 0f)
            haseeb.restoreFromSave(
                position = Vec3(0f, 0f, 0.8f),
                yawDeg = 0f,
                aiState = HaseebAiState.PATROL,
                stunRemainingSec = 0f
            )

            heldField.set(engine, ItemType.SHOCK_TASER)
            chargesField.setInt(engine, 1)
            assertTrue("Taser should fire on $diff", engine.useHeldDefenseTool())
            assertEquals("Taser max cooldown must be 40s", 40f, engine.taserMaxCooldownSec, 0.001f)
            assertTrue("Taser cooldown should start at 40s", engine.taserCooldownSec > 39.5f)
            assertEquals("Toast mismatch on $diff", expectedMsg, engine.toastMessage)
            assertTrue(engine.haseebSnapshot.stunIsTaser)

            // Finish the 2.6s taser electrocution stun animation -> enters ragdoll death
            repeat(55) {
                haseeb.onTick(0.05f, playerSpot, isPlayerHidden = false, isPlayerCrouching = false) {}
            }
            assertEquals(HaseebAiState.DEAD_GONE, haseeb.snapshot.aiState)
            assertTrue(haseeb.snapshot.isRagdollDead)
            assertEquals(1f, haseeb.snapshot.bodyAlpha, 0.001f)
            assertTrue(
                "Gone duration mismatch on $diff: got ${haseeb.snapshot.goneRemainingSec}",
                haseeb.snapshot.goneRemainingSec in (expectedGoneSec - 0.5f)..expectedGoneSec
            )

            // Advance 1.0s into ragdoll -> fully collapsed, still fully opaque
            repeat(20) {
                haseeb.onTick(0.05f, playerSpot, isPlayerHidden = false, isPlayerCrouching = false) {}
            }
            assertEquals(1f, haseeb.snapshot.ragdollBlend, 0.01f)
            assertEquals(1f, haseeb.snapshot.bodyAlpha, 0.001f)

            // Dead/gone Haseeb ignores loud noise
            haseeb.onNoiseEmitted(
                com.example.game.model.NoiseEvent(
                    id = 9002L,
                    position = Vec3(1f, 0f, 1f),
                    radius = 20f,
                    intensity = 1f,
                    sourceLabel = "Dropped Item"
                )
            )
            assertEquals(HaseebAiState.DEAD_GONE, haseeb.snapshot.aiState)

            // Advance to 9.5s elapsed -> still solid (stays 10 seconds before fading)
            repeat(170) {
                haseeb.onTick(0.05f, playerSpot, isPlayerHidden = false, isPlayerCrouching = false) {}
            }
            assertEquals("Body must stay solid for 10s on $diff", 1f, haseeb.snapshot.bodyAlpha, 0.001f)

            // Advance to 10.8s elapsed -> actively fading out
            repeat(26) {
                haseeb.onTick(0.05f, playerSpot, isPlayerHidden = false, isPlayerCrouching = false) {}
            }
            assertTrue(
                "Body should be fading after 10s on $diff (alpha=${haseeb.snapshot.bodyAlpha})",
                haseeb.snapshot.bodyAlpha in 0.05f..0.95f
            )

            // Advance to the exact respawn tick -> respawns silently away from player
            val remainingTicks = ((haseeb.snapshot.goneRemainingSec + 0.5f) / 0.05f).toInt()
            for (t in 0 until remainingTicks) {
                haseeb.onTick(0.05f, playerSpot, isPlayerHidden = false, isPlayerCrouching = false) {}
                if (!haseeb.snapshot.isRagdollDead) break
            }
            assertFalse("Haseeb must respawn after gone duration on $diff", haseeb.snapshot.isRagdollDead)
            assertEquals(HaseebAiState.PATROL, haseeb.snapshot.aiState)
            assertEquals(1f, haseeb.snapshot.bodyAlpha, 0.001f)
            assertEquals(0f, haseeb.snapshot.goneRemainingSec, 0.001f)
            assertEquals("Respawn must NOT display any alert message on $diff", null, haseeb.snapshot.alertLabel)
            val respawnDist = haseeb.snapshot.position.horizontalDistTo(playerSpot)
            assertTrue(
                "Respawn should be away from player on $diff (dist=$respawnDist, pos=${haseeb.snapshot.position})",
                respawnDist >= 6.0f || kotlin.math.abs(haseeb.snapshot.position.y - playerSpot.y) >= 2.0f
            )

            // Ensure engine toast clears after duration
            repeat(100) {
                engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
            }
            assertEquals("No toast message should remain at/after respawn on $diff", null, engine.toastMessage)
            audio.release()
        }
    }

    @Test
    fun day5BalconyThrowCutsceneRunsFullSequenceAndFiresGameOver() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false)

        // Move straight to Day 5 using a save snapshot so catch triggers balcony cutscene
        val snap = engine.exportRunSnapshot().copy(currentDay = 5)
        engine.restoreFromRunSnapshot(snap)

        var balconyStarted = false
        var gameOverFired = false
        val beginBalcony = engine.javaClass.getDeclaredMethod("beginBalconyCutscene", Function0::class.java)
        beginBalcony.isAccessible = true
        val startCb: () -> Unit = { balconyStarted = true }
        beginBalcony.invoke(engine, startCb)
        assertTrue("Day 5 catch must start balcony throw cutscene", balconyStarted)
        assertTrue("Engine must enter isBalconyCutscene", engine.isBalconyCutscene)
        assertEquals(
            "Begging subtitle must show exact YOU: prefix",
            "YOU: haseeb don't do it, don't do it",
            engine.balconyCutsceneCaption
        )

        var sawRightHeadTiltAndBlood = false
        var sawHaseebWalkBackInside = false
        var maxBloodProgress = 0f
        var sawBlackFadeBeforeEnd = false

        for (i in 0 until 340) {
            engine.step(
                0.05f,
                onDayResetCollapse = {},
                onBalconyCutsceneStarted = {},
                onGameOver = { gameOverFired = true },
                onEscaped = {}
            )
            if (engine.balconyBloodProgress > maxBloodProgress) {
                maxBloodProgress = engine.balconyBloodProgress
            }
            if (engine.cameraRollDeg > 45f && engine.balconyBloodProgress > 0.25f) {
                sawRightHeadTiltAndBlood = true
                val distToBlood = engine.balconyBloodCenter.horizontalDistTo(engine.playerPos)
                assertTrue(
                    "Blood must pool directly underneath the player (dist=$distToBlood)",
                    distToBlood <= 0.25f
                )
            }
            val hs = engine.haseebSnapshot
            if (hs.aiState == HaseebAiState.BALCONY_THROW && hs.yawDeg > 170f && hs.position.z < 11.0f) {
                sawHaseebWalkBackInside = true
            }
            if (!gameOverFired && engine.balconyFadeToBlackAlpha > 0.5f) {
                sawBlackFadeBeforeEnd = true
            }
            if (gameOverFired) break
        }

        assertTrue("Player head must tilt right while blood pools", sawRightHeadTiltAndBlood)
        assertTrue("Blood pool must fully expand (max=$maxBloodProgress)", maxBloodProgress >= 0.99f)
        assertTrue("Haseeb must turn around and walk back inside after looking down", sawHaseebWalkBackInside)
        assertTrue("Vision must fade to black before Game Over triggers", sawBlackFadeBeforeEnd)
        assertTrue("onGameOver must fire cleanly at end of balcony cutscene", gameOverFired)
        assertFalse("isBalconyCutscene must be cleared after Game Over", engine.isBalconyCutscene)
        assertEquals("Fade alpha must finish at pure black", 1.0f, engine.balconyFadeToBlackAlpha, 0.001f)
        audio.release()
    }

    @Test
    fun modMenuEventTriggersWorkCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false)

        // Skip to Day 5
        engine.modSkipToDay(5)
        assertEquals(5, engine.currentDay)

        // Trigger Haseeb placing a bear trap
        assertTrue(engine.modTriggerHaseebTrap())
        assertEquals(HaseebAiState.PLACING_TRAP, engine.haseebSnapshot.aiState)

        // Trigger balcony throw immediately
        var started = false
        engine.modTriggerBalconyThrow { started = true }
        assertTrue(started)
        assertTrue(engine.isBalconyCutscene)

        audio.release()
    }

    @Test
    fun masterBedroomTvAndHaseebsTapeSequence() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false)

        // Verify tape always spawns on the Master Bedroom table with the exact requested name
        val tape = engine.world.items.firstOrNull { it.id == "item_haseebs_tape" }
        assertNotNull("TAPE\"haseeb's background\" VHS tape must always spawn", tape)
        assertEquals(ItemType.VHS_TAPE, tape!!.type)
        assertEquals("TAPE\"haseeb's background\"", tape.type.displayName)
        assertEquals(null, tape.containerId)
        assertEquals(3.762f, tape.position.y, 0.05f)

        // Stand in front of the Master Bedroom CRT TV after waking up and aim directly at its center
        repeat(60) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        val tvBox = engine.world.masterTv.interactBox
        val tvCenter = Vec3(
            (tvBox.minX + tvBox.maxX) * 0.5f,
            (tvBox.minY + tvBox.maxY) * 0.5f,
            (tvBox.minZ + tvBox.maxZ) * 0.5f
        )
        engine.modTeleportTo(Vec3(tvCenter.x + 1.65f, 3.0f, tvCenter.z), targetYawDeg = 90f)
        val eye = engine.getEyePosition()
        val horizDist = kotlin.math.hypot((tvCenter.x - eye.x).toDouble(), (tvCenter.z - eye.z).toDouble())
        val desiredPitch = Math.toDegrees(kotlin.math.atan2((tvCenter.y - eye.y).toDouble(), horizDist)).toFloat()
        val currentPitch = Math.toDegrees(kotlin.math.asin(engine.getLookDirection().y.toDouble().coerceIn(-1.0, 1.0))).toFloat()
        engine.addLookDelta(0f, (currentPitch - desiredPitch) / 0.22f, 1.0f)
        engine.step(0.02f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})

        // Tapping TV without the tape says "No tape found" and stays idle
        assertTrue(engine.interact())
        assertEquals("No tape found", engine.toastMessage)
        assertEquals(TvPlaybackState.IDLE, engine.tvPlaybackState)

        // Holding the tape and interacting consumes it and begins static noise
        engine.modSpawnItem(ItemType.VHS_TAPE, equipInHand = true)
        assertTrue(engine.interact())
        assertEquals(null, engine.heldItem)
        assertEquals(TvPlaybackState.STATIC_NOISE, engine.tvPlaybackState)
        assertTrue(engine.isTvSequenceBlockingGame)

        // Advance through static noise -> fade to black -> playing video
        var sawFadingToVideo = false
        for (i in 0 until 80) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
            if (engine.tvPlaybackState == TvPlaybackState.FADING_TO_VIDEO) sawFadingToVideo = true
            if (engine.tvPlaybackState == TvPlaybackState.PLAYING_VIDEO) break
        }
        assertTrue("TV must fade to black before playing video", sawFadingToVideo)
        assertEquals(TvPlaybackState.PLAYING_VIDEO, engine.tvPlaybackState)
        assertEquals(1.0f, engine.tvFadeToBlackAlpha, 0.001f)

        // Game must be completely paused while video plays (no movement, no elapsed time change)
        val frozenPos = engine.playerPos
        val frozenTime = engine.elapsedTimeSec
        engine.moveInputX = 1f
        engine.moveInputY = 1f
        repeat(20) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }
        assertEquals(frozenPos, engine.playerPos)
        assertEquals(frozenTime, engine.elapsedTimeSec, 0.0001f)
        assertFalse("Interactions must be ignored during playback", engine.interact())

        // End video -> fade back in -> blast starts on intact screen -> cracks/destroys mid-blast -> permanently destroyed
        engine.onTvVideoFinished()
        assertEquals(TvPlaybackState.FADING_FROM_VIDEO, engine.tvPlaybackState)
        assertFalse("TV must NOT appear destroyed/cracked before the blast", engine.tvDestroyed)
        var sawBlasting = false
        var sawIntactOpeningBlast = false
        var sawCameraShake = false
        for (i in 0 until 100) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
            if (engine.tvPlaybackState == TvPlaybackState.FADING_FROM_VIDEO) {
                assertFalse("TV must stay intact during fade back from video", engine.tvDestroyed)
            }
            if (engine.tvPlaybackState == TvPlaybackState.BLASTING) {
                sawBlasting = true
                if (engine.tvBlastProgress < 0.18f && !engine.tvDestroyed) {
                    sawIntactOpeningBlast = true
                }
                if (kotlin.math.abs(engine.cameraShakeRollDeg) > 0.05f ||
                    kotlin.math.abs(engine.cameraShakePitchDeg) > 0.05f
                ) {
                    sawCameraShake = true
                }
            }
            if (engine.tvPlaybackState == TvPlaybackState.DESTROYED) break
        }
        assertTrue("Tape must blast smoothly after fading back in", sawBlasting)
        assertTrue("Blast must erupt before the TV cracks/destroys", sawIntactOpeningBlast)
        assertTrue("Blast must trigger realistic camera shake near the TV", sawCameraShake)
        assertEquals(TvPlaybackState.DESTROYED, engine.tvPlaybackState)
        assertTrue(engine.tvDestroyed)
        assertEquals(0f, engine.tvFadeToBlackAlpha, 0.001f)
        assertEquals(0f, engine.cameraShakeYawDeg, 0.001f)
        assertEquals(0f, engine.cameraShakePitchDeg, 0.001f)
        assertEquals(0f, engine.cameraShakeRollDeg, 0.001f)

        // TV cannot be used again in the same game
        engine.modSpawnItem(ItemType.VHS_TAPE, equipInHand = true)
        engine.step(0.02f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        engine.interact()
        assertEquals(TvPlaybackState.DESTROYED, engine.tvPlaybackState)

        // Destroyed TV state persists across save snapshot export/restore
        val snap = engine.exportRunSnapshot()
        assertTrue(snap.tvDestroyed)
        val restoredEngine = HouseEngine(audio, HaseebAiController(audio))
        restoredEngine.restoreFromRunSnapshot(snap)
        assertTrue(restoredEngine.tvDestroyed)
        assertEquals(TvPlaybackState.DESTROYED, restoredEngine.tvPlaybackState)

        audio.release()
    }
}

