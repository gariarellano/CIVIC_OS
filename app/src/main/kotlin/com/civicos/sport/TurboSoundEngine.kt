package com.civicos.sport

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sintetizador del turbo en tiempo real (un hilo con AudioTrack).
 *
 * - Silbido: tono que sube con la carga del turbo más un soplido de aire. Si el
 *   usuario cargó su propio sonido, se repite en bucle y se acelera con la carga.
 * - Blow-off ("pssh"): ráfaga de aire con caída rápida, o el sonido propio.
 *
 * Suena como música (USAGE_MEDIA) para salir por las bocinas o el Bluetooth del
 * estéreo, y no pide el foco de audio: la música sigue sonando encima.
 * Los parámetros se suavizan muestra a muestra para que no truene ni "escalone".
 */
class TurboSoundEngine {

    /** Muestras mono en flotante (-1..1) a [SAMPLE_RATE]. */
    class Sample(val data: FloatArray)

    @Volatile private var targetSpool = 0f
    @Volatile private var targetVolume = 0.6f
    @Volatile private var blowOffRequest = 0
    @Volatile private var running = false
    @Volatile var whistleSample: Sample? = null
    @Volatile var blowOffSample: Sample? = null

    private var thread: Thread? = null

    /** 0..1: carga del turbo. */
    fun setSpool(spool: Double) { targetSpool = spool.toFloat().coerceIn(0f, 1f) }

    fun setVolume(volume: Double) { targetVolume = volume.toFloat().coerceIn(0f, 1f) }

    fun triggerBlowOff() { blowOffRequest++ }

    @Synchronized
    fun start() {
        if (running) return
        running = true
        thread = Thread(::loop, "civicos-turbo").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    @Synchronized
    fun stop() {
        running = false
        thread?.join(500)
        thread = null
    }

    private fun loop() {
        val minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val frames = 1024
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(max(minBuf, frames * 2 * 3))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo abrir el audio", e)
            running = false
            return
        }
        val out = ShortArray(frames)
        val rng = Random(7)
        // Estado del sintetizador.
        var spool = 0f
        var volume = targetVolume
        var phase = 0.0
        var phase2 = 0.0
        var lpNoise = 0f
        var bpLow = 0f
        var bpBand = 0f
        var handledBlowOff = blowOffRequest
        var blowEnv = 0f
        var blowPos = -1.0
        var blowLp = 0f
        var blowFlutter = 0.0
        var loopPos = 0.0
        val paramSmooth = 1f - exp(-1.0 / (SAMPLE_RATE * 0.06)).toFloat()
        val blowDecay = exp(-1.0 / (SAMPLE_RATE * 0.22)).toFloat()
        try {
            track.play()
            while (running) {
                if (blowOffRequest != handledBlowOff) {
                    handledBlowOff = blowOffRequest
                    blowEnv = 1f
                    blowPos = 0.0
                    blowFlutter = 0.0
                }
                val whistleS = whistleSample
                val blowS = blowOffSample
                for (i in 0 until frames) {
                    spool += (targetSpool - spool) * paramSmooth
                    volume += (targetVolume - volume) * paramSmooth

                    // --- Silbido ---
                    val level = spool * spool
                    var whistle = 0f
                    if (level > 0.0005f) {
                        if (whistleS != null && whistleS.data.isNotEmpty()) {
                            // Sonido propio: más rápido (más agudo) con más carga.
                            val rate = 0.75 + spool * 0.6
                            val idx = loopPos.toInt()
                            val frac = (loopPos - idx).toFloat()
                            val a = whistleS.data[idx]
                            val b = whistleS.data[(idx + 1) % whistleS.data.size]
                            whistle = (a + (b - a) * frac) * level * 0.9f
                            loopPos += rate
                            if (loopPos >= whistleS.data.size) loopPos -= whistleS.data.size
                        } else {
                            val freq = 1_400.0 + spool * 5_200.0
                            phase += 2 * PI * freq / SAMPLE_RATE
                            if (phase > 2 * PI) phase -= 2 * PI
                            phase2 += 2 * PI * freq * 1.505 / SAMPLE_RATE
                            if (phase2 > 2 * PI) phase2 -= 2 * PI
                            val tone = sin(phase).toFloat() * 0.55f + sin(phase2).toFloat() * 0.12f
                            // Soplido: ruido pasabanda alrededor del tono.
                            val n = rng.nextFloat() * 2f - 1f
                            val f = (2 * sin(PI * min(freq * 0.8, 9_000.0) / SAMPLE_RATE)).toFloat()
                            bpLow += f * bpBand
                            val high = n - bpLow - 0.5f * bpBand
                            bpBand += f * high
                            whistle = (tone * 0.35f + bpBand * 0.25f) * level
                        }
                    }

                    // --- Blow-off ---
                    var blow = 0f
                    if (blowS != null && blowPos >= 0) {
                        val idx = blowPos.toInt()
                        if (idx < blowS.data.size) {
                            blow = blowS.data[idx] * 0.95f
                            blowPos += 1.0
                        } else {
                            blowPos = -1.0
                        }
                    } else if (blowEnv > 0.0005f) {
                        val n = rng.nextFloat() * 2f - 1f
                        // Aire brillante con un leve aleteo (flutter) al principio.
                        blowLp += (n - blowLp) * 0.55f
                        val air = n - blowLp * 0.6f
                        blowFlutter += 2 * PI * 28.0 / SAMPLE_RATE
                        val flutter = 1f - 0.35f * blowEnv * (0.5f + 0.5f * sin(blowFlutter).toFloat())
                        blow = air * blowEnv * flutter * 0.55f
                        blowEnv *= blowDecay
                    }

                    lpNoise += ((whistle + blow) - lpNoise) * 0.85f
                    val mixed = (lpNoise * volume).coerceIn(-1f, 1f)
                    out[i] = (mixed * Short.MAX_VALUE).toInt().toShort()
                }
                track.write(out, 0, frames)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio del turbo detenido", e)
        } finally {
            try { track.stop() } catch (_: Exception) {}
            track.release()
        }
    }

    companion object {
        const val SAMPLE_RATE = 44_100
        private const val TAG = "TurboSound"
    }
}
