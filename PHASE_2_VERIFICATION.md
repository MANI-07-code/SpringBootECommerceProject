# Phase 2 verification | Spring Boot shop

**Decision: ready for review on the Phase 1 branch. Production release is still blocked.** No PR was merged. All checkout smoke data was synthetic. Razorpay payments and refunds used mocks only. The Brevo sender stayed disabled.

## Where verification resumed

Local and remote Phase 2 started together at `d9eb044` with a clean tracked tree. The previous run had generated ignored files `target/bom.json` and `target/scan.json`. They contained real package data. Neither the workflow nor the POM yet enforced an SBOM scan. The saved reports were preserved outside Maven's clean directory before retesting.

[Old run 52546428433](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/52546428433) reported success but its Trivy log said `Number of language-specific files num=0` and `Supported files for scanner(s) not found`. The command was `trivy fs /scan` with only target mounted. That directory contains a packaged JAR and compiled classes. It lacks the project's Maven manifest. The pinned [Trivy filesystem runner](https://github.com/aquasecurity/trivy/blob/v0.77.0/pkg/commands/artifact/run.go) disables individual package and SBOM analyzers. A successful process exit with no supported input said nothing about dependency safety.

[Corrected run 52555681914](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/52555681914) tested [2457fb6](https://github.com/MANI-07-code/SpringBootECommerceProject/commit/2457fb6ca2f3f1a9bff0be8257b3197686c73ef1). Both jobs finished successfully. The authenticated logs show 1 Java scan target and **134 packages**, including the shop itself. Gitleaks inspected 275,505 bytes of tracked source with no findings. These byte counts belong to this revision and change with documentation edits. Download the [security summaries](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/52555681914/artifacts/18157584060) and [test results](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/52555681914/artifacts/18158584830) while GitHub retains them. Use the [branch workflow history](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/workflows/shop.yml?query=branch%3Acodex%2Fphase-2-advanced-backend) for later runs.

## How the application works

See the [architecture, database and delivery diagrams](docs/DIAGRAMS.md) and the [handbook](Phase-2-Handbook.pdf).

- A single Spring Boot process serves the REST API. Security authenticates short-lived signed cookies, checks CSRF, reloads roles, enforces throttling and checks SQL-backed session state. Refresh replay revokes a whole session family. Redis can remember revocation, but a cache miss still checks SQL.
- Public catalog reads use Redis with short expiration. Eviction follows a successful database commit. A failed cache read falls back to SQL. Checkout always locks products in MySQL and calculates prices with BigDecimal.
- Address and seller ownership are checked in services. The checkout key is scoped to the customer. OrderTransactions commits the reservation and payment intent before any network call. Polling or a signed webhook resolves uncertain results. Only a verified terminal outcome releases unpaid stock.
- The order state machine holds an order lock. Mixed-seller fulfillment requires an administrator. Cancellation records one full refund when appropriate. The refund worker looks up ambiguous responses by receipt before any operator intervention.
- Journal records an outbox event alongside each business change. KafkaOrders claims a lease and publishes by order ID. Inbox writes a processed-event marker and a notification together. Duplicate delivery cannot create a second job during retention. Brevo acceptance would still be external to the transaction. A dead-letter record contains the source location.
- Flyway V1 through V6 cover the baseline, integrity checks, event delivery, sessions, payment intents and fulfillment. Hibernate validates mappings. The upgrade fixture cannot establish compatibility with an arbitrary personal database.

## How the security gate works

1. CycloneDX Maven plugin 2.9.3 generates a version 1.6 JSON software bill of materials (SBOM). This is Maven's resolved graph, with test scope excluded. A direct dependency appears in the POM. A transitive dependency is pulled in by another library.
2. The validator checks format, application identity, component names, versions, package URLs, unique references, graph connectivity and required libraries. Missing input or malformed data fails the step. It checks the fields used by this project, not every optional field in the CycloneDX specification.
3. Digest-pinned Trivy 0.77.0 uses `sbom`, all severities and `--list-all-pkgs`. The latter is crucial. A clean dependency must appear even when it has zero reported vulnerabilities. Trivy warns that some optional hash algorithms are unsupported. Coverage is independently checked by package URL, name and version.
4. The gate compares the entire inventory to Trivy's Java package list. It rejects zero results, missing components, duplicate entries and version changes. It fails on high or critical findings after saving evidence. Shell error propagation also fails the job for a scanner or database-download error. No ignore rules or unfixed-vulnerability exclusions are used.
5. Gitleaks runs separately on an archive of tracked files. It must report a positive byte count and no leaks. Security artifacts contain only allowlisted package identifiers, finding metadata and scan counts. Raw responses, secrets and unrestricted logs are excluded.

| Measurement | Saved pre-fix scan | Corrected scan |
|---|---:|---:|
| Direct dependencies | 18 | 15 |
| Transitive dependencies | 148 | 118 |
| Total dependencies | 166 | 133 |
| Packages including application | 167 | 134 |
| Critical | 9 | 0 |
| High | 15 | 0 |
| Medium / low / unknown | Not collected | 0 / 0 / 0 |

The smaller inventory reflects moving the test security starter to test scope, replacing three JJWT modules and changing the managed dependency graph. The older report selected high and critical only. It has 24 package findings across 19 distinct CVEs. Five affect both Jackson generations. These are package advisories, not proof that every affected feature was reachable.

## Review of all high and critical findings

The CVE numbers below all use the prefix CVE-2026-. The last column gives the selected remediation. The saved Trivy report supplied affected versions and fix ranges. No advisory was waived.

| Component and severity | IDs and risk | Action |
|---|---|---|
| Spring Boot Security, critical | 59414, authorization path normalization mismatch | 4.1.1 to 4.1.4 via parent, fixed from 4.1.3 |
| Embedded Tomcat, critical | 118028 rewrite processing, 65182 constraint bypass, 65637 HTTP/2 SNI checks, 65905 Digest replay, 68525 form authentication | 11.0.24 to 11.0.30 via parent. The latest required minimum is 11.0.29. The shop uses cookie JWTs, not container form or Digest login. |
| Kafka client, critical | 110985 JWT verification, 111108 and 111115 protocol memory exhaustion | 4.2.1 to 4.2.2 via parent. The local broker is a separate container. |
| LZ4, high | 106451 unsafe temporary-file handling during native code loading | 1.10.1 to 1.11.4. Kafka 4.2.2 still requests 1.11.2. |
| Snappy, high | 108106 decompression memory allocation, 93451 and 93452 buffer handling | 1.1.10.7 to 1.1.10.13. Fixed from 1.1.10.9. |
| Jackson core, high | 89407 expensive parsing and 89425 unbounded string growth | 3.1.5 to 3.1.9 via parent, fixed from 3.1.7. The older 2.21.5 copy left with JJWT. |
| Jackson databind, high | 68497 CPU exhaustion, 91776 and 91777 unbounded cache growth | 3.1.5 to 3.1.9. The affected 2.21.5 copy also left. Fixed lines include 2.21.7 and 3.1.7. |
| JJWT implementation, high | [142242](https://www.cve.org/CVERecord?id=2026-142242), excessive JWE decompression | No patched JJWT version in the reviewed Maven metadata. Replace 0.13.0 with Nimbus JOSE + JWT 10.11.1. Only signed access tokens are parsed. The old application did not configure JWE decryption. |

Only LZ4 and Snappy need transitive version overrides. Recheck both when updating Kafka. Nimbus is a direct dependency. The expected HMAC algorithm comes from the configured key size. Clients cannot select it. Expiration, session identity and signature are checked before authentication. The token size limit is 4096 characters.

## Exact test evidence

The following runs passed locally and on GitHub with **zero failures, errors or skips**. These are separate executions. Most cases run against both SQL engines.

| Suite | Tests | What was exercised |
|---|---:|---|
| H2 clean verify | 37 | 28 ShopFlowTests, 3 PaymentLinksTests, 2 AccessTokenTests, one each for startup, inbox, mail and cache outage |
| Dedicated Redis and Kafka | 4 | Three CacheIT scenarios and KafkaIT using H2 for SQL. Includes rollback, token revocation after eviction, broker failure, replay after crash and duplicate handling. |
| Disposable MySQL 8.0.46 | 38 | Same 37 and UpgradeIT. Flyway validated a populated V1 fixture and a second migrate applied zero scripts. |
| Python gate tests | 3 | Missing, malformed and empty inputs, empty or incomplete scans and blocking high or critical results |

The MySQL suite includes competing buyers, duplicate checkout, transactional rollback, rejected seller actions, expired and replayed refresh tokens, offline payment reconciliation, cancellation and refund failure. The mail test exercises five templates with mock outcomes. Three extra HTTP checks ran outside JUnit.

- All four isolated containers became healthy. The health endpoint returned UP. A poison message produced one record across the three test dead-letter partitions.
- Signup and signin returned 200, refresh returned 204 and authenticated username returned 200. Signout returned 200. Replaying the saved access cookie after logout returned 401.
- A synthetic cash-on-delivery checkout changed catalog stock from one to zero. Repeating the same checkout key returned the same order ID. One confirmation was queued. Sending stayed disabled.

## Files changed since d9eb044

| File | Change |
|---|---|
| pom.xml | Patch Spring Boot, manage the two compression dependencies, use Nimbus and correct test-only scope. |
| security/JwtUtils.java | Sign and verify compact access tokens and enforce timing and claim checks. |
| security/AuthTokenFilter.java | Consume only the verified username and session ID. |
| AccessTokenTests.java | Reject missing or expired timestamps, unexpected algorithm, malformed and oversized input and wrong signer. Verify cookie flags. |
| CacheIT.java | Use the typed access result and a configurable isolated Redis port. |
| KafkaIT.java | Accept a dedicated loopback broker port. |
| UpgradeIT.java | Restrict the upgrade fixture to the two approved disposable loopback ports. |
| compose.yaml | Parameterize loopback ports without changing the default development stack. |
| scripts/smoke-shop.ps1 | Use the selected app port for the synthetic checkout. |
| .github/workflows/shop.yml | Independent backend and security jobs, digest-pinned scanners, fail-closed validation and sanitized artifacts. |
| scripts/check_scan.py | Validate graph, compare Maven and scanner coverage, enforce policy and write machine-readable JSON. |
| scripts/check_scan_test.py | Exercise rejection paths on temporary copies of real reports. |
| README.md, docs/07_JWT_SECURITY.md, docs/11_TESTING_AND_DEBUGGING.md and docs/12_DOCKER_AND_CI.md | Update runtime and reproduction notes. |
| Phase-2-Handbook.pdf and PHASE_2_VERIFICATION.md | Explain the evidence and interview takeaways. |

## Run on Windows with PowerShell 7

Use Docker Desktop, JDK 21, Maven 3.9 and Python 3.10+. Start in a fresh shell at the repository root. Use a fresh project name and unused ports. If the example is already running, stop and inspect the existing environment before proceeding. Generate fresh credentials only for new volumes. Keep them securely outside Git if reusing the volumes. The app will run at http://127.0.0.1:18093.

~~~powershell
mvn clean verify
$env:COMPOSE_PROJECT_NAME = 'shop-p2-practice'
$env:SHOP_ROOT_PASSWORD = [guid]::NewGuid().ToString('N')
$env:SHOP_TEST_PASSWORD = [guid]::NewGuid().ToString('N')
$env:JWT_SECRET = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
$env:SHOP_REDIS_PORT = '16393'
$env:SHOP_KAFKA_PORT = '19093'
$env:SHOP_HTTP_PORT = '18093'
$env:SHOP_TEST_PORT = '13393'
docker compose up -d --wait mysql redis kafka
# CacheIT and KafkaIT use H2 alongside Redis and Kafka.
Remove-Item Env:SHOP_TEST_PORT
mvn "-Dtest=CacheIT,KafkaIT" test
$env:SHOP_TEST_PORT = '13393'
mvn "-Dtest=UpgradeIT,*Tests" test
docker compose --profile app up -d --build --wait
curl.exe -fsS http://127.0.0.1:18093/actuator/health
pwsh -NoProfile -File scripts/smoke-shop.ps1
docker compose --profile app stop
~~~

Run UpgradeIT once on a fresh shop_upgrade schema. To run again on existing test volumes use the main suite without UpgradeIT. Never point the tests or Flyway at a personal database. See [backup and recovery](docs/02_DATABASE_AND_MIGRATIONS.md).

## Reproduce the security job

Run after Maven clean. The following PowerShell 7.4+ commands keep the SBOM and scanner output under ignored target. For each command check the exit code. The GitHub job stops on errors automatically.

~~~powershell
mvn -B org.cyclonedx:cyclonedx-maven-plugin:2.9.3:makeBom "-DincludeTestScope=false" "-DoutputFormat=json" "-DschemaVersion=1.6"
python scripts/check_scan.py target/bom.json
$image = 'aquasec/trivy@sha256:6c905f47039ccead7e05e9c452b9a880e02d5a410d7eb6b70fa71fd9f7f54a36'
docker run --rm -v "${PWD}/target:/scan:ro" $image sbom --scanners vuln --no-progress --format json --list-all-pkgs /scan/bom.json > target/trivy.json
if ($LASTEXITCODE) { throw 'Scanner failed' }
python -B scripts/check_scan_test.py target/bom.json target/trivy.json
python scripts/check_scan.py target/bom.json target/trivy.json target/dependencies.json
~~~

If package counts change, inspect Maven's dependency tree and compare the package URLs in both JSON files. Never lower the gate to match a broken scan. If the database download fails, check connectivity and rerun. If a key is invalid, use a fresh Base64-encoded 32-byte or longer key on disposable infrastructure. Authentication errors should not be debugged by logging cookie values.

## Release boundaries and Phase 3 recommendations

- The scan covers the Maven graph. Test-only dependencies, build plugins, the packaging-added Spring Boot jarmode helper, base images and operating system packages need separate coverage. This result is a point-in-time advisory match, not proof of complete security.
- The tracked-tree secret scan does not clear history. Historical database and JWT material from Phase 1 still requires owner-approved rotation wherever reused. No rotation or history rewrite was performed.
- Keep email disabled and use mocked payment tests. Before deployment, obtain approval for separate sandbox validation, delivery testing and an exercised recovery plan. The single-broker development stack and local HTTP cookies are unsuitable for production.
- Phase 3 priorities are credential rotation and TLS, backup and migration rehearsals, provider contract tests, image scanning, then metrics and alerts for queue age, errors and manual payment review. Load-test concurrent checkout and broker recovery before scaling. None of these Phase 3 tasks was started.
