# Phase 4 API additions

Account actions are public POST requests below /api/auth and require CSRF. Use forgot-password or request-verification with {"email":"sample@example.org"}. Both return 202 regardless of account existence. Use verify-email with a token or reset-password with a token and a new password of 12 to 40 characters, at most 72 UTF-8 bytes. Codes expire after 15 minutes. The default local stack does not deliver email.

Use the existing shop_session cookie under /api. Fetch GET /api/auth/csrf before a write and include the returned header and token with cookies. All identifiers below are numeric except coupon codes. The response to a successful write is empty unless stated otherwise.

| Method and path | Access | Behavior |
| --- | --- | --- |
| GET /api/admin/swagger-ui.html | Admin | Interactive documentation |
| GET /api/admin/openapi | Admin | Generated OpenAPI schema |
| GET /actuator/prometheus | Admin or configured scraper | See MONITORING_GUIDE.md for the dedicated token. |
| GET /api/admin/reconciliation | Admin | Includes intentState, cashDue and returnReviews. A paid COD order with a manual return remains visible until resolution |
| GET /api/admin/orders/{id}/cash | Admin | Chronological receipt attestations, actor ID and recording time |
| POST /api/admin/orders/{id}/cash | Admin | Record existing evidence for a delivered COD order with payment DUE |
| POST /api/admin/orders/{id}/cash/refunds/{rid} | Admin | Record evidence for a received manual COD refund after collection |
| GET /api/wishlist | Signed in | Own products after product ID, 50 per page |
| POST /api/wishlist/{product} | Signed in | Idempotently save product |
| DELETE /api/wishlist/{product} | Owner | Remove product |
| POST /api/reviews/{product} | Delivered buyer | One review per product. Send {"rating":4,"comment":"Good fit"} |
| PUT /api/reviews/{id} | Owner | Replace rating and comment without changing visibility |
| DELETE /api/reviews/{id} | Owner | Delete review |
| PUT /api/admin/reviews/{id}?visible=false | Admin | Hide review. Use true to restore |
| GET /api/public/products/{product}/reviews | Public | Visible reviews after review ID, 50 per page. Average across all visible reviews |
| POST /api/admin/coupons | Admin | Create an offer using the example below |
| GET /api/admin/coupons | Admin | Offers after code, 50 per page |
| PUT /api/admin/coupons/{code}?active=false | Admin | Disable offer. Use true to reactivate |
| POST /api/order/users/payments/{paymentMethod} | Signed in | Existing checkout accepts optional couponCode with addressId. Send Idempotency-Key |
| POST /api/orders/{id}/status/{target} | Admin or verified sole seller | SHIPPED creates internal tracking. OUT_FOR_DELIVERY is optional before DELIVERED |
| GET /api/orders/{id}/shipment | Owner | Internal reference, current status and shipping time in epoch milliseconds |
| GET /api/orders/{id}/invoice | Owner or admin | PDF for confirmed through delivered orders. Uses purchase snapshots and current payment state. Embedded Noto Sans supports Latin, Greek and Cyrillic. Missing glyphs use code points |
| POST /api/orders/{id}/returns | Owner | Send Idempotency-Key and {"productId":1,"units":1,"reason":"Wrong fit"} within shop.return-days (default 14) of recorded delivery. Submit one request per product |
| GET /api/orders/{id}/returns | Owner | Return requests and refund state |
| GET /api/admin/orders/{id}/returns | Admin | Review cases for one order |
| POST /api/admin/orders/{id}/returns/{rid}/{target} | Admin | APPROVED or REJECTED then RECEIVED for approved returns. Set restock=true only when items are suitable for resale |
| GET /api/admin/analytics?from=2026-01-01&to=2026-12-31 | Admin | Inclusive order dates up to 366 days. Optional lowStock defaults to 5 |

Analytics groups money by original order date. Delivered sales include order-level discounts before returns. Net collected counts paid orders, including those in refund processing, less completed cancellation and return refunds. Uncollected COD is excluded. Best sellers count delivered units before returns. Role totals, catalog counts and low stock reflect current state.

For paginated routes, pass the last returned identifier as the after query parameter.

```json
{"code":"SAVE10","kind":"PERCENT","amount":10,"minimum":100,"cap":50,"expires":"2030-12-31T23:59:59Z","globalLimit":100,"customerLimit":1}
```

Use FIXED for rupee values. Use uppercase codes. Discounts apply after product pricing and use half-up rounding to two decimal places. A positive balance must remain. Pending orders reserve uses, cancelled orders release them. Reusing a checkout key requires the same address, method and coupon.

## Complete controller operation inventory

The running application has 64 controller operations on 54 paths. The original 61 are retained. Management and documentation routes are separate.

Both cash writes accept a positive exact amount with up to two decimal places and an existing receipt reference of 8 to 80 uppercase letters, digits, underscores or hyphens beginning with a letter or digit. Use independent physical evidence. Duplicate transitions return 400 and a reused reference can return 409. Read the history after an uncertain response. These endpoints record attestations and do not move money.

```text
DELETE /api/address/{addressId}
DELETE /api/admin/categories/{categoryId}
DELETE /api/admin/products/{productId}
DELETE /api/carts/{cartId}/product/{productId}
DELETE /api/reviews/{id}
DELETE /api/wishlist/{product}
GET /api/address/{addressId}
GET /api/addresses
GET /api/admin/analytics
GET /api/admin/coupons
GET /api/admin/orders/{id}/cash
GET /api/admin/orders/{id}/returns
GET /api/admin/reconciliation
GET /api/auth/csrf
GET /api/auth/user
GET /api/auth/username
GET /api/carts
GET /api/carts/users/cart
GET /api/orders
GET /api/orders/{id}
GET /api/orders/{id}/history
GET /api/orders/{id}/invoice
GET /api/orders/{id}/returns
GET /api/orders/{id}/shipment
GET /api/public/categories
GET /api/public/categories/{categoryId}/products
GET /api/public/products
GET /api/public/products/keyword/{keyword}
GET /api/public/products/{id}
GET /api/public/products/{product}/reviews
GET /api/user/addresses
GET /api/wishlist
POST /api/addresses
POST /api/admin/categories/{categoryId}/product
POST /api/admin/coupons
POST /api/admin/orders/{id}/cash
POST /api/admin/orders/{id}/cash/refunds/{rid}
POST /api/admin/orders/{id}/returns/{rid}/{target}
POST /api/auth/forgot-password
POST /api/auth/refresh
POST /api/auth/request-verification
POST /api/auth/reset-password
POST /api/auth/signin
POST /api/auth/signout
POST /api/auth/signup
POST /api/auth/verify-email
POST /api/carts/products/{productId}/quantity/{quantity}
POST /api/order/users/payments/{paymentMethod}
POST /api/orders/{id}/cancel
POST /api/orders/{id}/refresh
POST /api/orders/{id}/returns
POST /api/orders/{id}/status/{target}
POST /api/payments/webhook
POST /api/public/categories
POST /api/reviews/{product}
POST /api/wishlist/{product}
PUT /api/address/{addressId}
PUT /api/admin/coupons/{code}
PUT /api/admin/products/{productId}
PUT /api/admin/reviews/{id}
PUT /api/cart/products/{productId}/quantity/{operation}
PUT /api/products/{productId}/image
PUT /api/public/categories/{categoryId}
PUT /api/reviews/{id}
```
