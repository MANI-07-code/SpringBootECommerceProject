# Spring Boot E-Commerce API

A Java 17, Spring Boot 4.1.1 and MySQL backend. Shoppers can browse products, maintain an address book and cart, and place orders using cash on delivery or Razorpay **test** payment links. Sellers manage their own products. Administrators manage categories and can inspect carts and addresses.

This branch completes the existing API. There is no storefront or live payment processing.

## Start with the tests

Use a JDK (17 or 21) and the Maven wrapper in the project root. The test profile uses disposable H2 in MySQL mode. Run with no external SPRING_DATASOURCE_* overrides. Tests recreate the test schema.

~~~powershell
.\mvnw.cmd test
~~~

On macOS or Linux use `sh mvnw test`. In IntelliJ, debug `ShopFlowTests.cartAndCheckout` with a breakpoint in `OrderServiceImpl.reserve`. See [the workflow tests](src/test/java/com/springBoot/ecommerce/ShopFlowTests.java).

## Run locally on Windows

1. Create an empty MySQL database named `shop` and grant a local application account access to that database. Use a fresh schema because IDs, monetary columns and payment mappings changed. Do not apply Hibernate update to your old data. Back it up and plan a separate migration.
2. Replace all credentials exposed in previous Git history. The application expects a fresh Base64 JWT signing key. The snippet sets process-local values and asks for your database password.
3. Run these commands in PowerShell from the project directory.

~~~powershell
$env:DDL_MODE = "update" # fresh schema only
$env:DB_USER = "shop"
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", (Read-Host "DB password" -AsSecureString)).Password
$key = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($key)
$rng.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($key)
$env:COOKIE_SECURE = "false"
.\mvnw.cmd spring-boot:run
~~~

Use COOKIE_SECURE=false only for local HTTP. Default DB_URL is jdbc:mysql://localhost:3306/shop. Default DDL_MODE is validate. Set DDL_MODE=update only to initialize an empty development schema. Visit GET /actuator/health. The application creates role rows on startup. No administrator credentials are seeded.

## Try one order

Use Postman with cookies enabled and the same host throughout. Start at http://localhost:8080. Before each POST, PUT or DELETE, GET /api/auth/csrf. Retain cookies and set the header named by `header` to the returned `token`. JSON requests use Content-Type application/json.

1. POST /api/auth/signup with username, email and password. Public signup always assigns ROLE_USER.
2. In your local database only, grant an administrator role to a verified demo account, replacing the example email below. Sign in using POST /api/auth/signin with username and password.
3. POST /api/public/categories with {"categoryName":"Stationery"}. Use the returned categoryId in POST /api/admin/categories/{categoryId}/product with {"productName":"Notebook","description":"Ruled pages","quantity":1,"price":199.99,"discount":10}.
4. In a separate shopper session, register and sign in. POST /api/addresses with {"building":"Block A","street":"South Street","city":"Trichy","state":"Tamil Nadu","country":"India","pincode":"620001"}. Record the addressId.
5. POST /api/carts/products/{productId}/quantity/1. GET /api/carts/users/cart should show 179.99.
6. POST /api/order/users/payments/COD with {"addressId":1} using the actual ID, and header `Idempotency-Key: attempt-01`. Repeat with the same key to retrieve the existing result. Generate a fresh key for the next purchase. GET /api/orders lists your orders.

~~~sql
INSERT INTO user_role (user_id, role_id)
SELECT u.user_id, r.role_id FROM users u CROSS JOIN roles r
WHERE u.email = 'verified-local-admin@example.org' AND r.role_name = 'ROLE_ADMIN';
~~~

## Permissions and routes

All paths below start with /api. Catalog GET requests are public. Every other customer operation needs a valid shop_session cookie. All authenticated roles can shop.

| Area | Routes |
|---|---|
| Authentication | GET /auth/csrf, POST /auth/signup, /auth/signin, /auth/signout, GET /auth/user and /auth/username |
| Categories | GET and admin POST /public/categories, admin PUT /public/categories/{categoryId}, admin DELETE /admin/categories/{categoryId} |
| Products | GET /public/products, /public/categories/{categoryId}/products, /public/products/keyword/{keyword} |
| Seller or admin | POST /admin/categories/{categoryId}/product, PUT or DELETE /admin/products/{productId}, PUT /products/{productId}/image (multipart field image, PNG or JPEG up to 2 MB). Sellers can modify only their own products. |
| Addresses | POST /addresses, GET /user/addresses, GET/PUT/DELETE /address/{addressId}. Admin GET /addresses |
| Cart | POST /carts/products/{productId}/quantity/{quantity}, GET /carts/users/cart, PUT /cart/products/{productId}/quantity/{add or delete}, DELETE /carts/{cartId}/product/{productId}. Admin GET /carts |
| Checkout | POST /order/users/payments/{COD or RAZORPAY}, GET /orders, POST /orders/{id}/refresh |
| Provider | POST /payments/webhook with a verified X-Razorpay-Signature |

## Payment boundaries

COD confirms the order with payment DUE. For RAZORPAY set RAZORPAY_KEY_ID (rzp_test_ prefix) and RAZORPAY_KEY_SECRET. Use the returned payment.checkoutUrl in test mode. POST /api/orders/{id}/refresh fetches provider status. Optionally configure RAZORPAY_WEBHOOK_SECRET and subscribe the webhook to payment_link.paid, payment_link.cancelled and payment_link.expired. The webhook verifies the original request bytes and re-fetches the link.

Stock is reserved on checkout and released when an unpaid cancelled or expired link is reconciled. No automatic polling runs. Without webhooks, refresh manually. A remote API call occurs inside the database transaction. A database rollback cannot undo a remote link creation. Reconcile orphaned links before retrying an ambiguous provider failure. There is no refund or shipping workflow.

## Verification scope

The local suite checks Spring startup, authentication, CSRF, ownership, cart changes, stock contention, retry behavior, payment reconciliation, rollback and webhook signatures. H2 is used for persistence and remote responses are mocked. Run a separate integration check on disposable MySQL and with the Razorpay sandbox before deployment. This branch does not rotate historical secrets or migrate existing databases.
