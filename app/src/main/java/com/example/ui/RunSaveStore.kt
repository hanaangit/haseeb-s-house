package com.example.ui

import android.content.Context
import com.example.game.hooks.HaseebAiState
import com.example.game.model.BackyardGateLocks
import com.example.game.model.BearTrapTarget
import com.example.game.model.DifficultyLevel
import com.example.game.model.FrontExitLocks
import com.example.game.model.ItemType
import com.example.game.model.PlayerMode
import com.example.game.model.Vec3
import com.example.game.world.HouseLayoutBuilder
import com.example.game.world.SavedDoorState
import com.example.game.world.SavedDrawerState
import com.example.game.world.SavedItemState
import com.example.game.world.SavedLightSwitchState
import com.example.game.world.SavedRunSnapshot
import com.example.game.world.SavedTrapState
import org.json.JSONArray
import org.json.JSONObject

class RunSaveStore(context: Context) {

    private val prefs = context.getSharedPreferences("haseeb_saved_run_v1", Context.MODE_PRIVATE)

    fun save(snapshot: SavedRunSnapshot) {
        val root = JSONObject().apply {
            put("version", 1)
            put("seed", snapshot.seed)
            put("difficulty", snapshot.difficulty.name)
            put("darkMode", snapshot.darkMode)
            put("currentDay", snapshot.currentDay)
            put("elapsedTimeSec", snapshot.elapsedTimeSec.toDouble())
            put("doorsOpenedCount", snapshot.doorsOpenedCount)
            put("drawersSearchedCount", snapshot.drawersSearchedCount)
            put("playerPos", snapshot.playerPos.toJson())
            put("yawDeg", snapshot.yawDeg.toDouble())
            put("pitchDeg", snapshot.pitchDeg.toDouble())
            put("playerMode", snapshot.playerMode.name)
            put("isFlashlightOn", snapshot.isFlashlightOn)
            put("heldItem", snapshot.heldItem?.name ?: JSONObject.NULL)
            put("heldItemCharges", snapshot.heldItemCharges)
            put("taserCooldownSec", snapshot.taserCooldownSec.toDouble())
            put("frontLocks", JSONObject().apply {
                put("padlock", snapshot.frontLocks.padlockUnlocked)
                put("plank", snapshot.frontLocks.plankRemoved)
                put("power", snapshot.frontLocks.powerRestored)
                put("wire", snapshot.frontLocks.alarmWireCut)
            })
            put("backyardLocks", JSONObject().apply {
                put("wrench", snapshot.backyardLocks.wrenchUnbolted)
                put("gateKey", snapshot.backyardLocks.gateKeyUnlocked)
            })
            put("wellCranked", snapshot.wellCranked)
            put("doors", JSONArray().apply {
                snapshot.doors.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id)
                        put("isOpen", d.isOpen)
                        put("isUnlocked", d.isUnlocked)
                        put("yaw", d.currentYawDeg.toDouble())
                    })
                }
            })
            put("cabinets", JSONArray().apply {
                snapshot.cabinets.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("isOpen", c.isOpen)
                        put("isUnlocked", c.isUnlocked)
                        put("yaw", c.currentYawDeg.toDouble())
                    })
                }
            })
            put("drawers", JSONArray().apply {
                snapshot.drawers.forEach { dr ->
                    put(JSONObject().apply {
                        put("id", dr.id)
                        put("isOpen", dr.isOpen)
                        put("slide", dr.currentSlide.toDouble())
                    })
                }
            })
            put("items", JSONArray().apply {
                snapshot.items.forEach { it ->
                    put(JSONObject().apply {
                        put("id", it.id)
                        put("type", it.type.name)
                        put("pos", it.position.toJson())
                        put("collected", it.isCollected)
                        put("containerId", it.containerId ?: JSONObject.NULL)
                        put("charges", it.chargesRemaining)
                        put("restYaw", it.restYawDeg.toDouble())
                        put("restPitch", it.restPitchDeg.toDouble())
                        put("restRoll", it.restRollDeg.toDouble())
                    })
                }
            })
            put("bearTraps", JSONArray().apply {
                snapshot.bearTraps.forEach { tr ->
                    put(JSONObject().apply {
                        put("id", tr.id)
                        put("pos", tr.pos.toJson())
                        put("triggered", tr.isTriggered)
                        put("rearm", tr.rearmCooldown.toDouble())
                        put("target", tr.trappedTarget.name)
                    })
                }
            })
            put("knockedPropIds", JSONArray().apply {
                snapshot.knockedPropIds.forEach { put(it) }
            })
            put("lightSwitches", JSONArray().apply {
                snapshot.lightSwitches.forEach { sw ->
                    put(JSONObject().apply {
                        put("id", sw.id)
                        put("isOn", sw.isOn)
                    })
                }
            })
            put("haseebPos", snapshot.haseebPos.toJson())
            put("haseebYawDeg", snapshot.haseebYawDeg.toDouble())
            put("haseebState", snapshot.haseebState.name)
            put("haseebStunRemainingSec", snapshot.haseebStunRemainingSec.toDouble())
        }

        val (roomName, _) = HouseLayoutBuilder.getRoomAndFloorName(snapshot.playerPos)
        val summary = buildString {
            append("Day ${snapshot.currentDay} • ${snapshot.difficulty.label} • $roomName • ")
            append("Front ${snapshot.frontLocks.unlockedCount}/4 • Gate ${snapshot.backyardLocks.unlockedCount}/2")
        }

        prefs.edit()
            .putString(KEY_SNAPSHOT_JSON, root.toString())
            .putString(KEY_SUMMARY, summary)
            .apply()
    }

    fun load(): SavedRunSnapshot? {
        val raw = prefs.getString(KEY_SNAPSHOT_JSON, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val difficulty = DifficultyLevel.valueOf(root.getString("difficulty"))
            val playerMode = PlayerMode.valueOf(root.getString("playerMode"))
            val heldItemName = if (root.isNull("heldItem")) null else root.optString("heldItem", "")
            val heldItem = heldItemName?.takeIf { it.isNotEmpty() }?.let { ItemType.valueOf(it) }

            val flObj = root.getJSONObject("frontLocks")
            val frontLocks = FrontExitLocks(
                padlockUnlocked = flObj.getBoolean("padlock"),
                plankRemoved = flObj.getBoolean("plank"),
                powerRestored = flObj.getBoolean("power"),
                alarmWireCut = flObj.getBoolean("wire")
            )
            val blObj = root.getJSONObject("backyardLocks")
            val backyardLocks = BackyardGateLocks(
                wrenchUnbolted = blObj.getBoolean("wrench"),
                gateKeyUnlocked = blObj.getBoolean("gateKey")
            )

            val doors = buildList {
                val arr = root.getJSONArray("doors")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        SavedDoorState(
                            id = o.getString("id"),
                            isOpen = o.getBoolean("isOpen"),
                            isUnlocked = o.getBoolean("isUnlocked"),
                            currentYawDeg = o.getDouble("yaw").toFloat()
                        )
                    )
                }
            }

            val cabinets = buildList {
                val arr = root.getJSONArray("cabinets")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        SavedDoorState(
                            id = o.getString("id"),
                            isOpen = o.getBoolean("isOpen"),
                            isUnlocked = o.getBoolean("isUnlocked"),
                            currentYawDeg = o.getDouble("yaw").toFloat()
                        )
                    )
                }
            }

            val drawers = buildList {
                val arr = root.getJSONArray("drawers")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        SavedDrawerState(
                            id = o.getString("id"),
                            isOpen = o.getBoolean("isOpen"),
                            currentSlide = o.getDouble("slide").toFloat()
                        )
                    )
                }
            }

            val items = buildList {
                val arr = root.getJSONArray("items")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val cid = if (o.isNull("containerId")) null else o.optString("containerId", "").takeIf { it.isNotEmpty() }
                    add(
                        SavedItemState(
                            id = o.getString("id"),
                            type = ItemType.valueOf(o.getString("type")),
                            position = o.getJSONObject("pos").toVec3(),
                            isCollected = o.getBoolean("collected"),
                            containerId = cid,
                            chargesRemaining = o.getInt("charges"),
                            restYawDeg = o.optDouble("restYaw", 0.0).toFloat(),
                            restPitchDeg = o.optDouble("restPitch", 0.0).toFloat(),
                            restRollDeg = o.optDouble("restRoll", 0.0).toFloat()
                        )
                    )
                }
            }

            val traps = buildList {
                val arr = root.getJSONArray("bearTraps")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        SavedTrapState(
                            id = o.getString("id"),
                            pos = o.getJSONObject("pos").toVec3(),
                            isTriggered = o.getBoolean("triggered"),
                            rearmCooldown = o.getDouble("rearm").toFloat(),
                            trappedTarget = BearTrapTarget.valueOf(o.getString("target"))
                        )
                    )
                }
            }

            val knockedIds = buildList {
                val arr = root.getJSONArray("knockedPropIds")
                for (i in 0 until arr.length()) {
                    add(arr.getString(i))
                }
            }

            val switchStates = buildList {
                val arr = root.optJSONArray("lightSwitches")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            SavedLightSwitchState(
                                id = o.getString("id"),
                                isOn = o.optBoolean("isOn", true)
                            )
                        )
                    }
                }
            }

            SavedRunSnapshot(
                seed = root.getLong("seed"),
                difficulty = difficulty,
                darkMode = root.getBoolean("darkMode"),
                currentDay = root.getInt("currentDay"),
                elapsedTimeSec = root.getDouble("elapsedTimeSec").toFloat(),
                doorsOpenedCount = root.getInt("doorsOpenedCount"),
                drawersSearchedCount = root.getInt("drawersSearchedCount"),
                playerPos = root.getJSONObject("playerPos").toVec3(),
                yawDeg = root.getDouble("yawDeg").toFloat(),
                pitchDeg = root.getDouble("pitchDeg").toFloat(),
                playerMode = playerMode,
                isFlashlightOn = root.getBoolean("isFlashlightOn"),
                heldItem = heldItem,
                heldItemCharges = root.getInt("heldItemCharges"),
                taserCooldownSec = root.getDouble("taserCooldownSec").toFloat(),
                frontLocks = frontLocks,
                backyardLocks = backyardLocks,
                wellCranked = root.getBoolean("wellCranked"),
                doors = doors,
                cabinets = cabinets,
                drawers = drawers,
                items = items,
                bearTraps = traps,
                knockedPropIds = knockedIds,
                lightSwitches = switchStates,
                haseebPos = root.getJSONObject("haseebPos").toVec3(),
                haseebYawDeg = root.getDouble("haseebYawDeg").toFloat(),
                haseebState = HaseebAiState.valueOf(root.getString("haseebState")),
                haseebStunRemainingSec = root.getDouble("haseebStunRemainingSec").toFloat()
            )
        }.getOrNull()
    }

    fun summaryLabel(): String? {
        if (!prefs.contains(KEY_SNAPSHOT_JSON)) return null
        return prefs.getString(KEY_SUMMARY, null)
    }

    fun clear() {
        prefs.edit()
            .remove(KEY_SNAPSHOT_JSON)
            .remove(KEY_SUMMARY)
            .apply()
    }

    private fun Vec3.toJson(): JSONObject = JSONObject().apply {
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("z", z.toDouble())
    }

    private fun JSONObject.toVec3(): Vec3 = Vec3(
        getDouble("x").toFloat(),
        getDouble("y").toFloat(),
        getDouble("z").toFloat()
    )

    private companion object {
        const val KEY_SNAPSHOT_JSON = "snapshot_json"
        const val KEY_SUMMARY = "summary_label"
    }
}
