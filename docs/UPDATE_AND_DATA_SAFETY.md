# App updates and user-data safety

PhoenixOS updates must preserve the user's local data. An app update is not a reset.

## Normal update contract

A normal in-place Android update is expected to preserve app-private data when all of these remain true:

- The application ID/package name remains `app.socialos`.
- The update is signed with the same release signing identity, or a valid Android signing-key rotation lineage.
- The user installs the update over the existing app rather than uninstalling first or clearing app storage.
- The app does not intentionally delete or recreate its data directory or database.
- Database schema changes are handled by explicit, tested migrations.

A debug APK signed with a development key must not be treated as a production upgrade package. Release signing material must be backed up securely and never committed to the repository.

## Persistent data

The following are user data and must survive an ordinary in-place update:

- Imported conversations, messages, source-import records and provenance.
- People profiles, sender links, self aliases and manually confirmed relationships.
- User corrections, confirmed insights, dismissed observations and insight history.
- Conversation memory indexes and their evidence links.
- App preferences and user-selected settings.
- User-imported local model files and other explicitly retained app-private assets.

Temporary media staging files and disposable caches are not persistent user data. They may be cleaned up. Original media is not retained by default under the media zero-retention policy.

## Database migration rules

- Never use Room destructive migration in a release path.
- Every schema version must have a sequential migration path from every supported earlier version.
- A migration must preserve existing rows and relationships unless a documented, user-visible data-retention change explicitly says otherwise.
- Prefer additive changes and safe defaults. Avoid rewriting user-confirmed records.
- Keep SQLCipher and Android Keystore integration stable across normal updates.
- Test migrations using representative databases containing messages, profiles, links, evidence, corrections, media metadata and memory indexes.
- Verify foreign keys, row counts, important indexes, and the ability to read the migrated database after reopening it.
- Do not bump the schema version without adding the corresponding migration and tests.
- Keep migration operations transactional and avoid long-running model work during migration.

## Encryption key continuity

The SQLCipher passphrase is protected using Android Keystore. Normal in-place updates should retain the app's Keystore entry. Do not rotate, replace or regenerate the database key as part of an ordinary update. The current key-store code now refuses to silently create a replacement key when an existing database or wrapped-key record is present but the original key cannot be accessed. It reports a recovery-oriented error instead, leaving the encrypted archive untouched. If a future key-rotation feature is introduced, it must be an explicit, recoverable operation with validation before old key material is retired.

A reinstall, device reset, app-data clear, or loss of the Keystore key is not equivalent to an ordinary update. The current manifest disables Android automatic backup; this does not provide a recovery path for those events.

## Backup and restore (planned)

Before public release, implement an explicit encrypted backup/export and restore workflow. It should:

- Be user initiated and clearly explain what is included.
- Encrypt the archive with a user-controlled recovery secret or another documented secure mechanism.
- Include the database and retained model/settings data only where appropriate.
- Exclude temporary caches and media originals that are not retained.
- Verify archive integrity and schema compatibility before modifying current data.
- Restore into a staging area, validate it, then atomically replace or merge according to a clearly defined policy.
- Never silently overwrite a newer archive or user-confirmed corrections.
- Support a clear recovery path if restore is interrupted.
- Explain that a backup password cannot be recovered by PhoenixOS if the user loses it.

## CI APK signing status

The current GitHub Actions workflow assembles a debug APK using the runner's default Android debug signing configuration. Hosted runners are disposable, so that debug signing identity is not a supported long-term update identity. Do not assume that a debug APK from one CI run can be installed over a debug APK from a different CI run.

Before distributing repeat-installable test APKs, configure one stable test keystore through protected GitHub Actions secrets and use it consistently. Before public release, configure a separate production release key, keep it outside the repository, and verify upgrade installation from the previously signed package. Never commit a keystore, signing password or private key.

## Release and rollback policy

- Keep application ID stable.
- Increment versionCode for every distributed release.
- Maintain the release signing key and a secure recovery copy.
- Test in-place upgrade from the previous supported release, not only fresh installation.
- Test database migration with realistic populated data.
- Avoid downgrades that would reopen a database schema the older app cannot understand. If rollback is required, restore a verified backup or provide an explicit downgrade migration.
- Keep a release manifest documenting app version, database schema version, model/runtime compatibility and migration notes.

## Current state

The app currently uses Room schema version 14 with sequential migrations through 13→14, SQLCipher storage and an Android Keystore-backed passphrase. The manifest currently sets `allowBackup=false`. This is a useful privacy default but means encrypted user-controlled backup/restore is still required for uninstall/device-loss recovery. The update contract above is a release requirement; it is not yet a complete backup implementation.


## Encrypted backup envelope foundation

PhoenixOS now has a file-based encrypted backup envelope implementation in
`EncryptedBackupEnvelope`. It uses PBKDF2-HMAC-SHA256 (310,000 iterations) to derive
an AES-256 key and AES-GCM authenticated encryption. The envelope contains the SQLCipher
database passphrase and a database snapshot; the passphrase is protected by the same
user-entered backup password as the snapshot. The implementation uses bounded streaming
I/O, rejects oversized inputs, authenticates the complete payload before exposing a
restored database file, and refuses to overwrite an existing backup.

### Staged restore-key handling

`DatabaseKeyStore` now has a separate staging slot for a restored SQLCipher passphrase.
It verifies that the current wrapped key and existing Android Keystore key are usable,
wraps the candidate passphrase without changing the active key, and can either discard
the staged value or promote it with one atomic SharedPreferences edit. It refuses to
overwrite an already-staged restore key and clears temporary plaintext key buffers after
use. Instrumentation coverage exercises staging, discard, promotion, and malformed-key
rejection.

This is only a key-storage primitive. It is **not safe to use as a database restore flow**
until the app also has a durable restore journal, Room maintenance/write coordination,
WAL checkpointing, SQLCipher integrity and schema validation, atomic database-file
replacement, crash recovery, and rollback. In particular, do not replace the live database
and then rely on a later key-promotion call without a journal that can recover either side
of that boundary.

Before production use, the application still needs to:
- pause writes and checkpoint/truncate the SQLCipher WAL before taking a consistent snapshot;
- close or otherwise safely snapshot Room without racing active database operations;
- use Android's document picker for user-selected backup destinations and sources;
- protect restore staging in app-private storage and validate SQLCipher integrity/schema before swapping files;
- re-wrap the restored database passphrase with the current device's Android Keystore key;
- atomically replace the database only after validation, with rollback on interruption;
- reopen Room and verify records, user-confirmed corrections, and migrations;
- test wrong passwords, corrupted/truncated files, low storage, cancellation, and interrupted restore on both target phones.

Do not copy a live database file while Room is writing. Do not uninstall or clear app data as
a backup/restore test. Until the complete restore flow is implemented and verified, normal
in-place updates remain the supported update path and backup must not be described as ready.
