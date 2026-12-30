# Test layers and debugging

Default Surefire tests run on H2 with externally generated keys from IsolatedDatabase. The real MySQL profile constructs a TLS loopback URL and uses the dedicated shop_it account. KafkaIT and CacheIT use H2 for records and dedicated broker and Redis namespaces. Run them before setting SHOP_TEST_PORT.

~~~
mvn clean verify
docker compose up -d --wait mysql redis kafka
mvn "-Dtest=CacheIT,KafkaIT" test
$env:SHOP_TEST_PORT = '13391'
mvn "-Dtest=UpgradeIT,*Tests" test
~~~

## Implementation excerpt

~~~
assertEquals(0,latest.migrate().migrationsExecuted);
~~~

## Failure and trade-off

See [Phase 2 verification](../PHASE_2_VERIFICATION.md) for a second stack on alternate loopback ports and the separate Python security tests. Use the environment variables exported in chapter 12. UpgradeIT requires a fresh shop_upgrade schema and should run once per disposable stack. For later runs omit UpgradeIT or use a new isolated stack. Never substitute an existing schema. The Windows scripts/test-mysql.ps1 runner covers the main suite independently.

## Reproduce and debug

Look in target/surefire-reports. Save summaries before another clean. Break at OrderTransactions.reserve, DeliveryQueue.claim and Inbox.accept. Pause only the current thread in barrier tests. ShopFlowTests uses mock principals for most business requests and a real cookie for login. Mock providers do not establish external compatibility.

## Interview practice

### Why run H2 and MySQL?

H2 keeps feedback short. InnoDB row locking, dialect validation, default collation and migration behavior require a real server. A passing controller test cannot establish queue delivery, so KafkaIT sends real records.

## Exercise

Race two requests against one item, then inspect quantity, order count, order_history and outbox in the same disposable schema.
