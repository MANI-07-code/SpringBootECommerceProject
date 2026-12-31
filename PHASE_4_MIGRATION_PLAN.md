# Phase 4 migration rehearsal

## Phase 4B runbook

V12 creates cod_evidence. Every collection is unique per order, each refund is unique per return and the receipt reference is unique across entries. No historical payment is backfilled. V1 through V11 remain unchanged. The local preflight expects 12 successful versions.

Use a separately approved change window for any permanent cutover. The following commands are templates for a MySQL operator using preconfigured login paths. All capitalized schema names are placeholders. Use a new, access-controlled encrypted backup directory with no existing files. Keep passwords outside arguments and logs.

1. Stop writes, API instances and queue workers. Confirm the host, schema and version using SELECT DATABASE(), @@hostname and SELECT version,success FROM flyway_schema_history ORDER BY installed_rank. Record per-table counts, SELECT COUNT(*),SUM(total_amount) FROM orders, payment state totals, open refund receipts, inventory, sessions and queue offsets. Stop for drift or failed history.
2. Set restrictive file permissions. Capture the frozen source using the command below. Record its checksum outside the backup directory. Never overwrite the original or an older backup.

```sh
umask 077
mysqldump --login-path=shop-backup --single-transaction --quick --hex-blob --order-by-primary --skip-comments --no-tablespaces --set-gtid-purged=OFF SOURCE_SCHEMA > before.sql
sha256sum before.sql > before.sha256
sha256sum -c before.sha256
mysql --login-path=shop-restore EMPTY_REHEARSAL_SCHEMA < before.sql
mysqldump --login-path=shop-restore --single-transaction --quick --hex-blob --order-by-primary --skip-comments --no-tablespaces --set-gtid-purged=OFF EMPTY_REHEARSAL_SCHEMA > restored.sql
cmp before.sql restored.sql
```

3. On the restored rehearsal copy only, configure a matching Flyway installation through protected environment settings. Confirm the explicit target host and database. Use FLYWAY_CLEAN_DISABLED=true, FLYWAY_BASELINE_ON_MIGRATE=false and FLYWAY_LOCATIONS=filesystem:src/main/resources/db/migration. Run flyway info, review all applied checksums and pending versions, flyway -target=11 migrate for V7 sources, then flyway -target=12 migrate, flyway validate and flyway migrate again. The last migration must be a no-op. Never use clean, repair or automatic baseline to address drift. For the disposable Compose path, use the existing one-shot migration job, which targets only shop_app.
4. Check 30 tables including Flyway history, 33 foreign keys and the seven V8–V11 named indexes. Compare all captured financial and inventory data, verify no fabricated collections, and start a single instance using Hibernate validate, SHOP_MIGRATE=false and workers off. Verify a read-only order lookup and the protected admin endpoints. Have the operator approve evidence before repeating the verified procedure on a new cutover copy. Reconfirm the original source has remained frozen.
5. Switch connections only after approval. On failure before writes resume, discard the failed cutover from service and reconnect the previous compatible release to the frozen original or a separately verified restore. After any new writes, stop all writers, preserve both copies, reconcile changes and provider receipts before a reviewed recovery. Never revert by dropping columns. Resume workers only after checking pending events and one-shot refund markers.

The Phase 4B rehearsal used a stopped disposable application, shop_app and a new shop_restore_4b schema. Both normalized dumps matched. The synthetic dump also survived an encryption and decryption check using Windows DPAPI for the current account. This local test is not a permanent recovery strategy. No permanent cutover has been approved.

V11 introduces account_action and defaults existing users to unverified without changing their login eligibility. Check that no old account inherits a verification claim. Keep provider delivery disabled during migration tests.

V10 adds merchandise_return and return_refund, plus order date and inventory indexes. Verify no historical orders receive fabricated delivery or return records. Reconcile the sum of return refund amounts against each order total before enabling background workers.

Keep ecommerce_learning offline for this rehearsal. The local preflight rejects a V7 database so the new application cannot accidentally rely on missing tables. Do not run the migration entry point against the permanent database.

1. Use a new disposable Compose project, unique volume and the isolated credentials described in DOCKER_SETUP_GUIDE.md. Check the resolved project name, port and schema before starting. Never reuse existing database volumes.
2. Run UpgradeIT against the empty shop_upgrade and shop_v6 schemas. It creates populated legacy fixtures, pauses at V7, upgrades, validates Flyway and Hibernate, and checks repeat migration. Run the default suite separately on a fresh shop_test schema.
3. V8 adds wishlist and product_review. Both enforce one row per customer and product. V9 adds coupon, a nullable order coupon code and a zero default discount for historical orders. Confirm unchanged historic totals, row counts, relationships, payment evidence and seller snapshots. Review index creation time on a representative disposable copy.
4. Stop on schema drift, failed constraints or mismatched counts. MySQL DDL can commit before a migration finishes. Preserve logs, restore a verified backup into a separate empty isolated schema and compare it with pre-migration checks. Avoid editing applied scripts or repairing history without an investigation.
5. A permanent rollout requires a separately approved maintenance window, stopped application and workers, an encrypted backup with tested restoration, preflight schema and version checks, a recovery owner, and approval of the rehearsal evidence. Keep writes paused until data, order totals, authentication and worker queues are validated. If validation fails, switch back to the verified pre-upgrade restore and compatible application version before accepting writes. Reconcile external payment events before resuming workers.
