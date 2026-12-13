package app.socialos.media

import java.io.File
import java.io.RandomAccessFile

/**
 * Strict PCM WAV reader used as the safe input boundary for offline ASR.
 * Supports RIFF/WAVE PCM 16-bit little-endian, mono or stereo only.
 */
object LocalPcmWavReader {
    const val TARGET_SAMPLE_RATE = 16_000
    const val MAX_DURATION_SECONDS = 120
    const val MAX_FILE_BYTES = 20L * 1024L * 1024L
    private const val MAX_CHANNELS = 2
    private const val MAX_PCM_BYTES = TARGET_SAMPLE_RATE.toLong() * MAX_DURATION_SECONDS * MAX_CHANNELS * 2L * 3L

    data class AudioSamples(
        val samples: FloatArray,
        val sampleRate: Int,
        val durationMillis: Long,
        val originalChannels: Int
    )

    fun read(file: File): AudioSamples {
        require(file.isFile && file.length() in 44L..MAX_FILE_BYTES) {
            "WAV file is missing or exceeds the 20 MB local audio limit."
        }
        RandomAccessFile(file, "r").use { input ->
            val riff = ByteArray(4)
            input.readFully(riff)
            require(String(riff, Charsets.US_ASCII) == "RIFF") { "Only RIFF WAV audio is supported." }
            input.skipBytes(4)
            val wave = ByteArray(4)
            input.readFully(wave)
            require(String(wave, Charsets.US_ASCII) == "WAVE") { "Invalid WAV header." }

            var format: Int? = null
            var channels: Int? = null
            var sampleRate: Int? = null
            var bitsPerSample: Int? = null
            var dataOffset = -1L
            var dataSize = -1L

            while (input.filePointer + 8 <= input.length()) {
                val idBytes = ByteArray(4)
                input.readFully(idBytes)
                val chunkSize = readUInt32(input)
                val chunkStart = input.filePointer
                when (String(idBytes, Charsets.US_ASCII)) {
                    "fmt " -> {
                        require(chunkSize in 16L..1024L) { "Unsupported WAV format header." }
                        format = readUInt16(input)
                        channels = readUInt16(input)
                        sampleRate = readUInt32(input).toInt()
                        input.skipBytes(6) // byte rate + block alignment
                        bitsPerSample = readUInt16(input)
                    }
                    "data" -> {
                        dataOffset = chunkStart
                        dataSize = chunkSize
                        break
                    }
                }
                val next = chunkStart + chunkSize + (chunkSize and 1L)
                require(next <= input.length()) { "WAV chunk extends beyond the file." }
                input.seek(next)
            }

            require(format == 1 && bitsPerSample == 16) { "Only uncompressed 16-bit PCM WAV is supported." }
            val channelCount = channels ?: error("WAV channel count is missing.")
            val rate = sampleRate ?: error("WAV sample rate is missing.")
            require(channelCount in 1..MAX_CHANNELS) { "Only mono and stereo WAV audio are supported." }
            require(rate in 8_000..96_000) { "WAV sample rate is outside the supported range." }
            require(dataOffset >= 0 && dataSize > 0 && dataSize <= MAX_PCM_BYTES) { "WAV audio data is missing or too large." }
            val bytesPerFrame = channelCount * 2
            require(dataSize % bytesPerFrame == 0L) { "WAV audio data has an incomplete sample frame." }
            val frameCount = dataSize / bytesPerFrame
            val durationMillis = frameCount * 1000L / rate
            require(durationMillis in 1..MAX_DURATION_SECONDS * 1000L) {
                "Audio exceeds the 120-second local transcription limit."
            }
            val pcm = ByteArray(dataSize.toInt())
            input.seek(dataOffset)
            input.readFully(pcm)
            val mono = downmixPcm16Le(pcm, channelCount)
            return AudioSamples(
                samples = resampleLinear(mono, rate, TARGET_SAMPLE_RATE),
                sampleRate = TARGET_SAMPLE_RATE,
                durationMillis = durationMillis,
                originalChannels = channelCount
            )
        }
    }

    /** Downmixes interleaved signed PCM16 little-endian frames into [-1, 1] mono floats. */
    fun downmixPcm16Le(bytes: ByteArray, channels: Int): FloatArray {
        require(channels in 1..MAX_CHANNELS)
        require(bytes.size % (channels * 2) == 0)
        val frames = bytes.size / (channels * 2)
        val output = FloatArray(frames)
        var offset = 0
        for (frame in 0 until frames) {
            var sum = 0
            repeat(channels) {
                val sample = ((bytes[offset + 1].toInt() shl 8) or (bytes[offset].toInt() and 0xff)).toShort().toInt()
                sum += sample
                offset += 2
            }
            output[frame] = (sum.toFloat() / channels / 32768f).coerceIn(-1f, 1f)
        }
        return output
    }

    /** Linear resampling with a bounded output length. */
    fun resampleLinear(input: FloatArray, inputRate: Int, outputRate: Int): FloatArray {
        require(inputRate in 1..192_000 && outputRate in 1..48_000)
        if (input.isEmpty() || inputRate == outputRate) return input.copyOf()
        val outputSize = ((input.size.toLong() * outputRate + inputRate - 1) / inputRate).toInt()
        require(outputSize <= TARGET_SAMPLE_RATE * MAX_DURATION_SECONDS) {
            "Resampled audio exceeds the local sample limit."
        }
        val output = FloatArray(outputSize)
        val ratio = inputRate.toDouble() / outputRate
        for (i in output.indices) {
            val position = i * ratio
            val left = position.toInt().coerceAtMost(input.lastIndex)
            val right = (left + 1).coerceAtMost(input.lastIndex)
            val fraction = (position - left).toFloat().coerceIn(0f, 1f)
            output[i] = input[left] + (input[right] - input[left]) * fraction
        }
        return output
    }

    private fun readUInt16(input: RandomAccessFile): Int {
        val low = input.read()
        val high = input.read()
        require(low >= 0 && high >= 0) { "Truncated WAV header." }
        return low or (high shl 8)
    }

    private fun readUInt32(input: RandomAccessFile): Long {
        val bytes = ByteArray(4)
        input.readFully(bytes)
        return (bytes[0].toLong() and 0xff) or
            ((bytes[1].toLong() and 0xff) shl 8) or
            ((bytes[2].toLong() and 0xff) shl 16) or
            ((bytes[3].toLong() and 0xff) shl 24)
    }
}
