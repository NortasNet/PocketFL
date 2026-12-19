package com.pocketfl.daw.data

import com.pocketfl.daw.model.AutomationLane
import com.pocketfl.daw.model.ChannelModel
import com.pocketfl.daw.model.DawConstants
import com.pocketfl.daw.model.DawProject
import com.pocketfl.daw.model.FxSlotModel
import com.pocketfl.daw.model.MidiNote
import com.pocketfl.daw.model.MixerTrackModel
import com.pocketfl.daw.model.PatternModel
import com.pocketfl.daw.model.PlaylistClip
import com.pocketfl.daw.model.PluginCatalog
import org.json.JSONArray
import org.json.JSONObject

object ProjectSerializer {

    fun toJsonString(project: DawProject): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("id", project.id)
        root.put("name", project.name)
        root.put("bpm", project.bpm.toDouble())
        root.put("swing", project.swing.toDouble())
        root.put("activePatternId", project.activePatternId)

        val channelsArr = JSONArray()
        for (ch in project.channels) {
            val obj = JSONObject()
            obj.put("id", ch.id)
            obj.put("name", ch.name)
            obj.put("colorHex", ch.colorHex)
            obj.put("pluginId", ch.pluginId)
            obj.put("mixerTrack", ch.mixerTrack)
            obj.put("volume", ch.volume.toDouble())
            obj.put("pan", ch.pan.toDouble())
            obj.put("muted", ch.muted)
            obj.put("solo", ch.solo)
            obj.put("builtInDrumIndex", ch.builtInDrumIndex)
            if (ch.customSampleFile != null) obj.put("customSampleFile", ch.customSampleFile)
            if (ch.sf2File != null) obj.put("sf2File", ch.sf2File)
            obj.put("sf2PresetIndex", ch.sf2PresetIndex)
            val paramsObj = JSONObject()
            for ((k, v) in ch.params) paramsObj.put(k.toString(), v.toDouble())
            obj.put("params", paramsObj)
            channelsArr.put(obj)
        }
        root.put("channels", channelsArr)

        val patternsArr = JSONArray()
        for (pat in project.patterns) {
            val pObj = JSONObject()
            pObj.put("id", pat.id)
            pObj.put("name", pat.name)
            pObj.put("colorHex", pat.colorHex)
            pObj.put("lengthSteps", pat.lengthSteps)
            val notesByCh = JSONObject()
            for ((chId, notes) in pat.notesByChannel) {
                val nArr = JSONArray()
                for (n in notes) {
                    val nObj = JSONObject()
                    nObj.put("id", n.id)
                    nObj.put("pitch", n.pitch)
                    nObj.put("startTick", n.startTick)
                    nObj.put("durationTicks", n.durationTicks)
                    nObj.put("velocity", n.velocity.toDouble())
                    nArr.put(nObj)
                }
                notesByCh.put(chId.toString(), nArr)
            }
            pObj.put("notesByChannel", notesByCh)
            val autoArr = JSONArray()
            for (lane in pat.automationLanes) {
                val aObj = JSONObject()
                aObj.put("channelId", lane.channelId)
                aObj.put("targetParamId", lane.targetParamId)
                val vArr = JSONArray()
                for (v in lane.values) vArr.put(v.toDouble())
                aObj.put("values", vArr)
                autoArr.put(aObj)
            }
            pObj.put("automationLanes", autoArr)
            patternsArr.put(pObj)
        }
        root.put("patterns", patternsArr)

        val clipsArr = JSONArray()
        for (clip in project.playlistClips) {
            val cObj = JSONObject()
            cObj.put("id", clip.id)
            cObj.put("trackIndex", clip.trackIndex)
            cObj.put("patternId", clip.patternId)
            cObj.put("startBar", clip.startBar)
            cObj.put("lengthBars", clip.lengthBars)
            clipsArr.put(cObj)
        }
        root.put("playlistClips", clipsArr)

        val mixerArr = JSONArray()
        for (tr in project.mixerTracks) {
            val mObj = JSONObject()
            mObj.put("index", tr.index)
            mObj.put("name", tr.name)
            mObj.put("volume", tr.volume.toDouble())
            mObj.put("pan", tr.pan.toDouble())
            mObj.put("stereoWidth", tr.stereoWidth.toDouble())
            mObj.put("muted", tr.muted)
            mObj.put("solo", tr.solo)
            val fxArr = JSONArray()
            for (slot in tr.fxSlots) {
                if (slot != null) {
                    val fObj = JSONObject()
                    fObj.put("slotIndex", slot.slotIndex)
                    fObj.put("pluginId", slot.pluginId)
                    fObj.put("bypassed", slot.bypassed)
                    val pObj = JSONObject()
                    for ((k, v) in slot.params) pObj.put(k.toString(), v.toDouble())
                    fObj.put("params", pObj)
                    fxArr.put(fObj)
                }
            }
            mObj.put("fxSlots", fxArr)
            mixerArr.put(mObj)
        }
        root.put("mixerTracks", mixerArr)

        return root.toString(2)
    }

    fun fromJsonString(json: String): DawProject {
        val root = JSONObject(json)
        val id = root.optString("id", "proj_${System.currentTimeMillis()}")
        val name = root.optString("name", "Untitled Project")
        val bpm = root.optDouble("bpm", 128.0).toFloat()
        val swing = root.optDouble("swing", 0.0).toFloat()
        val activePatternId = root.optInt("activePatternId", 1)

        val channels = mutableListOf<ChannelModel>()
        val chArr = root.optJSONArray("channels") ?: JSONArray()
        for (i in 0 until chArr.length()) {
            val o = chArr.getJSONObject(i)
            val pluginId = o.getString("pluginId")
            val defaults = PluginCatalog.findById(pluginId)?.defaultParamMap()?.toMutableMap() ?: mutableMapOf()
            val pObj = o.optJSONObject("params")
            if (pObj != null) {
                val keys = pObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    k.toIntOrNull()?.let { defaults[it] = pObj.getDouble(k).toFloat() }
                }
            }
            channels.add(
                ChannelModel(
                    id = o.getInt("id"),
                    name = o.getString("name"),
                    colorHex = o.optLong("colorHex", 0xFFFF7A1A),
                    pluginId = pluginId,
                    mixerTrack = o.optInt("mixerTrack", 1),
                    volume = o.optDouble("volume", 0.85).toFloat(),
                    pan = o.optDouble("pan", 0.0).toFloat(),
                    muted = o.optBoolean("muted", false),
                    solo = o.optBoolean("solo", false),
                    params = defaults,
                    builtInDrumIndex = o.optInt("builtInDrumIndex", 0),
                    customSampleFile = if (o.has("customSampleFile") && !o.isNull("customSampleFile")) o.getString("customSampleFile") else null,
                    sf2File = if (o.has("sf2File") && !o.isNull("sf2File")) o.getString("sf2File") else null,
                    sf2PresetIndex = o.optInt("sf2PresetIndex", 0)
                )
            )
        }

        val patterns = mutableListOf<PatternModel>()
        val pArr = root.optJSONArray("patterns") ?: JSONArray()
        for (i in 0 until pArr.length()) {
            val o = pArr.getJSONObject(i)
            val notesMap = mutableMapOf<Int, List<MidiNote>>()
            val nbObj = o.optJSONObject("notesByChannel")
            if (nbObj != null) {
                val keys = nbObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val chId = k.toIntOrNull() ?: continue
                    val arr = nbObj.getJSONArray(k)
                    val list = mutableListOf<MidiNote>()
                    for (j in 0 until arr.length()) {
                        val n = arr.getJSONObject(j)
                        list.add(
                            MidiNote(
                                id = n.getLong("id"),
                                pitch = n.getInt("pitch"),
                                startTick = n.getInt("startTick"),
                                durationTicks = n.optInt("durationTicks", DawConstants.TICKS_PER_STEP),
                                velocity = n.optDouble("velocity", 0.85).toFloat()
                            )
                        )
                    }
                    notesMap[chId] = list
                }
            }
            val autoLanes = mutableListOf<AutomationLane>()
            val aArr = o.optJSONArray("automationLanes")
            if (aArr != null) {
                for (j in 0 until aArr.length()) {
                    val ao = aArr.getJSONObject(j)
                    val vArr = ao.optJSONArray("values") ?: JSONArray()
                    val vals = List(vArr.length()) { k -> vArr.getDouble(k).toFloat() }
                    autoLanes.add(
                        AutomationLane(
                            channelId = ao.getInt("channelId"),
                            targetParamId = ao.getInt("targetParamId"),
                            values = vals
                        )
                    )
                }
            }
            patterns.add(
                PatternModel(
                    id = o.getInt("id"),
                    name = o.getString("name"),
                    colorHex = o.optLong("colorHex", 0xFFFF7A1A),
                    lengthSteps = o.optInt("lengthSteps", 16),
                    notesByChannel = notesMap,
                    automationLanes = autoLanes
                )
            )
        }

        val clips = mutableListOf<PlaylistClip>()
        val cArr = root.optJSONArray("playlistClips") ?: JSONArray()
        for (i in 0 until cArr.length()) {
            val o = cArr.getJSONObject(i)
            clips.add(
                PlaylistClip(
                    id = o.getLong("id"),
                    trackIndex = o.getInt("trackIndex"),
                    patternId = o.getInt("patternId"),
                    startBar = o.getInt("startBar"),
                    lengthBars = o.optInt("lengthBars", 1)
                )
            )
        }

        val mixerTracks = MutableList(DawConstants.NUM_MIXER_TRACKS) { idx ->
            MixerTrackModel(index = idx, name = if (idx == 0) "Master" else "Insert $idx")
        }
        val mArr = root.optJSONArray("mixerTracks") ?: JSONArray()
        for (i in 0 until mArr.length()) {
            val o = mArr.getJSONObject(i)
            val idx = o.getInt("index")
            if (idx !in 0 until DawConstants.NUM_MIXER_TRACKS) continue
            val slots = MutableList<FxSlotModel?>(DawConstants.MAX_FX_SLOTS) { null }
            val fArr = o.optJSONArray("fxSlots") ?: JSONArray()
            for (j in 0 until fArr.length()) {
                val f = fArr.getJSONObject(j)
                val sIdx = f.getInt("slotIndex")
                if (sIdx !in 0 until DawConstants.MAX_FX_SLOTS) continue
                val fPluginId = f.getString("pluginId")
                val fDefaults = PluginCatalog.findById(fPluginId)?.defaultParamMap()?.toMutableMap() ?: mutableMapOf()
                val fpObj = f.optJSONObject("params")
                if (fpObj != null) {
                    val keys = fpObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        k.toIntOrNull()?.let { fDefaults[it] = fpObj.getDouble(k).toFloat() }
                    }
                }
                slots[sIdx] = FxSlotModel(
                    slotIndex = sIdx,
                    pluginId = fPluginId,
                    bypassed = f.optBoolean("bypassed", false),
                    params = fDefaults
                )
            }
            mixerTracks[idx] = MixerTrackModel(
                index = idx,
                name = o.optString("name", if (idx == 0) "Master" else "Insert $idx"),
                volume = o.optDouble("volume", 0.85).toFloat(),
                pan = o.optDouble("pan", 0.0).toFloat(),
                stereoWidth = o.optDouble("stereoWidth", 1.0).toFloat(),
                muted = o.optBoolean("muted", false),
                solo = o.optBoolean("solo", false),
                fxSlots = slots
            )
        }

        return DawProject(
            id = id,
            name = name,
            bpm = bpm,
            swing = swing,
            activePatternId = activePatternId,
            channels = channels,
            patterns = if (patterns.isEmpty()) listOf(PatternModel(1, "Pattern 1", 0xFFFF7A1A)) else patterns,
            playlistClips = clips,
            mixerTracks = mixerTracks
        )
    }
}
