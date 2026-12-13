# Durable restore journal implementation

Status: journal persistence foundation only. This does not install a database, promote a key, run startup recovery, or enable backup/restore UI.

## Implemented in this change

- `RestoreJournalCodec` writes a deterministic, versioned binary record.
- The encoded body is protected by a SHA-256 integrity checksum and has a strict 4 KiB size ceiling.
- Decoding rejects unknown versions, invalid magic, malformed lengths, invalid UTF-8, unknown phases, trailing bytes, invalid model fields, and checksum mismatches.
- `DurableRestoreJournalStore` uses Android `AtomicFile` for journal replacement, flushes and syncs the file descriptor before finishing the atomic write, and uses `openRead()` so AtomicFile can recover its backup after an interrupted replacement.
- A present but unreadable or corrupt journal is an error, not equivalent to “no restore in progress”.
- The journal contains transaction identifiers, phases, timestamps, and SHA-256 fingerprints only. It does not serialize passwords or plaintext SQLCipher passphrases.
- Unit tests cover round-trip, determinism, corruption, truncation, oversize data and unsupported versions. Instrumentation tests cover persistence across store instances, corruption rejection and explicit deletion.

## Important boundaries

- The SHA-256 checksum detects accidental corruption and incomplete writes; it is not a keyed MAC or signature and must not be described as protection against an attacker who can rewrite the journal and recompute the checksum.
- AtomicFile makes the journal replacement resilient; it does not make database renames and Keystore preference changes one atomic transaction.
- Journal deletion is deliberately a low-level operation. A future coordinator must call it only after independently verifying a terminal state and safely retiring all rollback artifacts.
- The phase model now distinguishes `VERIFIED`, `CLEANUP_PENDING`, and `COMMITTED`. Rollback phases still record database and key restoration separately.
- `RestoreRecoveryPlanner` is a pure, conservative decision table. It checks the six observed live/candidate/rollback database and wrapped-key fingerprints against the journal and refuses incomplete observations, unknown fingerprints, orphaned transaction artifacts, and unsupported layouts.
- The planner covers the key rename/checkpoint windows on the forward path and the separately recorded rollback path. It only returns an action; it never performs a rename, deletes a file, promotes a key, or claims SQLCipher/Room validation.
- This branch adds durable rollback custody to `DatabaseKeyStoreBackend`: staging writes the candidate wrapped key, previous wrapped key, and transaction ID in one synchronous preferences commit; promotion retains the previous wrapped key; rollback restores it atomically; explicit retirement requires the expected active-key fingerprint and matching transaction ID.
- The rollback blob remains AES-GCM-wrapped by the existing Android Keystore key. The store exposes SHA-256 fingerprints of the decoded wrapped blobs so a coordinator can bind operations to the journal. Commit and rollback operations are idempotent across the preference-commit/journal-checkpoint crash window.
- This key-store primitive is not yet connected to the database transaction coordinator. The planner remains a decision table only, and callers must still verify database state before retiring rollback material.
- The model, store, and planner are not wired into application startup or LocalDatabase. No claim is made that restore recovery is active.

## Next required implementation

1. Verify this rollback-custody primitive under Android instrumentation and add process-death/fault-injection coverage around each SharedPreferences commit.
2. Add fault-injection tests for every journal write, database/sidecar rename, wrapped-key snapshot/promotion/restore and cleanup boundary.
3. Implement a filesystem observer that hashes database main files and the complete SQLite sidecar set consistently while Room is closed.
4. Connect planner actions to a coordinator that rechecks preconditions immediately before each operation and persists the next phase after each durable boundary.
5. Only then connect the coordinator to an accessor-level database maintenance gate and a pre-Compose startup coordinator.
