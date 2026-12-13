# Durable restore journal implementation

Status: journal persistence foundation only. This does not install a database, promote a key, run startup recovery, or enable backup/restore UI.

## Implemented in this change

- `RestoreJournalCodec` writes a deterministic, versioned binary record.
- The encoded body is protected by a SHA-256 integrity digest and has a strict 4 KiB size ceiling.
- Decoding rejects unknown versions, invalid magic, malformed lengths, invalid UTF-8, unknown phases, trailing bytes, invalid model fields, and checksum mismatches.
- `DurableRestoreJournalStore` uses Android `AtomicFile` for journal replacement, flushes and syncs the file descriptor before finishing the atomic write, and uses `openRead()` so AtomicFile can recover its backup after an interrupted replacement.
- A present but unreadable or corrupt journal is an error, not equivalent to “no restore in progress”.
- The journal contains transaction identifiers, phases, timestamps, and SHA-256 fingerprints only. It does not serialize passwords or plaintext SQLCipher passphrases.
- Unit tests cover round-trip, determinism, corruption, truncation, oversize data and unsupported versions. Instrumentation tests cover persistence across store instances, corruption rejection and explicit deletion.

## Important boundaries

- AtomicFile makes the journal replacement resilient; it does not make database renames and Keystore preference changes one atomic transaction.
- Journal deletion is deliberately a low-level operation. A future coordinator must call it only after independently verifying a terminal state and safely retiring all rollback artifacts.
- The current `RestorePhase` model is still incomplete for cleanup recovery. A verified new pair must remain recoverable while cleanup is pending; cleanup interruption must not make the transaction ambiguous.
- The current model and store are not wired into application startup or LocalDatabase. No claim is made that restore recovery is active.

## Next required implementation

1. Add explicit cleanup/commit terminal phases and transition tests.
2. Build a pure recovery planner that reconciles journal phase with observed live, candidate, rollback database and wrapped-key fingerprints.
3. Reject contradictory or unknown file layouts without deleting or replacing anything.
4. Add fault-injection tests for every journal write, rename and key update boundary.
5. Only then connect the planner to an accessor-level database maintenance gate and a pre-Compose startup coordinator.
