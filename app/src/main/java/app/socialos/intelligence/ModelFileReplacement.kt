package app.socialos.intelligence

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Installs a staged model without deleting the last known-good file first.
 * If the new file cannot be installed, the previous model is restored.
 */
internal object ModelFileReplacement {
    /** Restores a known-good backup left behind by an interrupted replacement. */
    fun recover(target: File) {
        val backup = File(target.parentFile, "${target.name}.previous")
        if (!backup.exists()) return
        if (target.exists()) {
            if (!backup.delete()) throw IOException("Couldn't clear the previous model's temporary backup.")
            return
        }
        try {
            Files.move(backup.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (error: Exception) {
            if (!backup.renameTo(target)) {
                throw IOException("A previous model backup exists but couldn't be restored.", error)
            }
        }
    }

    fun replace(temporary: File, target: File) {
        val backup = File(target.parentFile, "${target.name}.previous")
        if (backup.exists()) {
            if (target.exists()) {
                if (!backup.delete()) {
                    throw IOException("Couldn't clear the previous model's temporary backup.")
                }
            } else {
                try {
                    Files.move(backup.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                } catch (error: Exception) {
                    throw IOException("A previous model backup exists but couldn't be restored.", error)
                }
            }
        }

        if (!target.exists()) {
            try {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                if (!temporary.renameTo(target)) {
                    throw IOException("Couldn't finish saving the model.")
                }
            }
            return
        }

        try {
            Files.move(target.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (error: Exception) {
            throw IOException("Couldn't protect the currently stored model before replacement.", error)
        }

        try {
            try {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                if (!temporary.renameTo(target)) {
                    throw IOException("Couldn't finish saving the new model.")
                }
            }
        } catch (installError: Exception) {
            try {
                Files.move(backup.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (restoreError: Exception) {
                installError.addSuppressed(restoreError)
                throw IOException(
                    "The new model couldn't be installed and the previous model needs manual recovery from its backup.",
                    installError
                )
            }
            throw installError
        }

        if (backup.exists() && !backup.delete()) {
            // The new model is installed; a stale backup is harmless.
        }
    }
}
