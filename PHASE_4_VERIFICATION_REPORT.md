# Phase 4 verification

**Historical baseline.** Use the [Phase 4B report](PHASE_4B_HARDENING_REPORT.md) for the current branch. Phase 4B adds V12, 3 cash evidence operations, an embedded invoice font, review queue coverage, sign-in locking and a complete offline Newman runner. The counts below describe the earlier revision only.

## Scope and release state

Branch [codex/phase-4-backend-features](https://github.com/MANI-07-code/SpringBootECommerceProject/tree/codex/phase-4-backend-features) targets master in [draft PR 5](https://github.com/MANI-07-code/SpringBootECommerceProject/pull/5). [PR 4](https://github.com/MANI-07-code/SpringBootECommerceProject/pull/4) merged as ff44fb1 after the expected SHA, workflow diff, conflict status and [PR checks](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/52955833324) were verified. [Master push](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/52959448467) passed. Master protection was disabled and was left unchanged.

## Evidence for code revision bfa8064

Hosted CI passed 132 executions across 63 H2 tests, four Redis/Kafka integration tests and 65 MySQL tests including both upgrade paths. The Compose smoke check passed. The five core image scans returned no findings with the following inventories.

| Image | OS packages | JAR packages |
| --- | ---: | ---: |
| Application | 73 | 145 |
| Migration | 73 | 145 |
| Redis | 22 | 0 |
| Kafka | 80 | 109 |
| MySQL | 115 | 0 |

- Java 17 Maven verify on H2 passed 63 tests, zero skipped, errors or failures. This includes the original 55 default tests. Repeated runs and database variants overlap.
- Fresh isolated MySQL applied 11 migrations and had 29 tables including Flyway history. Docker app, database, Kafka and Redis became healthy. No migration or reset of ecommerce_learning was performed.
- An initial live delivery encountered an outbox gap-lock deadlock. The claim now uses READ_COMMITTED. Repeat deliveries succeeded with active workers. At the final sample, 29 events were DONE and 29 had inbox records. This limited run does not prove absence of future contention.
- A live discounted COD order totaling INR 349.98 was split into two INR 174.99 manual return cases. No money was transferred. Concurrent tests enforce one last-unit return, one mocked refund and one contested coupon use.
- Newman 6.2.1 exercised sign-in and 15 selected Phase 4 templates with seven CSRF requests on a synthetic administrator fixture. The initial promise-based pre-request scripts failed for writes. Callback scripts passed 16 of 16 assertions in the corrected run. Other templates require role or state fixtures and were not all executed. Historical 59-assertion results are separate.
- Authenticated HTTP verified the Swagger redirect, HTML, swagger-config and OpenAPI schema with 61 operations on 52 paths. MockMvc checked access restrictions. No visual browser interaction with Try it out was tested.
- Prometheus reported target up. Grafana provisioned 12 panels. Every panel query returned at least one series through the Grafana data source. The dashboard was verified by API, without a browser screenshot.
- [Hosted verification](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/52963960621) scanned approximately 566235 source bytes with Gitleaks, zero leaks. CycloneDX found 17 direct and 135 transitive Maven dependencies. Trivy scanned all 153 packages including the application and reported no findings. A passing scan is limited to the inventory, database and time tested.

## Feature status

| Area | Status | Boundary |
| --- | --- | --- |
| Reconciliation visibility and refund review | Implemented and verified | Manual payment intents and review states tested |
| Swagger and OpenAPI | Implemented and verified | Generated schemas and role notes. Examples are representative |
| Prometheus and Grafana | Implemented and verified | Local overlay only |
| Reviews and wishlist | Implemented and verified | Delivered buyers, moderation, ownership, visible average and cursor pages |
| Coupons | Implemented and verified | Fixed and percent, caps, usage limits, snapshots, activation and idempotency |
| Shipment tracking | Implemented and verified | One internal shipment per order, optional out-for-delivery step |
| Returns and refunds | Partially implemented | Individual lines support partial and full quantities. COD or missing evidence requires manual handling. No automated cash collection |
| Invoices | Implemented and verified | Customer and administrator PDF access, historical pricing, no tax calculation. Unsupported font characters render as Unicode codes |
| Email verification and reset | Partially implemented | One-time digest, expiry, rate limits and session revocation tested. Combined live account Kafka and mail path unverified. Verification remains opt-in |
| Analytics | Implemented and verified | Order-date reporting, current role and inventory counts. No accounting certification |
| Razorpay and Brevo | Blocked for live checks | Mocked tests only. See [sandbox procedures](PHASE_4_PROVIDER_CHECKS.md) |
| Permanent rollout | Blocked | Separate authorization, credential remediation and recovery review required |

## Next steps

The [endpoint inventory](PHASE_4_ENDPOINTS.md) supports frontend contract planning. Keep the branch in draft. Review manual settlement, browser usability, account delivery, international address rendering and monitoring image findings before release. See [migration plan](PHASE_4_MIGRATION_PLAN.md), [learning guide](PHASE_4_LEARNING_GUIDE.md) and [PDF](Phase-4-Learning-Guide.pdf). React development, deployment and a Phase 4 merge were excluded.
