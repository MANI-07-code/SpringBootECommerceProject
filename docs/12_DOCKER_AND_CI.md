# Container and CI runbook

Dockerfile runs the Maven-built jar as an unprivileged user on Java 21. compose.yaml declares the shop-phase2 project, CPU-aware JVM sizing, memory limits and readiness checks. Ports bind to loopback only. On fresh volumes scripts/init-shop.sql adds shop_app and shop_upgrade alongside shop_test. Local services share a development account. Do not reuse this topology for production.

~~~
# PowerShell, project root, new shell
$env:SHOP_ROOT_PASSWORD = [guid]::NewGuid().ToString("N")
$env:SHOP_TEST_PASSWORD = [guid]::NewGuid().ToString("N")
$key = New-Object byte[] 48
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($key)
$env:JWT_SECRET = [Convert]::ToBase64String($key)
mvn clean verify
docker compose --profile app up -d --build --wait
curl.exe -fsS http://127.0.0.1:18091/actuator/health
pwsh -NoProfile -File scripts/smoke-shop.ps1
docker compose --profile app stop
~~~

## Implementation excerpt

~~~
depends_on:
  mysql: {condition: service_healthy}
~~~

## Failure and trade-off

Generate credentials once per new volume. Keep them in a password manager or ignored .env before closing the shell. Never print docker compose config with values. Rotating only the environment does not change initialized MySQL accounts. The app profile does not receive provider credentials. Kafka uses local plaintext and one replica.

## Reproduce and debug

The smoke script creates a synthetic customer and COD order and verifies duplicate checkout, refreshed stock and queued confirmation with mail disabled. Use docker compose --profile app ps. MySQL, Redis, Kafka and app ports are 13391, 16391, 19091 and 18091. The shop.yml workflow builds on JDK 21, starts isolated services, runs migration and message tests, uploads text summaries and runs a separate security job. Gitleaks checks tracked source. Trivy reads Maven's CycloneDX inventory and scripts/check_scan.py requires the same package URLs, names and versions in the result. Empty coverage or a high or critical finding fails CI. See [the complete scan procedure](../PHASE_2_VERIFICATION.md). CI removes only the runner stack.

## Interview practice

### Why use readiness checks?

A running process can still be bootstrapping its controller or tables. Compose waits for service health before starting the app. A separate HTTP smoke test checks application initialization.

## Exercise

Restart only the Redis service during a catalog request. Observe SQL fallback and resumed cache fills.
