# Encrypted restore: cold-start transaction design

Status: design proposal only. This document does not enable backup or restore in the UI.

## Why restore must be a cold-start operation

PhoenixOS currently exposes Room through a process-wide singleton, and DAO/Flow access is distributed across Compose screens and background work. Closing the singleton from a restore screen is not sufficient: a retained DAO, Flow collector, coroutine, or worker can reopen the database or issue another operation after the file swap.

A restore must therefore not replace the live database inside an active app session. The safe initial implementation should stage and validate the candidate during an explicitly initiated maintenance flow, then defer installation until a controlled cold start. On the installation launch, the app must run recovery before any component capable of opening the application database is allowed to run.

## Required invariants

1. The currently active database and its active wrapped SQLCipher key remain recoverable until the new database has been opened and validated successfully.
2. The staged database and staged passphrase are a matched pair. Neither may be promoted independently.
3. Every filesystem transition is recorded in a durable journal before the next destructive transition.
4. Recovery is idempotent. Re-running startup recovery after any interruption must converge to either the complete old pair or the complete new pair.
5. No normal DAO, Flow, screen, initializer, or worker may open the application database while a restore journal is unresolved.
6. A missing, malformed, or contradictory journal must fail closed and preserve all candidate and rollback files for diagnosis; it must never guess which database/key pair to discard.
7. The old database, its sidecars, and old wrapped key are retained until the new database has passed post-install validation.
8. Passwords and plaintext SQLCipher passphrases are never written to the journal or logs.

## Proposed transaction layout

Use a private, app-internal transaction directory on the same filesystem as the live database, for example under `noBackupFilesDir/restore/`. The transaction contains:

- a versioned journal written using Android `AtomicFile` (or an equivalently crash-safe replace protocol);
- the fully decrypted candidate database;
- a candidate wrapped-key record, protected by the existing device Keystore key;
- a rollback copy of the previous database and any SQLite sidecars that must be retained;
- a rollback copy of the previous active wrapped-key record;
- metadata needed to verify file lengths, hashes, schema version, and transaction identity.

The journal contains phase and file metadata only. It must not contain plaintext secrets.

## Proposed phases

- `PREPARED`: candidate file and candidate key have been staged; active database/key are untouched.
- `VALIDATED`: SQLCipher authentication, database integrity, expected schema, and Room schema validation have all succeeded against the staged candidate.
- `INSTALLING`: startup maintenance gate is active; the old database/key pair is preserved; installation may be in progress.
- `NEW_DATABASE_INSTALLED`: candidate database is at the live path, but the candidate key has not yet been made authoritative.
- `NEW_PAIR_COMMITTED`: candidate database and candidate wrapped key are active; reopen and record-level checks remain.
- `VERIFIED`: the app reopened the database and verified expected records/schema; rollback material can now be retired.
- `ROLLED_BACK`: old database and old wrapped key have been restored and verified.

Every phase update must be durable before performing the next operation. Startup recovery must handle a crash after any individual file rename, key preference edit, or journal update.

## Candidate validation

Before scheduling cold-start installation:

1. Authenticate and decrypt the complete backup envelope into private staging. Do not expose a candidate file until the authenticated stream has reached EOF successfully.
2. Verify the candidate passphrase can open the staged database with SQLCipher.
3. Run the SQLCipher integrity check supported by the pinned SQLCipher runtime, then SQLite `PRAGMA integrity_check`.
4. Require the exact supported Room schema version (currently 14 for this branch); do not silently migrate an untrusted backup as part of initial validation.
5. Open the staged database through a temporary Room instance using the production entity definitions and expected schema, then close it cleanly. This catches Room schema mismatches beyond SQLite page integrity.
6. Verify required core tables and foreign-key consistency. Record only bounded, non-sensitive validation metadata in the journal.
7. Ensure sufficient free space for candidate, rollback copy, sidecars, and temporary validation files before scheduling installation.

Any validation failure deletes only the candidate staging material and leaves the live database/key unchanged.

## Cold-start installation and recovery

1. The application entry point checks for a restore journal before creating `LocalDatabase`, starting database-backed workers, or rendering screens that collect database Flows.
2. If no journal exists, normal startup proceeds.
3. If a valid `PREPARED` or `VALIDATED` journal exists, ask the user to resume or cancel; do not replace anything automatically unless the user already confirmed the scheduled operation.
4. For a confirmed operation, activate a process-wide startup gate and preserve the old database plus its `-wal`, `-shm`, and rollback-journal sidecars as one consistent set. The old database must have been cleanly closed/checkpointed before this point; if it cannot be proven quiescent, abort installation.
5. Persist `INSTALLING`, install the candidate database, and persist `NEW_DATABASE_INSTALLED`.
6. Promote the candidate wrapped key while retaining the old wrapped-key record in rollback storage. Do not use the current simple staged-key promotion as the entire transaction; it does not preserve the previous active value for rollback.
7. Persist `NEW_PAIR_COMMITTED`, then open the live database with the candidate key and run the same integrity/schema/Room checks again.
8. If all checks pass, persist `VERIFIED`, clear the startup gate, and only then delete rollback material.
9. If any step fails, restore the old database and sidecars and old wrapped key as a pair, reopen and verify the old database, then persist `ROLLED_BACK`. If rollback verification also fails, keep all files and show a recovery-required state without initializing the normal app.

Recovery code must be idempotent for every phase and every partially completed rename. Tests should inject interruption after each durable boundary and file/key operation.

## Snapshot/export is a separate problem

The encrypted envelope accepts an already-consistent database snapshot; it does not create one. A live copy of `phoenixos.db` is not a valid backup while Room/SQLCipher may be writing to its WAL.

The first safe restore milestone should not claim backup/export readiness. A later snapshot implementation must coordinate all database writers and readers, close or otherwise quiesce Room, checkpoint WAL, copy a consistent database, and verify the snapshot before encrypting it. Because DB access is currently distributed, a normal screen-level mutex is not sufficient. A cold-start maintenance snapshot or a central database-access gate may be required; the implementation must be tested against every DAO/Flow and background-work path before it is trusted.

## Test matrix required before UI release

- interruption before and after every journal phase update;
- interruption during each database/sidecar rename;
- interruption between database installation and key promotion;
- wrong password, truncated envelope, tampered envelope, malformed SQLCipher file;
- unsupported schema and Room schema mismatch;
- missing/invalid Android Keystore key;
- corrupted/missing journal and unexpected staging files;
- insufficient storage and filesystem rename failure;
- cancellation before installation and cancellation during preflight;
- app process death/reboot at each phase;
- successful rollback and rollback failure;
- populated database containing messages, imports, People profiles, links, evidence, user corrections, memory indexes and writing-style reviews;
- verification on both target phones.

Until this matrix passes, encrypted backup/restore must remain marked planned and must not be exposed as a working user feature.
