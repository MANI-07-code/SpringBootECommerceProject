# Local setup on Windows 11

Use PowerShell 7.2+ at the repository root. Check git status and branch first. Keep the old Phase 1 app and Phase 3 isolated. The packaged jar and reports now live under target/phase3, so cleaning this branch leaves the original jar alone.

## Build in a fresh shell

```powershell
$env:JAVA_HOME = "$HOME/.jdks/ms-17.0.18"
pwsh -NoProfile -File scripts/check-local-environment.ps1
.\mvnw.cmd -v
.\mvnw.cmd -B clean verify
```

The default suite uses isolated H2. For native Windows MySQL tests with an independent temporary directory and random port run `pwsh -NoProfile -File scripts/test-mysql.ps1`. Add -Practice to keep the disposable smoke app open until Enter. This rebuilds the jar. The native smoke schema mirrors V1 through V6, while the actual integration suite uses Flyway. Never set SHOP_TEST_PORT to a development database.

**Available now** — use [full Compose](DOCKER_SETUP_GUIDE.md). No persistent database changes are required. For authentication and checkout see [API testing](API_TESTING_GUIDE.md).

## Windows application with installed MySQL

This route requires the [approved upgrade](DATABASE_MIGRATION_GUIDE.md). The current V1 installation is intentionally blocked. Keep your DPAPI signing and database files in %LOCALAPPDATA%\SpringBootECommerceProject\phase1. The original setup-local-security.ps1 creates a missing signing key once. Its -StoreDatabasePassword option securely prompts for the dedicated application password only when the encrypted file is absent. Never use root there. Do not run the historical initialize-learning script for Phase 3.

In a dedicated PowerShell window start just the infrastructure you need:

```powershell
. ./scripts/phase3-env.ps1
docker compose up -d --wait redis kafka
```

In a **separate fresh terminal** without Compose secrets:

```powershell
pwsh -NoProfile -File scripts/verify-local-setup.ps1
pwsh -NoProfile -File scripts/run-local.ps1
```

The launcher checks the encrypted credential, authenticated database account and V1–V6 history, disables automatic migration, binds 127.0.0.1:18095, and uses Redis database 5 and shop.windows.orders.v1. A new Windows installation requires a reviewed migration first. Never use create-drop, update or unreviewed automatic baseline. Stop the foreground process with Ctrl+C.

## Configuration reference

| Variables | Meaning |
|---|---|
| DB_URL, DB_USER, DB_PASSWORD | JDBC URL, restricted principal, protected password. Windows uses ecommerce_learning on 3306, Compose uses shop_app internally. |
| JWT_SECRET, COOKIE_SECURE | Base64 signing bytes, secure-cookie flag. Only local HTTP disables Secure. |
| SERVER_PORT, SERVER_ADDRESS, IMAGE_DIR | HTTP port, bind address, local image directory |
| SHOP_MIGRATE | Off for runtime. The one-shot Compose job migrates separately. |
| SHOP_REDIS, SPRING_DATA_REDIS_HOST, SPRING_DATA_REDIS_PORT, SPRING_DATA_REDIS_DATABASE | Optional Redis and logical database |
| SHOP_KAFKA, SPRING_KAFKA_BOOTSTRAP_SERVERS, SHOP_TOPIC, SHOP_GROUP | Broker, order topic and consumer group |
| SHOP_WORKERS, SHOP_PUBLISH_DELAY | Scheduling and relay delay in ms |
| SHOP_MAIL, BREVO_SENDER, BREVO_API_KEY | Leave delivery off and settings absent |
| RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET, RAZORPAY_WEBHOOK_SECRET | Leave unset for offline development |
| COMPOSE_PROJECT_NAME, SHOP_HTTP_PORT, SHOP_REDIS_PORT, SHOP_KAFKA_PORT, SHOP_TEST_PORT | Isolated Compose identity and loopback ports |
| SHOP_ROOT_PASSWORD, SHOP_TEST_PASSWORD, SHOP_RUNTIME_PASSWORD | Docker-only bootstrap, test/migration and application credentials |

Use application.properties for defaults. Spring does not automatically load arbitrary .env files. Do not print docker compose config, container environments, cookie values or IDE credentials. Use config --quiet. If a script reports inherited overrides, use a clean terminal rather than changing machine settings.
