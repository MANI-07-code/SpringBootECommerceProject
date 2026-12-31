# Spring Boot E-Commerce API

## Phase 4 draft

This branch requires Flyway V12. Keep existing learning databases offline and use an isolated test project. Review the [hardening report](PHASE_4B_HARDENING_REPORT.md), [migration rehearsal](PHASE_4_MIGRATION_PLAN.md), [API inventory](PHASE_4_ENDPOINTS.md) and [monitoring restrictions](MONITORING_GUIDE.md). No frontend or public deployment is included.

The new modules cover verified reviews, saved products, checkout coupons, tracking, returns, invoices, account actions and analytics. The shop still uses a single Spring application. Sign in as a disposable administrator and visit /api/admin/swagger-ui.html on the same host. Keep provider credentials unset when testing.

A Java 17, Spring Boot 4.1.4 and MySQL backend. Shoppers can browse products, maintain an address book and cart, and place orders using cash on delivery or Razorpay **test** payment links. Sellers manage their own products. Administrators manage categories and can inspect carts and addresses.

## Phase 3 local consolidation

Use JDK 17 and PowerShell 7 from the checkout root. Start with [local setup](LOCAL_SETUP_GUIDE.md) and the [Docker instructions](DOCKER_SETUP_GUIDE.md). The Phase 1 database needs an approved [migration](DATABASE_MIGRATION_GUIDE.md) before use. Never run the application against an unverified schema.

- [Architecture](BACKEND_ARCHITECTURE.md) and [security](SECURITY_GUIDE.md)
- [IntelliJ](INTELLIJ_SETUP_GUIDE.md) and [API testing](API_TESTING_GUIDE.md)
- [Phase 3B reconciliation and rollout](PHASE_3B_HARDENING.md)
- [Earlier Phase 3 verification and limitations](PHASE_3_VERIFICATION_REPORT.md)
- Earlier [Phase 1](PHASE_1_VERIFICATION.md), [Windows hardening](SECURITY_SETUP_GUIDE.md), [Phase 2](PHASE_2_VERIFICATION.md) and [handbook](Phase-2-Handbook.pdf). Earlier launch instructions are historical.

## Try one order

Use Postman with cookies enabled and the same host throughout. Start at http://127.0.0.1:18094. Before each POST, PUT or DELETE, GET /api/auth/csrf. Retain cookies and set the header named by `header` to the returned `token`. JSON requests use Content-Type application/json.

1. POST /api/auth/signup with username, email and password. Public signup always assigns ROLE_USER.
2. Sign in using POST /api/auth/signin with username and password. Use a separately authorized catalog administrator for step 3, or select a product created by the isolated smoke script. Return to the customer before creating an address.
3. POST /api/public/categories with {"categoryName":"Stationery"}. Use the returned categoryId in POST /api/admin/categories/{categoryId}/product with {"productName":"Notebook","description":"Ruled pages","quantity":1,"price":199.99,"discount":10}.
4. In a separate shopper session, register and sign in. POST /api/addresses with {"building":"Block A","street":"South Street","city":"Trichy","state":"Tamil Nadu","country":"India","pincode":"620001"}. Record the addressId.
5. POST /api/carts/products/{productId}/quantity/1. GET /api/carts/users/cart should show 179.99.
6. POST /api/order/users/payments/COD with {"addressId":1} using the actual ID, and header `Idempotency-Key: attempt-01`. Repeat with the same key to retrieve the existing result. Generate a fresh key for the next purchase. GET /api/orders lists your orders.

Use only the isolated stack for synthetic fixtures. Never change personal database roles for this exercise.

## Permissions and routes

All paths below start with /api. Catalog GET requests are public. Every other customer operation needs a valid shop_session cookie. All authenticated roles can shop.

| Area | Routes |
|---|---|
| Authentication | GET /auth/csrf, POST /auth/signup, /auth/signin, /auth/refresh, /auth/signout, GET /auth/user and /auth/username |
| Categories | GET and admin POST /public/categories, admin PUT /public/categories/{categoryId}, admin DELETE /admin/categories/{categoryId} |
| Products | GET /public/products/{id}, /public/products, /public/categories/{categoryId}/products, /public/products/keyword/{keyword} |
| Seller or admin | POST /admin/categories/{categoryId}/product, PUT or DELETE /admin/products/{productId}, PUT /products/{productId}/image (multipart field image, PNG or JPEG up to 2 MB). Sellers can modify only their own products. |
| Addresses | POST /addresses, GET /user/addresses, GET/PUT/DELETE /address/{addressId}. Admin GET /addresses |
| Cart | POST /carts/products/{productId}/quantity/{quantity}, GET /carts/users/cart, PUT /cart/products/{productId}/quantity/{add or delete}, DELETE /carts/{cartId}/product/{productId}. Admin GET /carts |
| Checkout | POST /order/users/payments/{COD or RAZORPAY}, GET /orders, GET /orders/{id}, POST /orders/{id}/refresh, /orders/{id}/cancel, /orders/{id}/status/{target}, GET /orders/{id}/history |
| Provider | POST /payments/webhook with a verified X-Razorpay-Signature |

## Payment boundaries

COD confirms the order with payment DUE. For RAZORPAY set RAZORPAY_KEY_ID (rzp_test_ prefix) and RAZORPAY_KEY_SECRET. Use the returned payment.checkoutUrl in test mode. POST /api/orders/{id}/refresh fetches provider status. Optionally configure RAZORPAY_WEBHOOK_SECRET and subscribe the webhook to payment_link.paid, payment_link.cancelled and payment_link.expired. The webhook verifies the original request bytes and re-fetches the link.

Stock is reserved on checkout and released when an unpaid cancelled or expired link is reconciled. SHOP_WORKERS enables reconciliation. The provider call runs after the reservation commits. Refunds are full-order only. Review the [lifecycle guide](docs/09_ORDER_LIFECYCLE_AND_REFUNDS.md) and rotate historical credentials before deployment.
