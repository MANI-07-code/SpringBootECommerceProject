# Forma | Phase 5 final review

## Scope and evidence

The review started at f1bef8f389190374d0a99fd1b2fea0ee8e44037b on [PR 6](https://github.com/MANI-07-code/SpringBootECommerceProject/pull/6), based on master 1b9c0d5f7ed0439261d5c36afc358ffbea8d79dc. Local and remote matched. The working tree was clean. The draft had no conflicts or outstanding review threads. [Baseline CI](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/runs/53012165090) passed. The only workflow verifies the shop with read-only repository permissions. No deployment step or Phase 6 branch was present.

## Corrections

| Observation | Change and check |
| --- | --- |
| Signing out in one tab could leave private views visible elsewhere | Clear account queries, cancel stale identity reads, remount routed state and recheck the server on a same-origin tab signal. Mocked cache test and two-tab Chromium logout. |
| Deleting an unrelated address cleared checkout state while leaving the radio selected | Control the checked value and clear only the deleted selection. Regression test with two addresses. |
| Product editor allowed zero price and 100 percent discount | Align numeric and text bounds, enforce integer counts and two-decimal amounts. Validate image type and size. Second seller test checks discount limits and actual PNG upload. |
| Admin forms relied on server coercion | Submit numeric coupon values, constrain references and evidence amounts, confirm new categories. Exercise coupon disablement, category lifecycle and COD records. |
| Server errors could echo internal diagnostics | Use generic 5xx feedback, handle malformed error bodies and reject missing invoice blobs. Test redaction and PDF signature. |
| Workspace shipped charts to sellers | Lazy-load analytics separately, shorten dates and bound bar widths. Seller test checks that the analytics chunk is absent. |
| Focus and quantity controls were ambiguous | Add focus outlines, larger targets and descriptive quantity labels. Test Tab focus, increment, decrement and responsive width. |
| Missing static assets could receive HTML | Return 404 for missing assets, compress scripts and styles and limit browser permissions. Preserve SPA fallback, proxy and cookie handling. |

## Browser and API checks

The [matrix](PHASE_5_API_INTEGRATION.md) matches all 69 method and path pairs from the running admin OpenAPI response. The 63 integrated operations are a source inventory. Six unused operations remain excluded. The suite uses generated records, local COD and synthetic evidence only.

- **Implemented and verified** — search, sort, categories, pagination, empty results, wishlist, registration, sign-in and logout, expiry and refresh, address creation, cart updates, coupon order, fulfilment, internal tracking, PDF invoice, review create/edit/delete, moderation, both return decisions, receipt with stock restoration and evidence recording.
- **Implemented and verified** — two independent seller inventories, product creation, editing, upload and deletion, role denial, administrator overview, date filtering, category creation/rename/deletion, coupon creation and disabling. Reconciliation and admin inventory received read checks. Backend tests cover mixed and unverified historical ownership.
- **Implemented with limited verification** — browser address edit, customer cancellation and admin-specific product writes did not receive dedicated final journeys. Email screens were checked for required fields only. Login, refresh and logout use cookies. No session token is placed in browser storage.
- **Partial or blocked** — mail delivery and online payments are disabled. The server quotes coupons at submission. No live provider or external tracking tests. Production monitoring remains blocked by the [Phase 4B findings](PHASE_4B_HARDENING_REPORT.md).

## Measurements and reproducibility

At 360×800, 390×844, 768×1024, 1024×768, 1366×768, 1440×900 and 1920×1080 the homepage fit the document width in light and dark mode. Screenshots are linked in [README](README.md). Synthetic account identifiers are masked for capture. The focus check is a keyboard smoke test. No comprehensive screen reader or WCAG certification was performed.

On local Chromium with caching disabled, seller JavaScript response bodies fell from 823,453 bytes to 157,241 bytes after splitting charts and enabling gzip. Decoded JavaScript fell from 823,453 to 421,889 bytes. The final analytics chunk is about 403 KB before compression. These are script sizes, not page speed scores. Lighthouse was unavailable locally.

Run the commands in [README](README.md). The frontend suite comprises 16 Vitest cases and six Chromium journeys. GitHub Actions independently runs clean Maven verification, Redis/Kafka integration, MySQL migration and regression, Compose smoke checks, Gitleaks, npm audit, Maven scanning and six image scans. Consult the [PR checks](https://github.com/MANI-07-code/SpringBootECommerceProject/pull/6/checks) and [master workflow](https://github.com/MANI-07-code/SpringBootECommerceProject/actions/workflows/shop.yml?query=branch%3Amaster) for immutable run results. Do not add local and hosted repetitions together.

## Deferred verification for Phase 6

Exercise lost checkout responses, concurrent stock changes, multi-tab refresh races, return retries and multi-seller dispatch in a full integration environment. Extend cross-browser, assistive technology and long-list testing. Verify delivery and provider callbacks only with separate authorization. Confirm secure transport, backup recovery and replacement monitoring images before considering deployment.
