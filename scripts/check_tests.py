"""Fail CI on an absent suite, zero tests, skips, failures, or errors."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

mode = sys.argv[1]
sources = Path("src/test/java/com/springBoot/ecommerce")
unit = {path.stem for path in sources.glob("*Tests.java")}
expected = {"unit": unit, "mysql": unit | {"UpgradeIT"}, "infra": {"KafkaIT", "CacheIT"}}[mode]
if not expected:
    raise SystemExit("No suites selected")
total = 0
for name in sorted(expected):
    report = Path(f"target/phase3/surefire-reports/TEST-com.springBoot.ecommerce.{name}.xml")
    root = ET.parse(report).getroot()
    count = int(root.attrib["tests"])
    if count < 1 or any(int(root.attrib[key]) for key in ("skipped","errors","failures")):
        raise SystemExit(f"Missing or unsuccessful tests in {name}")
    total += count
print(f"{mode}: {len(expected)} suites, {total} passed")
