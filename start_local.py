from __future__ import annotations

import shutil
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request
from pathlib import Path


ROOT = Path(__file__).resolve().parent
PYTHON_EXE = ROOT / "venv" / "Scripts" / "python.exe"
MODEL_PATH = ROOT / "backend" / "models" / "memory_model.pkl"
TRAIN_SCRIPT = ROOT / "backend" / "scripts" / "train_memory_model.py"
APP_SCRIPT = ROOT / "app.py"
APP_URL = "http://127.0.0.1:5000"

BROWSER_CANDIDATES = [
    Path(r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"),
    Path(r"C:\Program Files\Google\Chrome\Application\chrome.exe"),
]


def main() -> int:
    if not PYTHON_EXE.exists():
        print("[ERROR] Python was not found in the project virtual environment.")
        print(PYTHON_EXE)
        return 1

    if not MODEL_PATH.exists():
        print("[INFO] memory_model.pkl was not found. Training it now...")
        train_result = subprocess.run([str(PYTHON_EXE), str(TRAIN_SCRIPT)], cwd=ROOT)
        if train_result.returncode != 0:
            print("[ERROR] Model training failed. The app was not started.")
            return train_result.returncode or 1

    browser_path = find_browser()
    if browser_path is None:
        print("[ERROR] Edge or Chrome was not found. Please install one of them first.")
        return 1

    print("[INFO] Starting Smart Review System...")
    server_proc = subprocess.Popen([str(PYTHON_EXE), str(APP_SCRIPT)], cwd=ROOT)

    temp_profile_dir = Path(tempfile.mkdtemp(prefix="smart-review-browser-"))
    browser_proc: subprocess.Popen[str] | None = None

    try:
        if not wait_for_server(APP_URL, server_proc, timeout_seconds=20):
            print("[ERROR] The app did not become ready in time.")
            return 1

        print(f"[INFO] Opening {APP_URL}")
        browser_proc = subprocess.Popen(
            [
                str(browser_path),
                f"--user-data-dir={temp_profile_dir}",
                "--new-window",
                "--no-first-run",
                "--disable-session-crashed-bubble",
                f"--app={APP_URL}",
            ],
            cwd=ROOT,
        )

        browser_proc.wait()
        print("[INFO] Browser window was closed. Stopping the app...")
        return 0
    except KeyboardInterrupt:
        print()
        print("[INFO] Stopping the app...")
        return 0
    finally:
        stop_process(browser_proc)
        stop_process(server_proc)
        shutil.rmtree(temp_profile_dir, ignore_errors=True)


def find_browser() -> Path | None:
    for candidate in BROWSER_CANDIDATES:
        if candidate.exists():
            return candidate
    return None


def wait_for_server(url: str, server_proc: subprocess.Popen[str], timeout_seconds: int) -> bool:
    deadline = time.time() + timeout_seconds
    while time.time() < deadline:
        if server_proc.poll() is not None:
            return False
        try:
            with urllib.request.urlopen(url, timeout=1):
                return True
        except (urllib.error.URLError, ConnectionError, TimeoutError):
            time.sleep(0.5)
    return False


def stop_process(proc: subprocess.Popen[str] | None) -> None:
    if proc is None:
        return
    if proc.poll() is not None:
        return
    proc.terminate()
    try:
        proc.wait(timeout=5)
    except subprocess.TimeoutExpired:
        proc.kill()
        proc.wait(timeout=5)


if __name__ == "__main__":
    raise SystemExit(main())
