# Phase 3 backend verification

## Decision

The consolidated backend is available for local API development against the isolated Compose project. Persistent Windows cutover, GitHub publication and hosted verification are pending. This report covers local execution. It makes no production-readiness claim.

## Starting point and integration

The clean starting branch was security/local-credential-hardening at 82ddcd1. Fetch confirmed master a6b48e3, codex/complete-ecommerce-backend 0e929b6, codex/phase-1-verification 7e8ccfc and codex/phase-2-advanced-backend 25d4f79. PR [1](https://github.com/MANI-07-code/SpringBootECommerceProject/pull/1) was an open draft to master. PR [2](https://github.com/MANI-07-code/SpringBootECommerceProject/pull/2) was an open draft to Phase 1. [Push](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/52556932476) and [PR](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/52557622275) CI succeeded for 25d4f79 only. No repository AGENTS.md was found.

The branch codex/phase-3-backend-consolidation starts at 25d4f79. Local merge fcf9108 has parents 25d4f79 and 82ddcd1. Both descend from 7e8ccfc. Manual resolutions combined JWT/session verification, environment examples, README, database settings and the flow tests. Existing branches and their documentation were retained. No learning branch, push, PR change or deployment was made.

| Commit | Implementation |
|---|---|
| fcf9108 | Retain 4.1.4, Nimbus 10.11.1 and session rotation. Integrate startup and DPAPI protections. Remove unused H2 console. Separate build directory from the running Windows jar. |
| bef0705 | Owned order detail, history fetch plan, category edits, product existence query, bounded paging and sorting, decoded uploads and catalog regression cases |
| 997c06b | Compose one-shot Flyway migration and runtime grants, Windows guard, CI, repeatable isolated testing, DLT assertion and cancellation/restart smoke |
| fb92785 | README, setup, migration, architecture, security and Postman files |

The final documentation commit contains this report. Use `git log -5 --oneline` and `git diff --name-status 25d4f79 HEAD` for its identifier and the full file manifest. No files outside this project were used as implementation sources.

## Implementation evidence

| Area | Classification | Evidence and boundary |
|---|---|---|
| Registration, BCrypt, JWT, roles, CSRF and authentication throttling | Implemented and verified | ShopFlowTests, AccessTokenTests and LocalSecurityTests include negative cases, key changes and expiry. The limiter is a per-IP fixed window. |
| Refresh rotation, replay, revocation, logout | Implemented and verified | Reuse invalidates the family. A saved access cookie fails after logout. CacheIT covers revocation and cache eviction. |
| Category and product CRUD, keyword, category filtering, sorting, paging, discounts, ownership | Implemented and verified | Administrator fixture edits and removes unreferenced records. Foreign seller denied. Invalid sort rejected. No faceted search. |
| Images | Partially implemented | PNG decoding, trailing-data removal and invalid header-only input tested. JPEG and multipart persistence across container recreation were not exercised. Public image delivery and automated orphan cleanup remain separate work. |
| Cart and order ownership, COD and inventory | Implemented and verified | Cart operations, amount, foreign address/cart, order detail ownership, duplicate keys, last-item concurrency, rollback and history. |
| Fulfillment and cancellation | Implemented and verified | State transition restrictions, seller snapshots and mixed sellers, repeated cancellation, COD stock restoration and VOID payment |
| Razorpay and refund engine | Partially implemented | Offline signatures, test transport, failed/expired links, ambiguous creation recovery, retries, status checks, refund response loss and duplicate prevention. No sandbox API calls. Full-order refunds only. |
| Redis | Implemented and verified | Real cache hit and eviction, rollback, session revocation and a separate outage fallback test. |
| Kafka and outbox | Implemented and verified | Expired lease, failed broker mock followed by real publish, duplicate delivery and consumer deduplication. KafkaIT reads the exact rejected offset from the sanitized DLT. |
| Brevo | Partially implemented | Template selection and worker outcomes under mocks. Actual email acceptance and exactly-once delivery are unverified. |
| Database migration | Implemented and verified in isolation | All eleven V1 tables populated before explicit baseline. V2 through V6 applied, checksums validated, repeat zero, Hibernate validate and joined monetary/relationship assertions passed. |
| Full Compose | Implemented and verified | Healthy app, MySQL, Redis and Kafka. Migration job exited 0. Separate TLS-only runtime grant. |
| Installed MySQL cutover | Blocked by approval | No persistent writes. The preflight correctly refused V1. No real backup or restore performed. |
| IntelliJ attach and Windows advanced launch | Implemented but unverified | IntelliJ version detected. Native temporary JDK 17 app exercised. Actual IDE debug session and migrated Windows application not run. |
| CI | Implemented but unverified on GitHub | YAML parsed locally, job permissions contents read, checkout persistence disabled. Equivalent local suites and coverage gates passed. |
| Frontend, cloud deployment, automatic historical secret cleanup | Not implemented | Outside the authorized phase |

## Exact final results

The totals count one final execution per test environment. Earlier diagnostic runs, native repeats and shell smoke checks are excluded. H2 and MySQL share tests. These are executions, not 98 unique Java methods.

| Suite | Executed | Passed | Failed | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| H2 and offline providers, clean verify | 45 | 45 | 0 | 0 | 0 |
| MySQL, clean verify including UpgradeIT | 46 | 46 | 0 | 0 | 0 |
| CacheIT and KafkaIT with real services | 4 | 4 | 0 | 0 | 0 |
| Python scanner tests | 3 | 3 | 0 | 0 | 0 |
| Total | 98 | 98 | 0 | 0 | 0 |

The common 45 cases are AccessTokenTests 2, CacheOutageTests 1, ECommerceApplicationTests 1, InboxTests 1, LocalSecurityTests 4, MailTests 1, PaymentLinksTests 3 and ShopFlowTests 32. The infrastructure suite is CacheIT 3 and KafkaIT 1. The separate native Windows disposable runner passed 44 tests and packaged HTTP checks before the last catalog CRUD case was added. That case passed on the final H2 and Docker MySQL builds.

The first expanded migration run had 44 passes and one Hibernate error. The standalone validator expected addressId instead of address_id. Configuring Spring Boot's snake-case physical naming convention fixed the test harness. The next fresh run passed 45 including UpgradeIT, then the new catalog case raised the final result to 46. No assertion, migration or security control was disabled.

## Business and operational checks

Java 17.0.18, Maven Wrapper 3.9.16 and Spring Boot 4.1.4 were used on Windows. The full image retained Temurin 21.0.13.1. Two independent HTTP runs on 127.0.0.1:18094 used synthetic customers, CSRF, a fixture product, addresses and carts. Each reserved one unit at 179.99, returned the same order ID on a duplicate key and found a completed outbox record joined to the processed ID and a READY confirmation notification. Cancellation restored one unit. Logout denied subsequent order access. Restarting the app and signing in again returned the same cancelled order and inventory. The last database check found 21 tables including Flyway, two CANCELLED orders at 179.99 with VOID payments, six DONE outbox records and four READY notifications. No email worker was enabled. On the second startup Flyway reported V6 current and six valid migrations. The isolated rehearsal and final SQL servers were stopped with volumes preserved. The main Phase 3 stack was left running.

The installed ecommerce_learning schema still had one order totaling 179.99 at the read-only audit. Its 97 compared metadata entries matched an isolated V1 reference and the four checked problem counts were zero. This does not authorize migration or replace a backup. See [the exact migration and recovery procedure](DATABASE_MIGRATION_GUIDE.md).

## Security and release controls

The local CycloneDX 1.6 inventory contained 131 non-test dependencies, 14 direct and 117 transitive. Trivy verified all 132 packages including the project. Critical, high, medium, low and unknown counts were all zero. The gate rejects empty or incomplete coverage. The scanner warned about unsupported additional hash algorithms. Package identity validation used Maven PURLs and versions. Local outputs at verification were target/phase3/bom.json, trivy.json and dependencies.json. Clean builds replace them. Gitleaks scanned approximately 426096 bytes in the tracked snapshot through fb92785 with zero findings. The report itself receives a final separate snapshot scan. This does not clear historical credentials or certify the base image.

Historical root and signing material remain high-priority rotation risks. Old credentials were neither printed nor tested. Follow [the security guide](SECURITY_GUIDE.md). The local stack is single-node and loopback only. Plan HTTPS, explicit frontend origins and cookie policy, image delivery, a review queue for manual payment and event outcomes, retention and provider acceptance tests. No live provider requests, refunds or emails were made.

## How to continue

Start with [Windows](LOCAL_SETUP_GUIDE.md), [Docker](DOCKER_SETUP_GUIDE.md), [IDE](INTELLIJ_SETUP_GUIDE.md), [architecture](BACKEND_ARCHITECTURE.md) and [the 38 API routes](API_TESTING_GUIDE.md). The Postman JSON parsed and method/path sets matched all controller mappings. Postman itself was not run.

With separate permission push only the integration branch and open a draft PR against master showing the complete change. Explain that it supersedes both stacked drafts. Review hosted CI, dependency coverage and the migration plan before deciding about merge. Leave both existing drafts open unless separately authorized. Treat migration approval, active credential rotation and any later deployment as independent decisions.

The isolated backend is suitable for frontend contract exploration. Before browser implementation choose a same-origin development proxy or an explicit credentialed origin policy, exercise CSRF and refresh in a browser, and agree on image URLs and errors. No frontend or deployment was started.
