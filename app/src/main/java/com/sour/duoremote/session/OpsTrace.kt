package com.sour.duoremote.session

import android.content.Context
import android.os.SystemClock
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter

/**
 * Diagnostic-only operation trace. Records per-second video/input counters plus
 * frame gaps so a real interaction session can be correlated afterwards.
 *
 * This is not a production feature; remove it (or set ENABLED=false) once the
 * interaction stutter is understood.
 */
object OpsTrace {
    const val ENABLED = false

    private val lock = Any()
    private val counts = HashMap<String, Long>()
    private val lastRecordAt = HashMap<String, Long>()
    private var writer: BufferedWriter? = null
    private var startedAt = 0L
    private var lines = 0

    fun start(context: Context) {
        if (!ENABLED) return
        synchronized(lock) {
            closeLocked()
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            runCatching {
                dir.mkdirs()
                writer = BufferedWriter(FileWriter(File(dir, "ops-trace.log"), false))
                startedAt = SystemClock.elapsedRealtime()
                lines = 0
                counts.clear()
                lastRecordAt.clear()
                writer?.write("# operation trace start ${System.currentTimeMillis()}\n")
                writer?.flush()
            }
        }
    }

    fun count(kind: String) {
        if (!ENABLED) return
        synchronized(lock) {
            counts[kind] = (counts[kind] ?: 0L) + 1L
        }
    }

    fun record(kind: String, detail: String) {
        if (!ENABLED) return
        synchronized(lock) {
            val w = writer ?: return
            if (lines >= 50_000) return
            val now = SystemClock.elapsedRealtime()
            if (kind == "ui_gap") {
                val last = lastRecordAt[kind] ?: 0L
                if (now - last < 100L) return
                lastRecordAt[kind] = now
            }
            writeLocked(w, now, kind, detail)
        }
    }

    fun sample(
        fps: Double,
        droppedFrames: Long,
        freezeCount: Long,
        freezeMs: Double,
        bitrateMbps: Double,
        jitterMs: Double,
        jitterBufferMs: Double,
        width: Int = 0,
        height: Int = 0,
        keyFrames: Long = 0L,
        packetsLost: Long = 0L,
        packetsReceived: Long = 0L,
        framesReceived: Long = 0L,
        ssrc: Long = 0L,
        nackCount: Long = 0L,
        pliCount: Long = 0L,
        firCount: Long = 0L,
        pauseCount: Long = 0L,
        assembled: Long = 0L,
        decodeMs: Double = 0.0,
        processingMs: Double = 0.0,
        assemblyMs: Double = 0.0,
        rttMs: Double = 0.0,
    ) {
        if (!ENABLED) return
        synchronized(lock) {
            val w = writer ?: return
            val input = counts.entries.joinToString(",") { "${it.key}=${it.value}" }
            counts.clear()
            val detail = buildString {
                append("fps=").append(String.format(java.util.Locale.US, "%.1f", fps))
                append(";drop=").append(droppedFrames)
                append(";freeze=").append(freezeCount)
                append(";freeze_ms=").append(String.format(java.util.Locale.US, "%.0f", freezeMs))
                append(";mbps=").append(String.format(java.util.Locale.US, "%.1f", bitrateMbps))
                append(";jitter=").append(String.format(java.util.Locale.US, "%.1f", jitterMs))
                append(";buffer=").append(String.format(java.util.Locale.US, "%.1f", jitterBufferMs))
                append(";rtt=").append(String.format(java.util.Locale.US, "%.1f", rttMs))
                append(";res=").append(width).append('x').append(height)
                append(";kf=").append(keyFrames)
                append(";lost=").append(packetsLost)
                append(";rxp=").append(packetsReceived)
                append(";rxf=").append(framesReceived)
                append(";ssrc=").append(ssrc)
                append(";nack=").append(nackCount)
                append(";pli=").append(pliCount)
                append(";fir=").append(firCount)
                append(";pause=").append(pauseCount)
                append(";asm=").append(assembled)
                append(";dec_ms=").append(String.format(java.util.Locale.US, "%.0f", decodeMs))
                append(";proc_ms=").append(String.format(java.util.Locale.US, "%.0f", processingMs))
                append(";assembly_ms=").append(String.format(java.util.Locale.US, "%.0f", assemblyMs))
                if (input.isNotEmpty()) append(';').append(input)
            }
            writeLocked(w, SystemClock.elapsedRealtime(), "sample", detail)
        }
    }

    fun stop() {
        if (!ENABLED) return
        synchronized(lock) { closeLocked() }
    }

    private fun writeLocked(w: BufferedWriter, now: Long, kind: String, detail: String) {
        val elapsed = (now - startedAt).coerceAtLeast(0L)
        runCatching {
            w.write("$elapsed\t$kind\t$detail\n")
            lines++
            if (lines % 20 == 0) w.flush()
        }
    }

    private fun closeLocked() {
        runCatching {
            writer?.flush()
            writer?.close()
        }
        writer = null
        counts.clear()
        lastRecordAt.clear()
    }
}
