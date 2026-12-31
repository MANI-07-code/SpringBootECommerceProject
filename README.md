# Forma · Full-stack commerce

Forma follows one order from a customer's shopping bag through seller fulfilment, delivery, returns and administrator reconciliation. It runs locally with real Spring Boot APIs, generated product artwork and isolated synthetic accounts.

![Forma storefront](docs/phase5/store.png)

[Mobile](docs/phase5/mobile.png) · [Dark theme](docs/phase5/dark.png) · [Product](docs/phase5/product.png) · [Cart](docs/phase5/cart.png) · [Checkout](docs/phase5/checkout.png) · [Account](docs/phase5/account.png) · [Seller](docs/phase5/seller.png) · [Admin](docs/phase5/admin.png)

## Explore the roles

| Route | Workflow |
| --- | --- |
| / and /shop | Search, filter, sort, browse stock, read verified reviews and save favourites |
| /account and /checkout | Manage addresses, use coupons, order by COD, track shipments, download invoices and request partial returns |
| /seller | Maintain owned inventory and product images, pack and advance eligible orders |
| /admin | Inspect sales and collections, manage catalog and offers, moderate reviews, decide returns and record verified offline payment evidence |

## Architecture

```mermaid
flowchart LR
  UI[React 19 and TypeScript] --> Edge[Nginx or Vite]
  Edge -->|same origin /api| App[Spring Boot 4.1.4]
  App --> DB[(MySQL)]
  Flyway --> DB
  App --> Redis
  App --> Outbox[Transactional outbox relay]
  Outbox --> Kafka
```

React Router handles navigation. TanStack Query shares server data. React Hook Form and Zod validate account input. Recharts loads on the administrator overview. Java 17 builds the backend. MySQL stores users and roles, addresses, listings, carts, order snapshots, payments, returns, reviews, coupons and delivery records. Flyway migrations through V12 initialize the isolated schema. Product files use a separate volume.

## First launch on Windows

Install Docker Desktop with Linux containers, JDK 17, Node 24 and PowerShell 7. Use an empty demo project and a clean shell without database or provider overrides. Run from the checkout root.

```powershell
.\mvnw.cmd -B verify
npm.cmd --prefix frontend ci
# Only on a new machine with no forma-p5 configuration
node frontend/demo/config.mjs
$dir = Join-Path $HOME '.codex/forma-p5-local'
$dc = @('compose','--env-file',"$dir/runtime.env",'-p','forma-p5',
        '-f','compose.yaml','-f','compose.frontend.yaml','--profile','app')
docker @dc up -d --build --wait web
# Once only on a fresh empty demo
node frontend/demo/seed.mjs
```

Visit [Forma](http://127.0.0.1:18080/). Open accounts.json privately in the directory referenced by $dir. Use separate browser profiles for concurrent roles. The fixture creates customer, buyer, seller, second and admin accounts. Try SAVE10 at checkout. For repeat starts reuse the original configuration and volumes. Define $dir and $dc again and run the up command. Stop with `docker @dc stop`. Keep runtime.env and accounts.json out of source control.

## IntelliJ and testing

Open pom.xml as a Maven project, set the SDK and Maven runner to JDK 17, reload and run verify. Rebuild Compose after Java changes. Keep the API on the isolated stack. Run `npm.cmd --prefix frontend run dev` for Vite on 127.0.0.1:5173 with an API proxy to port 18149.

```powershell
Set-Location frontend
npm.cmd run lint
npm.cmd test
npm.cmd run build
npm.cmd audit --audit-level=high
npx.cmd playwright install chromium --only-shell
npm.cmd run e2e
```

Browser tests create synthetic orders and consume stock. Use only disposable fixtures. The shop workflow runs clean Maven verification, infrastructure and MySQL upgrade suites, smoke tests, browser tests and scans. See the [final review](PHASE_5_FINAL_REVIEW.md) and [verification report](PHASE_5_VERIFICATION_REPORT.md).

## API and operating limits

The [API matrix](PHASE_5_API_INTEGRATION.md) maps 69 operations. Sign in as a demo administrator to read [OpenAPI JSON](http://127.0.0.1:18080/api/admin/openapi). The browser sends cookies and retrieves a CSRF token before writes. Spring enforces permissions and inventory checks. Checkout preserves its retry key. A coupon is priced at submission. The interface uses COD only. Recording cash evidence does not move money.

Loopback HTTP, disabled mail and offline payments are demo settings. Keep production databases separate. Deployment requires TLS, secure cookies, verified backup recovery, credential review and separately authorized provider tests. Leave monitoring disabled pending replacement image checks. See [Phase 4B](PHASE_4B_HARDENING_REPORT.md), [migration guidance](PHASE_4_MIGRATION_PLAN.md), [monitoring](MONITORING_GUIDE.md) and [security](SECURITY_GUIDE.md).

[Architecture](PHASE_5_ARCHITECTURE.md) · [Frontend guide](PHASE_5_FRONTEND_GUIDE.md) · [PDF handbook](Phase-5-Frontend-Guide.pdf) · [Backend guide](BACKEND_ARCHITECTURE.md)
