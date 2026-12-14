# Database access and startup audit

Status: repository-wide Kotlin source scan on branch \`feature/screenshot-row-removal\` at commit \`1f0cb583a8bb654cf19d7149d199bc2052230968\`, covering all 47 files under \`app/src/main/java\`. This is a source inventory, not an implementation of restore recovery or proof against reflective/third-party runtime access.

## Findings

### Database lifecycle

- \`app/src/main/java/app/socialos/security/LocalDatabase.kt\` exposes a process-wide \`SocialDatabase\` singleton through \`LocalDatabase.get(context)\`.
- The singleton is created lazily with Room and SQLCipher, using \`DatabaseKeyStore.getOrCreatePassphrase(context)\`, a \`SupportFactory\`, the filename \`phoenixos.db\`, and sequential migrations through schema version 14.
- The singleton caches one Room instance. `LocalDatabase.get()` now requires an ACCESS marker issued by the exact process-wide `DatabaseAccess` gate; a separately constructed `DatabaseAccessScope` cannot authorize access.
- PR #19 adds a synchronized `closeForMaintenance()` hook that requires a MAINTENANCE marker from that same process-wide gate. It clears the cached instance only after Room closes successfully.
- An internal named-database overload supports isolated close/reopen instrumentation without touching `phoenixos.db`.
- The accessor still has no startup-readiness barrier. Normal opens are not yet held behind crash-recovery journal inspection.

### Application startup

- \`app/src/main/AndroidManifest.xml\` declares \`.MainActivity\` as the launcher activity and does not declare a custom \`Application\` subclass.
- \`MainActivity.onCreate\` calls \`setContent { PhoenixOSHome() }\` immediately.
- The initial database open currently occurs in a \`LaunchedEffect(Unit)\` inside \`PhoenixOSHome\`, after Compose content has begun. That effect opens Room and reads trusted outgoing messages for communication-style analysis.
- Other Compose effects and user-triggered coroutine paths independently call \`LocalDatabase.get(context)\`. Therefore a UI loading flag or a single guarded startup effect would not provide a process-wide maintenance barrier.
- The existing startup effect also performs temporary-media cleanup before its database attempt. That cleanup is separate from database recovery and should remain bounded and independent.

### Repository-wide database access inventory

A scan of all 47 Kotlin files under \`app/src/main/java\` found direct \`LocalDatabase.get(context)\` calls in these five UI/source files:

- \`MainActivity.kt\`: startup style analysis, screenshot-contact lookup, pending media, Communication Profile review queues, import persistence, media analysis state/observations, writing-style decisions and other archive operations.
- \`LocalAiHomeScreen.kt\`: archive/context retrieval and user-triggered operations.
- \`ContactsManagerCard.kt\`: profile/contact reads and writes, participant links, insight review/history and corrections.
- \`ConversationArchiveCard.kt\`: conversation list and message search/history.
- \`RelationshipMapCard.kt\`: relationship network reads, link creation and deletion.

The scan found the only \`Room.databaseBuilder\` invocation in \`LocalDatabase.kt\`. It found no \`WorkManager\`, \`CoroutineWorker\`, database \`Flow\`/DAO Flow collector, or database injection implementation in the scanned main Kotlin source. \`LocalModelRuntime\` does use a \`StateFlow\`, but it is model-runtime state, not a database Flow. This inventory should be repeated if new source files, background schedulers, or database access abstractions are introduced.

The five caller files still contain many separate call sites. In particular, UI callbacks and Compose effects can begin database operations independently; the inventory is not a reason to rely on screen-level serialization. The first production migration now scopes both conversation-list loading and selected-conversation message queries in `ConversationArchiveCard.kt` through the shared `DatabaseAccess.scope.withAccess { ... }`. DAO acquisition and each suspend query remain inside the lease; no DAO or Flow escapes. The next migration now scopes `RelationshipMapCard.kt` as well: initial contacts/link loading, confirmed-link removal, and confirmed-link save/update all acquire a lease for the complete suspend database operation. No DAO or Flow escapes. `ContactsManagerCard.kt` is now the third migrated production caller. Its refresh/profile reads, communication-pattern and insight evidence queries, insight generation/update actions, contact/participant edits, avatar changes, and deletion operations all execute within scoped access blocks; multi-query DAO work stays inside one lease. `LocalAiHomeScreen.kt` is now migrated: initial conversation/contact reads and context retrieval are lease-scoped. The production `ConversationMemoryIndexer` entry point now acquires a separate process-wide lease for each bounded database read/write batch, performing token extraction and signal classification between leases rather than holding a lease for a full archive scan. `MainActivity.kt` is now the fifth migrated production caller. Startup style loading, conversation/media/profile reads, WhatsApp import preview, screenshot/media writes, writing-style review actions, and both import transaction helpers now hold leases across their complete database operations. All five primary UI caller files enumerated in this audit have been migrated. MainActivity's writing-style comparisons and Local AI's query expansion/context ranking are also performed outside DB leases. A fresh repository-wide search plus service/worker/DAO-retention lifecycle audit is still required before maintenance can be enabled.

## Lease migration progress

- `DatabaseAccess` now owns the single process-wide `DatabaseMaintenanceGate` and its `DatabaseAccessScope`.
- `ConversationArchiveCard` is the first migrated production caller. Its list and message-query operations each hold an access lease for the complete suspend operation.
- `RelationshipMapCard.kt` is now the second migrated production caller; refresh, removal and save operations are lease-scoped.
- `ContactsManagerCard.kt` is now migrated; its database reads/writes and multi-query operations are lease-scoped.
- `LocalAiHomeScreen.kt` is now migrated; initial archive reads and retrieval queries are lease-scoped. The production memory indexer uses bounded per-batch leases, with token/signal processing outside the gate.
- `MainActivity.kt` is now migrated; startup, archive/media/profile access, writing-style review, and screenshot/WhatsApp import transactions are lease-scoped.
- All five primary UI files enumerated in this audit have been migrated. Accessor enforcement now validates the exact process-wide gate identity, so a separately constructed gate cannot authorize Room access.
- These migrations still do not permit file maintenance or restore: the controlled Room close hook exists but its Android close/reopen instrumentation must pass; repeat the repository-wide scan on the final migrated branch, audit service/worker/startup paths, and verify no DAO/Flow references escape their lease.

## Restore implications

1. A restore must be a cold-start maintenance operation. Do not rename or replace \`phoenixos.db\` while the active Room instance or any database coroutine/collector may still use it.
2. A central gate must protect the database accessor itself. UI state alone cannot protect direct DAO callers.
3. The gate must be established before Compose content can trigger database access. A custom \`Application\` startup coordinator is a candidate, but its lifecycle, failure UI handoff, and process-death behavior must be designed and tested before wiring it in.
4. The database accessor needs an explicit, synchronized lifecycle contract: block new opens, stop/cancel owned database work, close the existing Room instance, perform recovery, then allow one validated instance to open. Do not expose a generic close call that screens can invoke casually.
5. Any existing DAO/Flow work must be accounted for. A closed database does not by itself cancel arbitrary coroutines that retain a DAO or already-started operation.
6. A recovery journal must preserve the old database, SQLite sidecars as a consistent set, and the old wrapped key until the new database has reopened and passed validation.
7. Do not promote the staged wrapped key independently from the database replacement. The current key staging primitives are useful building blocks but do not constitute an atomic database/key transaction.
8. Until cold-start recovery, rollback, and interruption tests are complete, backup/restore controls must remain unavailable.

## Recommended implementation sequence

1. Add pure JVM tests for a versioned journal model and every legal/illegal phase transition.
2. Define the recovery coordinator's inputs and outcomes without touching live database files.
3. Complete Android instrumentation proving that process-wide maintenance closes Room and the next access creates a fresh instance; keep the gate-identity regression tests.
4. Add a pre-Compose startup recovery barrier through a process-owned `Application` coordinator, with explicit fail-closed state and no Room open while recovery is unresolved.
5. Implement same-filesystem staging, old-pair preservation, journalled installation, post-install SQLCipher/Room validation, and idempotent rollback.
6. Add instrumentation fault-injection tests for process interruption after every journal write, rename, and wrapped-key transition.
7. Only then connect authenticated backup import/export and expose user-facing restore UI.

## Explicit non-claims

- This inventory covers the 47 main Kotlin source files at the stated commit; it does not prove the absence of access from reflection, third-party initialization, native code, or future code.
- It does not establish that all database-backed work can currently be cancelled or drained.
- It does not establish that the live database can safely be swapped today.
- It does not implement the pre-Compose startup barrier or restore coordinator. The process-wide gate and a controlled Room close/reopen hook are implemented, but the actual lifecycle instrumentation is still awaiting latest-head CI verification.
- It does not authorize enabling backup/restore UI.
