#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Serve one authorized local inventory over paired HTTPS (Python 3.9+)."""
import argparse
import hashlib
from http.server import BaseHTTPRequestHandler, HTTPServer
import ipaddress
import json
from pathlib import Path
import secrets
import ssl
import sys
import time

MAX_BYTES = 4 * 1024 * 1024
NETWORKS = tuple(ipaddress.IPv4Network(n) for n in ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16"))

def private_ip(value):
    try:
        ip = ipaddress.IPv4Address(value)
        return str(ip) == value and any(ip in network for network in NETWORKS)
    except ValueError:
        return False

def authorized(path, header, token):
    return path == "/inventory" and secrets.compare_digest(
        header.encode("utf-8"), ("Bearer " + token).encode("ascii"))

def read_inventory(path):
    with open(path, "rb") as stream:
        raw = stream.read(MAX_BYTES + 1)
    if not raw or len(raw) > MAX_BYTES:
        raise ValueError("Invalid size")
    data = json.loads(raw.decode("utf-8"))
    if not isinstance(data, dict) or data.get("bomFormat") != "CycloneDX" or data.get("specVersion") not in ("1.4", "1.5", "1.6", "1.7"):
        raise ValueError("Invalid inventory")
    rows = data.get("components")
    if not isinstance(rows, list) or not 1 <= len(rows) <= 2000:
        raise ValueError("Invalid count")
    return raw

class PairServer(HTTPServer):
    allow_reuse_address = False
    def get_request(self):
        sock, addr = super().get_request()
        sock.settimeout(5)
        try:
            return self.tls.wrap_socket(sock, server_side=True), addr
        except Exception:
            sock.close()
            raise
    def handle_error(self, request, client_address):
        pass  # No inventory, token, or remote addresses in logs.

class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass
    def do_GET(self):
        self.close_connection = True
        if self.server.used or time.monotonic() >= self.server.deadline or not authorized(self.path, self.headers.get("Authorization", ""), self.server.token):
            self.send_response(403)
            self.send_header("Content-Length", "0")
            self.end_headers()
            return
        # Consume authorization before writing; a failed transfer requires a new pairing.
        self.server.used = True
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(self.server.payload)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Connection", "close")
        self.end_headers()
        self.wfile.write(self.server.payload)
        self.wfile.flush()

def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--authorized", action="store_true")
    parser.add_argument("--bind", required=True, help="Explicit authorized private IPv4 address")
    parser.add_argument("--inventory", required=True)
    parser.add_argument("--cert", required=True, help="PEM server certificate with IP SAN matching bind address")
    parser.add_argument("--key", required=True, help="PEM private key; keep local")
    args = parser.parse_args(argv)
    if not args.authorized or not private_ip(args.bind):
        parser.error("Authorization and a canonical RFC1918 IPv4 address are required")
    try:
        payload = read_inventory(args.inventory)
        pem = Path(args.cert).read_text(encoding="ascii")
        if pem.count("-----BEGIN CERTIFICATE-----") != 1:
            raise ValueError("Provide one server certificate")
        pin = hashlib.sha256(ssl.PEM_cert_to_DER_cert(pem.strip())).hexdigest()
        tls = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        tls.minimum_version = ssl.TLSVersion.TLSv1_2
        tls.load_cert_chain(args.cert, args.key)
        with PairServer((args.bind, 8443), Handler) as server:
            server.tls = tls
            server.payload = payload
            server.token = secrets.token_hex(32)
            server.used = False
            server.deadline = time.monotonic() + 300
            server.timeout = 1
            print("Authorized local pairing (expires in 5 minutes; one accepted GET):", flush=True)
            print("IPv4:", args.bind, "\nCertificate SHA-256:", pin, "\nPairing code:", server.token, flush=True)
            while not server.used and time.monotonic() < server.deadline:
                server.handle_request()
            print("Pairing consumed; server closed." if server.used else "Pairing expired; server closed.")
        return 0
    except (OSError, ValueError, UnicodeError, RecursionError):
        print("Pairing failed. Check certificate, private key, inventory and authorized bind address.", file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        return 1

if __name__ == "__main__":
    sys.exit(main())
