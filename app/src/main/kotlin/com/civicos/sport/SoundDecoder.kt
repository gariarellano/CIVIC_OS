package com.civicos.sport

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import java.nio.ByteOrder

/**
 * Decodifica un sonido elegido por el usuario (mp3, ogg, wav, m4a…) a mono en
 * flotante a [TurboSoundEngine.SAMPLE_RATE]. Se limita a 8 s para no llenar la memoria.
 */
object SoundDecoder {
    private const val TAG = "SoundDecoder"
    private const val MAX_SECONDS = 8

    fun decode(context: Context, uri: Uri): TurboSoundEngine.Sample? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val mono = ArrayList<Float>(rate * 2)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone && mono.size < rate * MAX_SECONDS) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buf = codec.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = codec.outputFormat
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (outIndex >= 0) {
                    val out = codec.getOutputBuffer(outIndex)!!
                    out.position(info.offset)
                    out.limit(info.offset + info.size)
                    val shorts = out.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val ch = channels.coerceAtLeast(1)
                    while (shorts.remaining() >= ch) {
                        var sum = 0f
                        repeat(ch) { sum += shorts.get() / 32768f }
                        mono.add(sum / ch)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
            if (mono.isEmpty()) return null
            return TurboSoundEngine.Sample(normalize(resample(mono, rate, TurboSoundEngine.SAMPLE_RATE)))
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo leer el sonido $uri", e)
            return null
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            codec?.release()
            extractor.release()
        }
    }

    private fun resample(src: List<Float>, from: Int, to: Int): FloatArray {
        if (from == to) return src.toFloatArray()
        val outSize = (src.size.toLong() * to / from).toInt()
        val ratio = from.toDouble() / to
        return FloatArray(outSize) { i ->
            val pos = i * ratio
            val idx = pos.toInt().coerceAtMost(src.size - 1)
            val next = (idx + 1).coerceAtMost(src.size - 1)
            val frac = (pos - idx).toFloat()
            src[idx] + (src[next] - src[idx]) * frac
        }
    }

    /** Lleva el pico a 0.9 para que todos los sonidos suenen parejo. */
    private fun normalize(data: FloatArray): FloatArray {
        var peak = 0f
        for (v in data) peak = maxOf(peak, kotlin.math.abs(v))
        if (peak < 1e-4f) return data
        val g = 0.9f / peak
        for (i in data.indices) data[i] *= g
        return data
    }
}
