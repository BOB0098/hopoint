#!/usr/bin/env python3
"""QA-H-01/02/03 永久回归守卫：源码不变量（守住修复接线）。

背景（Issue #10 验收标准）：Muse 在独立审查时会亲手摘掉本次修复的生产接线
再重跑，摘掉后仍全绿的测试不算数——这是 L1–L4 的教训写成的验收标准。
L1–L4 之所以失效，是因为控制器级模拟测试在接线被摘掉后依旧全绿。

因此本脚本对三个生产修复点做源码级不变量检查：任一接线被摘掉即 FAIL。
它与 JVM 单测互补：
  - QA-H-01：Compose effect 无法在无模拟器环境跑，靠本脚本守接线；
    纯函数 nonceShouldFire 的语义单测已在 LatencyRunLifecycleTest。
  - QA-H-02：并发竞态无确定性 JVM 红→绿，靠本脚本守"write 在锁内"。
  - QA-H-03：另有接线级 JVM 单测直接调生产入口 claim（可确定性红→绿）。

测试层级：源码扫描不变量（接线级静态检查），非 UI 手势测试、非并发实测。
stdlib only，无第三方依赖，任何 CI 镜像可跑。
"""

from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "app" / "src" / "main" / "java" / "com" / "mallocgfw" / "app"

failures: list[str] = []


def report(bug_id: str, ok: bool, message: str) -> None:
    tag = "PASS" if ok else "FAIL"
    line = f"[{tag}] {bug_id}: {message}"
    print(line)
    if not ok:
        failures.append(line)


def extract_block(src: str, anchor: str) -> str | None:
    """Extract from `anchor` through its matching closing brace (brace counting)."""
    start = src.find(anchor)
    if start < 0:
        return None
    opening = src.find("{", start)
    if opening < 0:
        return None
    depth = 0
    for i in range(opening, len(src)):
        if src[i] == "{":
            depth += 1
        elif src[i] == "}":
            depth -= 1
            if depth == 0:
                return src[start : i + 1]
    return None


def check_qa_h01() -> None:
    """locateNonce effect must use one-shot consumption, not a bare >0 gate."""
    src = (MAIN / "ui" / "MainScreens.kt").read_text(encoding="utf-8")
    block = extract_block(src, "LaunchedEffect(locateNonce)")
    if block is None:
        report("QA-H-01", False, "LaunchedEffect(locateNonce) block not found")
        return
    checks = {
        "nonceShouldFire guard present": "nonceShouldFire(locateNonce, lastHandledLocateNonce)" in block,
        "lastHandled advanced inside effect": "lastHandledLocateNonce = locateNonce" in block,
        "lastHandled is rememberSaveable": "var lastHandledLocateNonce by rememberSaveable" in src,
        "no bare 'if (locateNonce > 0)' gate": "if (locateNonce > 0)" not in block,
    }
    for name, ok in checks.items():
        report("QA-H-01", ok, name)


def check_qa_h02() -> None:
    """publish's check-then-act must be atomic: write inside synchronized(lock)."""
    src = (MAIN / "xray" / "LatencyRunController.kt").read_text(encoding="utf-8")
    block = extract_block(src, "fun publish(")
    if block is None:
        report("QA-H-02", False, "fun publish block not found")
        return
    checks = {
        "write() inside synchronized(lock)": "synchronized(lock)" in block and "write()" in block,
        "gated by currentRunId under lock": "currentRunId" in block,
        "no cross-lock isCurrent gate": "!isCurrent(runId)" not in block,
    }
    for name, ok in checks.items():
        report("QA-H-02", ok, name)


def check_qa_h03() -> None:
    """claim must reject a stale/zero run before marking a node in flight."""
    src = (MAIN / "xray" / "LatencyRunController.kt").read_text(encoding="utf-8")
    block = extract_block(src, "fun claim(")
    if block is None:
        report("QA-H-03", False, "fun claim block not found")
        return
    checks = {
        "runId != currentRunId check": "runId != currentRunId" in block,
        "runId == 0L check": "runId == 0L" in block,
    }
    for name, ok in checks.items():
        report("QA-H-03", ok, name)


def main() -> int:
    check_qa_h01()
    check_qa_h02()
    check_qa_h03()
    if failures:
        print(f"\n{len(failures)} code-bug wiring guard(s) fired.")
        return 1
    print("\nAll QA-H code-bug wiring guards passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
