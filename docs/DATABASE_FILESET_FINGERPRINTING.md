# Database file-set fingerprinting

`DatabaseFileSetFingerprintObserver` reads the main SQLite database and the recognised
`-wal`, `-shm`, and `-journal` sidecars as one logical artifact. It streams each file
through SHA-256 with a bounded 32 KiB buffer and incorporates the ordered filename, file length,
and bytes into a versioned digest. Absolute paths and timestamps are not part of the digest.

The observer makes two complete passes and compares the file-set presence, digest, byte count,
and ordered members. It also checks each file's type, size, creation/modification times, and
file key before and after reading. A sidecar without the main database, symlink, non-regular
file, disappearing artifact, read failure, or detected mutation fails closed. A null result
means the main database and every recognised sidecar were observed absent.

**Critical lifecycle requirement:** call this only after a process-wide maintenance gate has
prevented new Room opens and all database writers have stopped, and after Room has been closed.
The double pass detects many races; it does not make concurrent database writes safe and is not
a replacement for quiescence.

This is a read-only fingerprint primitive. It does not rename, delete, validate SQLCipher,
open Room, or coordinate the restore journal/key store. The transaction coordinator must record
the resulting fingerprint only after it has established the quiescent database lifecycle.
