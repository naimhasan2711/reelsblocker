#!/usr/bin/env python3
"""Fail CI when a MobSF JSON report contains high-severity findings (brief §4.2, §8).

Accepted findings must be listed with a justification in scripts/ci/mobsf_allowlist.txt
(one MobSF rule key per line, '#' comments allowed) and referenced in docs/THREAT_MODEL.md.
"""
import json
import pathlib
import sys

ALLOWLIST = pathlib.Path(__file__).with_name("mobsf_allowlist.txt")


def load_allowlist() -> set[str]:
    if not ALLOWLIST.exists():
        return set()
    keys = set()
    for line in ALLOWLIST.read_text(encoding="utf-8").splitlines():
        line = line.split("#", 1)[0].strip()
        if line:
            keys.add(line)
    return keys


def high_findings(report: dict) -> list[str]:
    found = []
    for section in ("code_analysis", "manifest_analysis", "binary_analysis", "network_security"):
        data = report.get(section) or {}
        findings = data.get("findings", data) if isinstance(data, dict) else {}
        if isinstance(findings, dict):
            items = findings.items()
        else:
            items = ((str(i), f) for i, f in enumerate(findings))
        for key, finding in items:
            if not isinstance(finding, dict):
                continue
            meta = finding.get("metadata", finding)
            severity = str(meta.get("severity", "")).lower()
            if severity == "high":
                rule = meta.get("rule") or key
                found.append(f"{section}:{rule}")
    return found


def main() -> int:
    report = json.loads(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"))
    allow = load_allowlist()
    failures = [f for f in high_findings(report) if f.split(":", 1)[1] not in allow]
    for f in failures:
        print(f"HIGH: {f}")
    print(f"MobSF high-severity findings (not allowlisted): {len(failures)}")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
