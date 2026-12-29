# Cache-aside catalog

ProductServiceImpl.detail and the three paginated product methods use Spring Cache. CategoryServiceImple caches category pages. CatalogCache scopes keys by schema, method and arguments. A miss runs SQL and caches a typed JSON DTO. Details expire after 30 seconds, pages after 45 and categories after 180.

~~~
GET /api/public/products/42 -> shop:v1:product::42 -> SQL on miss
~~~

## Implementation excerpt

~~~
@Cacheable("product")
public ProductDTO detail(Long id)
~~~

## Failure and trade-off

CatalogWrite evicts all pages after a successful service call. Cache advice surrounds the service transaction. A failed commit throws before eviction. A cache outage or racing read can retain stale data until expiry. Broad SCAN eviction costs more than per-product deletion but avoids maintaining reverse page indexes. Keep the annotated write at the outer service boundary. Checkout reads locked SQL rows.

## Reproduce and debug

Run CacheIT with the dedicated Redis service and CacheOutageTests on the closed loopback port. Break at CatalogCache.errorHandler and verify an SQL result survives a Redis failure.

## Interview practice

### Why not cache checkout prices?

A cache miss may refill during a concurrent price change. TTL bounds staleness but cannot serialize purchases. Reading price and quantity under the same row lock gives checkout a coherent decision.

## Exercise

Compare SQL query counts for repeated reads before and after a category rename.
