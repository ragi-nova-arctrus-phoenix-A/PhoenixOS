# Database Access Caller Audit

Audit baseline: `feature/process-database-maintenance-gate` at `826ca0fb92c4f511a85dc2188e16e8f0566d0ae6`.

## Executive finding

The process-wide maintenance gate cannot safely be connected only to `LocalDatabase.get()`. The application obtains Room DAOs in multiple Compose screens and coroutine paths, and some callers pass DAO instances into longer-running helpers. A maintenance lease must cover the complete operation, not merely database construction or DAO lookup.

This document records the original caller inventory. On the migrated branch, all five primary UI callers have since been moved to scoped access and `LocalDatabase.get()` enforces an access marker. Backup/restore and live database-file maintenance remain unavailable until lifecycle ownership, startup recovery and the full fault matrix are complete.

## Database construction and lifecycle

- `app/src/main/java/app/socialos/security/LocalDatabase.kt` is the only Room construction point found in the main Kotlin source tree.
- `LocalDatabase.get(context)` lazily creates and caches a process-wide `SocialDatabase` using SQLCipher and migrations through schema v14.
- There is no controlled close/reset/reopen API in the current singleton.
- `MainActivity.onCreate()` calls `setContent { PhoenixOSHome() }` immediately. The initial DB read happens later in a Compose `LaunchedEffect`; there is no pre-Compose recovery barrier.
- No custom Application startup coordinator is present in the inspected manifest/startup implementation.

## Direct access call sites

The direct `LocalDatabase.get(context)` call sites are concentrated in these UI files:

| File | Access pattern / migration concern |
| --- | --- |
| `MainActivity.kt` | Startup style analysis, contacts/media/style-review reads, import and media persistence, and user-triggered review/import operations. Multiple independent coroutine paths; migrate in coherent groups and keep each lease across all DAO calls in one logical operation. |
| `LocalAiHomeScreen.kt` | Initial conversation/contact load and conversation/person context assembly. Context assembly calls the memory indexer and performs several related DAO reads; one lease must cover the whole assembly/indexing operation. |
| `ContactsManagerCard.kt` | Contact/profile loading, insight analysis and evidence retrieval, review/accept/dismiss/delete actions, identity linking and avatar updates. Several helpers retain DAO references across multiple calls. |
| `ConversationArchiveCard.kt` | Conversation listing and message retrieval. Keep the access lease through both related reads. |
| `RelationshipMapCard.kt` | People/link loading and confirmed relationship create/edit/delete actions. |

## DAO and helper boundaries

- `MessageRepository` accepts a `MessageDao` in its constructor. Its caller must own the lease for the complete repository operation; handing a DAO to the repository must not outlive the lease.
- `ConversationMemoryIndexer` accepts `MessageDao` and `ArchiveDao` parameters and performs multiple suspend DAO operations. Its caller must hold one lease across the full indexing call.
- The DAO interfaces expose suspend database methods. The inspected DAO declarations do not expose Room `Flow` return types, but any future Flow query must hold a lease for the full collection lifetime.
- The analysis and media helper classes inspected in this audit do not construct Room or call `LocalDatabase.get()` directly; where they receive DAO/database-derived data, lease ownership remains with their caller.

On the migrated branch, the `ContactsManagerCard` profile path now reads bounded message inputs under an access lease, runs `CommunicationPatternAnalyzer` and `LocalPersonInsightAnalyzer` after the read lease closes, then reacquires access only for evidence and insight persistence. CPU-bound analysis therefore no longer holds the process-wide database gate while it runs.
- Temporary media cache cleanup and temporary media processing do not directly access Room in their current implementations.

## Required migration sequence

1. Introduce a single lease-scoped database operation API that safely acquires access without blocking the Android main thread and retains the lease across coroutine suspension.
2. Migrate the smaller screen-level accessors first, preserving existing transaction boundaries and moving DAO references inside the lease scope.
3. Migrate `LocalAiHomeScreen` and `ContactsManagerCard`, ensuring indexing, evidence reads and all dependent DAO calls stay within one lease.
4. Migrate `MainActivity` in separately testable groups: startup reads, style-review workflow, import persistence, media persistence and screenshot import.
5. Search the complete main and test source trees again for `LocalDatabase.get`, `Room.databaseBuilder`, `SocialDatabase`, DAO acquisition, repository constructors and Flow collection. No unleased production access may remain.
6. Add tests proving cancellation, exceptions and coroutine suspension always release leases, and that a queued maintenance request blocks later access until current work drains.
7. Only after the caller audit is clean, add controlled Room close/reopen and maintenance lifecycle ownership.
8. Add a pre-Compose startup recovery coordinator; do not allow UI, workers or background tasks to open Room before recovery completes.
9. Integrate the journal, rollback-key custody, file-set fingerprint observer and recovery planner only after the gate and Room lifecycle are enforced.
10. Keep backup/restore UI disabled until the interrupted-restore fault-injection matrix and database/key-pair integrity checks pass.

## Safety constraints

- Never treat wrapping `LocalDatabase.get()` alone as quiescence.
- Never keep a DAO reference after its access lease closes.
- Never release a lease before a suspend operation or transaction completes.
- Never perform database-file rename/delete/fingerprint maintenance while Room may still be open.
- Preserve the main database and all SQLite sidecars as one consistent file set.
- Keep the previous wrapped key and database rollback material until candidate verification and cleanup commit are durable.
- Do not claim restore safety or enable backup/restore based on this audit document; it records the migration boundary only.
