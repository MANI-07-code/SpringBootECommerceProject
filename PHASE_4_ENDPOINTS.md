# Phase 4 API additions

Use the existing shop_session cookie under /api. Fetch GET /api/auth/csrf before a write and include the returned header and token with cookies. All identifiers below are numeric except coupon codes. The response to a successful write is empty unless stated otherwise.

| Method and path | Access | Behavior |
| --- | --- | --- |
| GET /api/admin/swagger-ui.html | Admin | Interactive documentation |
| GET /api/admin/openapi | Admin | Generated OpenAPI schema |
| GET /actuator/prometheus | Admin | Metrics. Browser cookies scoped to /api do not reach this path. Scraper configuration pending. |
| GET /api/admin/reconciliation | Admin | Includes intentState and manual payment intents |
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
| GET /api/orders/{id}/invoice | Owner or admin | PDF for confirmed through delivered orders. Uses purchase snapshots and current payment state. Unsupported Helvetica characters appear as Unicode code points. |

For paginated routes, pass the last returned identifier as the after query parameter.

```json
{"code":"SAVE10","kind":"PERCENT","amount":10,"minimum":100,"cap":50,"expires":"2030-12-31T23:59:59Z","globalLimit":100,"customerLimit":1}
```

Use FIXED for rupee values. Use uppercase codes. Discounts apply after product pricing and use half-up rounding to two decimal places. A positive balance must remain. Pending orders reserve uses, cancelled orders release them. Reusing a checkout key requires the same address, method and coupon.
