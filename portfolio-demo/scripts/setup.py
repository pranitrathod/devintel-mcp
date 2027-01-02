#!/usr/bin/env python3
"""Create a private local workspace without committing credentials."""
import getpass
from pathlib import Path

root = Path(__file__).resolve().parents[1]
folder = root / "secrets"
folder.mkdir(exist_ok=True)
target = folder / "dashboard.htpasswd"
if target.exists():
    raise SystemExit("Credentials already exist. Remove the file manually to rotate them.")
password = getpass.getpass("Choose a strong DevIntel password (at least 16 characters): ")
if len(password) < 16:
    raise SystemExit("Password too short.")
# Generate bcrypt via the official Apache httpd utility instead.
import subprocess
result = subprocess.run(
    ["docker", "run", "--rm", "-i", "httpd:2.4-alpine", "htpasswd", "-niB", "devintel"],
    input=password + "\n", text=True, capture_output=True, check=True
)
target.write_text(result.stdout.strip() + "\n", encoding="utf-8")
try:
    target.chmod(0o644)
except OSError:
    pass
print("Credentials saved locally. Never commit secrets/. Login: devintel")
