# Phase 4 migration rehearsal

V11 introduces account_action and defaults existing users to unverified without changing their login eligibility. Check that no old account inherits a verification claim. Keep provider delivery disabled during migration tests.

V10 adds merchandise_return and return_refund, plus order date and inventory indexes. Verify no historical orders receive fabricated delivery or return records. Reconcile the sum of return refund amounts against each order total before enabling background workers.

Keep ecommerce_learning offline for this rehearsal. The local preflight rejects a V7 database so the new application cannot accidentally rely on missing tables. Do not run the migration entry point against the permanent database.

1. Use a new disposable Compose project, unique volume and the isolated credentials described in DOCKER_SETUP_GUIDE.md. Check the resolved project name, port and schema before starting. Never reuse existing database volumes.
2. Run UpgradeIT against the empty shop_upgrade and shop_v6 schemas. It creates populated legacy fixtures, pauses at V7, upgrades, validates Flyway and Hibernate, and checks repeat migration. Run the default suite separately on a fresh shop_test schema.
3. V8 adds wishlist and product_review. Both enforce one row per customer and product. V9 adds coupon, a nullable order coupon code and a zero default discount for historical orders. Confirm unchanged historic totals, row counts, relationships, payment evidence and seller snapshots. Review index creation time on a representative disposable copy.
4. Stop on schema drift, failed constraints or mismatched counts. MySQL DDL can commit before a migration finishes. Preserve logs, restore a verified backup into a separate empty isolated schema and compare it with pre-migration checks. Avoid editing applied scripts or repairing history without an investigation.
5. A permanent rollout requires a separately approved maintenance window, stopped application and workers, an encrypted backup with tested restoration, preflight schema and version checks, a recovery owner, and approval of the rehearsal evidence. Keep writes paused until data, order totals, authentication and worker queues are validated. If validation fails, switch back to the verified pre-upgrade restore and compatible application version before accepting writes. Reconcile external payment events before resuming workers.
