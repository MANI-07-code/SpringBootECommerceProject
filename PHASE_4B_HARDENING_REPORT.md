# Phase 4B hardening report

## Decision

The backend is ready for review and local frontend contract planning. Keep [PR 5](https://github.com/MANI-07-code/SpringBootECommerceProject/pull/5) in draft pending approval. Production deployment remains blocked. No React work, external deployment, provider activity, repository setting changes, credential rotation or permanent database migration was performed.

The checkout started clean on codex/phase-4-backend-features at 33b1ee2916be7111bc7905174ed1f1e5bc0aa31b. [The baseline workflow](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/52965035478) passed. There was no AGENTS.md in the project. The earlier 132 executions counted overlapping suites. The prior Postman result covered only selected templates. Earlier invoices used fallback code points. A MANUAL refund state was only a queue entry, with no cash settlement API.

## Changes and review

- [c67649c](https://github.com/MANI-07-code/SpringBootECommerceProject/commit/c67649c) adds admin-only evidence, V12, refund validation, invoice font embedding, reset serialization and regression checks. [5826a4b](https://github.com/MANI-07-code/SpringBootECommerceProject/commit/5826a4b) adds collection coverage and an isolated runner.
- CashController locks the order, requires delivered COD and exact evidence, and appends actor, time, reference and amount. V12 enforces a single collection per order, one reimbursement per return and unique receipt references. An evidence insert conflict rolls the payment or refund state back. A physical receipt still requires independent operator validation. There is no cash movement integration or automated correction of a mistaken attestation.
- RefundPolicy validates received units, individual allocation bounds and the cumulative coupon-adjusted entitlement. ReturnRefundWorker checks these at claim and again before recording the result. A newly issued return and its refund job share the receipt transaction. Manual COD reimbursement requires prior collection. The reconciliation queue now includes uncollected deliveries and manual or failed return cases.
- Sessions.loginAuthenticated locks the same user row as reset and compares the credential snapshot. This closes a race where an earlier password check could establish a session after revocation. Verification and reset remain separate, expiring, digest-only workflows. Live account notification delivery remains unverified.
- Checkout keeps a customer-scoped idempotency key and ordered inventory locks. The coupon row serializes limited redemptions. Direct delivery remains compatible with prior clients. Seller updates still require every line to have verified ownership. The outbox uses read-committed claims, leases and predecessor checks. Kafka consumers deduplicate by event ID. The tests exercise contention and redelivery but cannot prove deadlocks impossible under all loads.
- Invoices use embedded [Noto Sans](https://github.com/notofonts/noto-fonts) with the bundled SIL OFL. Extraction and visual inspection verified Latin, accented Latin, Greek and Cyrillic. Unsupported characters still use code points. Complex scripts, RTL layout and complete CJK coverage are unverified. A live PDF showed 2 x 179.99 less 10.00, totaling INR 349.98, and two separate return allocations of 174.99. The invoice is a purchase summary with no tax-compliance claim.

## Verification

The implementation workflow passed 134 executions. There were 64 H2 tests, 4 Redis/Kafka integration tests and 66 MySQL tests, including two populated upgrade paths through V7 and V11 to V12. Each suite reported zero failures, errors and skips. Database variants overlap. Both upgrade paths preserved the order totals and payment IDs, checked new indexes and legacy defaults, reran Flyway with no pending migrations, and validated Hibernate mappings. Compose smoke passed.

All five core scans reported zero findings. Inventories contained 73 OS packages and 145 JARs in each of the app and migration images, 22 OS packages in Redis, 80 OS packages and 109 JARs in Kafka and 115 OS packages in MySQL. These results exclude the optional monitoring images below.

Local Java 17 Maven verify passed 64 tests with zero failures, errors or skips. See [hosted checks for the implementation](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/53004201327). Gitleaks reported no leaks in approximately 615236 bytes. CycloneDX inventoried 17 direct and 135 transitive dependencies. Trivy scanned all 153 packages including the application and reported zero vulnerabilities. The workflow rejects missing packages and zero coverage. Source scanning applies to the checkout, not repository history.

### Offline Postman

The running Swagger configuration linked to /api/admin/openapi. Matching HTTP methods and templated URLs found all original 61 and all three added operations on 54 paths. The 67 templates include two concrete operation variants and the schema endpoint. Newman 6.2.1 executed 99 top-level calls plus 69 CSRF requests, 168 HTTP requests in total. All 134 assertions passed with zero failures and zero skipped templates on the final build. This includes response status assertions and repeated operations, not 134 distinct business cases.

The runner provisions disposable customer, seller and admin identities. It exercises ownership denial, duplicate cash transitions, excess returns, coupon math, upload, moderation, order transitions and cancellation. The first run caught an incorrect fixture expectation and address setup order. A quick retry hit HTTP 429. The corrected run waited for a new limit window without bypassing throttling. Provider success for webhook and payment links is covered separately offline. Newman expects rejection of an invalid signature and seeds only test digests in the isolated database for email codes. It does not test real provider delivery.

For reproduction, use a new isolated stack named shop-p4b-33b1ee2 with SHOP_HTTP_PORT=18149 and SHOP_MAIL=false. Leave provider keys unset. Build the application, install Newman 6.2.1 in a disposable directory and set NODE_PATH to its node_modules. Run node scripts/phase4b-newman.cjs from the checkout after the application becomes healthy. Use a fresh sign-in window. The runner depends on the checked-in template order and writes only synthetic fixtures. Never point it at an existing personal project.

### Migration and recovery

The disposable shop_app applied all 12 versions. No applied migrations were edited. With the app stopped, a consistent ordered MySQL dump was restored into a newly created shop_restore_4b schema. Re-export produced an identical SHA-256 digest of 51e3e2c67c6e9ab3ada3ed745262577431b38fba7300e0ff94a037d6b44618ab. The rehearsal snapshot contained 30 tables, 12 successful migrations, 33 foreign keys, seven expected new named indexes, six orders and two synthetic cash records. The snapshot predates the final replay. See the [migration and rollback runbook](PHASE_4_MIGRATION_PLAN.md).

### Monitoring comparison

| Official image | Package entries | Critical | High | Medium | Low | Distinct high IDs |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Prometheus 3.17.0 | 445 | 0 | 12 | 11 | 0 | 5 |
| Grafana 13.4.1 | 1983 | 0 | 98 | 144 | 13 | 12 |

Both current official images resolved to the pinned digests in compose.monitoring.yaml. Updated Trivy scans reproduced the previous counts. The high occurrences were concentrated in Go standard-library and x/net components with additional Grafana OS findings. No severity suppression or threshold change was applied. Leave the optional overlay out of production until maintained replacement builds pass equivalent scans.

The target was up and all 12 Grafana queries succeeded. Eleven returned series. The server-error query had no samples in the observation window. Grafana, OpenAPI and Prometheus denied anonymous access with 401. The metrics endpoint rejected an invalid bearer token. Prometheus had no published host port. Other services were loopback-only. Separate temporary file secrets protected scraping and dashboard login.

## GitHub and deployment gates

The master branch API reported protected=false. Passing jobs are not enforced branch policy. Shop verification uses contents read permission. Require backend and security checks on the latest revision, up-to-date PRs, resolved conversations and independent review. Restrict direct pushes, deletion, force pushes and bypasses. Consider immutable action revisions and repository push protection. No settings were changed. Native GitHub secret-scanning entitlement and organization-level rules were not independently confirmed.

Keep credential remediation, verified restore access, monitoring replacement scans, external delivery checks and production transport review open. Test provider integrations only with [separate approval](PHASE_4_PROVIDER_CHECKS.md). The permanent ecommerce_learning database and existing backups were left untouched.
