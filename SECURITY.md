# Muna security requirements

## Scope and current protection

Protect dates, contacts, notes, future workout history, keys and backups against unauthorized access, accidental disclosure and damaged or interrupted writes. Assume Android and the device lock are trustworthy. A compromised OS or someone using an already unlocked session can expose data.

The current [vault](app/src/main/java/app/muna/Vault.java) uses an authentication-bound Android Keystore key to wrap a random vault key. `key.v1` holds the wrapped key. `dates.v1` holds AES-GCM ciphertext in app-private, backup-excluded storage. Hardware backing depends on the device. Backup and restore remain unavailable. Losing the device key can permanently lose all records.

## Rules for every change

- Require system authentication on cold start. Cancelled or failed authentication reveals nothing. Lock on screen off or after one minute in the background. Recheck elapsed time and device lock state on return.
- Protect every private window, including editors and pickers, from screenshots and recent-app previews. Clear drafts and private UI on lock. Keep personal data out of saved UI state, preferences, logs, crash reports, test fixtures and benchmark output. Use synthetic test records.
- Keep the app offline. No internet permission, automatic vault backup, plaintext temporary files, bypass unlock or unwrapped keys on disk. Review merged permissions when dependencies change.
- Use maintained, reviewed cryptographic implementations. Never reuse an AES-GCM nonce with the same key. Authenticate ciphertext before parsing. Minimize plaintext copies and lifetime; clear mutable secret buffers when done. Managed strings can remain in memory. Rust ownership alone cannot ensure erasure.
- Validate lengths, types, ranges, record IDs and schema versions at storage and JNI interfaces. Bound allocations. Keep `unsafe` Rust small and document its safety assumptions. Translate failures into safe errors; never unwind across JNI.
- Review dependency changes, advisories, licenses, native libraries and lockfiles. Record unresolved risks before release.

## Vault upgrades and locking

Version 2 keeps the existing encryption and filenames. First authenticated open converts nonempty legacy arrays. Empty vaults persist version 2 on first save. The app validates the converted document and compares staged ciphertext with the encrypted output before atomic replacement. A successful replacement leaves no legacy copy. Older builds cannot read version 2. Do not downgrade, uninstall or clear storage to troubleshoot an unlock failure.

- Lock invalidates the session, hides private UI and suppresses queued work and callbacks. A write past its final cancellation check may complete. The serial worker clears the document buffer and vault key before processing a new unlock. Managed strings and view objects may remain in memory until garbage collection.

## Remaining safeguards and release checks
- Distinguish first use from missing vault files. The current reader treats absent `dates.v1` as empty; a new vault can also lack that file. Define how initialization is recorded before changing this behavior. Never silently reset an established vault after a read or authentication failure.
- Validate legacy input and the converted result. Stage only encrypted output. Verify before atomic replacement. Preserve the prior readable vault on failure. Test repeat attempts, corruption, unknown versions, insufficient space and interruption around commit. Document downgrade limits before shipping.
- If a database is adopted, cover journals, temporary files, indexes and recovery files under the same protections. Check key management and recovery behavior before migration.

Future portable backups require a versioned, authenticated format, password-based key derivation using reviewed libraries, and validation before restore. Keep the current vault intact on wrong passwords, corruption or cancellation. Obtain explicit approval for replacement semantics first.

Track verification in [PROGRESS.md](PROGRESS.md). Report suspected vulnerabilities privately to the maintainer. Do not publish real records, keys or vault files.
