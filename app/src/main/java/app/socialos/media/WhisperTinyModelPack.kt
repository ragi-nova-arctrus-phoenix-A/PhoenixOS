package app.socialos.media

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream

/** Safe installer for a user-selected multilingual Whisper Tiny int8 ZIP. */
object WhisperTinyModelPack {
    const val MODEL_ID = "whisper-tiny-multilingual-int8"
    const val ENCODER_FILE = "tiny-encoder.int8.onnx"
    const val DECODER_FILE = "tiny-decoder.int8.onnx"
    const val TOKENS_FILE = "tiny-tokens.txt"

    private const val MAX_ENTRIES = 32
    private const val MAX_TOTAL_BYTES = 125L * 1024L * 1024L
    private const val MAX_ENCODER_BYTES = 20L * 1024L * 1024L
    private const val MAX_DECODER_BYTES = 95L * 1024L * 1024L
    private const val MAX_TOKENS_BYTES = 2L * 1024L * 1024L
    private val requiredFiles = setOf(ENCODER_FILE, DECODER_FILE, TOKENS_FILE)

    fun validate(directory: File): Boolean = runCatching {
        if (!directory.isDirectory) return@runCatching false
        val canonicalDirectory = directory.canonicalFile
        val encoder = File(canonicalDirectory, ENCODER_FILE)
        val decoder = File(canonicalDirectory, DECODER_FILE)
        val tokens = File(canonicalDirectory, TOKENS_FILE)
        listOf(encoder, decoder, tokens).all { file ->
            file.isFile && file.canonicalFile.parentFile == canonicalDirectory
        } &&
            encoder.length() in (1L * 1024L * 1024L)..MAX_ENCODER_BYTES &&
            decoder.length() in (50L * 1024L * 1024L)..MAX_DECODER_BYTES &&
            tokens.length() in (100L * 1024L)..MAX_TOKENS_BYTES
    }.getOrDefault(false)

    /** Installs into a staging directory and swaps only after full validation. */
    fun install(zipInput: InputStream, allowedRoot: File): File {
        require(allowedRoot.exists() || allowedRoot.mkdirs()) {
            "Could not create the local speech-model directory."
        }
        require(allowedRoot.isDirectory) { "The speech-model root is not a directory." }
        val root = allowedRoot.canonicalFile
        val finalDirectory = File(root, MODEL_ID)
        require(finalDirectory.parentFile == root) { "Invalid model destination." }

        val staging = File(root, ".${MODEL_ID}-${UUID.randomUUID()}.staging")
        val backup = File(root, ".${MODEL_ID}-${UUID.randomUUID()}.backup")
        check(staging.mkdir()) { "Could not create a temporary model-install directory." }

        try {
            val seen = mutableSetOf<String>()
            var totalBytes = 0L
            var entries = 0
            ZipInputStream(zipInput).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries += 1
                    require(entries <= MAX_ENTRIES) { "Model archive contains too many entries." }
                    val normalized = entry.name.replace('\\', '/')
                    require(
                        normalized.isNotBlank() &&
                            !normalized.startsWith("/") &&
                            !normalized.split('/').any { it == ".." } &&
                            !normalized.contains(':')
                    ) { "Model archive contains an unsafe path." }

                    if (!entry.isDirectory) {
                        val name = normalized.substringAfterLast('/')
                        if (name in requiredFiles) {
                            require(seen.add(name)) { "Model archive contains duplicate model files." }
                            val maxBytes = when (name) {
                                ENCODER_FILE -> MAX_ENCODER_BYTES
                                DECODER_FILE -> MAX_DECODER_BYTES
                                TOKENS_FILE -> MAX_TOKENS_BYTES
                                else -> error("Unexpected model file.")
                            }
                            val destination = File(staging, name)
                            require(destination.canonicalFile.parentFile == staging.canonicalFile) {
                                "Model file escaped its staging directory."
                            }
                            FileOutputStream(destination).use { output ->
                                val buffer = ByteArray(32 * 1024)
                                while (true) {
                                    val count = zip.read(buffer)
                                    if (count < 0) break
                                    totalBytes += count
                                    require(totalBytes <= MAX_TOTAL_BYTES) {
                                        "Expanded model archive exceeds the local storage limit."
                                    }
                                    require(destination.length() + count <= maxBytes) {
                                        "A model file exceeds its allowed size."
                                    }
                                    output.write(buffer, 0, count)
                                }
                                output.fd.sync()
                            }
                        } else {
                            var ignoredBytes = 0L
                            val buffer = ByteArray(8 * 1024)
                            while (true) {
                                val count = zip.read(buffer)
                                if (count < 0) break
                                ignoredBytes += count
                                totalBytes += count
                                require(totalBytes <= MAX_TOTAL_BYTES && ignoredBytes <= 2L * 1024L * 1024L) {
                                    "Model archive contains excessive unrelated data."
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            require(seen == requiredFiles) { "Model archive is missing required Whisper files." }
            require(validate(staging)) { "Imported Whisper model files failed validation." }

            if (finalDirectory.exists()) {
                check(finalDirectory.renameTo(backup)) {
                    "Could not safely replace the existing local speech model."
                }
            }
            if (!staging.renameTo(finalDirectory)) {
                if (backup.exists()) backup.renameTo(finalDirectory)
                error("Could not activate the imported speech model.")
            }
            backup.deleteRecursively()
            return finalDirectory
        } finally {
            staging.deleteRecursively()
            if (backup.exists() && !finalDirectory.exists()) backup.renameTo(finalDirectory)
            else backup.deleteRecursively()
        }
    }

    fun metadata(directory: File): OfflineSpeechModel? {
        if (!validate(directory)) return null
        return OfflineSpeechModel(
            modelId = MODEL_ID,
            displayName = "Whisper Tiny (multilingual, int8)",
            engineId = "sherpa-onnx",
            modelDirectory = directory,
            languages = setOf("auto", "en", "hi"),
            estimatedBytes = directory.listFiles()?.sumOf { it.length() },
            quantization = "int8",
            requiresNetwork = false
        )
    }
}
