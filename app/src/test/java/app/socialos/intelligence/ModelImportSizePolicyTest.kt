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
        org.junit.Assert.assertFalse(ModelImportProgressPolicy.shouldReport(0L, Long.MAX_VALUE))
    }

    @Test
    fun storagePreflightReservesSpaceForModelAndSafetyCushion() {
        val reserve = ModelImportStoragePolicy.REQUIRED_RESERVE_BYTES
        val model = 512L * 1024L * 1024L

        org.junit.Assert.assertTrue(ModelImportStoragePolicy.canStart(model + reserve, model))
        org.junit.Assert.assertFalse(ModelImportStoragePolicy.canStart(model + reserve - 1L, model))
        org.junit.Assert.assertTrue(ModelImportStoragePolicy.canStart(reserve, null))
        org.junit.Assert.assertFalse(ModelImportStoragePolicy.canStart(reserve - 1L, null))
        org.junit.Assert.assertFalse(ModelImportStoragePolicy.canStart(reserve * 2L, -1L))
    }

    @Test
    fun storagePreflightUsesOverflowSafeSubtraction() {
        val reserve = ModelImportStoragePolicy.REQUIRED_RESERVE_BYTES

        org.junit.Assert.assertTrue(
            ModelImportStoragePolicy.canStart(Long.MAX_VALUE, Long.MAX_VALUE - reserve)
        )
        org.junit.Assert.assertFalse(
            ModelImportStoragePolicy.canStart(Long.MAX_VALUE, Long.MAX_VALUE - reserve + 1L)
        )
    }

    @Test
    fun storageReserveIsRecheckedAtExactBoundary() {
        val reserve = ModelImportStoragePolicy.REQUIRED_RESERVE_BYTES

        org.junit.Assert.assertTrue(ModelImportStoragePolicy.hasReserve(reserve))
        org.junit.Assert.assertFalse(ModelImportStoragePolicy.hasReserve(reserve - 1L))
    }

    @Test
    fun rejectsActualStreamAboveMaximum() {
        org.junit.Assert.assertThrows(IOException::class.java) {
            ModelImportSizePolicy.validate(ModelImportSizePolicy.MAX_MODEL_BYTES + 1L, null)
        }
    }
}
