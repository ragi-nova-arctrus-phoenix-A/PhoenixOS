package app.socialos.media

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

/** Safe installer for a pinned, user-selected multilingual Whisper Tiny int8 ZIP. */
object WhisperTinyModelPack {
    const val MODEL_ID = "whisper-tiny-multilingual-int8"
    const val ENCODER_FILE = "tiny-encoder.int8.onnx"
    const val DECODER_FILE = "tiny-decoder.int8.onnx"
    const val TOKENS_FILE = "tiny-tokens.txt"
    const val CHECKSUMS_FILE = "SHA256SUMS"
    const val LICENSE_FILE = "LICENSE"

    private const val MAX_ENTRIES = 32
    private const val MAX_TOTAL_BYTES = 125L * 1024L * 1024L
    private const val MAX_ENCODER_BYTES = 20L * 1024L * 1024L
    private const val MAX_DECODER_BYTES = 95L * 1024L * 1024L
    private const val MAX_TOKENS_BYTES = 2L * 1024L * 1024L
    private const val MAX_CHECKSUMS_BYTES = 2L * 1024L
    private const val MAX_LICENSE_BYTES = 16L * 1024L

    private val modelFiles = setOf(ENCODER_FILE, DECODER_FILE, TOKENS_FILE)
    private val integrityFiles = modelFiles + LICENSE_FILE
    private val requiredFiles = integrityFiles + CHECKSUMS_FILE

    // Pinned to csukuangfj/sherpa-onnx-whisper-tiny at upstream revision
    // 65176e2deb88badc814a94058666cadccc29b61c, plus the upstream OpenAI Whisper MIT notice.
    private val pinnedSha256 = mapOf(
        ENCODER_FILE to "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434",
        DECODER_FILE to "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925",
        TOKENS_FILE to "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126",
        LICENSE_FILE to "4cee032c257507f36fc09453706ccbb936d29a2ee5d7932141e443517c1de330"
    )
    private val pinnedBytes = mapOf(
        ENCODER_FILE to 12_937_772L,
        DECODER_FILE to 89_855_401L,
        TOKENS_FILE to 816_730L,
        LICENSE_FILE to 1_062L
    )

    fun validate(directory: File): Boolean = validate(directory, pinnedSha256, pinnedBytes)

    /** Injectable expectations keep checksum verification testable with small synthetic files. */
    internal fun validate(
        directory: File,
        expectedHashes: Map<String, String>,
        expectedSizes: Map<String, Long>
    ): Boolean = runCatching {
        if (!directory.isDirectory || expectedHashes.keys != integrityFiles || expectedSizes.keys != integrityFiles) {
            return@runCatching false
        }
        val canonicalDirectory = directory.canonicalFile
        for (name in integrityFiles) {
            val file = File(canonicalDirectory, name)
            val size = file.length()
            val sizeValid = when (name) {
                ENCODER_FILE -> size in (1L * 1024L * 1024L)..MAX_ENCODER_BYTES
                DECODER_FILE -> size in (50L * 1024L * 1024L)..MAX_DECODER_BYTES
                TOKENS_FILE -> size in (100L * 1024L)..MAX_TOKENS_BYTES
                LICENSE_FILE -> size in 500L..MAX_LICENSE_BYTES
                else -> false
            }
            if (!file.isFile || file.canonicalFile.parentFile != canonicalDirectory ||
                !sizeValid || size != expectedSizes[name] ||
                sha256(file) != expectedHashes[name]
            ) return@runCatching false
        }

        val checksumFile = File(canonicalDirectory, CHECKSUMS_FILE)
        val licenseFile = File(canonicalDirectory, LICENSE_FILE)
        if (!checksumFile.isFile || checksumFile.canonicalFile.parentFile != canonicalDirectory ||
            checksumFile.length() !in 100L..MAX_CHECKSUMS_BYTES ||
            !licenseFile.isFile || licenseFile.canonicalFile.parentFile != canonicalDirectory ||
            licenseFile.length() !in 500L..MAX_LICENSE_BYTES
        ) return@runCatching false

        val manifest = parseChecksumManifest(checksumFile) ?: return@runCatching false
        if (manifest != expectedHashes) return@runCatching false

        val license = licenseFile.readText(Charsets.UTF_8)
        license.contains("MIT License") && license.contains("Copyright (c) 2022 OpenAI") &&
            license.contains("Permission is hereby granted") && license.contains("THE SOFTWARE IS PROVIDED") &&
            sha256(licenseFile) == expectedHashes[LICENSE_FILE]
    }.getOrDefault(false)

    private fun parseChecksumManifest(file: File): Map<String, String>? {
        val parsed = linkedMapOf<String, String>()
        val pattern = Regex("^([0-9a-fA-F]{64})\\s+\\*?([A-Za-z0-9._-]+)$")
        for (line in file.readLines(Charsets.US_ASCII)) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val match = pattern.matchEntire(trimmed) ?: return null
            val name = match.groupValues[2]
            if (name !in integrityFiles || parsed.put(name, match.groupValues[1].lowercase()) != null) return null
        }
        return parsed.takeIf { it.keys == integrityFiles }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }

    /** Installs into a staging directory and swaps only after full checksum and licence validation. */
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
                            require(seen.add(name)) { "Model archive contains duplicate required files." }
                            val maxBytes = when (name) {
                                ENCODER_FILE -> MAX_ENCODER_BYTES
                                DECODER_FILE -> MAX_DECODER_BYTES
                                TOKENS_FILE -> MAX_TOKENS_BYTES
                                CHECKSUMS_FILE -> MAX_CHECKSUMS_BYTES
                                LICENSE_FILE -> MAX_LICENSE_BYTES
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
            require(seen == requiredFiles) {
                "Model archive is missing required files, checksum manifest or licence."
            }
            require(validate(staging)) {
                "Imported Whisper model files failed size, checksum or licence validation."
            }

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
            estimatedBytes = modelFiles.sumOf { File(directory, it).length() },
            quantization = "int8",
            requiresNetwork = false
        )
    }
}
