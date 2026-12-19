package com.pocketfl.daw.data

import com.pocketfl.daw.model.DawConstants
import com.pocketfl.daw.model.MidiNote
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

data class ImportedSequenceData(
    val title: String,
    val bpm: Float?,
    val notes: List<MidiNote>,
    val lengthSteps: Int
)

object MidiAndFlpImporter {

    // Parses Standard MIDI Files (.mid, SMF Type 0 / Type 1)
    fun parseMidi(bytes: ByteArray, defaultTitle: String = "Imported MIDI"): ImportedSequenceData? {
        if (bytes.size < 14) return null
        if (String(bytes, 0, 4) != "MThd") return null

        fun u16BE(off: Int): Int = ((bytes[off].toInt() and 0xFF) shl 8) or (bytes[off + 1].toInt() and 0xFF)
        fun u32BE(off: Int): Int = ((bytes[off].toInt() and 0xFF) shl 24) or
            ((bytes[off + 1].toInt() and 0xFF) shl 16) or
            ((bytes[off + 2].toInt() and 0xFF) shl 8) or
            (bytes[off + 3].toInt() and 0xFF)

        val headerLen = u32BE(4)
        val division = u16BE(12)
        if (division <= 0 || (division and 0x8000) != 0) return null
        val ppqScale = DawConstants.PPQ.toDouble() / division.toDouble()

        var pos = 8 + headerLen
        var detectedBpm: Float? = null
        val collected = ArrayList<MidiNote>()
        var noteId = 50_000L

        while (pos + 8 <= bytes.size) {
            val tag = String(bytes, pos, 4)
            val chunkLen = u32BE(pos + 4)
            pos += 8
            val trackEnd = (pos + chunkLen).coerceAtMost(bytes.size)

            if (tag == "MTrk") {
                var p = pos
                var absTick = 0
                var runningStatus = 0
                val openNotes = HashMap<Int, Pair<Int, Float>>() // pitch -> (startTick, velocity)

                fun readVlq(): Int {
                    var v = 0
                    while (p < trackEnd) {
                        val b = bytes[p++].toInt() and 0xFF
                        v = (v shl 7) or (b and 0x7F)
                        if ((b and 0x80) == 0) break
                    }
                    return v
                }

                while (p < trackEnd) {
                    absTick += readVlq()
                    if (p >= trackEnd) break
                    var status = bytes[p].toInt() and 0xFF
                    if (status >= 0x80) {
                        p++
                        if (status < 0xF0) runningStatus = status
                    } else {
                        status = runningStatus
                    }

                    val cmd = status and 0xF0
                    when {
                        status == 0xFF -> {
                            if (p >= trackEnd) break
                            val metaType = bytes[p++].toInt() and 0xFF
                            val len = readVlq()
                            if (metaType == 0x51 && len == 3 && p + 3 <= trackEnd) {
                                val usPerQuarter = ((bytes[p].toInt() and 0xFF) shl 16) or
                                    ((bytes[p + 1].toInt() and 0xFF) shl 8) or
                                    (bytes[p + 2].toInt() and 0xFF)
                                if (usPerQuarter > 0) {
                                    detectedBpm = (60_000_000.0 / usPerQuarter).toFloat().coerceIn(40f, 240f)
                                }
                            }
                            p = (p + len).coerceAtMost(trackEnd)
                        }
                        status == 0xF0 || status == 0xF7 -> {
                            val len = readVlq()
                            p = (p + len).coerceAtMost(trackEnd)
                        }
                        cmd == 0x90 -> {
                            if (p + 2 > trackEnd) break
                            val pitch = bytes[p++].toInt() and 0x7F
                            val vel = bytes[p++].toInt() and 0x7F
                            val scaledTick = (absTick * ppqScale).roundToInt()
                            if (vel > 0) {
                                openNotes[pitch] = scaledTick to (vel / 127f).coerceIn(0.1f, 1f)
                            } else {
                                openNotes.remove(pitch)?.let { (st, v) ->
                                    collected.add(MidiNote(noteId++, pitch, st, max(12, scaledTick - st), v))
                                }
                            }
                        }
                        cmd == 0x80 -> {
                            if (p + 2 > trackEnd) break
                            val pitch = bytes[p++].toInt() and 0x7F
                            p++ // release velocity
                            val scaledTick = (absTick * ppqScale).roundToInt()
                            openNotes.remove(pitch)?.let { (st, v) ->
                                collected.add(MidiNote(noteId++, pitch, st, max(12, scaledTick - st), v))
                            }
                        }
                        cmd == 0xA0 || cmd == 0xB0 || cmd == 0xE0 -> p = (p + 2).coerceAtMost(trackEnd)
                        cmd == 0xC0 || cmd == 0xD0 -> p = (p + 1).coerceAtMost(trackEnd)
                        else -> break
                    }
                }
                // Close any lingering open notes
                for ((pitch, pair) in openNotes) {
                    collected.add(MidiNote(noteId++, pitch, pair.first, DawConstants.TICKS_PER_STEP, pair.second))
                }
            }
            pos = trackEnd
        }

        if (collected.isEmpty()) return null
        val maxTick = collected.maxOf { it.startTick + it.durationTicks }
        val bars = ceil(maxTick / DawConstants.TICKS_PER_BAR.toDouble()).toInt().coerceIn(1, 4)
        return ImportedSequenceData(
            title = defaultTitle,
            bpm = detectedBpm,
            notes = collected.filter { it.startTick < bars * DawConstants.TICKS_PER_BAR },
            lengthSteps = bars * 16
        )
    }

    // Parses FL Studio binary project files (.flp: FLhd + FLdt event stream)
    fun parseFlp(bytes: ByteArray, defaultTitle: String = "Imported FLP"): ImportedSequenceData? {
        if (bytes.size < 22) return null
        if (String(bytes, 0, 4) != "FLhd") return null

        fun u16LE(off: Int): Int = (bytes[off].toInt() and 0xFF) or ((bytes[off + 1].toInt() and 0xFF) shl 8)
        fun u32LE(off: Int): Int = (bytes[off].toInt() and 0xFF) or
            ((bytes[off + 1].toInt() and 0xFF) shl 8) or
            ((bytes[off + 2].toInt() and 0xFF) shl 16) or
            ((bytes[off + 3].toInt() and 0xFF) shl 24)

        val headerLen = u32LE(4)
        val ppq = if (headerLen >= 6 && 12 + 2 <= bytes.size) u16LE(12).coerceAtLeast(24) else 96
        val ppqScale = DawConstants.PPQ.toDouble() / ppq.toDouble()

        var pos = 8 + headerLen
        if (pos + 8 > bytes.size || String(bytes, pos, 4) != "FLdt") return null
        val dataLen = u32LE(pos + 4)
        pos += 8
        val dataEnd = (pos + dataLen).coerceAtMost(bytes.size)

        var title = defaultTitle
        var bpm: Float? = null
        val notes = ArrayList<MidiNote>()
        var noteId = 70_000L

        while (pos < dataEnd) {
            val eventId = bytes[pos++].toInt() and 0xFF
            when {
                eventId < 64 -> { // 1-byte event
                    if (pos >= dataEnd) break
                    pos += 1
                }
                eventId < 128 -> { // 2-byte event
                    if (pos + 2 > dataEnd) break
                    val v = u16LE(pos)
                    pos += 2
                    if (eventId == 66 && v in 40..240) bpm = v.toFloat() // FLP_Tempo (old word)
                }
                eventId < 192 -> { // 4-byte event
                    if (pos + 4 > dataEnd) break
                    val v = u32LE(pos)
                    pos += 4
                    if (eventId == 156 && v > 10_000) { // FLP_NewTempo (BPM * 1000)
                        bpm = (v / 1000f).coerceIn(40f, 240f)
                    }
                }
                else -> { // Variable-length data event
                    var len = 0
                    var shift = 0
                    while (pos < dataEnd) {
                        val b = bytes[pos++].toInt() and 0xFF
                        len = len or ((b and 0x7F) shl shift)
                        if ((b and 0x80) == 0) break
                        shift += 7
                    }
                    if (pos + len > dataEnd) break
                    if (eventId == 194 && len > 1) { // FLP_Text_Title
                        val parsed = String(bytes, pos, len).replace("\u0000", "").trim()
                        if (parsed.isNotEmpty()) title = parsed
                    } else if (eventId == 224 && len >= 24) { // FLP_PatternNotes (24-byte FL note structs)
                        var np = pos
                        while (np + 24 <= pos + len) {
                            val rawPos = u32LE(np)
                            val rawDur = u32LE(np + 8)
                            val rawKey = u32LE(np + 12)
                            val velByte = bytes[np + 21].toInt() and 0xFF
                            val pitch = rawKey.coerceIn(24, 108)
                            val startTick = (rawPos * ppqScale).roundToInt().coerceAtLeast(0)
                            val durTicks = max(12, (rawDur * ppqScale).roundToInt())
                            val vel = (if (velByte in 1..128) velByte / 128f else 0.85f).coerceIn(0.1f, 1f)
                            notes.add(MidiNote(noteId++, pitch, startTick, durTicks, vel))
                            np += 24
                        }
                    }
                    pos += len
                }
            }
        }

        val maxTick = notes.maxOfOrNull { it.startTick + it.durationTicks } ?: DawConstants.TICKS_PER_BAR
        val bars = ceil(maxTick / DawConstants.TICKS_PER_BAR.toDouble()).toInt().coerceIn(1, 4)
        return ImportedSequenceData(
            title = title,
            bpm = bpm,
            notes = notes.filter { it.startTick < bars * DawConstants.TICKS_PER_BAR },
            lengthSteps = bars * 16
        )
    }
}
