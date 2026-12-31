# Docker development and verification

For Phase 4 use fresh isolated project names and volumes with V12. Add the optional [monitoring overlay](MONITORING_GUIDE.md) for Prometheus and Grafana. Keep SHOP_MAIL false and provider keys unset. The five-image workflow does not cover the two optional monitoring images.

Use a fresh PowerShell 7 terminal at the repository root. Start Docker Desktop with Linux containers. The Compose name is shop-phase3. Do not reuse the earlier shop-phase2 credentials or project. This stack is for local synthetic data.

```powershell
$env:JAVA_HOME = "$HOME/.jdks/ms-17.0.18"
.\mvnw.cmd -B clean verify
if ($LASTEXITCODE) { throw 'Build failed' }
. ./scripts/phase3-env.ps1
docker compose --profile app config --quiet
docker compose --profile app up -d --build --wait --wait-timeout 240
docker compose --profile app ps -a
Invoke-RestMethod http://127.0.0.1:18094/actuator/health
```

The helper creates missing DPAPI files under %LOCALAPPDATA%\SpringBootECommerceProject\compose-phase3 and reuses them. Keep those files with the same Windows identity while retaining the volumes. Each helper invocation sets only the current process environment. Close the shell when finished. Never print raw Compose configuration or Docker inspect environment data.

| Service | Loopback port | Internal endpoint or storage |
|---|---:|---|
| MySQL 8.0 | 13394 | mysql:3306, shopdb |
| Redis 8.8 | 16394 | redis:6379, disposable cache |
| Apache Kafka 4.3.2 | 19094 | kafka:9092, shopbroker |
| Spring Boot | 18094 | app:18091, shopimages |
| Migration job | none | exits 0 after Flyway validation |

Use current Docker Compose v2 with inline Dockerfile support. Build on a trusted network with access to Alpine and Oracle Linux package repositories. The infrastructure builds pin upstream image digests and update OS packages without replacing the database server. The derived MySQL image runs as mysql and omits MySQL Shell and gosu. The mysql and mysqladmin clients remain available. Redis and Kafka run as redis and appuser. Use fresh volumes with matching ownership and avoid changing permissions on existing data. To refresh cached OS packages, rebuild with docker compose --profile app build --no-cache and rescan before use.

The app runs as UID 10001. The build context permits only the packaged jar. MySQL starts first. The migration job uses shop_it on shop_app and must exit successfully. The application waits for MySQL, Redis, Kafka and that exit. Its shop_runtime identity requires SSL and has only SELECT, INSERT, UPDATE and DELETE on shop_app. The integration identity can also manage shop_test and both shop_upgrade and shop_v6. Infrastructure is loopback-bound, with plaintext Kafka and no Redis authentication. Use a trusted machine. The stack is not a production security boundary.

## Smoke and shutdown

```powershell
pwsh -NoProfile -File scripts/smoke-shop.ps1
docker compose --profile app stop
```

The smoke script inserts a new synthetic user, address, catalog fixture and order. It retries checkout, joins journal, consumer and notification evidence, cancels the order, signs out and restarts the Phase 3 app. It checks the same order and restored inventory after a fresh login. It never sends mail. Use only when a brief interruption of this stack is acceptable. Close other clients before the restart. The stop command preserves volumes. Repeat the up command to resume. Do not use down -v or system prune.

## Optional infrastructure tests

Run from a separate dedicated shell to prevent test variables leaking into other runs.

```powershell
. ./scripts/phase3-env.ps1
docker compose up -d --wait redis kafka
Remove-Item Env:SHOP_TEST_PORT
.\mvnw.cmd -B "-Dtest=CacheIT,KafkaIT" test
```

The cache tests use Redis database 12. Kafka tests use a separate topic and group. The command removes only the current process port variable so those tests use H2. Close that terminal afterward.

## Fresh migration rehearsal

Use a new project name and check that 13395 is free. Never reuse an initialized upgrade volume. The script intentionally stops if either shop_upgrade or shop_v6 contains tables. These commands leave the temporary volume intact.

```powershell
. ./scripts/phase3-env.ps1
$env:COMPOSE_PROJECT_NAME = "shop-phase3-check-" + [guid]::NewGuid().ToString("N").Substring(0,8)
$env:SHOP_TEST_PORT = '13395'
docker compose up -d --wait --wait-timeout 240 mysql
if ($LASTEXITCODE) { throw 'MySQL did not become ready' }
try {
    .\mvnw.cmd -B clean "-Dtest=UpgradeIT,*Tests" verify
    if ($LASTEXITCODE) { throw 'Migration or tests failed' }
} finally { docker compose stop mysql }
```

The Docker app image needs a completed package build. For port collisions, check Get-NetTCPConnection before starting and leave unrelated services running. If an old volume rejects credentials, recover the matching DPAPI files or use a new isolated project. Never reset an existing database. For a failed migration inspect the exit state and sanitized errors, then consult [recovery](DATABASE_MIGRATION_GUIDE.md).

See [Compose startup order](https://docs.docker.com/compose/how-tos/startup-order/) for health and completion dependencies.
