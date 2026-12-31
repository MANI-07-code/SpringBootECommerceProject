# Forma architecture

## Request path

Browser → React Router → feature hooks → TanStack Query → /api → Nginx or Vite → Spring Security → controller → service → MySQL. Redis, Kafka and the transactional outbox remain backend responsibilities. The browser never uses their ports.

## Code map

| File under frontend/src | Responsibility |
| --- | --- |
| main.tsx | BrowserRouter, header, theme, session lifecycle and lazy workspace boundary |
| types.ts | DTOs such as Page<Product>, Cart, Order and Dispatch |
| shared.tsx | Session context, Gate, reusable forms, mutation lock, loading and empty states, currency helpers and data hooks |
| api/client.ts | Credentialed fetch, CSRF, refresh, errors, blobs and checkout keys |
| features/Auth.tsx | React Hook Form and Zod validation for authentication |
| pages/Store.tsx | Catalog URL state, product details, reviews, wishlist and quick add |
| pages/Customer.tsx | Cart, address editor, COD checkout, history, shipment, review and return actions |
| pages/Workspace.tsx | Role-specific navigation, analytics, fulfillment, inventory and administrator actions |
| style.css | Shared CSS variables, light and dark palettes, responsive grids and workspace styles |
| tests/shop.test.tsx | Mocked HTTP and DOM assertions |

The small app groups related primitives and hooks in one shared module. Plain CSS keeps the design independent of a utility framework. DM Sans is bundled locally. Artwork is original generated demonstration material. The product sprite stays outside the production image. Analytics.tsx loads Recharts only for the administrator overview. Nginx compresses JavaScript and CSS. Product images use browser lazy loading.

## State ownership

React owns temporary state such as quantity, selected address, open order and cursor. URL parameters keep searches and sort order shareable. TanStack Query caches server responses and keys private data by account. The session query survives login and logout cleanup. api/session.ts cancels previous identity reads, clears other queries and signals same-origin tabs using a random storage event. Each tab rechecks its own cookies. Account changes remount the routed forms. Mutations invalidate other queries. Automatic retries are disabled. The server controls roles, financial amounts, stock and transitions. Typed interfaces document expected shapes and do not validate untrusted JSON at runtime.

## Authentication sequence

1. Read /api/auth/user on app load. A 401 can trigger a single shared refresh promise. A generation counter lets a late 401 use the new session. A failed retry ends the session.
2. A state change first fetches /api/auth/csrf. The response names the header and supplies its value. The browser sends cookies automatically, including shop_session when applicable. No session or refresh token enters Web Storage.
3. Gate redirects guests to sign-in and rejects insufficient roles. Backend checks still govern every request. A 403 surfaces a permission error without a refresh loop.
4. Signing out posts to the server, removes cached data and resets the active session. The demo is loopback HTTP. Production requires a separate HTTPS configuration with secure cookies.

## COD and accounting

Bag reads the server cart and sends addressId and optional couponCode. The local retry key includes user, cart, item quantities, address and normalized coupon. useAction synchronously prevents overlapping submissions in the same form. The saved random UUID survives reload for a matching retry and is removed after success. A different browser or cleared storage cannot recover it. For ambiguous outcomes, check order history before changing the cart.

Daily delivered sales sum totals of delivered orders by order date. Net collected uses qualifying payment states less completed full and return refunds. An unpaid COD delivery contributes to delivered sales before collection. Pending refunds are separate. Customer and seller counts are role memberships and may overlap. Catalog counts and low stock are current snapshots. Best sellers count delivered units in the selected period.

## Operations

The overlay adds an unprivileged Nginx process with a read-only root filesystem, temporary writable storage and a loopback port. React routes fall back to index.html. /api is forwarded to the app service. /healthz checks Nginx separately from Spring health. The workflow retains backend and security jobs and independently builds the frontend, runs tests and audits the runtime image. Monitoring remains disabled.
