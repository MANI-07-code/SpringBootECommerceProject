"""Require a non-root runtime, supported Alpine and actual nested JAR coverage."""
from collections import Counter
import json
from pathlib import Path
import sys


def validate(report):
    metadata = report["Metadata"]
    if report["ArtifactType"] != "container_image" or metadata["ImageConfig"]["config"]["User"] != "10001":
        raise ValueError("Unexpected image or runtime identity")
    if metadata["OS"].get("EOSL"):
        raise ValueError("Unsupported OS")
    results = report["Results"]
    packages = {kind: {p["Name"] for result in results if result["Type"] == kind
                       for p in result["Packages"]} for kind in ("alpine", "jar")}
    if not {"busybox", "musl", "libcrypto3"} <= packages["alpine"]:
        raise ValueError("Missing OS inventory")
    if not {"org.springframework.boot:spring-boot-security", "com.mysql:mysql-connector-j",
            "org.apache.kafka:kafka-clients", "com.nimbusds:nimbus-jose-jwt"} <= packages["jar"]:
        raise ValueError("Missing Java inventory")
    counts = Counter()
    for result in results:
        for finding in result.get("Vulnerabilities", []):
            counts[finding["Severity"]] += 1
            print(finding["Severity"], finding["VulnerabilityID"], finding["PkgName"])
    print(f"Image scan User=10001 OS={len(packages['alpine'])} JAR={len(packages['jar'])} findings={dict(counts)}")
    if counts["HIGH"] or counts["CRITICAL"]:
        raise ValueError("High or critical image vulnerability")


if __name__ == "__main__":
    validate(json.loads(Path(sys.argv[1]).read_text(encoding="utf-8-sig")))
