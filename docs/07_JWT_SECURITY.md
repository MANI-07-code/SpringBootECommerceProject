# Rotating sessions and revocation

JwtUtils uses Nimbus to verify signed access tokens. The configured key size determines the allowed HMAC algorithm. The parser rejects tokens longer than 4096 characters, invalid signatures, missing expiration, future not-before claims and absent username or session ID. AccessTokenTests exercises these boundaries.

AuthController issues a ten-minute signed JWT and a random 32-byte opaque refresh cookie. Sessions stores only a SHA-256 digest of each random refresh value. The family expires after fourteen days. Both cookies are HttpOnly and SameSite Strict, with Secure enabled by default. Existing BCrypt password hashing and role checks remain.

~~~
POST /api/auth/signin -> shop_session + shop_refresh
POST /api/auth/refresh -> consume digest -> rotate -> 204
POST /api/auth/signout -> revoke family -> expire cookies
~~~

## Implementation excerpt

~~~
update refresh_token set consumed=true where digest=? and consumed=false
~~~

## Failure and trade-off

Sessions.rotate locks the family and consumes one token. A second use revokes the whole family and returns an empty result so the transaction commits before HTTP 401. Two simultaneous browser refreshes can trigger this protection. Coordinate refresh in the client. Redis caches revoked IDs when enabled. SQL is consulted even on a cache miss, at the cost of an extra read.

## Reproduce and debug

Use ShopFlowTests.replayInvalidatesNewCookieAndLogoutRevokes. Inspect revoked and consumed flags, never raw cookies. Include CSRF on every auth POST. Fixed per-address minute limits are 10 for login and 60 each for refresh and signup. Behind a proxy, configure a trusted address boundary before deployment.

## Interview practice

### Why not delete the consumed refresh row?

Deleting it prevents associating a replay with the active family. Keeping a digest until absolute expiry allows detection without retaining reusable material. Old access tokens from the same family remain valid until expiry unless revoked.

## Exercise

Test expiration by moving auth_session.expires into the past in an isolated test. Add a second login and prove family revocation is scoped.
