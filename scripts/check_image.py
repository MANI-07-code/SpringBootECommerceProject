"""Require a non-root runtime, supported OS and actual nested JAR coverage."""
from collections import Counter
import json
from pathlib import Path
import sys


def validate(report, service):
    user = {"app": "10001", "migrate": "10001", "mysql": "mysql",
            "redis": "redis", "kafka": "appuser", "web": "nginx"}[service]
    os_type = "oracle" if service == "mysql" else "alpine"
    metadata = report["Metadata"]
    if report["ArtifactType"] != "container_image" or metadata["ImageConfig"]["config"]["User"] != user:
        raise ValueError("Unexpected image or runtime identity")
    if metadata["OS"].get("EOSL"):
        raise ValueError("Unsupported OS")
    results = report["Results"]
    packages = {kind: {p["Name"] for result in results if result["Type"] == kind
                       for p in result["Packages"]} for kind in (os_type, "jar")}
    required = ({"glibc", "mysql-community-server-minimal", "openssl-libs"}
                if service == "mysql" else {"busybox", "musl", "libcrypto3"})
    if service == "web":
        required.add("nginx")
    if not required <= packages[os_type]:
        raise ValueError("Missing OS inventory")
    if service == "kafka" and "org.apache.kafka:kafka-clients" not in packages["jar"]:
        raise ValueError("Missing broker inventory")
    if service in ("app", "migrate") and not {"org.springframework.boot:spring-boot-security", "com.mysql:mysql-connector-j",
            "org.apache.kafka:kafka-clients", "com.nimbusds:nimbus-jose-jwt"} <= packages["jar"]:
        raise ValueError("Missing Java inventory")
    counts = Counter()
    for result in results:
        for finding in result.get("Vulnerabilities", []):
            counts[finding["Severity"]] += 1
            print(finding["Severity"], finding["VulnerabilityID"], finding["PkgName"])
    print(f"Image scan {service} User={user} OS={len(packages[os_type])} JAR={len(packages['jar'])} findings={dict(counts)}")
    if counts["HIGH"] or counts["CRITICAL"]:
        raise ValueError("High or critical image vulnerability")


if __name__ == "__main__":
    validate(json.loads(Path(sys.argv[1]).read_text(encoding="utf-8-sig")), sys.argv[2])
