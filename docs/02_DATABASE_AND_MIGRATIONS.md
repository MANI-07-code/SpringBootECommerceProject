# Versioned database changes

Flyway reads src/main/resources/db/migration in numeric order. V1 models the Phase 1 tables. V2 adds checks and indexes. Hibernate validates mappings. Enable SHOP_MIGRATE only for a provisioned target after review. Startup also seeds missing roles.

~~~
users -> carts -> cart_items -> products -> category
users -> addresses       products -> seller (users)
orders -> payments       orders -> order_items -> products
~~~

## Failure and trade-off

On an existing untracked schema, stop writers, take a consistent encrypted backup with routines and triggers, record binary log coordinates and restore it to an isolated clone. Compare SHOW CREATE TABLE and key definitions against V1, inspect negative quantities, invalid prices, duplicate references and orphan rows. Repair differences in reviewed scripts. Only after equivalence is established, explicitly baseline the clone at 1 with Flyway CLI and migrate. Never enable automatic baseline. MySQL DDL may commit independently. On failure restore the verified backup into a clean instance and check row counts and monetary totals before switching traffic.

## Reproduce and debug

Run UpgradeIT on an empty shop_upgrade schema. It inserts a product at version 1, migrates and validates price and stock. Repeat migration must apply zero scripts. This fixture does not certify a real legacy database.

## Interview practice

### Why keep both Flyway and validation?

Flyway records the sequence and checksums. Hibernate catches mapping drift at startup but cannot prove all constraints, so ShopFlowTests inspects JDBC metadata too.

## Exercise

Change the fixture quantity to a negative number and identify which migration rejects it.
