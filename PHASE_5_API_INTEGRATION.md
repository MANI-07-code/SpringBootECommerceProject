# Phase 5 API integration

The Phase 4B OpenAPI inventory had 64 operations. Five read operations in StorefrontController bring it to 69. The final review compared every method and path to the running authenticated OpenAPI document. No missing entries were found. The browser uses 63 distinct method and route pairs. This matrix describes implementation coverage. It does not imply that all 63 were exercised by Chromium.

The API client adds /api, includes same-origin credentials and obtains a fresh CSRF header before writes. It parses JSON, text and invoice blobs. A page number starts at zero. Catalog category and keyword searches are separate backend queries. Reviews, coupons, saved products and workspace products use ascending cursors. Workspace orders use a descending cursor. Catalog stock and cart quantity are different meanings of the quantity field.

| Method and route | Consumer or reason omitted |
| --- | --- |
| `GET /api/address/{addressId}` | Unused — Saved-address list has all edit fields |
| `PUT /api/address/{addressId}` | Customer |
| `DELETE /api/address/{addressId}` | Customer |
| `GET /api/addresses` | Unused — Cross-account address export excluded |
| `POST /api/addresses` | Customer |
| `GET /api/admin/analytics` | Workspace |
| `DELETE /api/admin/categories/{categoryId}` | Workspace |
| `POST /api/admin/categories/{categoryId}/product` | Workspace |
| `GET /api/admin/coupons` | Workspace |
| `POST /api/admin/coupons` | Workspace |
| `PUT /api/admin/coupons/{code}` | Workspace |
| `GET /api/admin/orders/{id}/cash` | Workspace |
| `POST /api/admin/orders/{id}/cash` | Workspace |
| `POST /api/admin/orders/{id}/cash/refunds/{rid}` | Workspace |
| `GET /api/admin/orders/{id}/returns` | Workspace |
| `POST /api/admin/orders/{id}/returns/{rid}/{target}` | Workspace |
| `PUT /api/admin/products/{productId}` | Workspace |
| `DELETE /api/admin/products/{productId}` | Workspace |
| `GET /api/admin/reconciliation` | Workspace |
| `GET /api/admin/reviews` | Reviews |
| `PUT /api/admin/reviews/{id}` | Reviews |
| `GET /api/auth/csrf` | Session client and Auth |
| `POST /api/auth/forgot-password` | Session client and Auth |
| `POST /api/auth/refresh` | Session client and Auth |
| `POST /api/auth/request-verification` | Session client and Auth |
| `POST /api/auth/reset-password` | Session client and Auth |
| `POST /api/auth/signin` | Session client and Auth |
| `POST /api/auth/signout` | Session client and Auth |
| `POST /api/auth/signup` | Session client and Auth |
| `GET /api/auth/user` | Session client and Auth |
| `GET /api/auth/username` | Unused — Current user already includes username |
| `POST /api/auth/verify-email` | Session client and Auth |
| `PUT /api/cart/products/{productId}/quantity/{operation}` | Customer |
| `GET /api/carts` | Unused — Cross-account cart export excluded |
| `DELETE /api/carts/{cartId}/product/{productId}` | Customer |
| `POST /api/carts/products/{productId}/quantity/{quantity}` | Customer |
| `GET /api/carts/users/cart` | Customer |
| `POST /api/order/users/payments/{paymentMethod}` | Bag, COD only |
| `GET /api/orders` | Customer |
| `GET /api/orders/{id}` | Customer |
| `POST /api/orders/{id}/cancel` | Customer |
| `GET /api/orders/{id}/history` | Customer |
| `GET /api/orders/{id}/invoice` | Customer |
| `POST /api/orders/{id}/refresh` | Unused — External payment refresh disabled |
| `GET /api/orders/{id}/returns` | Customer |
| `POST /api/orders/{id}/returns` | Customer |
| `GET /api/orders/{id}/shipment` | Customer |
| `POST /api/orders/{id}/status/{target}` | Workspace |
| `POST /api/payments/webhook` | Unused — Provider callback only |
| `PUT /api/products/{productId}/image` | Workspace |
| `GET /api/public/categories` | Store and Save |
| `POST /api/public/categories` | Workspace |
| `PUT /api/public/categories/{categoryId}` | Workspace |
| `GET /api/public/categories/{categoryId}/products` | Store and Save |
| `GET /api/public/images/{name}` | Photo |
| `GET /api/public/products` | Store and Save |
| `GET /api/public/products/{id}` | Store and Save |
| `GET /api/public/products/{product}/reviews` | Store and Save |
| `GET /api/public/products/keyword/{keyword}` | Store and Save |
| `PUT /api/reviews/{id}` | Customer |
| `DELETE /api/reviews/{id}` | Customer |
| `POST /api/reviews/{product}` | Customer |
| `GET /api/reviews/mine` | Reviews |
| `GET /api/user/addresses` | Customer |
| `GET /api/wishlist` | Store and Save |
| `POST /api/wishlist/{product}` | Store and Save |
| `DELETE /api/wishlist/{product}` | Store and Save |
| `GET /api/workspace/orders` | Workspace |
| `GET /api/workspace/products` | Workspace |

## Integration changes

* Public image retrieval accepts generated UUID filenames for PNG and JPG only, verifies a product reference and reads a regular file. The demo uploads the nine original tiles using the normal image endpoint.
* Workspace products require staff permissions. Sellers see their inventory. Workspace orders require every line to have a verified snapshot belonging to the seller. Admins see all. Item summaries are read only for the authorized order IDs. Seller delivery addresses are omitted after delivery.
* My reviews returns the authenticated user's comments. Admin review listing uses the existing admin authorization boundary. Moderation and edits go through existing writes.
* ShopFlowTests.workspaceReadsRespectSellerSnapshots covers denial, filtered ownership, dispatch lines, review access and image rejection. Browser tests cover actual image delivery, owner inventory, customer reviews and fulfilment. The Phase 4B Newman script now expects 69 documented operations. Its original templates remain unchanged.

## Contract limits

No preflight discount quote, combined category and keyword search, external carrier lookup, seller sales report or store-wide customer management API is assumed. Orders use the stored shipping snapshot. Only confirmed COD orders expose cancellation here. Online checkout and provider refresh are unavailable in the offline demo. A return is subject to the server's configured window (default 14 days), previous non-rejected quantities and payment rules. The server can reject a submission even when its form is visible.
