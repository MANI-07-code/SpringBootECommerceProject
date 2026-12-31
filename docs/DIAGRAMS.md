# Phase 4 entity relationships

```mermaid
erDiagram
  users ||--o{ wishlist : saves
  products ||--o{ wishlist : appears_in
  users ||--o{ product_review : writes
  products ||--o{ product_review : receives
  users ||--o{ account_action : requests
  coupon o|--o{ orders : discounts
  orders ||--|{ order_items : contains
  orders ||--o{ order_history : records
  orders ||--o{ merchandise_return : accepts
  products ||--o{ merchandise_return : identifies
  merchandise_return ||--o| return_refund : initiates
  users ||--o{ cod_evidence : attests
  orders ||--o{ cod_evidence : documents
  merchandise_return o|--o| cod_evidence : reimburses
```

## Phase 2 system maps

## Runtime boundaries

```mermaid
flowchart LR
    Client --> Security
    subgraph Spring_Boot
      Security --> Catalog
      Security --> Checkout
      Checkout --> Journal
      Poller --> Checkout
      Publisher
      Consumer --> MailWorker
    end
    Catalog --> Redis
    Catalog --> MySQL
    Security --> MySQL
    Checkout --> MySQL
    Journal --> MySQL
    Checkout --> RazorpayTest
    MySQL --> Publisher --> Kafka --> Consumer
    Consumer --> MySQL
    MailWorker -. disabled .-> Brevo
```

## Schema map

```mermaid
erDiagram
  users ||--o{ user_role : has
  roles ||--o{ user_role : assigns
  users ||--o{ addresses : owns
  users ||--o| carts : owns
  users o|--o{ products : sells
  category ||--o{ products : groups
  carts ||--o{ cart_items : contains
  products ||--o{ cart_items : references
  products ||--o{ order_items : sold
  orders ||--|{ order_items : contains
  orders ||--|| payments : settles
  orders ||--o| payment_intent : reconciles
  orders ||--o| refund_request : refunds
  orders ||--o{ order_history : records
  orders ||--o{ outbox : emits
  orders ||--o{ notification : informs
  auth_session ||--o{ refresh_token : rotates
  processed_event ||..o| notification : deduplicates
  auth_limit { varchar bucket PK }
```

Order email, address and seller snapshots preserve purchase-time facts. The notification event ID is a logical link with separate retention.

## Event flow

```mermaid
sequenceDiagram
    participant C as Checkout
    participant DB as MySQL
    participant P as Publisher
    participant K as Kafka
    participant I as Inbox
    participant M as Mail worker
    C->>DB: Commit reservation, history and outbox
    P->>DB: Lock and lease next eligible event
    P->>K: Send JSON keyed by order ID
    K-->>P: Acknowledge
    P->>DB: Complete matching lease
    K->>I: Deliver or redeliver
    I->>DB: Commit dedup marker and notification
    I-->>K: Offset commit
    M->>DB: Claim notification when enabled
```
