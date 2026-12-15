package app.socialos.intelligence

import java.io.IOException
import org.junit.Test

class ModelImportSizePolicyTest {
    @Test
    fun acceptsActualSizeWhenProviderMetadataMatches() {
        val size = 8L * 1024L * 1024L
        ModelImportSizePolicy.validate(size, size)
    }

    @Test
    fun acceptsBoundedActualSizeWhenProviderDoesNotAdvertiseSize() {
        ModelImportSizePolicy.validate(2L * 1024L * 1024L, null)
    }

    @Test
    fun rejectsTruncatedOrChangedStreamWhenMetadataDoesNotMatch() {
        org.junit.Assert.assertThrows(IOException::class.java) {
            ModelImportSizePolicy.validate(7L * 1024L * 1024L, 8L * 1024L * 1024L)
        }
    }

    @Test
    fun rejectsActualStreamBelowMinimum() {
        org.junit.Assert.assertThrows(IOException::class.java) {
            ModelImportSizePolicy.validate(ModelImportSizePolicy.MIN_MODEL_BYTES - 1L, null)
        }
    }

    @Test
    fun progressCallbacksAreThrottledToFourMegabyteIntervals() {
        val interval = ModelImportProgressPolicy.REPORT_INTERVAL_BYTES

        org.junit.Assert.assertFalse(ModelImportProgressPolicy.shouldReport(interval - 1L, 0L))
        org.junit.Assert.assertTrue(ModelImportProgressPolicy.shouldReport(interval, 0L))
        org.junit.Assert.assertFalse(ModelImportProgressPolicy.shouldReport(interval + 1L, interval))
        org.junit.Assert.assertTrue(ModelImportProgressPolicy.shouldReport(interval * 2L, interval))
    }

    @Test
    fun rejectsActualStreamAboveMaximum() {
        org.junit.Assert.assertThrows(IOException::class.java) {
            ModelImportSizePolicy.validate(ModelImportSizePolicy.MAX_MODEL_BYTES + 1L, null)
        }
    }
}
