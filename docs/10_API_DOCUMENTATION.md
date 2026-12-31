# HTTP contracts

For the current contract see [Phase 4 endpoints](../PHASE_4_ENDPOINTS.md). The running administrator documentation is under /api/admin/swagger-ui.html.

Get /api/auth/csrf and retain both the XSRF cookie and the named header from the response before a browser write. Use application/json. AuthController accepts username, email and password on signup and username and password on signin. Obtain a fresh CSRF token after changing authentication. JWT and refresh values are HttpOnly cookies.

~~~
GET /api/public/products/{id}
GET /api/public/products?pageNumber=0&pageSize=10
POST /api/order/users/payments/COD  Idempotency-Key: demo-1
{"addressId":42}
GET /api/orders
GET /api/orders/{id}/history
POST /api/orders/{id}/refresh
POST /api/orders/{id}/cancel
POST /api/orders/{id}/status/PROCESSING
POST /api/auth/refresh
POST /api/auth/signout
~~~

## Implementation excerpt

~~~
@PostMapping("/status/{target}")
public String advance(@PathVariable long id,@PathVariable String target)
~~~

## Failure and trade-off

A reused checkout key with a different method or address is rejected. Invalid state changes return 400, invalid auth 401, forbidden access or missing CSRF 403, data conflicts 409 and rate limits 429. The public provider callback POST /api/payments/webhook requires X-Razorpay-Signature and the exact signed bytes.

## Reproduce and debug

Follow README.md for product, address and cart creation. Use the X-Correlation-ID response header to locate server logs. Never include raw cookies in a bug report.

## Interview practice

### Can a shopper submit a paid status?

The checkout DTO accepts only an address. The server determines prices from locked products and settlement from verified provider data. A client-supplied payment status cannot authorize shipment.

## Exercise

Trace an unauthorized order refresh and confirm that the mock provider receives no call.
