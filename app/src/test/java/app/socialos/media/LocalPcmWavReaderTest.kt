package app.socialos.media

import android.media.AudioFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class LocalPcmWavReaderTest {
    @Test
    fun downmixesStereoSamplesToMono() {
        val bytes = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(10_000).putShort(20_000)
            .putShort((-10_000).toShort()).putShort((-20_000).toShort())
            .array()
        val mono = LocalPcmWavReader.downmixPcm16Le(bytes, 2)
        assertEquals(2, mono.size)
        assertTrue(kotlin.math.abs(mono[0] - (15_000f / 32768f)) < 0.0001f)
        assertTrue(kotlin.math.abs(mono[1] + (15_000f / 32768f)) < 0.0001f)
    }

    @Test
    fun resamplesFortyEightKhzToSixteenKhz() {
        val input = FloatArray(4_800) { if (it % 2 == 0) 0.5f else -0.5f }
        val output = LocalPcmWavReader.resampleLinear(input, 48_000, 16_000)
        assertEquals(1_600, output.size)
    }

    @Test
    fun readsSmallMonoPcmWavAndNormalisesToSixteenKhz() {
        val dir = Files.createTempDirectory("phoenix-wav-test").toFile()
        val file = File(dir, "voice.wav")
        try {
            val pcm = ByteArray(16_000 * 2)
            file.writeBytes(makeWav(pcm, 16_000, 1))
            val result = LocalPcmWavReader.read(file)
            assertEquals(16_000, result.sampleRate)
            assertEquals(1_000L, result.durationMillis)
            assertEquals(16_000, result.samples.size)
            assertEquals(1, result.originalChannels)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun rejectsNonPcmWav() {
        val dir = Files.createTempDirectory("phoenix-wav-bad-test").toFile()
        val file = File(dir, "voice.wav")
        try {
            file.writeBytes(makeWav(ByteArray(320), 16_000, 1, format = 3))
            val failure = runCatching { LocalPcmWavReader.read(file) }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun decodesInterleavedPcm16ToMonoSamples() {
        val buffer = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(10_000).putShort(20_000)
            .putShort((-10_000).toShort()).putShort((-20_000).toShort())
            .flip() as ByteBuffer
        val resampler = AndroidCompressedAudioDecoder.BoundedMonoResampler(16_000)
        AndroidCompressedAudioDecoder.appendDecodedPcm(
            buffer, 2, AudioFormat.ENCODING_PCM_16BIT, resampler
        )
        val samples = resampler.finish()
        assertEquals(2, samples.size)
        assertTrue(kotlin.math.abs(samples[0] - (15_000f / 32768f)) < 0.0001f)
        assertTrue(kotlin.math.abs(samples[1] + (15_000f / 32768f)) < 0.0001f)
    }

    @Test
    fun resamplerKeepsOutputAtSixteenKhz() {
        val resampler = AndroidCompressedAudioDecoder.BoundedMonoResampler(48_000)
        repeat(4_800) { resampler.accept(if (it % 2 == 0) 0.5f else -0.5f) }
        assertEquals(1_600, resampler.finish().size)
    }

    private fun makeWav(pcm: ByteArray, sampleRate: Int, channels: Int, format: Int = 1): ByteArray {
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + pcm.size)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(format.toShort())
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(sampleRate * channels * 2)
        header.putShort((channels * 2).toShort())
        header.putShort(16)
        header.put("data".toByteArray())
        header.putInt(pcm.size)
        return header.array() + pcm
    }
}
