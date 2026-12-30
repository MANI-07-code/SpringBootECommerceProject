# Phase 1 | E-commerce backend verification

## 01 / Scope and evidence

The work starts at implementation commit 0e929b6, directly above master a6b48e3. The Phase 1 branch is codex/phase-1-verification. The pull request includes that earlier backend work as well as this verification pass. Review the smaller commits above 0e929b6 to isolate Phase 1.

### What ran

- Windows, Maven 3.9.15 and JDK 25 targeting Java 17. Spring Boot 4.1.1 uses Spring Security, Hibernate, MySQL Connector/J, JJWT 0.13.0, Lombok and ModelMapper 3.2.6. H2 is a test dependency.
- Initial compilation failed on generated methods and constructors. Explicit Lombok processing restored compilation. The original H2 suite passed 13 of 13, with zero failures, errors or skips.
- Final H2 clean verify passed 20 of 20. MySQL 8.0.45 clean verify passed 20 of 20. Both builds recorded zero failures, errors or skips. The suite comprises one context test, three offline provider tests and sixteen workflow and schema tests.

### Reproducing the results

The final clean builds used JAVA_TOOL_OPTIONS with -XX:ActiveProcessorCount=2 and -XX:TieredStopAtLevel=1 for local resource control. No test, validation or security feature was disabled. The H2 build used a temporary copy of the same sources. MySQL ran in the branch workspace. JDK 25 reported deprecation warnings from Lombok and ModelMapper.

### Interpreting the evidence

MockMvc exercises the Spring filter chain, controllers, services and database. The login test submits a real CSRF token and uses the returned JWT cookie. Most workflow requests use Spring Security test principals. Admin and seller access in those requests does not prove deployment provisioning.

The payment tests use synthetic responses. No API keys, public callback endpoint or money were involved. A passing build establishes the specific scenarios below. It cannot certify arbitrary migrations, all possible race schedules or provider availability.

### Before deployment

Rotate the exposed database credential and JWT signing material wherever reused. Historical application.properties contains literals in 18d0c8a, 84906bf and a6b48e3. Removing them at the branch tip leaves older copies readable. No credentials were rotated and no Git history was rewritten. Review and revoke old sessions during rotation.

## 02 / Running safely

### Local development

Use a newly provisioned, empty shop_phase1 schema and an account restricted to it. Do not point the application at existing data. The .env.example file lists variable names. Spring reads the process environment. Copying the template alone does not load it.

~~~powershell
$env:DB_URL = "jdbc:mysql://127.0.0.1:3306/shop_phase1"
$env:DB_USER = "shop_phase1"
$dbLogin = Get-Credential -UserName $env:DB_USER -Message "Local DB"
$env:DB_PASSWORD = $dbLogin.GetNetworkCredential().Password
$key = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($key)
$env:JWT_SECRET = [Convert]::ToBase64String($key)
$env:COOKIE_SECURE = "false"
$env:DDL_MODE = "update"
mvn spring-boot:run
~~~

Use update only on first startup of the new development schema. Stop with Ctrl+C, set DDL_MODE to validate and restart. The application seeds roles, without creating an administrator. Use HTTPS and secure cookies outside local HTTP. Persist the signing key securely if sessions must survive restarts.

### Test and debug

~~~powershell
mvn clean verify
mvn "-Dtest=ShopFlowTests#cartAndCheckout" test
mvn "-Dtest=PaymentLinksTests" test
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-mysql.ps1
~~~

Run from the project root. Open target/surefire-reports/*.txt after each run. A clean build replaces earlier reports. In IntelliJ, debug a test method and inspect quantity at reserve, then order status at reconcile. For concurrency tests, suspend one thread only. Breakpoints can exceed barrier deadlines. Never print token, password, authorization or raw webhook values.

## 03 / MySQL and transaction boundaries

### Disposable server

scripts/test-mysql.ps1 expects Windows MySQL 8 binaries. Supply -Bin with their directory if installed elsewhere. It ignores machine option files, initializes a random temporary data directory, binds only to 127.0.0.1 on a system-selected port and disables MySQL X. Bootstrap SQL creates shop_test and temporary accounts. The test account is restricted to shop_test. The runner shuts down its own process and removes the generated directory.

IsolatedDatabase.java supplies a dynamic JDBC URL and temporary signing key to both Spring contexts. With no runner it selects in-memory H2. With runner variables it constructs the loopback MySQL URL and requires TLS. The test profile recreates tables. Hibernate may warn about dropping absent foreign keys during the first create-drop on an empty MySQL schema. The metadata assertions check the resulting constraints. Never substitute a normal datasource or pass deployment credentials to a test process.

### Reading the model

- User owns addresses and a cart. The user_role join table associates users and roles. Product references category and seller. A cart item references a cart and product. Its composite unique constraint rejects duplicate lines.
- Order records email, original address ID and a delivery snapshot. Each line references the order and product and copies the sale price and name. The order references a payment. A product used in history cannot be deleted through the tested foreign key.
- The cart is an intention to buy. Checkout reads current locked prices. For INR 199.99 with 10 percent off, HALF_UP rounds 179.991 to 179.99. The provider receives 17999 paise. The server ignores client-supplied sale prices and payment status.

### Race and rollback

OrderServiceImpl.placeOrder locks the user, checks the scoped request key, verifies address ownership and locks product rows in ascending ID order at READ_COMMITTED. Two buyers compete for the last unit. One must fail without negative inventory. Two retries by one buyer must return the same order ID. A failed link creation rolls back stock and leaves the cart available for a COD retry.

## 04 / Payments and access controls

### From checkout to settlement

1. A shopper sends POST /api/order/users/payments/RAZORPAY with an addressId, CSRF header and Idempotency-Key. The service assigns a random reference. PaymentLinks sends an INR amount, disables partial payment and requests a one-hour expiry. Its test-key guard rejects live mode.
2. OrderServiceImpl compares the provider reference, amount and currency. It checks the link ID, creation state, zero paid amount and HTTPS checkout URL before storing a pending order. URL syntax checks do not authenticate a host. The response comes from the fixed provider endpoint.
3. POST /api/payments/webhook accepts the original bytes and X-Razorpay-Signature. PaymentLinks computes HMAC-SHA256 with the separate webhook secret and compares bytes with MessageDigest.isEqual. Parsing or reformatting JSON first could change the signed bytes.
4. The webhook supplies a lookup ID. Reconciliation locks the order and fetches current provider data. An owner can also POST /api/orders/{id}/refresh. A paid link must show the full amount. An unpaid cancellation or expiry restores stock once. A failed attempt can leave a payable link open. That case stays pending.
5. A terminal order short-circuits duplicate notifications. This is state-based idempotency. There is no durable event inbox. An HTTP timeout after provider creation can leave an orphan link because SQL rollback cannot undo an external API call.

### Security boundaries

WebSecurityConfig uses stateless authentication. The JWT cookie is HttpOnly, SameSite Strict and scoped to /api. The secure flag defaults on. Obtain the CSRF token from GET /api/auth/csrf and return its named header and cookie on writes. The webhook alone bypasses CSRF and requires a signature.

AuthController assigns ROLE_USER during signup and hashes passwords with BCrypt. The JWT filter reloads current authorities. Route restrictions limit global cart and address reads to admins. AddressServiceImpl checks user ID, CartServiceImpl scopes cart access, ProductServiceImpl checks seller ownership and OrderServiceImpl scopes history and refresh.

References for further study

- https://razorpay.com/docs/webhooks/validate-test/
- https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html
- https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html

## 05 / File-by-file change map

### Configuration and security

- pom.xml explicitly lists Lombok on the annotation processor path. This limits processing to the needed generator on newer JDKs.
- .gitattributes marks PDFs as binary so Git preserves the bytes of Phase-1-Learning-Guide.pdf.
- .gitignore keeps environment files out of Git and permits .env.example. The template has blank credentials. README.md explains the fresh-schema exception to validation.
- application.properties defaults DDL_MODE to validate. It retains environment-supplied database and signing credentials.
- LoginRequest.java and SignupRequest.java check the UTF-8 byte count before BCrypt. A 25-character password made of three-byte characters occupies 75 bytes. Character limits alone miss this case.
- AuthEntryPointJwt.java emits a generic 401 message. JwtUtils.java handles JWT exceptions without logging parser details. UserDetailsImpl.java excludes the password hash from generated string output and uses the same ID for equality and hashing.

### Verification and payments

- OrderServiceImpl.java validates provider responses before committing a reservation. A malformed creation response causes rollback.
- PaymentLinks.java rejects malformed signed JSON and missing link IDs with HTTP 400. PaymentLinksTests.java exercises the HTTP client boundary offline. It captures the POST body and GET path, checks provider errors, validates signed bytes and rejects live-mode keys.
- application-test.properties retains test-only schema recreation and local cookie settings. IsolatedDatabase.java generates the signing key and selects the test connection. ECommerceApplicationTests.java uses this same base class for the startup check.
- ShopFlowTests.java reuses existing fixtures. New scenarios cover duplicate checkout, rejected credentials and cookies, cancellation, unsafe links, database constraints and order history. The schema test inspects 11 foreign keys and 10 unique column sets through JDBC metadata. The database product assertion detects a silent fallback to H2.
- scripts/test-mysql.ps1 owns the lifecycle of the temporary MySQL instance. PHASE_1_VERIFICATION.md records the commands, results and remaining risks.

## 06 / Interview practice and next steps

### Why use both a lock and a unique key?

The user lock serializes cart mutation and checkout for the same account. The product lock handles buyers who do not share a user row. A unique email and request-key pair protects the database even if another writer misses the application check. Returning the first order after a retry also avoids charging twice within the successful local workflow.

### Why keep payment pending after a failed attempt?

A user can try again while a link is still open. Releasing inventory immediately could sell the final item to someone else just before the first customer pays. Fetch the link again, require a matching full payment to confirm, or a terminal unpaid cancellation or expiry to release. Unexpected partial payments need investigation.

### Why does cookie authentication still need CSRF protection?

A browser attaches cookies automatically. HttpOnly limits script access to a cookie but does not prevent a cross-site request. Spring verifies an additional token on state changes. Machine callbacks cannot participate in this browser flow, so their narrow exception uses a separate HMAC verification step.

### What can fail after the database rolls back?

The provider might have created the link before the network timed out. A new transaction cannot know that from an empty orders table. A production design should persist a stable payment intent before sending the request, reconcile ambiguous results by reference and retry with bounds. Do not hold inventory locks across slow network calls in that design.

### What should Phase 2 address first?

- Prepare versioned migrations with backup and restore rehearsals. Validate old rows and request-key collation before migrating. Review nullable columns and enforce quantity and amount bounds at the database level.
- Rotate exposed credentials, provision least-privilege roles, enforce TLS, rate-limit authentication and run a dependency advisory scan. Decide whether logout needs immediate server-side revocation.
- Verify test-mode link creation, failed attempts, paid settlement and signed delivery with the real provider before enabling payments. Add scheduled reconciliation for missed callbacks, then contention and failure-injection tests.
- This pass did not benchmark load, validate live credentials, exercise a deployed reverse proxy or certify every route and database constraint. Review the PR before merge.
