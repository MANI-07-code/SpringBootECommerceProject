# Security boundaries and remaining work

## Credentials

High priority: the historical MySQL root password and JWT signing material remain in Git history, including 18d0c8a, 84906bf and a6b48e3. Treat them as compromised. Current-source scanning cannot invalidate those copies. No authentication attempt used recovered values. The active root password's relationship to that historical value is unknown. Never start master against the personal service.

The Windows development credential and independent 64-byte signing key are protected with DPAPI. Compose uses separate files. Encryption at rest does not prevent a process with the same user rights, a debugger or a Docker administrator from seeing runtime credentials. Avoid console transcripts, environment dumps, sensitive request logging and shared IDE configurations. Never store populated credentials in .env.example, Postman exports or frontend code.

For a future authorized rotation, inventory root consumers, confirm a second administrative recovery route, move consumers to dedicated accounts, verify backups and schedule downtime. Change root only via an authorized administrator, update approved consumers securely and test new connections. Verify retirement through administrative records without replaying secrets from Git. Rotate any signing key reused elsewhere with the owner's approval. Coordinate all instances, revoke affected sessions and issue fresh logins. Never restore exposed keys or rewrite history as a substitute for rotation.

## Authentication and controls

- BCrypt checks the 72-byte input limit. Signup assigns ROLE_USER regardless of submitted roles. The API applies a fixed window per remote IP and action, with 10 signin attempts per minute and 60 for other limited auth actions. Reassess proxy addressing before deployment.
- JWTs last ten minutes. The configured key fixes the HMAC algorithm. Reject invalid signatures, expiry, missing session/subject, oversized input and malformed keys. The security branch's former stateless replay behavior has been replaced. Logout revokes the family in SQL and expires cookies. Revocation checks consult SQL even on Redis misses. A token already accepted by an in-flight request cannot undo that request.
- An opaque 32-byte refresh secret is stored as a digest and rotated under a family lock. Reuse revokes that family. Absolute lifetime is 14 days. Serialize browser refreshes to avoid accidental replay detection.
- HttpOnly cookies use SameSite Strict and separate /api and /api/auth paths. Secure is true by default. The two trusted development launchers allow HTTP on loopback. CSRF is required on browser mutations. The provider webhook authenticates raw bytes using HMAC-SHA256 and fetches canonical state. No permissive cross-origin policy was added. Decide the frontend origin and cookie policy before browser integration.
- Roles alone cannot establish ownership. The order detail endpoint checks the principal email. Address, cart, catalog and seller fulfillment have additional checks. Restrict database users because raw SQL can bypass HTTP authorization.
- Images require matching MIME and magic bytes, a successful decode and at most eight million pixels. Encoding again removes trailing and metadata bytes. Files larger than 2 MiB are rejected. External file writes are not transactional with MySQL. Old image cleanup, malware scanning and a public serving policy remain future work.
- Actuator exposes health only over HTTP. Review logs for PII before sharing. No broad statement about every possible exception or production logging configuration is implied.

## Build gates

The workflow uses contents: read and disables checkout credential persistence. The normal build uses JDK 17. check_tests.py rejects missing reports, zero cases, skips, failures and errors. A fresh SQL build prevents stale H2 reports from substituting for MySQL results.

Gitleaks scans a tracked archive with redaction. CycloneDX creates a non-test Maven dependency graph. check_scan.py rejects an empty, disconnected or incomplete graph and requires expected starter, security, web server, Kafka, MySQL and JWT packages. Trivy scans the SBOM including all package identifiers. Any coverage mismatch or high/critical result fails the gate. check_scan_test.py exercises negative cases. Use the exact image digests and commands in .github/workflows/shop.yml. The scanner does not cover OS packages, unseen historical values or business-logic errors. A third-party SBOM may yield inaccurate findings. Recheck on each dependency change.

## External boundaries

Keep SHOP_MAIL false and all provider keys absent for this verification. The email worker selects event-specific subjects and plain text. Inbox uniqueness protects duplicate Kafka deliveries. Ambiguous delivery cannot guarantee exactly-once email. Payment code is test-key-only. Full-order refunds reconcile by receipt and stop for review on ambiguity. No real provider authentication, payment, refund, delivery or webhook endpoint registration was attempted.
