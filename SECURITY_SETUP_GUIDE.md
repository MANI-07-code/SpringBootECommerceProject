# Secure local development for the Spring Boot shop

This guide follows the Step 1 security branch based on Phase 1 at `7e8ccfc`. Keep Phase 2 at `25d4f79` for comparison. The existing PRs do not contain these local edits. Start in a fresh PowerShell 7 window at the directory containing pom.xml. On this machine the directory is named Ecommerce project.

**Fastest safe exercise** — Run `pwsh -NoProfile -File scripts/test-mysql.ps1 -Practice`. It creates its own temporary server, runs the suite and prints a loopback URL after the HTTP checks. Leave that terminal open while using Postman. Press Enter to finish. Only disposable practice data disappears. You need no administrator password for this exercise.

## 1. How the shop fits together

```mermaid
flowchart LR
    Client[Postman or browser] --> Security[Spring Security]
    Security --> MVC[REST controllers and validation]
    MVC --> Service[Transactional services]
    Service --> Repo[Spring Data repositories]
    Repo --> DB[(MySQL)]
    Service --> Images[Local product images]
    Service -. offline test double .-> Links[PaymentLinks]
```

Trace a cash purchase from OrderController to OrderServiceImpl to the repositories. The controller reads the authenticated identity. The service checks the delivery address, locks stock and records the order. A retry uses the same customer and request key. An exception can roll database changes back. An external network operation cannot be rolled back by a database transaction. Keep providers off for these exercises.

## 2. What was exposed

Master uses root on localhost port 3306 with the ecommerce schema. The project history includes a literal database password and signing key in 18d0c8a, 84906bf and a6b48e3. A running Windows service does not prove that either old value is still accepted. Never try credentials recovered from Git. Check account ownership and rotation records with the owner.

Phase 1 replaced the literals but deferred key decoding until a request. A missing or malformed key could go unnoticed until login. This branch checks it when Spring constructs JwtUtils. The Phase 2 audit also documented package concerns in Boot 4.1.1 and JJWT 0.13.0. Here the parent is 4.1.4 and signed tokens use Nimbus 10.11.1. No refresh-token or Flyway features were imported.

## 3. Why a hardcoded password matters

Anyone with an old checkout could read it. A root password can expose unrelated databases. A signing key lets a holder create trusted tokens for existing identities. Treat both as compromised even if this laptop has never been deployed. Avoid screenshots of environment editors, credentials in URLs, saved API examples and shell transcripts.

| Setting | Earlier configuration, redacted | Current configuration |
|---|---|---|
| Database user | root | DB_USER, local launcher selects ecommerce_app |
| Password | [removed literal] | DB_PASSWORD, empty value stops startup |
| Signing key | [removed literal] | JWT_SECRET, Base64 checked on startup |
| Schema | ecommerce | launcher selects ecommerce_learning over TLS |
| Schema writes | unsafe to assume compatibility | validate in local launch |

## 4. Why deleting a line is insufficient

Git commits preserve snapshots. A cleanup commit changes a new snapshot. Earlier commits, forks and downloaded archives can retain copies. Ignore rules affect untracked files and cannot untrack a committed secret. Check `git status --short`, `git diff --cached --stat` and `git check-ignore .env.local` before committing. Never post an unfiltered historical diff. No history rewrite was performed.

## 5. Rotation and recovery

The new local signing file is independent of existing services. Changing the key used by a running installation invalidates its previously signed tokens once all instances switch. Schedule the switch, warn users to sign in again, protect the new key and verify login plus rejection of a token signed by an independent old test key. Never restore a leaked key to recover sessions. The setup script refuses to replace a file. For an authorized future replacement, stop only this shop, archive its encrypted signing file securely outside Git, rerun setup and restart it.

Before changing root, identify every connection using it, including database tools, jobs and other apps. Move consumers to their own accounts, verify a second authorized administrative recovery path and a restorable backup, then obtain separate approval. Change the password in a trusted local administration UI, update authorized consumers and test fresh connections. Verify retirement through an approved rotation procedure. If access breaks, use the recovery administrator and another fresh password. Do not fall back to the leaked one. This task does not change root or inspect other projects.

## 6. MySQL authentication and connection

```mermaid
sequenceDiagram
    participant W as Windows DPAPI
    participant P as PowerShell
    participant J as Java and HikariCP
    participant D as Local MySQL
    W->>P: Unprotect secrets for this Windows user
    P->>J: Pass settings to child process
    J->>D: TLS login on loopback
    D-->>J: Match user and host, enforce grants
    J->>D: Validate entity mappings
    J->>D: Seed missing roles
```

The MySQL80 service and test server are different processes. MySQL identifies an account by name and host. A connection to 127.0.0.1 uses TCP. The local client requires TLS. REQUIRED encrypts the channel but does not authenticate the server certificate. Use managed trust and identity verification for remote systems.

## 7. Users and grants

Only after approval, initialize-learning.ps1 checks for existing names and refuses collisions. It creates a new schema, loads eleven tables, generates a random dedicated password and creates a TLS-required account at 127.0.0.1. The password goes into Windows-protected storage. The administrator password is entered once using a masked prompt. MySQL clients receive it transiently in a child process environment. An administrator or same-user debugger may inspect process memory. Use a trusted machine.

| Permission | Example |
|---|---|
| SELECT | Read roles, products and the current shopper's orders |
| INSERT | Register a shopper or record an order |
| UPDATE | Reduce inventory and change quantities |
| DELETE | Remove a cart item |

There is no runtime grant for schema management, global access or delegating privileges. The underscore in the schema grant is escaped because it can be a wildcard. The setup checks partial_revokes before using that syntax. MySQL DDL commits independently. If setup fails partway, inspect the new names and grants with an administrator before retrying. The script never drops or repairs existing objects.

## 8. Schema safety and least privilege

Master and Phase 1 differ in identifiers, monetary precision and payment/order mappings. Phase 2 extends the core with integrity, event, session, payment-intent and fulfilment migrations. Do not point one branch at another's database. The local SQL is the Phase 1 baseline from the reference branch, without a migration engine. Validate the exact schema against the packaged application.

| Hibernate mode | Effect |
|---|---|
| none | No Hibernate schema action |
| validate | Check mapped structures at startup. This is not a complete data or constraint audit. |
| update | May change existing tables. Avoid on personal data. |
| create | Rebuild schema objects, risking data loss |
| create-drop | Also drops objects at shutdown. Only for throwaway tests here. |

Validation does not make the application read-only. RoleSetup inserts missing roles. A future Flyway migration should be reviewed, versioned, applied once by a separate migration identity and rehearsed against a backup.

## 9. Configuration sources

Spring Boot reads application.properties as key-value pairs. YAML expresses the same hierarchy by indentation. Keep one format to reduce conflicting settings. An environment variable belongs to a process. Windows user and machine variables persist for future processes. An IDEA run configuration can override the child environment and may serialize it to disk. A Spring profile selects a related configuration set. The test profile belongs only to automated tests.

Spring Boot does not automatically import arbitrary .env files. The example is a list of names. Do not source the Phase 2 environment. The launcher uses the packaged application.properties and the default profile.

## 10. Variables used here

```properties
DB_URL=jdbc:mysql://127.0.0.1:3306/ecommerce_learning?sslMode=REQUIRED
DB_USER=ecommerce_app
DB_PASSWORD=
JWT_SECRET=
COOKIE_SECURE=false
DDL_MODE=validate
```

Blank fields deliberately cannot start the app. The launcher fills them from encrypted files. The ordinary application defaults are localhost:3306/shop, user shop and secure cookies. The launcher overrides these only for loopback HTTP. Leave RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET and RAZORPAY_WEBHOOK_SECRET unset. Brevo has no role here. IMAGE_DIR defaults to images. Never use your repository as a password store.

## 11. Authentication flow

```mermaid
sequenceDiagram
    participant C as Browser
    participant S as Security filters
    participant A as AuthController
    participant U as User database
    C->>S: GET /api/auth/csrf
    S-->>C: Cookie and header name plus token
    C->>S: POST signin with matching pair
    S->>A: CSRF validated
    A->>U: Load user and compare BCrypt hash
    A-->>C: Set HttpOnly shop_session
    C->>S: GET /api/auth/username with cookie
    S->>U: Reload current authorities after signature check
    S-->>C: Username
```

Registration always gives ROLE_USER. A submitted list of administrator roles cannot elevate a new shopper. Authentication answers who signed in. Authorization checks roles and ownership for the requested resource.

## 12. Signing and validation

The payload is readable. Keep passwords and private data out of it. JWT_SECRET is standard Base64 of random bytes. Base64 is encoding and adds no entropy. Keys of 32–47 bytes select HS256, 48–63 select HS384 and 64 or more select HS512. The generated 64 bytes use HS512. The server selects the algorithm independently of the incoming header. It checks the signature, expiry, optional not-before time and subject. Unexpected algorithms, oversized tokens, blank subjects and malformed inputs fail.

## 13. Expiration and logout

The access lifetime is 3,600,000 milliseconds, or one hour. shop_session is HttpOnly, SameSite Strict and scoped to /api. Secure defaults to true. The local HTTP launcher binds only to 127.0.0.1 and changes this flag to false. Signout expires the matching cookie with Max-Age zero. A copied token remains valid until expiry or key replacement. There is no server-side revocation list in Phase 1.

## 14. Security filters

The JWT filter runs before UsernamePasswordAuthenticationFilter and loads authorities from the database. A separate servlet registration is disabled so it executes once. The security context is stateless. Public reads and auth entry points have explicit rules. A missing identity normally produces 401. A logged-in shopper requesting administrator data receives 403. CSRF protection also returns 403 for missing token pairs. Only the payment webhook bypasses CSRF and uses provider signature validation. Keep it offline.

## 15. BCrypt

BCrypt includes a salt and work factor. Compare using PasswordEncoder.matches rather than comparing two output strings. The login and signup requests check the 72-byte UTF-8 boundary. A multibyte character can consume several bytes. Set a breakpoint after registration to inspect whether a hash exists without opening or copying the hash or raw request.

## 16. PowerShell on Windows

Use a fresh PowerShell 7.2+ terminal. Do not change execution policy. If a centrally managed policy blocks scripts, ask the administrator to review and sign them. Run each script as a child process so environment changes end with it.

```powershell
pwsh -NoProfile -File scripts/check-local-environment.ps1
pwsh -NoProfile -File scripts/setup-local-security.ps1
$env:JAVA_HOME = "$HOME/.jdks/ms-17.0.18"
.\mvnw.cmd -B clean verify
```

The second command creates a signing file once. Repeating it preserves the key. Files are under %LOCALAPPDATA%\SpringBootECommerceProject\phase1. Windows DPAPI binds the protected data to the Windows account and machine. Do not sync these files, copy them into the repository or print their contents.

For an approved **new** schema and account only, run the next command once. Skip it if setup already succeeded or a prompt is still open.

```powershell
pwsh -NoProfile -File scripts/initialize-learning.ps1
```

If a database administrator has already provisioned this exact account and schema separately, use `pwsh -NoProfile -File scripts/setup-local-security.ps1 -StoreDatabasePassword` instead. Supply only the application password at that prompt. Neither setup path overwrites existing protected files. A lost Windows profile requires approved re-provisioning.

## 17. IntelliJ IDEA 2025.3.3

1. In File → Open, select this checkout's pom.xml. Choose Open as Project and trust only the reviewed checkout. Wait for indexing.
2. In File → Project Structure → Project choose SDK 17. If missing, Add SDK → JDK and select the ms-17.0.18 folder under your home .jdks directory. Set language level 17. In Modules → Dependencies choose Project SDK.
3. In File → Settings → Build, Execution, Deployment → Build Tools → Maven select Use Maven wrapper for Maven home. In Maven → Runner choose Project JDK. For Importing select the same JDK. In View → Tool Windows → Maven click Reload All Maven Projects.
4. Under Settings → Build, Execution, Deployment → Compiler → Annotation Processors, enable annotation processing if necessary. The Maven compiler already lists Lombok. If editor symbols remain red, inspect Settings → Plugins → Lombok and the Maven reload result.
5. Press Shift twice and search ECommerceApplication. Confirm the package is com.springBoot.ecommerce. A plain green-arrow launch will not load the DPAPI files. Leave profiles empty for development. Never select test for the main app.
6. Use View → Tool Windows → Terminal for the launch commands below. For debugging choose Run → Edit Configurations → + → Remote JVM Debug. Select Attach, Socket, host 127.0.0.1, port 5005. Name it Shop local attach. Leave Store as project file unchecked. Do not enter credentials.
7. Start run-local.ps1 with -DebugShop, then choose this configuration and Debug. Startup pauses until attach. Only enable this on a trusted local machine. A debugger has full process access.
8. Place a breakpoint in AuthTokenFilter after the token check, then in OrderServiceImpl.reserve. Use F8 to step over, F7 to enter and F9 to resume. Avoid inspecting password or token values.
9. For a test run, open ShopFlowTests, click the gutter icon next to cartAndCheckout and select Debug. The normal test run uses H2. Use the PowerShell script for MySQL.
10. For optional database browsing open View → Tool Windows → Database → + → Data Source → MySQL if available. Use 127.0.0.1, port 3306, database ecommerce_learning, user ecommerce_app and required TLS. Use an approved secure password prompt or skip this tool and use the verification script. Do not export a password from DPAPI for the IDE.

These are setup instructions. No IDE settings were changed and no IntelliJ run was observed.

## 18. Running the backend

```powershell
$env:JAVA_HOME = "$HOME/.jdks/ms-17.0.18"
.\mvnw.cmd -B clean verify
pwsh -NoProfile -File scripts/verify-local-setup.ps1
pwsh -NoProfile -File scripts/run-local.ps1
```

Check for the Tomcat port and Started ECommerceApplication. Wait until `Invoke-RestMethod http://127.0.0.1:8080/actuator/health` reports UP from a second terminal. The startup line can precede role seeding. Stop the launcher with Ctrl+C. For a debugger replace the last command with `pwsh -NoProfile -File scripts/run-local.ps1 -DebugShop`. Do not run a stale jar after switching branches. Rebuild first.

## 19. Postman lab

Use the temporary practice server for writes. In a private, unsynced workspace set baseUrl to the URL printed by -Practice. Keep the cookie jar enabled. Use 127.0.0.1 consistently, including when refreshing CSRF. Never paste actual credentials in examples. The placeholders below are local test inputs.

1. GET `{{baseUrl}}/api/public/products`. Then GET `{{baseUrl}}/api/orders` without a session and expect 401.
2. GET `{{baseUrl}}/api/auth/csrf`. Keep XSRF-TOKEN in the jar. For the next POST, set the header named by the returned header field to the returned token. Keep these values transient.
3. POST `/api/auth/signup` as application/json with a fresh test identity. Use Postman Vault for the password. Avoid saving populated requests.
4. Refresh CSRF and POST `/api/auth/signin` using only username and password. Check for an HttpOnly cookie without copying it. GET `/api/auth/username` should return the new username. GET `/api/carts` should return 403.
5. Refresh CSRF, POST `/api/auth/signout`, then repeat the username request and expect 401. Clear the cookie jar after practice.

```json
{"username":"buyer42","email":"buyer42@example.org","password":"{{vault:shop-test-password}}"}
```

For checkout, use the seeded fixtures in ShopFlowTests instead of giving yourself an administrator role. Trace the POST to /api/order/users/payments/COD with an addressId and an Idempotency-Key. Two identical retries should yield one order.

## 20. Maven and JUnit

```powershell
.\mvnw.cmd -v
.\mvnw.cmd -B clean verify
.\mvnw.cmd "-Dtest=LocalSecurityTests" test
.\mvnw.cmd "-Dtest=ShopFlowTests#realCookieAndCsrf" test
pwsh -NoProfile -File scripts/test-mysql.ps1
```

Use a fresh shell without external data source or provider overrides. The wrapper downloads Maven if absent. Surefire summaries are under target/surefire-reports. A clean build replaces that directory. The MySQL script requires MySQL Server 8.0 binaries and uses a fresh temporary directory, a random loopback port and isolated credentials. Its optional -Bin argument selects the MySQL binary directory. It uses an offline data-directory initialization, sets temporary passwords through an initialization file, checks authenticated readiness and removes that file. Its cleanup targets the generated directory only. If forcibly interrupted, check for a leftover temporary process before rerunning. Never stop MySQL80 to clean up a test.

The tests use create-drop only on disposable shop_test or in-memory H2. Hibernate may warn about missing constraints on the first empty test schema. Check the final results and investigate any unexpected errors. The separate HTTP smoke test runs the packaged jar on the temporary ecommerce_learning database using validate and the limited account. The test account's DDL and the shutdown account's privilege exist only on this temporary server.

## 21. Debugging authentication

| Symptom | Check |
|---|---|
| 401 after successful login | Cookie domain, /api path, clock, key consistency, expiry and whether Secure was used on HTTP |
| 403 on signin | Refresh the CSRF endpoint and send both the matching cookie and header |
| 403 on an administrator endpoint | Check database roles and the requested method |
| 404 on an address | Check ownership. A foreign address can be hidden deliberately. |
| Missing or invalid key | Check the encrypted file under the correct Windows account and use the launcher |

Avoid HTTP wire logs, config dumps and copying cookies to tickets. Examine status codes, exception types and test assertions.

## 22. Debugging MySQL

- A connection refusal calls for checking MySQL80, port 3306 and whether another process has that port. Use Get-Service MySQL80 and Get-NetTCPConnection -LocalPort 3306.
- Error 1045 usually indicates account, host or credential trouble. Error 1044 points to grants. Error 1049 means the requested schema was not found. Check the exact spelling before requesting changes.
- On a TLS failure, check server TLS support. Do not disable TLS to make the check pass.
- On a Hibernate validation failure, compare the mapped column with scripts/phase1-schema.sql. Back up and review a migration. Never switch an old personal schema to update or create.
- On a missing jar, run clean verify again. On this machine an absolute jar path containing Japanese characters failed under JDK 17. The launcher uses the repository as the working directory and a relative jar path.

## 23. File-by-file map

Java sources are under com/springBoot/ecommerce in src/main/java or src/test/java.

| File | Reason for change |
|---|---|
| pom.xml | Patch Boot, replace three JJWT modules with Nimbus, scope security test tools to tests, remove unused H2 console dependency |
| ECommerceApplication.java | Check effective database fields before pool initialization |
| security/JwtUtils.java | Decode the key once, pin HMAC algorithm, validate claims and retain Phase 1 cookie behavior |
| security/AuthTokenFilter.java | Verify once and avoid request path and authority debug logging |
| src/main/resources/application.properties | Empty missing secret inputs reach explicit startup guards |
| IsolatedDatabase.java | Random H2 database and password per context, numeric port guard including padded 3306 |
| LocalSecurityTests.java | Startup, previous-key, expiry and algorithm regressions |
| ShopFlowTests.java | Preserve both cookies in MockMvc and check bad passwords and stateless logout |
| .env.example | Safe local names and blank secret slots |
| .gitignore | Ignore personal run configurations, local profiles and key material |
| scripts/local-common.ps1 | Shared guard, DPAPI reads, JDK choice and child environment |
| scripts/check-local-environment.ps1 | Report tool versions, service and file presence only |
| scripts/setup-local-security.ps1 | Generate a protected key once and optionally accept a dedicated password |
| scripts/initialize-learning.ps1 | Check names and SQL checksum, create only approved new objects and apply local grants |
| scripts/phase1-schema.sql | Eleven CREATE TABLE statements copied from the reviewed core baseline |
| scripts/verify-local-setup.ps1 | Test TLS login, effective account and schema |
| scripts/run-local.ps1 | Launch the packaged app on loopback and optionally wait for IntelliJ |
| scripts/test-mysql.ps1 | Manage the temporary server and run the wrapper and HTTP checks |
| scripts/smoke-disposable.ps1 | Internal test helper invoked by test-mysql.ps1, never run independently |
| README.md | Direct Windows users to the safe launch path |
| SECURITY_SETUP_GUIDE.md | Learning labs, recovery steps and implementation map |

## 24. Common mistakes

Do not paste the root password into a command, commit a populated .env file, assume Base64 hides a key, share a browser cookie, use root for application work, disable CSRF for Postman or trust an old green CI result for a different branch. Never run the historical master configuration against your current service. Leave the two draft PRs untouched during Step 1.

## 25. Interview practice

1. **Why move secrets outside Git?** A commit is copied to every clone. External storage lets operators change credentials without rebuilding the program.
2. **Why rotate after deletion?** Old copies can still authenticate. Only changing what the server accepts stops reuse.
3. **What does DPAPI protect?** It encrypts stored data for the Windows identity and machine. Code executing as that user may still decrypt it.
4. **Why choose a process environment?** The launcher can pass values to Java without making them persistent Windows settings. Protect child processes too.
5. **Why is root dangerous?** A bug in one shop request can affect databases outside the shop if the account has global rights.
6. **Why specify a host?** MySQL matches both identity and origin. A loopback grant limits where that account can connect.
7. **Why escape underscores in grants?** With wildcard grant matching enabled, an underscore can match another character and unintentionally include more schemas.
8. **Why separate schema management?** Runtime CRUD does not need permission to alter tables. A separate reviewed process can handle changes.
9. **Can validate guarantee correct data?** It checks aspects of mappings. Foreign keys, uniqueness, sample calculations and behavior require separate evidence.
10. **Why use MySQL as well as H2?** H2 is quick. MySQL exercises vendor DDL, transaction isolation and row locks on the actual engine.
11. **What does a pessimistic lock do?** It serializes competing updates to the selected stock row during the transaction. A second buyer observes the committed quantity.
12. **Why is a lock insufficient for retries?** Sequential retries still run one after another. A customer-scoped idempotency key lets the service return the original order.
13. **Why BigDecimal?** Decimal arithmetic avoids binary rounding surprises. An explicit scale and rounding rule determine the charged amount.
14. **What is transaction rollback?** A failed unit of database work can undo its pending writes. Remote calls require their own reconciliation.
15. **What does an HMAC prove?** Someone holding the shared secret signed the bytes and the bytes have not changed. It does not conceal the content.
16. **Why pin the algorithm?** The header is supplied by the client. The server must enforce its own signing policy before trusting claims.
17. **Why check expiry after signature validation?** Only authenticated claims are trustworthy. A valid signature alone can outlive the intended session.
18. **How does logout work here?** The server expires the browser cookie. Another retained copy remains usable until expiry or a key change.
19. **Why HttpOnly?** Browser JavaScript cannot directly read that cookie. A script may still issue authenticated requests.
20. **Why CSRF for stateless requests?** A browser can attach cookies automatically. The extra token demonstrates that the requesting client obtained the matching value.
21. **What is RBAC missing?** Two shoppers have the same role. Ownership controls determine which address, cart or order each can access.
22. **How do 401 and 403 differ?** A protected resource without usable authentication usually returns 401. A role or CSRF check can deny the operation with 403.
23. **Why BCrypt instead of encryption?** A slow salted one-way computation supports password comparison without a recoverable password database.
24. **Why use the wrapper?** It selects the repository's Maven release and removes one source of local build differences.
25. **Why test a packaged jar?** MockMvc exercises Spring inside a test process. A real launch also checks classpath, OS paths, TLS, HTTP cookies, startup and permissions.

### Exercises and self-check

- [ ] Draw the signin flow from memory and identify the CSRF cookie and the session cookie.
- [ ] Run the bad-password and logout test. Explain why replaying a saved copy succeeds.
- [ ] Follow onlyOneCustomerGetsLastItem and identify the transaction that keeps the stock.
- [ ] Calculate the discounted price of 199.99 at 10 percent and compare it with the 179.99 assertion.
- [ ] Explain why the temporary test runner can create tables while ecommerce_app cannot.
- [ ] Demonstrate a 401 and a 403 in a disposable session, then remove the cookies.
- [ ] Explain why the original root password still needs a separate rotation decision.

### Further reading

See [Microsoft's Windows credential export notes](https://learn.microsoft.com/en-us/powershell/module/microsoft.powershell.utility/export-clixml), [MySQL grants](https://dev.mysql.com/doc/refman/8.0/en/grant.html), [IntelliJ Maven settings](https://www.jetbrains.com/help/idea/maven-settings.html) and [JJWT key selection](https://github.com/jwtk/jjwt#secret-keys) for the earlier algorithm behavior.
