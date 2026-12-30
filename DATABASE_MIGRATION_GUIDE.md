# Controlled V1 to V7 migration

**This is a plan. Do not execute against ecommerce_learning without explicit approval.** The existing Windows app still targets the original data. Never run the Compose migration job against this service. No automatic baseline, clean, reset or reverse SQL is appropriate.

## Current evidence

On Windows MySQL 8.0.45 the account ecommerce_app@127.0.0.1 has only SELECT, INSERT, UPDATE and DELETE on ecommerce_learning. The read-only comparison with the reviewed V1 schema on isolated MySQL returned 97 rows on both sides and no differences. The comparison covered table and column names, SQL types, nullability, extra attributes, referenced columns and index column lists with uniqueness. It did not compare every default, collation, trigger or foreign key action. One order was present for 179.99. Invalid prices or quantities and duplicate non-null provider references each returned zero conflicts.

The eleven starting tables are users, roles, user_role, addresses, category, products, carts, cart_items, orders, order_items and payments. scripts/phase1-schema.sql matches V1 after newline normalization.

| Version | Change and review |
|---|---|
| V1 | Original schema. Baseline only after establishing compatibility. Empty databases use normal migration from V1. |
| V2 | Stock, price and quantity checks, owner index and unique provider references. Resolve exceptions explicitly first. |
| V3 | outbox, processed_event, notification and order_history. Historical orders do not acquire invented event histories. |
| V4 | auth_session, refresh_token and auth_limit. Old access tokens lack a session ID. Plan a login cutover. |
| V5 | payment_intent and reference-based backfill. Manually review unresolved links or missing references. |
| V6 | seller_snapshot backfill from current products and refund_request. Audit changed seller ownership before allowing historical fulfillment. |
| V7 | Preserve snapshots as unverified, add capture evidence and an audit trail, quarantine open legacy refunds. Stop all old workers first. See [review procedure](PHASE_3B_HARDENING.md). |

Expect 20 application tables and flyway_schema_history. Check row counts and relationships rather than table count alone.

## Rehearsal

UpgradeIT runs only on an empty shop_upgrade on the designated loopback Docker ports. It loads the reviewed V1 SQL without history, populates all eleven tables with representative data, explicitly baselines at version 1, applies five migrations, validates checksums, asserts zero changes on another migrate and verifies a joined customer, role, address, cart, inventory, seller, payment and order result. Hibernate then validates entity mappings using Spring's physical naming convention. This is a synthetic rehearsal. A restore rehearsal using an actual protected backup remains necessary before cutover.

## Approved maintenance procedure

1. Obtain a maintenance window, a rollback owner and specific permission for the persistent change. Identify writers, stop the original app and background writers with permission, and recheck the schema and customer/order totals. Record grants, all table counts, stock totals, amount sums, distinct transaction references and pending workflows. Keep these records private.
2. Use a dedicated authorized backup identity and a protected, encrypted location outside Git and OneDrive. In PowerShell, use the native client's password prompt and binary-safe result file. Never put the password in a command. Configure the reviewed backup location and username first.

```powershell
$bin = 'C:\Program Files\MySQL\MySQL Server 8.0\bin'
$file = Join-Path $env:SHOP_PROTECTED_BACKUP_DIR ("learning-" + [guid]::NewGuid() + ".sql")
& "$bin/mysqldump.exe" --no-defaults --host=127.0.0.1 --ssl-mode=REQUIRED --user=$env:SHOP_BACKUP_USER --password --single-transaction --quick --no-tablespaces --set-gtid-purged=OFF --skip-add-drop-table --routines --events --triggers --result-file=$file ecommerce_learning
if ($LASTEXITCODE -or !(Get-Item $file).Length) { throw 'Backup failed' }
Get-FileHash $file -Algorithm SHA256
```

3. Inspect object definitions for external schema references and definers. Restore to an empty, isolated MySQL server using the mysql client's SOURCE command from that recovery schema. Keep all network workers and providers off. Compare the snapshot, constraints, indexes and totals. Do not proceed if restoration or comparisons fail.
4. Use a separate short-lived migration identity scoped only to this schema. Review the SQL for CREATE, ALTER, INDEX, REFERENCES and required DML including history writes. Keep those rights off ecommerce_app. Use a trusted Flyway installation compatible with the project and a protected configuration supplied outside the repo. Set the target schema explicitly and locations to filesystem:src/main/resources/db/migration. Set cleanDisabled=true and baselineOnMigrate=false. Inspect info before any change. Only for an exact V1 schema with no history, run `flyway -baselineVersion=1 baseline`. If history exists, validate it instead. Run `flyway migrate`, `flyway validate`, `flyway info`, then `flyway migrate` again expecting zero pending changes. First perform this on the restored copy.
5. After a successful rehearsal and explicit cutover approval, repeat on the frozen target using a fresh backup. Reconcile all eleven original tables, IDs, line extensions, order amounts, foreign keys, inventory and provider mappings. Verify V7 and remove elevated access. Launch the restricted application with Hibernate validate. RoleSetup can insert missing roles. Verify health and a controlled login before resuming writes.

## Recovery

MySQL DDL can commit independently. On a failure, keep writers off, preserve the failed state and identify the last applied statement. Do not blindly repair Flyway checksums or rerun a partial script. Restore the known-good snapshot on a separate empty server, verify counts and financial invariants, and obtain approval before redirecting the prior application to that recovered database. If writes resumed, reconcile later orders and provider effects first. Never overwrite the original database during recovery.

References include [Flyway baseline](https://documentation.red-gate.com/flyway/reference/commands/baseline) and [MySQL backup options](https://dev.mysql.com/doc/refman/8.0/en/mysqldump.html).
