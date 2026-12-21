#!/usr/bin/env python3
"""Fail CI if mandatory PostgreSQL integration or architecture suites are missing or skipped."""

from __future__ import annotations

import json
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path


MINIMUM_INTEGRATION_TESTS = {
    "AppointmentIntegrationTest": 5,
    "AuditEventRepositoryIntegrationTest": 1,
    "AuditRecorderTransactionIntegrationTest": 5,
    "EducationPlanIntegrationTest": 9,
    "PostgresFlywayIntegrationTest": 2,
    "ReportRepositoryIntegrationTest": 1,
    "StudentRepositoryIntegrationTest": 10,
}

MINIMUM_ARCHITECTURE_TESTS = {
    "ArchitectureBoundaryTest": 2,
    "ArchitectureRuleEffectivenessTest": 28,
}


def main() -> int:
    reports_directory = Path("target/surefire-reports")
    output_path = Path("target/ci-test-summary.json")
    report_paths = sorted(reports_directory.glob("TEST-*.xml"))

    totals = {"tests": 0, "skipped": 0, "failures": 0, "errors": 0}
    suites: dict[str, dict[str, int]] = defaultdict(
        lambda: {"tests": 0, "skipped": 0, "failures": 0, "errors": 0}
    )
    problems: list[str] = []

    if not report_paths:
        problems.append(f"No Surefire XML reports found in {reports_directory}.")

    for report_path in report_paths:
        try:
            root = ET.parse(report_path).getroot()
            suite_name = root.attrib.get("name", report_path.stem.removeprefix("TEST-"))
            values = {
                key: int(root.attrib.get(key, "0"))
                for key in ("tests", "skipped", "failures", "errors")
            }
        except (ET.ParseError, OSError, ValueError) as error:
            problems.append(f"Could not read {report_path.name}: {type(error).__name__}.")
            continue

        for key, value in values.items():
            totals[key] += value
            suites[suite_name][key] += value

    def verify_required_suites(
        required_suites: dict[str, int], suite_kind: str
    ) -> dict[str, dict[str, int]]:
        verified: dict[str, dict[str, int]] = {}
        for required_name, minimum_tests in required_suites.items():
            matching = [
                values
                for suite_name, values in suites.items()
                if suite_name.rsplit(".", maxsplit=1)[-1] == required_name
            ]
            observed = {
                key: sum(values[key] for values in matching)
                for key in ("tests", "skipped", "failures", "errors")
            }
            verified[required_name] = observed
            if not matching:
                problems.append(f"Required {suite_kind} suite {required_name} has no Surefire report.")
            elif observed["tests"] - observed["skipped"] < minimum_tests:
                problems.append(
                    f"{required_name} executed {observed['tests'] - observed['skipped']} tests; "
                    f"at least {minimum_tests} are required."
                )
        return verified

    integration_suites = verify_required_suites(MINIMUM_INTEGRATION_TESTS, "PostgreSQL integration")
    architecture_suites = verify_required_suites(MINIMUM_ARCHITECTURE_TESTS, "architecture")

    if totals["skipped"]:
        problems.append(f"Surefire reported {totals['skipped']} skipped tests; none are allowed in CI.")
    if totals["failures"] or totals["errors"]:
        problems.append(
            f"Surefire reported {totals['failures']} failures and {totals['errors']} errors."
        )

    summary = {
        "totals": totals,
        "required_integration_suites": integration_suites,
        "required_architecture_suites": architecture_suites,
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")

    print(
        "Surefire totals: "
        f"{totals['tests']} tests, {totals['skipped']} skipped, "
        f"{totals['failures']} failures, {totals['errors']} errors."
    )
    for suite_name, values in integration_suites.items():
        executed = values["tests"] - values["skipped"]
        print(f"{suite_name}: {executed} executed, {values['skipped']} skipped.")
    for suite_name, values in architecture_suites.items():
        executed = values["tests"] - values["skipped"]
        print(f"{suite_name}: {executed} executed, {values['skipped']} skipped.")

    if problems:
        for problem in problems:
            print(f"ERROR: {problem}", file=sys.stderr)
        return 1

    print("All required PostgreSQL/Testcontainers and architecture suites executed without skips.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
