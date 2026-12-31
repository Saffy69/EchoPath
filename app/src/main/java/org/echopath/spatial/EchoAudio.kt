package org.echopath.spatial

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Stereo guidance relative to the simulated listener. Call start/stop on the main thread. */
class EchoAudio(context: Context, private val onUnavailable: () -> Unit = {}) {
    private val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val main = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private var focus: AudioFocusRequest? = null
    @Volatile private var worker: Thread? = null
    @Volatile private var pose = Cue(0.0, 10.0, Double.POSITIVE_INFINITY, false)
    private val replay = AtomicBoolean(false)

    /** Bearing in degrees, negative left. Distance and forward clearance in metres. */
    fun update(bearing: Double, distance: Double, clearance: Double, arrived: Boolean) {
        pose = Cue(bearing, distance, clearance, arrived)
    }

    fun ping() { replay.set(true) }

    fun start() {
        if (focus != null) return
        lateinit var request: AudioFocusRequest
        val listener = AudioManager.OnAudioFocusChangeListener { change ->
            // A delayed callback from a previous session must not unmute this one.
            if (focus === request) {
                when (change) {
                    AudioManager.AUDIOFOCUS_GAIN -> play()
                    AudioManager.AUDIOFOCUS_LOSS -> {
                        stop()
                        onUnavailable()
                    }
                    else -> worker = null // Silence directional cues rather than duck them.
                }
            }
        }
        request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(listener, main)
            .build()
        if (manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            focus = request
            play()
        } else {
            onUnavailable()
        }
    }

    fun stop() {
        worker = null
        focus?.let { manager.abandonAudioFocusRequest(it) }
        focus = null
    }

    private fun play() {
        if (worker != null) return
        val thread = Thread({
            val current = Thread.currentThread()
            try {
                stream(current)
            } catch (e: RuntimeException) {
                Log.w("EchoAudio", "Stereo output unavailable", e)
                main.post {
                    if (worker === current) {
                        stop()
                        onUnavailable()
                    }
                }
            }
        }, "EchoPath audio")
        worker = thread
        thread.start()
    }

    private fun stream(current: Thread) {
        val mixer = Sonar()
        val stereo = AudioFormat.CHANNEL_OUT_STEREO
        val pcm = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioTrack.getMinBufferSize(RATE, stereo, pcm)
        check(minimum > 0) { "Unsupported stereo format" }
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE)
                .setChannelMask(stereo).setEncoding(pcm).build())
            .setBufferSizeInBytes(maxOf(minimum, 4 * FRAMES * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            if (worker !== current) return
            track.play()
            val pcmBlock = ShortArray(FRAMES * 2)
            while (worker === current) {
                mixer.fill(pcmBlock, pose, replay.getAndSet(false))
                var offset = 0
                while (offset < pcmBlock.size && worker === current) {
                    val n = track.write(pcmBlock, offset, pcmBlock.size - offset, AudioTrack.WRITE_BLOCKING)
                    check(n > 0) { "AudioTrack.write failed ($n)" }
                    offset += n
                }
            }
        } finally {
            track.release()
        }
    }
}

private const val RATE = 48000
private const val FRAMES = RATE / 100 // Ten milliseconds per pose snapshot.
private data class Cue(val bearing: Double, val distance: Double, val clearance: Double, val arrived: Boolean)

private object Sounds {
    // Short attack and smooth release keep the transients gentle on headphones.
    private fun pulse(ms: Int, hz: Double, riseHz: Double, decay: Double): DoubleArray {
        val size = ms * RATE / 1000
        return DoubleArray(size) { i ->
            val t = i.toDouble() / RATE
            val u = i.toDouble() / size
            val envelope = minOf(1.0, t * 300.0) * exp(-decay * u) * (1.0 - u)
            envelope * sin(2.0 * PI * t * (hz + 0.5 * riseHz * u))
        }
    }
    val ahead = pulse(180, 860.0, -90.0, 2.5)
    private val low = pulse(105, 490.0, -65.0, 2.0)
    val behind = low + DoubleArray(RATE / 25) + low
    val click = pulse(23, 2000.0, -1350.0, 3.0)
    val arrival = pulse(540, 550.0, 920.0, 0.8)
}

/** Time is tracked in rendered frames, independent of UI timing and display refresh. */
private class Sonar {
    private var beacon = Sounds.ahead
    private var age = 0
    private var tickAge = 0
    private var arrived = false
    private var warning = false

    fun fill(output: ShortArray, cue: Cue, replay: Boolean) {
        val rear = abs(cue.bearing) > 90.0
        val interval = (RATE * (0.34 + 0.10 * cue.distance.coerceIn(0.0, 8.0))).toInt()
        if (replay || cue.arrived != arrived || (!cue.arrived && (age == 0 || age >= interval))) {
            beacon = when {
                cue.arrived -> Sounds.arrival
                rear -> Sounds.behind
                else -> Sounds.ahead
            }
            age = 0
        }
        arrived = cue.arrived
        val pan = if (arrived) 0.0 else sin(Math.toRadians(cue.bearing))
        val angle = (pan + 1.0) * PI / 4.0
        val left = cos(angle)
        val right = sin(angle)
        val blocked = !arrived && cue.clearance < 1.5
        val tickInterval = (RATE * (0.16 + 0.31 * cue.clearance.coerceIn(0.0, 1.5))).toInt()
        if (blocked && (!warning || tickAge >= tickInterval)) tickAge = 0
        warning = blocked
        for (i in output.indices step 2) {
            val sound = if (age < beacon.size) 8200 * beacon[age] else 0.0
            val tick = if (blocked && tickAge < Sounds.click.size) 4800 * Sounds.click[tickAge] else 0.0
            output[i] = (left * sound + tick).toInt().toShort()
            output[i + 1] = (right * sound + tick).toInt().toShort()
            if (age < RATE * 2) age++
            if (tickAge < RATE) tickAge++
        }
    }
}
