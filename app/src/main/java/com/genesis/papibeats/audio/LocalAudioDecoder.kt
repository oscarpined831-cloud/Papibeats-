package com.genesis.papibeats.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.floor

data class LocalAudioMetadata(
    val uri: Uri,
    val title: String,
    val artist: String,
    val formatLabel: String,
    val durationMs: Long,
    val sourceSampleRate: Int
)

/**
 * Decodes local WAV / MP3 / FLAC / M4A / OGG files on a background IO coroutine
 * via Android MediaExtractor + MediaCodec, resamples to Oboe's native hardware rate
 * if needed, and pushes interleaved stereo float32 PCM directly into the C++20
 * lock-free SPSC RingBuffer.
 */
class LocalAudioDecoder(private val context: Context) {

    private var decodeJob: Job? = null
    private val paused = AtomicBoolean(false)
    private val pendingSeekUs = AtomicLong(-1L)

    fun extractMetadata(uri: Uri): LocalAudioMetadata {
        var title = queryDisplayName(uri) ?: "Pista Local"
        var artist = "Archivo Local"
        var durationMs = 0L
        var sampleRate = 48000
        var mime = "audio"

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }?.let { title = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }?.let { artist = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.let { durationMs = it }
        } catch (_: Exception) {
            // Fallback to MediaExtractor below
        } finally {
            runCatching { retriever.release() }
        }

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val trackIdx = selectAudioTrack(extractor)
            if (trackIdx >= 0) {
                val fmt = extractor.getTrackFormat(trackIdx)
                mime = fmt.getString(MediaFormat.KEY_MIME) ?: "audio"
                if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                }
                if (durationMs <= 0L && fmt.containsKey(MediaFormat.KEY_DURATION)) {
                    durationMs = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { extractor.release() }
        }

        val formatLabel = when {
            mime.contains("flac", true) -> "FLAC"
            mime.contains("raw", true) || title.endsWith(".wav", true) -> "WAV"
            mime.contains("mpeg", true) || title.endsWith(".mp3", true) -> "MP3"
            mime.contains("mp4a", true) -> "AAC / M4A"
            mime.contains("opus", true) -> "OPUS"
            mime.contains("vorbis", true) -> "OGG"
            else -> mime.substringAfter('/').uppercase()
        }

        return LocalAudioMetadata(
            uri = uri,
            title = title,
            artist = artist,
            formatLabel = formatLabel,
            durationMs = durationMs,
            sourceSampleRate = sampleRate
        )
    }

    fun startStreaming(
        scope: CoroutineScope,
        uri: Uri,
        targetSampleRate: Int,
        onPositionMs: (Long) -> Unit,
        onPlaybackCompleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        stop()
        paused.set(false)
        pendingSeekUs.set(-1L)
        NativeAudioEngine.nativeClearBuffer()

        decodeJob = scope.launch(Dispatchers.IO) {
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                extractor.setDataSource(context, uri, null)
                val trackIndex = selectAudioTrack(extractor)
                if (trackIndex < 0) {
                    onError("No se encontró una pista de audio válida en el archivo.")
                    return@launch
                }
                extractor.selectTrack(trackIndex)

                val inputFormat = extractor.getTrackFormat(trackIndex)
                val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                    ?: throw IllegalStateException("Formato MIME no soportado")

                var srcSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                var srcChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

                val dec = MediaCodec.createDecoderByType(mime)
                codec = dec
                dec.configure(inputFormat, null, null, 0)
                dec.start()

                val bufferInfo = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false

                // Reusable scratch buffers to keep GC allocations near zero even on decoder thread
                var stereoScratch = FloatArray(16384)
                var resampledScratch = FloatArray(32768)

                while (isActive && !sawOutputEos) {
                    val seekReq = pendingSeekUs.getAndSet(-1L)
                    if (seekReq >= 0L) {
                        extractor.seekTo(seekReq, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        dec.flush()
                        NativeAudioEngine.nativeClearBuffer()
                        sawInputEos = false
                        sawOutputEos = false
                    }

                    if (paused.get()) {
                        delay(15)
                        continue
                    }

                    // Backpressure: don't over-decode when lock-free RingBuffer is already > 75% full
                    if (NativeAudioEngine.nativeGetBufferFillRatio() > 0.75f) {
                        delay(4)
                        continue
                    }

                    if (!sawInputEos) {
                        val inIdx = dec.dequeueInputBuffer(5_000)
                        if (inIdx >= 0) {
                            val inBuf = dec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    dec.queueInputBuffer(
                                        inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    sawInputEos = true
                                } else {
                                    val ptsUs = extractor.sampleTime
                                    dec.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = dec.dequeueOutputBuffer(bufferInfo, 5_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = dec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                                outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)
                            ) {
                                pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                        }

                        outIdx >= 0 -> {
                            val outBuf = dec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                outBuf.order(ByteOrder.LITTLE_ENDIAN)

                                val frames = extractStereoFloat(
                                    buf = outBuf,
                                    byteCount = bufferInfo.size,
                                    channels = srcChannels,
                                    pcmEncoding = pcmEncoding,
                                    ensureCapacity = { needed ->
                                        if (stereoScratch.size < needed) {
                                            stereoScratch = FloatArray(needed)
                                        }
                                        stereoScratch
                                    }
                                )

                                val outFrames: Int
                                val dataToPush: FloatArray
                                if (srcSampleRate != targetSampleRate && frames > 1) {
                                    val expectedFrames = ((frames.toLong() * targetSampleRate) / srcSampleRate).toInt() + 2
                                    val needed = expectedFrames * 2
                                    if (resampledScratch.size < needed) {
                                        resampledScratch = FloatArray(needed)
                                    }
                                    outFrames = resampleStereoLinear(
                                        src = stereoScratch,
                                        srcFrames = frames,
                                        srcRate = srcSampleRate,
                                        dst = resampledScratch,
                                        dstRate = targetSampleRate
                                    )
                                    dataToPush = resampledScratch
                                } else {
                                    outFrames = frames
                                    dataToPush = stereoScratch
                                }

                                pushAllBlocking(dataToPush, outFrames * 2) { isActive && pendingSeekUs.get() < 0L }
                                onPositionMs(bufferInfo.presentationTimeUs / 1000L)
                            }

                            dec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                        }
                    }
                }

                // Wait for RingBuffer to drain naturally when reaching EOS
                while (isActive && sawOutputEos && NativeAudioEngine.nativeGetBufferFillRatio() > 0.01f) {
                    if (paused.get()) {
                        delay(15)
                    } else {
                        delay(10)
                    }
                }
                if (isActive && sawOutputEos) {
                    onPlaybackCompleted()
                }
            } catch (_: CancellationException) {
                // Normal cancellation
            } catch (e: Exception) {
                onError("Error decodificando audio: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
            }
        }
    }

    fun setPaused(isPaused: Boolean) {
        paused.set(isPaused)
    }

    fun seekToMs(ms: Long) {
        pendingSeekUs.set((ms.coerceAtLeast(0L)) * 1000L)
    }

    fun stop() {
        decodeJob?.cancel()
        decodeJob = null
        NativeAudioEngine.nativeClearBuffer()
    }

    private suspend fun pushAllBlocking(
        samples: FloatArray,
        totalSamples: Int,
        keepGoing: () -> Boolean
    ) {
        var offset = 0
        while (offset < totalSamples && keepGoing()) {
            val remaining = totalSamples - offset
            val slice = if (offset == 0) samples else samples.copyOfRange(offset, totalSamples)
            val written = NativeAudioEngine.nativePushPcmFloat(slice, remaining)
            if (written > 0) {
                offset += written
            } else {
                delay(3)
            }
        }
    }

    private fun extractStereoFloat(
        buf: ByteBuffer,
        byteCount: Int,
        channels: Int,
        pcmEncoding: Int,
        ensureCapacity: (Int) -> FloatArray
    ): Int {
        val safeChannels = channels.coerceAtLeast(1)
        return when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val totalFloats = byteCount / 4
                val frames = totalFloats / safeChannels
                val out = ensureCapacity(frames * 2)
                val fb = buf.asFloatBuffer()
                for (f in 0 until frames) {
                    val l = fb.get(f * safeChannels)
                    val r = if (safeChannels > 1) fb.get(f * safeChannels + 1) else l
                    out[f * 2] = l
                    out[f * 2 + 1] = r
                }
                frames
            }

            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                pcmEncoding == AudioFormat.ENCODING_PCM_24BIT_PACKED
            ) {
                val bytesPerFrame = 3 * safeChannels
                val frames = byteCount / bytesPerFrame
                val out = ensureCapacity(frames * 2)
                val basePos = buf.position()
                for (f in 0 until frames) {
                    val idxL = basePos + f * bytesPerFrame
                    val l = readInt24Le(buf, idxL) / 8388608f
                    val r = if (safeChannels > 1) {
                        readInt24Le(buf, idxL + 3) / 8388608f
                    } else l
                    out[f * 2] = l
                    out[f * 2 + 1] = r
                }
                frames
            } else {
                // Default PCM 16-bit signed LE (standard for WAV, MP3, FLAC via MediaCodec)
                val totalShorts = byteCount / 2
                val frames = totalShorts / safeChannels
                val out = ensureCapacity(frames * 2)
                val sb = buf.asShortBuffer()
                for (f in 0 until frames) {
                    val l = sb.get(f * safeChannels) / 32768f
                    val r = if (safeChannels > 1) sb.get(f * safeChannels + 1) / 32768f else l
                    out[f * 2] = l
                    out[f * 2 + 1] = r
                }
                frames
            }
        }
    }

    private fun readInt24Le(buf: ByteBuffer, pos: Int): Int {
        val b0 = buf.get(pos).toInt() and 0xFF
        val b1 = buf.get(pos + 1).toInt() and 0xFF
        val b2 = buf.get(pos + 2).toInt() // sign-extended MSB
        return (b2 shl 16) or (b1 shl 8) or b0
    }

    private fun resampleStereoLinear(
        src: FloatArray,
        srcFrames: Int,
        srcRate: Int,
        dst: FloatArray,
        dstRate: Int
    ): Int {
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val dstFrames = floor(srcFrames.toDouble() / ratio).toInt().coerceAtMost(dst.size / 2)
        for (i in 0 until dstFrames) {
            val pos = i * ratio
            val idx0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, srcFrames - 1)
            val frac = (pos - idx0).toFloat()

            val l0 = src[idx0 * 2]
            val l1 = src[idx1 * 2]
            val r0 = src[idx0 * 2 + 1]
            val r1 = src[idx1 * 2 + 1]

            dst[i * 2] = l0 + (l1 - l0) * frac
            dst[i * 2 + 1] = r0 + (r1 - r0) * frac
        }
        return dstFrames
    }

    private fun selectAudioTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
