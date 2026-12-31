# Backend architecture

## Phase 4 changes

The checkout transaction locks the customer, products in ascending ID order and then the coupon. A return locks the order before summing reserved quantities. Receipt processing restores inventory only after an explicit restock decision and inserts a unique refund job in the same transaction. ReturnRefundWorker commits its claim before provider I/O. Attempts after the first perform receipt lookup only.

Account requests use an independent account_action outbox because the order outbox requires an order foreign key. Kafka carries only the event UUID. The consumer generates a code, commits its digest, then uses Brevo. Failed delivery requires a fresh request. SQL session checks make revocation effective without a cache update.

DeliveryQueue claims use READ_COMMITTED to avoid locking unused portions of outbox_ready during dispatch. Row locks, leases and predecessor checks still coordinate workers. See [monitoring](MONITORING_GUIDE.md).

This is one Spring Boot 4.1.4 application targeting Java 17. Maven Wrapper builds the application. The Docker image currently uses the existing Temurin 21 JRE. Java 17 runs the CI build and Windows app. Spring MVC, Bean Validation, Security, Nimbus JOSE, BCrypt, Hibernate, Spring Data JPA and JDBC implement the API. MySQL 8 owns state. Redis caches reads. Kafka transports events. Flyway versions database changes. H2, JUnit, MockMvc and Mockito support isolated tests. Actuator exposes health.

## Find the code

| Path under src/main/java/com/springBoot/ecommerce | Responsibility |
|---|---|
| controller, payload, Exceptions | HTTP contracts, validation, errors |
| security, security/service, util | Cookies, CSRF, current principal and session families |
| model, Repository | Mappings, queries and pessimistic locks |
| service | Catalog, cart, checkout, provider and lifecycle decisions |
| catalog | Typed cache configuration and write eviction |
| events, notifications | Outbox leases, Kafka, consumer deduplication and mail |
| ComposeMigration.java | One-shot migration process in Compose |

SQL lives under src/main/resources/db/migration. Tests mirror the package under src/test/java. scripts contains Windows helpers, Compose initialization, smoke verification and scanner gates. .github/workflows/shop.yml is CI. postman contains the HTTP collection.

```mermaid
flowchart LR
    Client --> Filters[Security filters] --> Controller --> Service
    Service --> Repository --> SQL[(MySQL)]
    Service --> Cache[Spring Cache] --> Redis
    SQL --> Publisher --> Kafka --> Inbox --> SQL
    SQL --> Mail[Mail worker disabled]
    Service -. test mode only .-> Provider[Razorpay adapter]
```

## Database relationships

```mermaid
erDiagram
    USERS ||--o{ USER_ROLE : has
    ROLES ||--o{ USER_ROLE : assigns
    USERS ||--o{ ADDRESSES : owns
    USERS ||--o| CARTS : owns
    CARTS ||--o{ CART_ITEMS : contains
    PRODUCTS ||--o{ CART_ITEMS : references
    CATEGORY ||--o{ PRODUCTS : groups
    USERS o|--o{ PRODUCTS : sells
    ORDERS ||--o{ ORDER_ITEMS : records
    PRODUCTS ||--o{ ORDER_ITEMS : references
    ORDERS ||--|| PAYMENTS : uses
    ORDERS ||--o| PAYMENT_INTENT : tracks
    ORDERS ||--o| REFUND_REQUEST : refunds
    ORDERS ||--o{ ORDER_HISTORY : transitions
    ORDERS ||--o{ OUTBOX : emits
    ORDERS ||--o{ NOTIFICATION : schedules
    AUTH_SESSION ||--o{ REFRESH_TOKEN : rotates
```

Order ownership uses email. Delivery address, item name, price, discount and seller ID are snapshots. Legacy seller IDs are backfilled from the current product, which cannot reconstruct a past ownership transfer. processed_event deduplicates by event ID. auth_limit holds fixed-window counters.

## Authentication

```mermaid
sequenceDiagram
    Client->>API: GET /api/auth/csrf
    API-->>Client: Cookie and paired header value
    Client->>API: Signin with pair
    API->>MySQL: Check BCrypt and create family plus refresh digest
    API-->>Client: HttpOnly access and refresh cookies
    Client->>API: Protected request
    API->>MySQL: Check signed session and current roles
    Client->>API: Refresh with CSRF
    API->>MySQL: Lock family and consume digest once
    alt Reused token
        API->>MySQL: Revoke whole family
    else Active family
        API-->>Client: Replacement pair
    end
```

## Checkout and payments

```mermaid
sequenceDiagram
    Customer->>OrderServiceImpl: Address, method and Idempotency-Key
    OrderServiceImpl->>OrderTransactions: Reserve under customer lock
    OrderTransactions->>MySQL: Check previous key and address ownership
    OrderTransactions->>MySQL: Lock products in ID order and snapshot prices
    OrderTransactions->>MySQL: Commit order, payment, journal and cart changes
    alt COD
        OrderServiceImpl-->>Customer: CONFIRMED and DUE
    else Test payment
        OrderServiceImpl->>Provider: Create link by durable reference
        Provider-->>OrderServiceImpl: Link or uncertain result
        OrderServiceImpl->>OrderTransactions: Apply verified state or reconcile later
    end
```

```mermaid
flowchart TD
    Intent --> Link --> Pending
    Pending --> SignedWebhook --> Refetch
    Pending --> Reconciliation --> Refetch
    Refetch --> Match{Reference, amount and currency match?}
    Match -->|no| Review
    Match -->|paid| Confirmed
    Match -->|expired or cancelled and unpaid| Restore
    Confirmed -->|eligible paid cancellation| RefundRequest --> RefundWorker
    RefundWorker --> ReconcileByReceipt --> RefundedOrReview
```

A failed payment attempt can leave the link payable. The service retains stock until it has a terminal result. Eligible COD cancellation voids the payment and restores inventory. Only the administrator or a seller owning every line can progress CONFIRMED → PROCESSING → SHIPPED → DELIVERED.

## Redis, Kafka and notifications

```mermaid
flowchart LR
    Read --> Hit{Redis hit?}
    Hit -->|yes| DTO
    Hit -->|miss or outage| SQL --> DTO
    SQL --> Cache[Timed cache fill]
    Commit[Catalog or inventory commit] --> Eviction[Invalidate affected caches]
```

```mermaid
flowchart TD
    Transaction --> Outbox --> Lease --> Kafka
    Lease -->|retry after expiry| Outbox
    Kafka --> Consumer --> Seen{Processed event ID?}
    Seen -->|yes| Ignore
    Seen -->|no| Atomic[Record ID and enqueue eligible notification]
    Consumer -->|exhausted listener retries| DLT[Sanitized dead-letter location]
    Atomic --> Queue --> Worker[Optional Brevo worker]
    Worker --> Done
    Worker --> RetryOrReview
```

At-least-once delivery requires deduplication. Leases protect retry ownership and earlier incomplete events block later ones for the order. A MANUAL event needs operator review. The DLT contains topic, partition and offset only. Inspect the retained original securely before replay. Provider acceptance followed by a crash can still duplicate external effects. The separate Phase 2 [engineering chapters](docs/01_ARCHITECTURE.md) give further background.
