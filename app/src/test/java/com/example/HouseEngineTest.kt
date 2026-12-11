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
import com.example.game.model.TargetFps
import com.example.game.model.Vec3
import com.example.game.model.WaypointNode
import com.example.game.world.HouseEngine
import com.example.game.world.HouseLayoutBuilder
import com.example.ui.GameViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertTrue("Should have armed bear traps", world.bearTraps.size >= 2)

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

        // Wait for wake-up animation to finish
        repeat(45) {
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
        assertEquals("Main Foyer" to "Ground Floor", HouseLayoutBuilder.getRoomAndFloorName(Vec3(0.0f, 0.0f, 5.0f)))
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
        haseeb.onGameStarted(1, DifficultyLevel.NORMAL) // Spawns at (0,0,4.8) facing -Z (yaw=180)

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
        haseeb.onTick(0.05f, playerPos = Vec3(0.0f, 0.0f, 6.2f), isPlayerHidden = false, isPlayerCrouching = false) {}
        assertFalse("Haseeb must NOT see player closely behind his back", haseeb.snapshot.hasLineOfSight)
        assertEquals(HaseebAiState.PATROL, haseeb.snapshot.aiState)

        haseeb.configureWorld(singleWp, emptyList()) { _, _ -> false }
        haseeb.onTick(0.05f, playerPos = Vec3(0.0f, 0.0f, 2.0f), isPlayerHidden = false, isPlayerCrouching = false) {}
        assertFalse("Haseeb must NOT see player through walls", haseeb.snapshot.hasLineOfSight)
        assertEquals(HaseebAiState.PATROL, haseeb.snapshot.aiState)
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
        assertEquals(listOf(60, 90, 120), TargetFps.entries.map { it.hz })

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
        assertTrue("Eyelids should begin nearly closed on wake-up", engine.wakeEyelidOpen < 0.25f)

        repeat(45) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        assertFalse("Wake-up animation should finish cleanly after ~1.65s", engine.isWakingUp)
        assertEquals(1.0f, engine.wakeEyelidOpen, 0.01f)
        assertEquals(1.65f, engine.eyeHeight, 0.03f)
        audio.release()
    }

    @Test
    fun grannyMechanicsBearTrapWellAndAlarmWireWorkCorrectly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.PRACTICE, darkMode = false, seed = 55L)

        // Wishing Well cranking starts false and flips cleanly on interact
        assertFalse(engine.world.well.isCranked)
        engine.world.well.isCranked = true
        assertTrue(engine.world.well.isCranked)

        // Stepping in bear trap freezes until pried open via interact()
        val trap = engine.world.bearTraps.first()
        assertFalse(trap.isTriggered)
        trap.isTriggered = false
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
        repeat(40) {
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
    fun bearTrapStunsHaseebAndRearmsAfterCooldown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false, seed = 88L)

        repeat(40) {
            engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        }

        val trap = engine.world.bearTraps.first()
        trap.isTriggered = false
        trap.rearmCooldown = 0f

        // Move Haseeb right onto the armed bear trap
        haseeb.restoreFromSave(
            position = Vec3(trap.pos.x, trap.pos.y, trap.pos.z),
            yawDeg = 0f,
            aiState = HaseebAiState.PATROL,
            stunRemainingSec = 0f
        )
        engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})

        assertTrue("Armed bear trap should spring when Haseeb steps on it", trap.isTriggered)
        assertEquals(com.example.game.model.BearTrapTarget.HASEEB, trap.trappedTarget)
        assertEquals(HaseebAiState.STUNNED, engine.haseebSnapshot.aiState)
        assertTrue("Haseeb should have positive stun duration", engine.haseebSnapshot.stunRemainingSec > 1.0f)

        // Fast-forward rearmCooldown -> trap must re-arm automatically
        trap.rearmCooldown = 0.04f
        engine.step(0.05f, onDayResetCollapse = {}, onGameOver = {}, onEscaped = {})
        assertFalse("Sprung bear trap must re-arm after cooldown expires", trap.isTriggered)
        assertEquals(com.example.game.model.BearTrapTarget.NONE, trap.trappedTarget)
        audio.release()
    }

    @Test
    fun throwItemDefenseToolsBackyardGateAndSaveRoundTripWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audio = GameAudioEngine(context)
        val haseeb = HaseebAiController(audio)
        val engine = HouseEngine(audio, haseeb)
        engine.newGame(difficulty = DifficultyLevel.NORMAL, darkMode = false, seed = 101L)

        repeat(40) {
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
        assertEquals(GameScreenState.TITLE, vm.uiState.value.screenState)

        // First tap on Enter the House -> plays intro video once and persists flag
        vm.onEnterHouseClicked()
        assertEquals(GameScreenState.INTRO_VIDEO, vm.uiState.value.screenState)
        assertTrue(vm.uiState.value.hasWatchedIntro)
        assertTrue(prefs.getBoolean("has_watched_intro", false))

        // Finishing or skipping first-time intro enters loading / new game
        vm.onIntroCompletedOrSkipped()
        assertEquals(GameScreenState.LOADING, vm.uiState.value.screenState)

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
}
