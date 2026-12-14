# Coroutine-Scoped Database Leases

## Purpose

`DatabaseAccessScope` is the coroutine-facing adapter for the process-wide `DatabaseMaintenanceGate`. It keeps a lease alive for the entire suspend block rather than only while obtaining the Room singleton or DAO references.

Example migration shape:

```kotlin
databaseAccessScope.withAccess {
    val database = LocalDatabase.get(context)
    val messages = database.messageDao().getMessages(conversationKey)
    // Keep every related DAO call and Flow collection inside this block.
}
```

The sample is an API shape, not evidence that production callers have been migrated.

## Guarantees

- Access and maintenance admission run on the configured dispatcher (IO by default).
- Blocking gate acquisition uses coroutine-aware thread interruption through `runInterruptible`.
- Cancellation while waiting interrupts the condition wait; interrupted access acquisition does not create a lease.
- Cancellation while waiting for maintenance removes the pending-maintenance count.
- Access and maintenance scopes install distinct coroutine-propagated markers that follow suspension and dispatcher changes, and restore the previous thread-local state on exit.
- Each marker carries the identity of the exact `DatabaseMaintenanceGate` that issued it.
- `LocalDatabase.get()` accepts only an ACCESS marker issued by the private gate owned by the process-wide `DatabaseAccess` singleton. Constructing another `DatabaseAccessScope` with a different gate cannot authorize access to the process Room singleton.
- The maintenance close hook accepts only a MAINTENANCE marker issued by that same process-wide gate. A maintenance marker never authorizes Room access.
- The marker is an accessor guard only: it cannot prevent callers from retaining a database or DAO after leaving the block. Callers must keep all DAO work inside the lease and must not return DAO/database references.
- Access leases remain held across suspend DAO calls and Flow collection inside the block.
- Both access and maintenance leases release in `finally`, including exceptions and cancellation.
- The underlying gate remains process-local and does not close Room, cancel workers, or manipulate database files.
- Conversation-memory indexing uses a short process-wide access lease for each bounded read/write batch; token extraction and signal classification run between leases.

## Caller contract

- Do not return a DAO or database object from the block.
- Do not launch child work that outlives the block while retaining a DAO.
- Collect Room Flows entirely inside the access block.
- Keep a complete logical operation inside one access block where multiple DAO calls must be coordinated.
- Keep exclusive maintenance work entirely inside a maintenance block.
- Do not call `LocalDatabase.get()` outside a lease after a caller is migrated.

## Production migration progress

`DatabaseAccess` provides the single process-wide gate/scope instance. `ConversationArchiveCard`, `RelationshipMapCard`, `ContactsManagerCard`, and `LocalAiHomeScreen` are now migrated production callers. Archive loading and message searches; relationship-map loading, connection removal and save/update; contact/profile/insight reads and writes; and initial/context-preparation work for Local AI all acquire leases and keep DAO acquisition plus complete suspend database work inside them. Multi-query operations use a single lease, and no DAO object or Flow escapes. `MainActivity` is now the fifth migrated production caller. Startup style loading, conversation/media/profile reads, import preview, media/screenshot writes, writing-style review actions, and screenshot/WhatsApp import transaction helpers now keep database operations inside scoped leases. All five primary UI callers identified in the audit use the shared scope, and `LocalDatabase.get()` rejects calls unless the marker comes from the exact process-wide gate. Conversation-memory indexing also uses per-batch process-wide leases. The expanded 55-file main-source scan found Room construction only in `LocalDatabase.kt` and direct `LocalDatabase.get()` use only in the five migrated UI files. A worker/service/startup and DAO-retention review remains required before maintenance can be enabled.

## Integration boundary

The scope API is now used by all five primary UI caller files identified in the database audit, and `LocalDatabase.get()` rejects calls unless the lease marker was issued by the process-wide gate. Maintenance blocks cannot call `LocalDatabase.get()`; a future lifecycle coordinator must explicitly close Room before filesystem maintenance and reopen it only after recovery/validation. This is a meaningful enforcement boundary, but it does not make escaped DAO/database references safe. The original repository-wide inventory must still be repeated on the migrated branch, including any newly introduced services, workers, startup hooks, and retained DAO/Flow references. The accessor guard must remain disabled from release use until the complete migration chain and its instrumentation checks pass.

Controlled Room close/reopen, startup recovery before Compose, and restore coordinator integration remain separate follow-up work. Backup/restore must remain unavailable until those stages and the fault-injection matrix are complete.
