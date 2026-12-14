package de.systemglitch.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Collections
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

enum class Snd { BLIP, BEEP, ERROR_TONE, GLITCH, NOISE_BURST, HEARTBEAT, SWEEP, WHISPER, DRONE_HIT }

/**
 * Erzeugt alle Sounds zur Laufzeit synthetisch (keine Audio-Assets nötig).
 * Alle Tracks werden beim Beenden der Simulation freigegeben.
 */
class SoundEngine {
    @Volatile
    var volume: Float = 0.7f

    private val rate = 22050
    private val tau = (2.0 * PI).toFloat()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val live = Collections.synchronizedSet(HashSet<AudioTrack>())
    private var ambient: AudioTrack? = null

    fun play(kind: Snd, gain: Float = 1f) {
        val v = volume * gain
        if (v <= 0.001f) return
        scope.launch {
            playPcm(gen(kind), v)
        }
    }

    fun startAmbient() {
        stopAmbient()
        if (volume <= 0.001f) return
        try {
            val pcm = genDrone()
            val t = buildTrack(pcm.size)
            t.write(pcm, 0, pcm.size)
            t.setLoopPoints(0, pcm.size, -1)
            t.setVolume((volume * 0.35f).coerceIn(0f, 1f))
            t.play()
            ambient = t
        } catch (e: Exception) {
            ambient = null
        }
    }

    /** Leiser stellen, solange ein Video mit Ton läuft. */
    fun duck(on: Boolean) {
        try {
            ambient?.setVolume((volume * if (on) 0.04f else 0.35f).coerceIn(0f, 1f))
        } catch (_: Exception) {
        }
    }

    private fun stopAmbient() {
        ambient?.let {
            try { it.stop() } catch (_: Exception) {}
            try { it.release() } catch (_: Exception) {}
        }
        ambient = null
    }

    /** Stoppt und gibt alles frei. */
    fun stopAll() {
        stopAmbient()
        val copy = synchronized(live) { live.toList() }
        copy.forEach { release(it) }
    }

    fun shutdown() {
        stopAll()
        scope.cancel()
    }

    // ---------- intern ----------

    private fun buildTrack(samples: Int): AudioTrack =
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(samples * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

    private fun playPcm(pcm: ShortArray, vol: Float) {
        try {
            val track = buildTrack(pcm.size)
            track.write(pcm, 0, pcm.size)
            track.setVolume(vol.coerceIn(0f, 1f))
            live.add(track)
            track.play()
            scope.launch {
                delay(pcm.size * 1000L / rate + 300)
                release(track)
            }
        } catch (_: Exception) {
        }
    }

    private fun release(t: AudioTrack) {
        if (live.remove(t)) {
            try { t.stop() } catch (_: Exception) {}
            try { t.release() } catch (_: Exception) {}
        }
    }

    private fun buf(sec: Float) = FloatArray((sec * rate).toInt())

    private fun pcm(f: FloatArray): ShortArray =
        ShortArray(f.size) { (f[it].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }

    private fun rnd(): Float = Random.nextFloat() * 2f - 1f

    private fun gen(kind: Snd): ShortArray {
        when (kind) {
            Snd.BLIP -> {
                val b = buf(0.08f)
                for (i in b.indices) {
                    val t = i / rate.toFloat()
                    b[i] = sin(tau * 1400f * t) * (1f - i / b.size.toFloat()) * 0.6f
                }
                return pcm(b)
            }
            Snd.BEEP -> {
                val b = buf(0.6f)
                for (i in b.indices) {
                    val t = i / rate.toFloat()
                    val on = (t % 0.2f) < 0.12f
                    b[i] = if (on) (if (sin(tau * 900f * t) > 0f) 0.3f else -0.3f) else 0f
                }
                return pcm(b)
            }
            Snd.ERROR_TONE -> {
                val b = buf(0.55f)
                for (i in b.indices) {
                    val t = i / rate.toFloat()
                    val first = t < 0.18f
                    val f = if (first) 523f else 392f
                    val local = if (first) t else t - 0.18f
                    b[i] = sin(tau * f * t) * exp(-5f * local) * 0.55f
                }
                return pcm(b)
            }
            Snd.GLITCH -> {
                val b = buf(0.45f)
                var i = 0
                while (i < b.size) {
                    val len = Random.nextInt(rate / 80, rate / 16)
                    val type = Random.nextInt(3)
                    val f = Random.nextInt(80, 2400).toFloat()
                    val step = 0.2f + Random.nextFloat() * 0.4f
                    for (k in 0 until len) {
                        if (i + k >= b.size) break
                        val v = when (type) {
                            0 -> rnd()
                            1 -> if (sin(tau * f * k / rate) > 0f) 1f else -1f
                            else -> 0f
                        }
                        b[i + k] = (v / step).toInt() * step * 0.5f
                    }
                    i += len
                }
                return pcm(b)
            }
            Snd.NOISE_BURST -> {
                val b = buf(0.5f)
                for (i in b.indices) {
                    val t = i / rate.toFloat()
                    b[i] = rnd() * exp(-7f * t) * 0.9f
                }
                return pcm(b)
            }
            Snd.HEARTBEAT -> {
                val b = buf(1.3f)
                fun thump(t0: Float, amp: Float) {
                    val s = (t0 * rate).toInt()
                    for (i in s until b.size) {
                        val t = (i - s) / rate.toFloat()
                        if (t > 0.35f) break
                        b[i] += sin(tau * 55f * t) * exp(-14f * t) * amp +
                            rnd() * exp(-60f * t) * amp * 0.3f
                    }
                }
                thump(0f, 0.9f)
                thump(0.30f, 0.65f)
                return pcm(b)
            }
            Snd.SWEEP -> {
                val dur = 1.8f
                val b = buf(dur)
                var phase = 0f
                for (i in b.indices) {
                    val t = i / rate.toFloat()
                    val p = t / dur
                    val f = 700f * (40f / 700f).pow(p) * (1f + 0.03f * sin(tau * 7f * t))
                    phase += tau * f / rate
                    val env = min(1f, t * 8f) * (1f - p).coerceAtLeast(0f).pow(0.5f)
                    b[i] = (sin(phase) + 0.5f * sin(2f * phase)) * env * 0.5f
                }
                return pcm(b)
            }
            Snd.WHISPER -> {
                val b = buf(2.2f)
                val bumps = List(Random.nextInt(6, 10)) {
                    Pair(Random.nextFloat() * 2.0f, 0.08f + Random.nextFloat() * 0.12f)
                }
                var lp1 = 0f
                var lp2 = 0f
                for (i in b.indices) {
                    val t = i / rate.toFloat()
                    val n = rnd()
                    lp1 += 0.35f * (n - lp1)
                    lp2 += 0.04f * (n - lp2)
                    val band = lp1 - lp2
                    var env = 0f
                    for ((c, w) in bumps) {
                        val d = (t - c) / w
                        env += exp(-d * d)
                    }
                    b[i] = band * min(env, 1f) * 1.6f
                }
                return pcm(b)
            }
            Snd.DRONE_HIT -> {
                val b = buf(1.8f)
                for (i in b.indices) {
                    val t = i / rate.toFloat()
                    val env = min(1f, t * 20f) * exp(-2.2f * t)
                    b[i] = (sin(tau * 41f * t) + sin(tau * 43.3f * t) * 0.8f + rnd() * 0.15f) * env * 0.5f
                }
                return pcm(b)
            }
        }
        @Suppress("UNREACHABLE_CODE")
        return ShortArray(0)
    }

    /** 4 Sekunden Dauerbrummen, nahtlos loopbar (ganzzahlige Perioden). */
    private fun genDrone(): ShortArray {
        val b = buf(4f)
        for (i in b.indices) {
            val t = i / rate.toFloat()
            val trem = 0.75f + 0.25f * sin(tau * 0.25f * t)
            val v = (sin(tau * 55f * t) + sin(tau * 55.75f * t)) * 0.3f + sin(tau * 82.5f * t) * 0.15f
            b[i] = v * trem
        }
        return pcm(b)
    }
}
