# Process-wide database maintenance gate

Status: admission-gate primitive and JVM concurrency tests; not yet wired into Room callers or restore.

## Purpose

PhoenixOS must perform encrypted database replacement only during a controlled cold start. The existing `LocalDatabase.get(context)` API returns a Room database whose DAO references can escape Compose callbacks, coroutine scopes, and Flow collectors. Preventing new calls to that accessor is not enough to prove that previously obtained DAOs have stopped using the database.

`DatabaseMaintenanceGate` introduces a process-local reader/maintenance admission protocol:

- Normal database work acquires an access lease.
- The lease must cover the entire operation, including suspension and the full lifetime of any Flow collection.
- A maintenance request prevents later readers from entering.
- Existing access leases drain before maintenance is granted.
- Multiple maintenance requests are serialized.
- Interrupted acquisition removes its pending request and restores the thread interrupt flag.
- Lease close is idempotent.

## Deliberate integration boundary

This commit adds the gate as an independently tested primitive. It does not yet guard `LocalDatabase.get`, close Room, or move database files.

The current application has many direct `LocalDatabase.get(context)` calls, and callers retain DAO references for multi-query operations. Wiring the gate into the accessor before migrating those call sites would create a false safety guarantee: the accessor's lease would end before DAO work begins.

The next integration step must migrate every database operation to a lease-scoped API, including long-lived Flow collectors and background work. Only after a repository-wide audit proves there are no unleased access paths may a coordinator acquire maintenance, close the Room instance, fingerprint the quiescent database file set, and perform a restore transition.

## Safety invariants

1. No database file mutation while any access lease is active.
2. Once a maintenance request is queued, later readers cannot starve it.
3. A maintenance lease is exclusive and remains exclusive until closed.
4. Interrupted waiters cannot leave the gate permanently closed.
5. Closing a lease more than once cannot decrement counters twice.
6. The gate itself never assumes Room is closed and never performs filesystem operations.
7. Backup/restore UI remains unavailable until the Room lifecycle, startup recovery and fault-injection matrix are complete.

## Tests

JVM tests cover draining existing access, blocking new access, idempotent release, interrupted acquisition cleanup, and serialization of concurrent maintenance requests.
