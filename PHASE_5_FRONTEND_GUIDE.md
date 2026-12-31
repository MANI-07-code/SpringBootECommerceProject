# Forma | Phase 5 frontend guide

## 01  Run the isolated shop

Use Docker Desktop with Linux containers, JDK 17 and Node 24. Run the commands below in PowerShell from the repository root. The app image copies the packaged Spring Boot jar. The optional configuration generator refuses to overwrite an existing setup. Start in a clean shell without pre-existing SHOP_* or JWT_SECRET overrides.

```powershell
.\mvnw.cmd -B verify
npm.cmd --prefix frontend ci
# Fresh machines only, once before creating volumes
node frontend/demo/config.mjs
$dir = Join-Path $HOME '.codex/forma-p5-local'
$dc = @('compose','--env-file',"$dir/runtime.env",'-p','forma-p5',
        '-f','compose.yaml','-f','compose.frontend.yaml','--profile','app')
docker @dc up -d --build --wait web
# Fresh empty demo only, once after the stack is healthy
node frontend/demo/seed.mjs
```

For subsequent starts define $dir and $dc again and run the up command only. Stop services with docker @dc stop. Preserve the volumes, runtime.env and accounts.json. The generated files live under the current user's private profile. Never commit or share them.

## 02  Explore as a customer

Open http://127.0.0.1:18080/ and sign in through /signin. Choose the customer account in accounts.json for populated history, or buyer for a clean start. Search for Halo, open its product page, change quantity and add to cart. The heart saves the product. The bag opens /cart.

Create a delivery address using at least five characters for building, street, city, state and country. Select it in /checkout. Enter SAVE10 for ten percent off qualifying purchases up to INR 500. The server applies eligibility rules when placing the COD order. Check the discount, total and payment status on the order.

Follow /account for addresses, purchases and review editing. An eligible order has an invoice download. After dispatch, tracking uses an internal reference. Delivered purchases support reviews and partial return requests. The server checks quantities and the return window.

## 03  Follow the same order as staff

Use separate browser profiles or sign out between roles. The seller account opens /seller and owns the headphones. The second seller owns the satchel. Create or edit a listing, set stock and discount, and upload a PNG or JPEG. Under /seller/orders advance a single-seller order through processing, shipped, out for delivery and delivered.

Use /admin for the administrator. Filter the chart by order date. Compare delivered sales with net collected. A delivered COD order still marked DUE explains why these amounts can differ. Manage products, categories, coupons and review visibility from the sidebar.

Open /admin/orders and select Returns & evidence. Approval and receipt are separate actions. Receipt can include restocking. For a verified offline transaction record the exact amount and a unique receipt reference. This records evidence only. Reconciliation lists cases needing attention. No payment provider is required.

## 04  Develop in IntelliJ

Open pom.xml as a Maven project. Set Project SDK and Maven runner to JDK 17, reload Maven and run verify. Keep the API in the isolated Compose stack. Do not run Spring against an unrelated default database. To test backend edits, package the jar again and run the Compose up command with --build.

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd run dev
```

Open http://127.0.0.1:5173/ using the address printed by Vite if the port is busy. Vite forwards /api to 127.0.0.1:18149. Nginx uses app:18091 in Compose. Both keep browser requests same-origin. Use one frontend origin per test session because browser cookies can span ports on a host.

## 05  Trace a request

Read main.tsx first. React Router selects the page. Gate checks the current user and role. The workspace is loaded on demand. Only the administrator overview requests the chart bundle. Signing out also clears other open tabs on the same origin. The shared session survives query cleanup. Private query keys include the user ID. A product is typed with productId, price and specialPrice. The cart's quantity represents selected units.

In api/client.ts a write first requests /api/auth/csrf. The browser includes its cookies and the client copies the token into the header named by the server. Concurrent 401 responses share one refresh. A second failure ends the session. The UI shows permission errors on 403.

For checkout, the form locks immediately and reuses an Idempotency-Key for the same intent. The server determines the amount. Retry a lost response with the same cart, address and coupon. Check history before initiating a different purchase. Session tokens are never stored in browser storage.

## 06  Verify changes

Run the following inside frontend. Browser tests require a seeded, running demo. Each run creates synthetic users and consumes stock. Keep tests away from personal databases. The seed script grants roles only to freshly created fixture accounts and uploads product artwork through the API.

```powershell
npm.cmd run lint
npm.cmd test
npm.cmd run build
npm.cmd audit --audit-level=high
npx.cmd playwright install chromium --only-shell
npm.cmd run e2e
```

Vitest and Testing Library mock fetch for deterministic state and error handling. Playwright uses real Chromium, Nginx, Spring and MySQL. The hosted workflow also checks migrations, infrastructure, backend tests and image inventories. See PHASE_5_VERIFICATION_REPORT.md for evidence and limits.

## 07  Interview practice

Why use TanStack Query? It shares cached responses across components, tracks loading and errors and refetches after changes. React state handles local interactions. Search parameters make catalog navigation reproducible.

Why protect routes twice? A route guard improves navigation. Only the server can reject an unauthorized direct HTTP request. The workspace query checks every seller snapshot before reading order lines.

Why use CSRF with a JWT? The browser sends the authentication cookie automatically. The separate header proves that the client obtained a token for the session. Sign-in and refresh also use this mechanism.

Why can checkout still fail after stock was visible? Another order can consume the remaining units. The storefront surfaces the rejection. A click lock covers rapid clicks, while the idempotency key covers a repeated HTTP request.

Why is revenue different from sales? Delivery and collection are distinct events. The daily report subtracts completed refunds from qualifying collections. A pending refund stays visible until its status changes.
