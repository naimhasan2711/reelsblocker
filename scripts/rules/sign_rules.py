"""Signs detection rules for remote delivery (ADR-049, docs/DETECTION_RULES.md §6).

The private key never enters the repository. Keep it (and a backup) outside the project:

    python scripts/rules/sign_rules.py keygen --key ~/.reelsblocker/rules-signing-key.pem
    python scripts/rules/sign_rules.py sign --key ~/.reelsblocker/rules-signing-key.pem

`keygen` prints the raw public key (base64) to paste into `RulesPublicKeys.kt`. It asks for a
passphrase and encrypts the key with it (ADR-068); `protect` adds a passphrase to an existing
unencrypted key. Set REELS_RULES_KEY_PASSPHRASE to skip the prompt (for example in a script).

`sign` reads rules/remote-rules.json, sets "expiresOn" (default: 180 days from today, at most 400,
because the app refuses remote rules without one or past it) and writes rules/remote-rules.signed.json:

    {"keyId": "...", "version": N, "payload": "<base64 rules JSON>", "signature": "<base64 Ed25519>"}

The signature covers CONTEXT + payload bytes, so it can't be replayed for another purpose.
Requires the `cryptography` package.
"""

import argparse
import base64
import datetime
import getpass
import json
import os
import sys

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey

CONTEXT = b"reelsblocker-rules-v1\n"
DEFAULT_KEY_ID = "rules-2026-12"
MAX_PAYLOAD = 256 * 1024
DEFAULT_LIFETIME_DAYS = 180
MAX_LIFETIME_DAYS = 400  # must match RuleSetLoader.MAX_LIFETIME_DAYS
PASSPHRASE_ENV = "REELS_RULES_KEY_PASSPHRASE"
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


def raw_public(private_key):
    return private_key.public_key().public_bytes(
        encoding=serialization.Encoding.Raw, format=serialization.PublicFormat.Raw
    )


def new_passphrase():
    env = os.environ.get(PASSPHRASE_ENV)
    if env:
        return env.encode()
    first = getpass.getpass("new key passphrase: ")
    if len(first) < 12:
        sys.exit("use a passphrase of at least 12 characters")
    if getpass.getpass("repeat passphrase: ") != first:
        sys.exit("passphrases don't match")
    return first.encode()


def load_key(path):
    with open(os.path.expanduser(path), "rb") as f:
        pem = f.read()
    if b"ENCRYPTED" not in pem:
        print("warning: this key has no passphrase; run `protect` to add one", file=sys.stderr)
        return serialization.load_pem_private_key(pem, password=None)
    env = os.environ.get(PASSPHRASE_ENV)
    password = env.encode() if env else getpass.getpass("key passphrase: ").encode()
    return serialization.load_pem_private_key(pem, password=password)


def write_key(path, key, passphrase):
    pem = key.private_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PrivateFormat.PKCS8,
        encryption_algorithm=serialization.BestAvailableEncryption(passphrase),
    )
    tmp = path + ".tmp"
    with open(tmp, "wb") as f:
        f.write(pem)
    os.replace(tmp, path)


def protect(path):
    path = os.path.expanduser(path)
    with open(path, "rb") as f:
        pem = f.read()
    if b"ENCRYPTED" in pem:
        sys.exit("key already has a passphrase")
    key = serialization.load_pem_private_key(pem, password=None)
    write_key(path, key, new_passphrase())
    print("key encrypted in place:", path, "- update your backup copy too")


def keygen(path):
    path = os.path.expanduser(path)
    if os.path.exists(path):
        sys.exit(f"refusing to overwrite existing key: {path}")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    key = Ed25519PrivateKey.generate()
    write_key(path, key, new_passphrase())
    print("private key written to", path, "- back it up, never commit it")
    print("public key (base64):", base64.b64encode(raw_public(key)).decode())


def sign(key_path, source, target, key_id, lifetime_days):
    if not 1 <= lifetime_days <= MAX_LIFETIME_DAYS:
        sys.exit(f"--days must be between 1 and {MAX_LIFETIME_DAYS}")
    key = load_key(key_path)
    with open(source, "r", encoding="utf-8") as f:
        rules = json.load(f)
    expires = datetime.datetime.now(datetime.timezone.utc).date() + datetime.timedelta(days=lifetime_days)
    rules["expiresOn"] = expires.isoformat()
    payload = (json.dumps(rules, indent=2, ensure_ascii=False) + "\n").encode("utf-8")
    if len(payload) > MAX_PAYLOAD:
        sys.exit("rules file is larger than 256 KB")
    version = json.loads(payload)["version"]
    signature = key.sign(CONTEXT + payload)
    envelope = {
        "keyId": key_id,
        "version": version,
        "payload": base64.b64encode(payload).decode(),
        "signature": base64.b64encode(signature).decode(),
    }
    with open(target, "w", encoding="utf-8", newline="\n") as f:
        json.dump(envelope, f, indent=2)
        f.write("\n")
    print(f"signed version {version} with {key_id}, valid until {rules['expiresOn']}:", target)
    print("public key (base64):", base64.b64encode(raw_public(key)).decode())


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="command", required=True)
    k = sub.add_parser("keygen")
    k.add_argument("--key", required=True)
    s = sub.add_parser("sign")
    s.add_argument("--key", required=True)
    s.add_argument("--in", dest="source", default=os.path.join(ROOT, "rules", "remote-rules.json"))
    s.add_argument("--out", dest="target", default=os.path.join(ROOT, "rules", "remote-rules.signed.json"))
    s.add_argument("--key-id", default=DEFAULT_KEY_ID)
    s.add_argument("--days", type=int, default=DEFAULT_LIFETIME_DAYS, help="days until the rules expire")
    p = sub.add_parser("protect")
    p.add_argument("--key", required=True)
    args = parser.parse_args()
    if args.command == "keygen":
        keygen(args.key)
    elif args.command == "protect":
        protect(args.key)
    else:
        sign(args.key, args.source, args.target, args.key_id, args.days)


if __name__ == "__main__":
    main()
