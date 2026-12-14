# Controlled Room lifecycle: first maintenance close hook

This change adds one narrowly scoped lifecycle primitive: `LocalDatabase.closeForMaintenance()`.

## Contract

- The caller must already hold the process-wide exclusive maintenance lease through `DatabaseAccess.scope.withMaintenance { ... }`.
- The method independently checks the propagated `MAINTENANCE` lease marker. An ordinary access lease is not sufficient.
- It synchronizes on the same `LocalDatabase` monitor used by lazy instance creation.
- If an instance exists, it calls `RoomDatabase.close()` before clearing the cached singleton.
- If close throws, the cached reference is not cleared, allowing the failure to remain visible rather than pretending the database is closed.
- It does not create a new database. The next normal access lease lazily opens a fresh Room instance after maintenance completes.

## What this does not guarantee

This hook is not a restore coordinator and does not make file replacement safe by itself.

- The maintenance gate only drains operations that obey the shared `DatabaseAccessScope`.
- It cannot revoke a `SocialDatabase`, DAO, cursor, or other database-backed object retained outside its lease.
- It does not close arbitrary third-party connections or stop unregistered workers.
- It does not install a startup barrier before Compose.
- It does not perform WAL checkpointing, sidecar preservation, file renames, key promotion, validation, rollback, or journal recovery.
- It does not make a warm-process restore supported.

All production callers must continue to keep DAO/database references inside access scopes. A fresh repository-wide scan and a service/worker/child-coroutine audit remain mandatory before enabling maintenance.

## Required follow-up sequence

1. Added `LocalDatabaseMaintenanceLifecycleTest`: it opens a uniquely named encrypted Room database under an access lease, closes it under exclusive maintenance, and verifies a later access lease receives a distinct open instance. CI must pass before this lifecycle primitive is considered verified.
2. Add a process-owned database operation registry/cancellation policy if any database work can outlive its caller's scoped block.
3. Introduce a custom `Application` startup coordinator or equivalent process entry point that completes journal recovery before `MainActivity` calls `setContent`.
4. Keep the app in a database-unavailable state when recovery cannot be completed; do not open Room as a fallback.
5. Integrate the durable journal, file-set observer, rollback-key custody and recovery planner only after lifecycle ownership is tested.
6. Add fault-injection instrumentation for interruption around every close, sidecar, rename and wrapped-key transition.

## Explicit safety boundary

Backup/restore must remain unavailable. This hook is a controlled close primitive only; it does not authorize live file swaps or prove restore atomicity.