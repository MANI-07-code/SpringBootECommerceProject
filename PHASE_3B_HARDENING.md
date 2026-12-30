# Phase 3B review and operations

## Money and fulfillment

V5 did not create an intent for a missing reference. Its backfill also could not prove capture. V6 copied the seller then attached to the product. Neither migration can reconstruct historical facts. V7 leaves the old payment fields and seller IDs intact. It flags every pre-existing line as unverified, including genuine snapshots that cannot be distinguished from the backfill. No existing order is automatically issued capture evidence.

OrderTransactions saves a verified seller ID during new checkout while the product is locked. OrderLifecycle requires a matching verified seller on every line and a valid next status. A later product transfer does not transfer the order. For uncertain or mixed ownership, an administrator must compare original invoices and fulfillment records before using the existing status endpoint. Journal records the actor and transition. Do not grant fulfillment rights by copying today's product owner.

RefundPolicy records evidence only during payment reconciliation after the link checks, a single full captured settlement and a matching waiting intent. Cancellation requires the owner and an eligible state. The server chooses the full amount. Missing or conflicting evidence results in MANUAL and REFUND_REVIEW, with a local receipt only. Stock restoration, request insertion and the audit entry share the cancellation transaction. V7 moves prior REQUESTED and CHECKING rows to MANUAL with LEGACY_REFUND_REVIEW. Completed records stay completed.

RefundWorker locks the order and request, verifies the payment, closed intent and evidence, then commits a one-use dispatch marker before a provider call. Later attempts only look up that receipt. A crash before sending can therefore require human intervention. This is intentional. Settlement checks the payment again and guards against stale attempts. Failed, manual and completed requests are never automatically sent again. The worker cannot detect refunds made independently outside the application.

## Administrator procedure

1. With an ADMIN session read GET /api/admin/reconciliation?after=0. Page by the last orderId, up to 50 per page. The view exposes statuses, review flags and the last audit code. It cannot issue a refund or change seller ownership.
2. For each exception reconcile the original invoice, amount, currency, capture and provider refund ledger in a separately authorized secure channel. Check all receipts including out-of-band transactions. Never infer a capture from PAID alone. Preserve the audit trail and record the decision in a restricted case file.
3. If evidence is missing or inconsistent, keep the case blocked. There is no automatic retry from MANUAL and no admin bypass endpoint. Any ledger correction or external action requires separate authorization and independent review. Do not reset the dispatch flag. A queued case can remain visible until reviewed data is corrected.

## Migration and recovery

Follow [the migration guide](DATABASE_MIGRATION_GUIDE.md). Stop old writers and scheduled workers before taking the protected backup. Rehearse on an isolated restore, verify checksums and compare order, stock, amount, payment, seller and refund records before and after. Verify open legacy requests were quarantined once. Test a second migrate and Hibernate validate. Never run old workers against V7. If partial DDL or reconciliation fails, keep traffic off and recover from the verified backup to a separate target. Reconcile any external activity before switching back. Production and persistent local migrations each require separate approval.

## Credentials and release boundaries

Historical master revisions including 18d0c8a, 84906bf and a6b48e3 contain literal MySQL root and JWT settings in application.properties. Treat both as compromised. No current match in src/main proves only removal from this code. It cannot establish whether an old secret is still active elsewhere.

- With approval, inventory the exact MySQL account and host grants, local Workbench profiles, legacy shop processes, scheduled backups, imports and other applications sharing that server. Migrate each consumer to its own restricted identity. Verify an independent recovery administrator and backup restore before a planned root change. Update authorized stores, reconnect and verify every dependent job. Never reuse an exposed password. Windows ecommerce_app and the separate Compose server should have independent credentials. No unrelated application was inspected.
- Replace the signing secret per environment in protected storage, revoke old session families and refresh tokens, restart all instances together, require login and test rejection of prior tokens. Logout revokes a session, not a compromised signing key. Requests already in flight can complete. Keep old history restricted and plan any history cleanup separately.
- Current BCrypt, CSRF, role checks and one-use refresh digests remain enabled. Redis aids revocation and MySQL verifies active sessions. Keep SQL bind and HTTP body logging off. Audit codes omit provider data. Protect database access since runtime DML can change audit records.
- Compose is for trusted loopback development. Plaintext Kafka, unauthenticated Redis, local HTTP cookies and the mutable application base tag need release review. Actions uses contents read and disables checkout credential persistence. Trivy scans the Maven graph and all five Compose images separately. The image gate checks expected non-root users, OS packages and nested JAR coverage for Java workloads. It fails on high or critical findings. Package scans cannot certify every standalone binary, including the Redis executable or JDK. Rebuild and rescan before deployment.

## Reproducible checks

Run the Java 17 wrapper clean verify with SHOP_TEST_PORT unset. Follow [Docker setup](DOCKER_SETUP_GUIDE.md) for CacheIT and KafkaIT and use a fresh disposable MySQL rehearsal project for UpgradeIT and *Tests. ShopFlowTests covers capture conflicts, duplicate dispatch, terminal refunds, seller changes and unauthorized review. UpgradeIT verifies populated V1 and V6 paths, data retention, repeated migration and Hibernate validation. The Compose smoke script uses COD, an isolated identity and a restart. Leave provider keys unset and mail off. Inspect the three Actions artifacts for suite reports, Maven identifiers, source-scan bytes and all five image inventories. Counts across engines overlap.
