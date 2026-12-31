# Monitoring the disposable shop

**Deployment blocked.** Leave compose.monitoring.yaml out of production and ordinary startup. The base Compose file excludes both services. Only the isolated rehearsal below uses the overlay.

The Phase 4B pull of official Prometheus 3.17.0 and Grafana 13.4.1 resolved to the existing SHA-256 pins. Updated Trivy data showed no change. Prometheus had 12 high and 11 medium occurrences across 445 package entries. Grafana had 98 high, 144 medium and 13 low across 1,983 entries. Neither had critical findings. Most high occurrences were Go standard library and x/net packages in the shipped binaries. Grafana also included OS package findings. Repeated findings account for multiple occurrences.

Before enabling the overlay outside disposable development, obtain upstream builds with updated toolchains, libraries and base packages. Pin replacement digests, repeat an inventory-enabled Trivy image scan, require nonempty package coverage and zero high or critical findings, then verify credentials, port bindings, scrape health and every dashboard query again. Do not suppress repeated findings.

Use the same isolated Compose project, disposable database credentials and app profile as the Docker guide. Add compose.monitoring.yaml as the second file. Set SHOP_SCRAPE_FILE and SHOP_GRAFANA_FILE to absolute paths outside the checkout containing different randomly generated single-line values of at least 32 characters without a trailing newline. Limit file access to the operator and the participating containers. The first secret authorizes GET /actuator/prometheus only. Grafana reads the second for its initial admin login. Never reuse a customer token.

```powershell
docker compose -p shop-p4-monitor -f compose.yaml -f compose.monitoring.yaml --profile app up -d --build
```

Open http://127.0.0.1:13040 and select Shop operations. Confirm the Shop data source can query up{job="shop"} and returns 1. Prometheus has no published host port. Scrapes run every 15 seconds. Worker gauges refresh every 30 seconds. Use disposable local networks only. Protect transport separately before any remote use.

The request rate and latency panels use five-minute windows. Generate traffic before evaluating them. Checkout counters measure controller responses, including replays. OrderProcessing counts current processing orders. The Kafka gauge counts retained inbox records and may fall after cleanup. Investigate growing outbox depth alongside consumer and broker health. The manual notification and payment gauges count unresolved cases. A blank panel can mean no samples, so check the target before interpreting it. Redis statistics require enabled Redis caches.

The overlay adds two images outside the original five-image CI scan. Include these in deployment review. Keep branch protection, outstanding credential remediation, backup restoration and monitoring access review on the deployment checklist.
