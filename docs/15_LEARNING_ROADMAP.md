# Practice roadmap

Week 1. Trace one authenticated request through WebSecurityConfig, AuthController, Sessions and the repositories. Draw the cookies and CSRF header separately. Week 2. Debug stock contention and inspect Flyway metadata. Week 3. Run Redis and Kafka outage experiments. Week 4. Explain provider uncertainty and practice a recovery drill.

~~~
Study loop: predict -> reproduce -> inspect -> change -> retest
Evidence: assertion + SQL state + sanitized log + trade-off
~~~

## Implementation excerpt

~~~
verify(links,times(1)).refund(payment,receipt,17999,true);
~~~

## Failure and trade-off

Avoid memorizing framework annotations without knowing the failure they prevent. A passing mock cannot prove network behavior. A successful container run cannot prove disaster recovery. Keep test results and limitations together.

## Reproduce and debug

Begin with mvn clean verify. Then run CacheIT, KafkaIT and UpgradeIT on isolated infrastructure. Practice finding the exact failed invariant before changing code. Preserve the existing tests in every exercise.

## Interview practice

### How would you present this project in an interview?

Describe one order with contention, one payment timeout and one Kafka replay. Name the responsible classes and transaction boundaries. Explain how durable state guides recovery and which effects still need manual review. Distinguish local evidence from unverified external integrations.

## Exercise

Build a five-minute demonstration using only test data. Show a denied seller action, a duplicate checkout, one notification after replay and a refund awaiting reconciliation.
