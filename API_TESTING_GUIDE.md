# API testing guide

The [Phase 4B hardening report](PHASE_4B_HARDENING_REPORT.md) documents the offline Newman runner. Use scripts/phase4b-newman.cjs only in the specified disposable Compose project. The three cash evidence requests require independently verified receipts outside synthetic tests. Never enter real payment data into a shared collection.

The [Phase 4 inventory](PHASE_4_ENDPOINTS.md) lists all controller operations. The added Postman folder uses selected fixtures and roles. Run the appropriate requests individually. Use a delivered order for reviews and returns, and use a fresh checkoutKey or returnKey for a distinct purchase or return. Keep codes and replacement passwords in Postman Vault. Do not run provider calls against live credentials.

Import [collection](postman/Shop.postman_collection.json) and [local variables](postman/Shop.postman_environment.json) in a private Postman workspace. Select the example environment. Set a unique username, email under example.org and a local-only password using Postman Vault key `shop-password`. Do not sync populated environments or export the cookie jar. Run individual requests. The collection includes privileged operations and deletes.

All paths below follow `/api`. Use 127.0.0.1 consistently. Before a write, the collection requests the CSRF pair and sets the returned header. Keep cookies enabled. Auth uses HttpOnly shop_session and shop_refresh. A webhook uses a provider signature over exact bytes instead. The unsigned placeholder is a rejection example only.

1. Signup and signin as a shopper. Check the username. Refresh once for a new cookie pair.
2. Create an address and set addressId. Read the catalog and set productId. Public registration never creates a privileged actor. Use an authorized account for catalog writes or run the Docker smoke script to seed a synthetic product.
3. Add a unit and inspect the cart. Submit COD with a fresh checkoutKey. Keep the same key for a retry. Compare order IDs and set orderId.
4. Read order details and history. Cancel before processing, check stock, then sign out. Processing, shipping and delivery form a separate path for a seller with verified ownership of every line or an administrator. An admin can page through GET /api/admin/reconciliation?after=0 using the last orderId as the next cursor. See [review procedure](PHASE_3B_HARDENING.md).
5. For listing endpoints try `?pageNumber=0&pageSize=10&sortBy=price&sortOrder=asc` on products. Category sorting supports categoryId and categoryName. Cart operation accepts add or delete. Upload field image takes PNG or JPEG up to 2 MiB. Keep online providers off.

A 401 usually means expired or missing authentication. Check the CSRF pair and roles on 403, owner and input on 400 or 404, constraints on 409, and the throttle window on 429.

## Auth

- `GET /auth/csrf`
- `POST /auth/signup`
- `POST /auth/signin`
- `GET /auth/username`
- `GET /auth/user`
- `POST /auth/refresh`
- `POST /auth/signout`

## Addresses

- `POST /addresses`
- `GET /addresses`
- `GET /user/addresses`
- `GET /address/{addressId}`
- `PUT /address/{addressId}`
- `DELETE /address/{addressId}`

## Categories

- `GET /public/categories`
- `POST /public/categories`
- `PUT /public/categories/{categoryId}`
- `DELETE /admin/categories/{categoryId}`

## Products

- `GET /public/products`
- `GET /public/products/{id}`
- `GET /public/categories/{categoryId}/products`
- `GET /public/products/keyword/{keyword}`
- `POST /admin/categories/{categoryId}/product`
- `PUT /admin/products/{productId}`
- `PUT /products/{productId}/image`
- `DELETE /admin/products/{productId}`

## Cart

- `POST /carts/products/{productId}/quantity/{quantity}`
- `GET /carts`
- `GET /carts/users/cart`
- `PUT /cart/products/{productId}/quantity/{operation}`
- `DELETE /carts/{cartId}/product/{productId}`

## Orders

- `POST /order/users/payments/{paymentMethod}`
- `GET /orders`
- `GET /orders/{id}`
- `GET /orders/{id}/history`
- `POST /orders/{id}/refresh`
- `POST /orders/{id}/status/{target}`
- `POST /orders/{id}/cancel`
- `POST /payments/webhook`
