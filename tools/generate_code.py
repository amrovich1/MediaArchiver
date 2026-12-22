#!/usr/bin/env python3
"""
Velo Offline Entitlement Code Generator (ECDSA P-256 / SHA256withECDSA)

Developer-only tool — NEVER embed your private key in the Android APK!
Uses openssl CLI so no external pip packages are required.

Usage:
  1) Generate a new production P-256 keypair:
     python3 tools/generate_code.py --keygen

  2) Issue a signed code (e.g. 100% off for 30 days, or 0 days = Lifetime):
     python3 tools/generate_code.py --priv tools/velo_private.pem --id VIP2026-01 --pct 100 --days 30 --note "Launch Gift"
     python3 tools/generate_code.py --priv tools/velo_private.pem --id LIFE-01 --pct 100 --days 0 --note "Lifetime VIP"
     python3 tools/generate_code.py --priv tools/velo_private.pem --id PROMO50 --plan yearly --pct 50 --days 30 --exp-days 14
"""

import argparse
import base64
import json
import os
import subprocess
import sys
import tempfile
import time


def b64url(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).decode("ascii")


def keygen(priv_path: str, pub_path: str) -> None:
    subprocess.check_call(["openssl", "ecparam", "-name", "prime256v1", "-genkey", "-noout", "-out", priv_path])
    pub_der = subprocess.check_output(["openssl", "ec", "-in", priv_path, "-pubout", "-outform", "DER"])
    spki_b64 = base64.b64encode(pub_der).decode("ascii")
    with open(pub_path, "w", encoding="utf-8") as f:
        f.write(spki_b64 + "\n")
    print(f"Generated P-256 private key -> {priv_path} (KEEP SECRET, DO NOT COMMIT)")
    print(f"Public SPKI Base64 (paste into EntitlementCodeVerifier.DEFAULT_PUBLIC_KEY_SPKI_B64):")
    print(spki_b64)


def sign_code(priv_path: str, code_id: str, pct: int, days: int, exp_days: int, note: str, plan: str = "") -> str:
    if not (1 <= pct <= 100):
        raise ValueError("--pct must be 1..100")
    if days < 0:
        raise ValueError("--days must be >= 0 (0 = Lifetime)")
    if pct < 100 and not plan:
        raise ValueError("--plan is required for a discount code")
    payload = {
        "id": code_id.strip(),
        "pct": pct,
        "days": days,
        "tier": "pro",
    }
    if plan:
        payload["plan"] = plan
    if exp_days > 0:
        payload["exp"] = int(time.time()) + exp_days * 86400
    if note:
        payload["note"] = note[:80]

    payload_b64 = b64url(json.dumps(payload, separators=(",", ":"), ensure_ascii=False).encode("utf-8"))
    signing_input = f"VELO1.{payload_b64}".encode("utf-8")

    with tempfile.NamedTemporaryFile(delete=False) as tf:
        tf.write(signing_input)
        tf.flush()
        tmp_path = tf.name
    try:
        sig_der = subprocess.check_output(["openssl", "dgst", "-sha256", "-sign", priv_path, tmp_path])
    finally:
        os.unlink(tmp_path)

    return f"VELO1.{payload_b64}.{b64url(sig_der)}"


def main() -> int:
    parser = argparse.ArgumentParser(description="Velo ECDSA P-256 Entitlement Code Generator")
    parser.add_argument("--keygen", action="store_true", help="Generate P-256 private PEM + SPKI Base64 public key")
    parser.add_argument("--priv", default="tools/velo_private.pem", help="Path to EC P-256 private key PEM")
    parser.add_argument("--pub-out", default="tools/velo_public_spki.txt", help="Output path for SPKI public key")
    parser.add_argument("--id", default=f"VELO-{int(time.time())}", help="Unique code ID (for one-time redemption)")
    parser.add_argument("--pct", type=int, default=100, help="Discount percent 1..100 (100 = full Pro unlock)")
    parser.add_argument("--days", type=int, default=30, help="Entitlement days (0 = Lifetime)")
    parser.add_argument("--exp-days", type=int, default=0, help="Redemption deadline in days from now (0 = no expiry)")
    parser.add_argument("--note", default="", help="Optional label shown on activation")
    parser.add_argument("--plan", choices=["weekly", "monthly", "yearly", "lifetime"], default="", help="Plan a discount applies to (required when --pct < 100)")
    args = parser.parse_args()

    if args.keygen:
        os.makedirs(os.path.dirname(args.priv) or ".", exist_ok=True)
        keygen(args.priv, args.pub_out)
        return 0

    if not os.path.exists(args.priv):
        print(f"Private key not found at {args.priv}. Run --keygen first.", file=sys.stderr)
        return 1

    code = sign_code(args.priv, args.id, args.pct, args.days, args.exp_days, args.note, args.plan)
    print(code)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
