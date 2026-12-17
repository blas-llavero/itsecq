"""Provision a new ITSECQ signing identity from the owner's trusted computer."""
import base64
import getpass
import hashlib
import json
import os
from pathlib import Path
import subprocess

REPO = "blas-llavero/itsecq"


def gh(*args, data=None):
    return subprocess.run(["gh", *args, "--repo", REPO], input=data,
                          stdout=subprocess.PIPE, check=True).stdout


def main():
    folder = Path.home() / ".itsecq-signing"
    key = folder / "itsecq.p12"
    variables = {v["name"]: v["value"] for v in json.loads(
        gh("variable", "list", "--json", "name,value", "--limit", "1000"))}
    secrets = {s["name"] for s in json.loads(
        gh("secret", "list", "--json", "name", "--limit", "1000"))}
    pin = variables.get("ITSECQ_CERT_SHA256")
    if not pin and secrets.intersection({"ITSECQ_STORE_PASSWORD", "ITSECQ_STORE_B64"}):
        raise SystemExit("Existing signing settings. Review them before continuing.")
    if pin and not key.exists():
        raise SystemExit("Restore the original signing key from backup.")
    if input("Configure signing for " + REPO + "? Type ITSECQ to continue: ") != "ITSECQ":
        raise SystemExit("Cancelled")
    password = getpass.getpass("Keystore password (save it offline): ")
    if len(password) < 16 or not password.isascii() or not password.isprintable() or password != password.strip() or password != getpass.getpass("Confirm password: "):
        raise SystemExit("Use at least 16 printable ASCII characters and repeat exactly.")
    folder.mkdir(mode=0o700, exist_ok=True)
    env = dict(os.environ, ITSECQ_PASS=password)
    options = ["-alias", "itsecq", "-keystore", str(key), "-storetype", "PKCS12",
               "-storepass:env", "ITSECQ_PASS"]
    if not key.exists():
        subprocess.run(["keytool", "-genkeypair", *options, "-keyalg", "RSA",
                        "-keysize", "3072", "-validity", "15000", "-dname", "CN=ITSECQ"],
                       check=True, env=env)
        key.chmod(0o600)
    cert = subprocess.check_output(["keytool", "-exportcert", *options], env=env)
    digest = hashlib.sha256(cert).hexdigest()
    print("Certificate SHA-256", digest)
    if pin and pin.lower() != digest:
        raise SystemExit("Signer mismatch. No changes made.")
    if not pin:
        gh("variable", "set", "ITSECQ_CERT_SHA256", "--body", digest)
    gh("secret", "set", "ITSECQ_STORE_PASSWORD", data=password.encode())
    gh("secret", "set", "ITSECQ_STORE_B64", data=base64.b64encode(key.read_bytes()))
    print("Back up", key, "offline. Run Android alpha build on main.")


if __name__ == "__main__":
    main()
