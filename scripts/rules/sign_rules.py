"""Signs detection rules for remote delivery (ADR-049, docs/DETECTION_RULES.md §6).

The private key never enters the repository. Keep it (and a backup) outside the project:

    python scripts/rules/sign_rules.py keygen --key ~/.reelsblocker/rules-signing-key.pem
    python scripts/rules/sign_rules.py sign --key ~/.reelsblocker/rules-signing-key.pem

`keygen` prints the raw public key (base64) to paste into `RulesPublicKeys.kt`.
`sign` reads rules/remote-rules.json and writes rules/remote-rules.signed.json:

    {"keyId": "...", "version": N, "payload": "<base64 rules JSON>", "signature": "<base64 Ed25519>"}

The signature covers CONTEXT + payload bytes, so it can't be replayed for another purpose.
Requires the `cryptography` package.
"""

import argparse
import base64
import json
import os
import sys

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey

CONTEXT = b"reelsblocker-rules-v1\n"
DEFAULT_KEY_ID = "rules-2026-12"
MAX_PAYLOAD = 256 * 1024
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


def raw_public(private_key):
    return private_key.public_key().public_bytes(
        encoding=serialization.Encoding.Raw, format=serialization.PublicFormat.Raw
    )


def keygen(path):
    path = os.path.expanduser(path)
    if os.path.exists(path):
        sys.exit(f"refusing to overwrite existing key: {path}")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    key = Ed25519PrivateKey.generate()
    pem = key.private_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PrivateFormat.PKCS8,
        encryption_algorithm=serialization.NoEncryption(),
    )
    with open(path, "wb") as f:
        f.write(pem)
    print("private key written to", path, "- back it up, never commit it")
    print("public key (base64):", base64.b64encode(raw_public(key)).decode())


def sign(key_path, source, target, key_id):
    with open(os.path.expanduser(key_path), "rb") as f:
        key = serialization.load_pem_private_key(f.read(), password=None)
    with open(source, "rb") as f:
        payload = f.read()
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
    print(f"signed version {version} with {key_id}:", target)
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
    args = parser.parse_args()
    if args.command == "keygen":
        keygen(args.key)
    else:
        sign(args.key, args.source, args.target, args.key_id)


if __name__ == "__main__":
    main()
