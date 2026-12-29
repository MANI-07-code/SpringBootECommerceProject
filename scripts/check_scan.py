"""Validate this project's CycloneDX graph and Trivy coverage. Python 3.10+."""
import json
from pathlib import Path
import sys

KNOWN = {"org.springframework.boot:spring-boot-starter-webmvc",
         "org.springframework.boot:spring-boot-security",
         "org.apache.tomcat.embed:tomcat-embed-core", "org.apache.kafka:kafka-clients",
         "com.mysql:mysql-connector-j", "com.nimbusds:nimbus-jose-jwt"}
LEVELS = ("CRITICAL", "HIGH", "MEDIUM", "LOW", "UNKNOWN")


def require(ok, message):
    if not ok:
        raise ValueError(message)


def inventory(bom):
    require(bom["bomFormat"] == "CycloneDX" and bom["specVersion"] == "1.6", "Expected CycloneDX 1.6")
    app = bom["metadata"]["component"]
    require((app["group"], app["name"]) == ("com.mani", "ECommerce"), "Unexpected root")
    root = app["bom-ref"]
    components = bom["components"]
    require(isinstance(components, list) and components, "Empty Maven inventory")
    packages = {}
    for obj in [app, *components]:
        ref = obj["bom-ref"]
        name = obj["group"] + ":" + obj["name"]
        version = obj["version"]
        expected = "pkg:maven/" + obj["group"] + "/" + obj["name"] + "@" + version
        require(version and ref == obj["purl"] and ref.split("?")[0] == expected and ref not in packages,
                "Missing, inconsistent or duplicate component")
        packages[ref] = (name, version)
    require(KNOWN <= {x[0] for x in packages.values()}, "Required Maven packages missing")
    graph = {}
    for edge in bom["dependencies"]:
        deps = edge["dependsOn"]
        require(isinstance(deps, list) and edge["ref"] not in graph, "Invalid graph entry")
        graph[edge["ref"]] = deps
    require(graph.keys() == packages.keys(), "Incomplete dependency graph")
    seen, pending = set(), [root]
    while pending:
        ref = pending.pop()
        if ref not in seen:
            seen.add(ref)
            pending.extend(graph[ref])
    require(seen == packages.keys(), "Disconnected dependency inventory")
    direct = len(set(graph[root]))
    require(0 < direct < len(components), "Direct or transitive dependencies missing")
    print(f"CycloneDX dependencies={len(components)} direct={direct} transitive={len(components)-direct}")
    return packages


def coverage(expected, report):
    require(report["SchemaVersion"] == 2 and report["ArtifactType"] == "cyclonedx", "Unexpected Trivy input")
    results = report["Results"]
    require(isinstance(results, list) and results, "Trivy produced no results")
    scanned, findings = {}, []
    counts = dict.fromkeys(LEVELS, 0)
    for result in results:
        require(result["Class"] == "lang-pkgs" and result["Type"] == "jar", "Expected Java scan")
        for pkg in result["Packages"]:
            ref = pkg["Identifier"]["PURL"]
            require(ref not in scanned, "Duplicate package in scan")
            scanned[ref] = (pkg["Name"], pkg["Version"])
        for issue in result.get("Vulnerabilities", []):
            counts[issue["Severity"]] += 1
            findings.append({k: issue.get(k) for k in (
                "PkgName", "InstalledVersion", "VulnerabilityID", "Severity", "FixedVersion")})
    require(scanned and scanned == expected, "Trivy package set differs from Maven inventory")
    print(f"Trivy scanned {len(scanned)} packages including application")
    for name, version in sorted(scanned.values()):
        if name in KNOWN:
            print(f"Verified {name} {version}")
    print("Findings", counts)
    return {"trivy": report["Trivy"]["Version"], "created": report["CreatedAt"],
            "dependencies": len(expected)-1, "scanned": len(scanned),
            "packages": sorted(scanned), "counts": counts, "findings": findings}


def main(args):
    require(len(args) in (1, 3), "Usage: check_scan.py BOM [SCAN SUMMARY]")
    expected = inventory(json.loads(Path(args[0]).read_text(encoding="utf-8-sig")))
    if len(args) == 3:
        summary = coverage(expected, json.loads(Path(args[1]).read_text(encoding="utf-8-sig")))
        Path(args[2]).write_text(json.dumps(summary, indent=2)+"\n", encoding="utf-8")
        require(not (summary["counts"]["HIGH"] or summary["counts"]["CRITICAL"]),
                "High or critical findings require remediation")


if __name__ == "__main__":
    try:
        main(sys.argv[1:])
    except (OSError, ValueError, TypeError, KeyError, AttributeError) as error:
        sys.exit(f"Security gate failed ({type(error).__name__}). Check inventory, coverage and findings.")
