"""Run against a dedicated test emulator. The suite resets its app preferences."""

import re
import subprocess
import sys


def main():
    runner = "br.com.timerinfantil.test/br.com.timerinfantil.tests.SmokeInstrumentation"
    # --parents inclui o alarme de ponta a ponta, que usa o servidor publicado.
    extra = ["-e", "parents", "true"] if "--parents" in sys.argv else []
    if "--production-push" in sys.argv:
        extra = ["-e", "parents", "true", "-e", "productionPush", "true"]
    result = subprocess.run(
        ["adb", "shell", "am", "instrument", "-w", *extra, runner],
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=480,
        encoding="utf-8", errors="replace",
    )
    print(result.stdout, end="")
    # adb can exit zero after an assertion, process death, or missing instrumentation.
    lines = result.stdout.strip().splitlines()
    passed = lines and re.fullmatch(r"[1-9]\d* device checks passed", lines[-1])
    return 0 if result.returncode == 0 and passed else 1


if __name__ == "__main__":
    sys.exit(main())
