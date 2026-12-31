# Provider sandbox checklist

## Phase 4B offline boundaries

Run the default Maven suite with SHOP_TEST_PORT unset and provider keys absent. PaymentLinksTests exercises a local HTTP transport and verifies signatures over original bytes. The Postman collection intentionally sends an invalid signature and expects 401. ShopFlowTests sends refund jobs only to mocks and verifies one dispatch, receipt lookup and capture evidence. A cash receipt never authorizes an online refund.

The isolated Newman script creates random verification and reset codes in memory and stores digests on synthetic account_action rows. It checks code use and replay without contacting Brevo. For a separately approved sandbox exercise, use one controlled address for each flow. Confirm verification sets email_verified, reset invalidates prior cookies, duplicate Kafka IDs cause one delivery and expired codes fail. Verify one transactional order message and correlate the outbox and processed event IDs without logging the code, recipient or provider key. Review uncertain deliveries before retrying.

Keep all external checks on hold until separately approved. Use the disposable project only. Leave production credentials and backups untouched. Keep workers and real mail disabled during the offline tests.

## Razorpay test mode

1. Review PaymentLinksTests for offline creation, fetch, rejection of live credentials and exact webhook bytes. ShopFlowTests exercises capture evidence, ambiguous provider responses, cancellation, refund receipt lookup and duplicate dispatch prevention.
2. After explicit sandbox authorization, use a dedicated Razorpay test account, test-only keys and a controlled webhook secret supplied outside Git. Check test mode before creating a single disposable payment link. No real transfers, public tunnel or externally deployed callback are authorized.
3. Compare order reference, amount in paise and currency. Verify the same checkout key returns the same order. Verify signed events against the original request bytes and refresh from the provider. Reject mismatched payment IDs and amounts. Use local fixtures for callbacks unless separately approved.
4. Obtain separate authorization for a simulated refund. Check the receipt, payment, currency and exact allocated amount before recording a result. A timeout requires a lookup. Do not repeat the original dispatch. Review any discrepancy with the operator.

## Brevo test delivery

1. Run MailTests and the account action test using mock delivery. Confirm no account token or password is present in Kafka, the outbox, logs or test artifacts.
2. Only after explicit approval of the controlled sender, recipient and message, supply a sandbox key through a private secret store and enable the isolated notification path. Keep ordinary customer data out of the test database. Check for pre-existing jobs before starting workers.
3. Verify only the approved template and recipient. Exercise expiration and replay offline. Disable delivery, remove temporary configuration and record the outcome without codes or addresses.

## Deployment blockers

Branch protection is disabled. Earlier credential remediation and backup recovery work need separate review before deployment. Confirm verified provider credentials, approved recovery procedures, monitoring image scans and live access controls before enabling external traffic.
