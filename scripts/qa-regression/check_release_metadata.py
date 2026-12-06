#!/usr/bin/env python3
"""Permanent regression guards for Hopoint release metadata.

Each check maps 1:1 to a confirmed BUG and is designed to FAIL on the
unfixed code and PASS after the fix. Run from the repository root:

    python3 scripts/qa-regression/check_release_metadata.py

Exit status 0 = all checks pass, 1 = at least one regression guard fired.
No third-party dependencies (stdlib only), so it runs in any CI image.
"""

from __future__ import annotations

import hashlib
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

failures: list[str] = []


def report(bug_id: str, ok: bool, message: str) -> None:
    tag = "PASS" if ok else "FAIL"
    line = f"[{tag}] {bug_id}: {message}"
    print(line)
    if not ok:
        failures.append(line)


def sha256_of(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def check_bug_h001() -> None:
    """AAR SHA-256 declaration must match the actually packaged AAR."""
    notices = (ROOT / "THIRD_PARTY_NOTICES.md").read_text(encoding="utf-8")
    match = re.search(r"Packaged AAR SHA-256:\s*`([0-9a-f]{64})`", notices)
    aar = ROOT / "app" / "libs" / "libXray.aar"
    if not match:
        report("BUG-H-001", False, "no 'Packaged AAR SHA-256' declaration found")
        return
    if not aar.exists():
        report("BUG-H-001", False, "app/libs/libXray.aar missing")
        return
    declared = match.group(1).lower()
    actual = sha256_of(aar)
    report(
        "BUG-H-001",
        declared == actual,
        f"declared={declared} actual={actual}",
    )

    # Secondary guard: every patch actually applied by build-libxray.sh must be
    # declared in THIRD_PARTY_NOTICES.md. Prevents the 0003 omission recurring.
    build_script = (ROOT / "xray-patches" / "build-libxray.sh").read_text(encoding="utf-8")
    has_xray_0003 = "0*.patch" in build_script  # loop applies 0001/0002/0003
    xray_0003 = ROOT / "xray-patches" / "0003-connection-tracker.patch"
    omitted = []
    if has_xray_0003 and xray_0003.exists() and "0003-connection-tracker" not in notices:
        omitted.append("0003-connection-tracker.patch")
    for patch in sorted((ROOT / "xray-patches").glob("libxray-*.patch")):
        if patch.stem not in notices:
            omitted.append(patch.name)
    report(
        "BUG-H-001",
        not omitted,
        "all applied patches declared" if not omitted else f"undeclared patches: {omitted}",
    )


def check_bug_h002() -> None:
    """build-apk.yml must derive artifact names from the real versionName."""
    workflow = (ROOT / ".github" / "workflows" / "build-apk.yml").read_text(encoding="utf-8")
    gradle = (ROOT / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    vm = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)
    real_version = vm.group(1) if vm else None

    # Fail if any literal version token is baked into artifact name/path/artifact label.
    literal_hits = re.findall(r"Hopoint-(\d+\.\d+\.\d+)-arm64", workflow)
    if literal_hits:
        report(
            "BUG-H-002",
            False,
            f"hardcoded version(s) in artifact names: {sorted(set(literal_hits))}",
        )
        return

    # The versionName must be parsed from build.gradle.kts (not a gradle task —
    # there is none) and the parsed value must actually be USED in the artifact
    # name / upload label. A bare substring check is too weak: it would pass
    # even if VERSION were parsed but never applied to the output filename.
    uses_version = re.search(
        r"\$\{VERSION\}|\$\{\{\s*env\.VERSION\s*\}\}", workflow
    ) is not None
    report(
        "BUG-H-002",
        uses_version,
        "parsed VERSION used in artifact names"
        if uses_version
        else "versionName parsed but not used in artifact names",
    )

    # Guard the parsing source: the workflow must read from build.gradle.kts
    # and fail fast if the literal cannot be found, so a format change cannot
    # silently produce a wrong artifact name.
    parses_source = "app/build.gradle.kts" in workflow and "versionName" in workflow
    fail_fast = "Could not parse versionName" in workflow
    report(
        "BUG-H-002",
        parses_source and fail_fast,
        "version parsed from build.gradle.kts with fail-fast"
        if parses_source and fail_fast
        else "version parsing source or fail-fast guard missing",
    )


def main() -> int:
    check_bug_h001()
    check_bug_h002()
    if failures:
        print(f"\n{len(failures)} regression guard(s) fired.")
        return 1
    print("\nAll release-metadata regression guards passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
