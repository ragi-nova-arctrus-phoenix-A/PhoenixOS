package app.socialos.media

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decodes locally supported container/codecs through Android's platform codecs.
 * No network or third-party service is involved. Output is downmixed and resampled
 * incrementally so decoded PCM never accumulates as a large intermediate buffer.
 */
object AndroidCompressedAudioDecoder {
    private const val MAX_DECODE_MILLIS = 30_000L
    private const val MAX_SOURCE_SAMPLE_RATE = 96_000
    private const val MAX_CHANNELS = 2
    private const val MAX_OUTPUT_SAMPLES =
        LocalPcmWavReader.TARGET_SAMPLE_RATE * LocalPcmWavReader.MAX_DURATION_SECONDS

    suspend fun decode(file: File): LocalPcmWavReader.AudioSamples {
        require(file.isFile && file.length() in 1L..TemporaryMediaProcessor.DEFAULT_MAX_BYTES) {
            "Audio file is missing or exceeds the local analysis size limit."
        }
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var audioFormat: MediaFormat? = null
            var audioTrack = -1
            for (index in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(index)
                val mime = candidate.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioFormat = candidate
                    audioTrack = index
                    break
                }
            }
            val format = audioFormat ?: error("No supported audio track was found.")
            extractor.selectTrack(audioTrack)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                -1L
            }
            require(durationUs in 1L..(LocalPcmWavReader.MAX_DURATION_SECONDS * 1_000_000L)) {
                "Audio must have a known duration of no more than 120 seconds."
            }

            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: error("Audio codec information is missing.")
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val deadline = SystemClock.elapsedRealtime() + MAX_DECODE_MILLIS
            var inputEnded = false
            var outputEnded = false
            var outputRate = 0
            var outputChannels = 0
            var pcmEncoding = android.media.AudioFormat.ENCODING_PCM_16BIT
            var resampler: BoundedMonoResampler? = null

            while (!outputEnded) {
                currentCoroutineContext().ensureActive()
                check(SystemClock.elapsedRealtime() <= deadline) {
                    "Local audio decoding exceeded its time limit."
                }

                if (!inputEnded) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                            ?: error("Audio decoder input buffer is unavailable.")
                        inputBuffer.clear()
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(
                                inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputEnded = true
                        } else {
                            val sampleTime = extractor.sampleTime.coerceAtLeast(0L)
                            if (sampleTime > LocalPcmWavReader.MAX_DURATION_SECONDS * 1_000_000L) {
                                codec.queueInputBuffer(
                                    inputIndex, 0, 0, sampleTime, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputEnded = true
                            } else {
                                codec.queueInputBuffer(inputIndex, 0, sampleSize, sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val info = MediaCodec.BufferInfo()
                when (val outputIndex = codec.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val decodedFormat = codec.outputFormat
                        outputRate = decodedFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        outputChannels = decodedFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        pcmEncoding = if (decodedFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            decodedFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else {
                            android.media.AudioFormat.ENCODING_PCM_16BIT
                        }
                        require(outputRate in 8_000..MAX_SOURCE_SAMPLE_RATE) {
                            "Decoded audio sample rate is outside the supported range."
                        }
                        require(outputChannels in 1..MAX_CHANNELS) {
                            "Only mono and stereo audio can be transcribed."
                        }
                        require(
                            pcmEncoding == android.media.AudioFormat.ENCODING_PCM_16BIT ||
                                pcmEncoding == android.media.AudioFormat.ENCODING_PCM_FLOAT
                        ) { "The device decoder returned an unsupported PCM format." }
                        resampler = BoundedMonoResampler(outputRate)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> Unit
                    else -> if (outputIndex >= 0) {
                        val buffer = codec.getOutputBuffer(outputIndex)
                        if (buffer != null && info.size > 0) {
                            val activeResampler = resampler
                                ?: error("Audio decoder did not report its PCM output format.")
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            appendDecodedPcm(
                                buffer.slice().order(ByteOrder.LITTLE_ENDIAN),
                                outputChannels,
                                pcmEncoding,
                                activeResampler
                            )
                        }
                        outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }

            val finalResampler = resampler ?: error("No decoded audio samples were produced.")
            val samples = finalResampler.finish()
            require(samples.isNotEmpty()) { "No audio samples were decoded." }
            val durationMillis = finalResampler.inputFrames * 1000L / outputRate
            require(durationMillis in 1L..(LocalPcmWavReader.MAX_DURATION_SECONDS * 1000L)) {
                "Decoded audio exceeds the 120-second local transcription limit."
            }
            return LocalPcmWavReader.AudioSamples(
                samples = samples,
                sampleRate = LocalPcmWavReader.TARGET_SAMPLE_RATE,
                durationMillis = durationMillis,
                originalChannels = outputChannels
            )
        } finally {
            runCatching { codec?.stop() }
            codec?.release()
            extractor.release()
        }
    }

    /** Converts interleaved PCM16/float into bounded mono 16 kHz samples. */
    internal fun appendDecodedPcm(
        buffer: ByteBuffer,
        channels: Int,
        encoding: Int,
        resampler: BoundedMonoResampler
    ) {
        require(channels in 1..MAX_CHANNELS)
        val bytesPerSample = when (encoding) {
            android.media.AudioFormat.ENCODING_PCM_16BIT -> 2
            android.media.AudioFormat.ENCODING_PCM_FLOAT -> 4
            else -> error("Unsupported decoded PCM encoding.")
        }
        require(buffer.remaining() % (channels * bytesPerSample) == 0) {
            "Decoded audio contains an incomplete PCM frame."
        }
        while (buffer.remaining() >= channels * bytesPerSample) {
            var sum = 0f
            repeat(channels) {
                val value = when (encoding) {
                    android.media.AudioFormat.ENCODING_PCM_16BIT ->
                        (buffer.short.toInt() / 32768f)
                    else -> buffer.float
                }
                sum += value.coerceIn(-1f, 1f)
            }
            resampler.accept((sum / channels).coerceIn(-1f, 1f))
        }
    }

    internal class BoundedMonoResampler(private val inputRate: Int) {
        private val output = FloatArray(MAX_OUTPUT_SAMPLES)
        private val step = inputRate.toDouble() / LocalPcmWavReader.TARGET_SAMPLE_RATE
        private var outputCount = 0
        private var previous = 0f
        private var nextOutputPosition = 0.0
        var inputFrames: Long = 0
            private set

        init {
            require(inputRate in 8_000..MAX_SOURCE_SAMPLE_RATE)
        }

        fun accept(sample: Float) {
            val index = inputFrames
            if (index == 0L) {
                append(sample)
                nextOutputPosition = step
            } else {
                while (nextOutputPosition <= index.toDouble()) {
                    val fraction = (nextOutputPosition - (index - 1L)).toFloat().coerceIn(0f, 1f)
                    append(previous + (sample - previous) * fraction)
                    nextOutputPosition += step
                }
            }
            previous = sample
            inputFrames++
            require(inputFrames <= inputRate.toLong() * LocalPcmWavReader.MAX_DURATION_SECONDS) {
                "Decoded audio exceeds the 120-second local transcription limit."
            }
        }

        fun finish(): FloatArray = output.copyOf(outputCount)

        private fun append(sample: Float) {
            require(outputCount < output.size) { "Decoded audio exceeds the output sample limit." }
            output[outputCount++] = sample
        }
    }
}
