# Paired collector transfer (v0.1.40-alpha)

Explicit one-use HTTPS inventory pull on an authorized private IPv4 network. No cloud service, discovery scan, automatic scheduled sync, listener on Android or remote command execution. Requires Python 3.9+ and a local TLS certificate/key. The collector server serves one already prepared JSON inventory file; it does not collect on request.

1. Generate a local inventory with collectors/inventory.py (see LOCAL_COLLECTORS.md).
2. On the authorized collector, choose its actual private IPv4 address. With OpenSSL installed, create a short-lived self-signed certificate with that address in its IP subject alternative name. Example only; replace 192.168.1.20 with the authorized address. Use a protected local directory, restrict access to the private key, never upload it or the inventory to GitHub.

```sh
openssl req -x509 -newkey rsa:3072 -sha256 -nodes -days 7 -keyout collector-key.pem -out collector-cert.pem -subj "/CN=ITSECQ Collector" -addext "subjectAltName=IP:192.168.1.20"
```

3. Run locally (Windows: use py -3 instead of python3). Allow TCP 8443 only from the authorized Android device if a firewall rule is needed; do not expose or forward the port to the Internet.

```sh
python3 collectors/serve_inventory.py --authorized --bind 192.168.1.20 --inventory inventory.json --cert collector-cert.pem --key collector-key.pem
```

4. Verify the SHA-256 fingerprint on the trusted collector console, not an untrusted message. In ITSECQ, confirm the enterprise scope and choose Connect collector. Enter the private IP, 64 hexadecimal fingerprint and 64 hexadecimal temporary code displayed on the collector. The console contains a secret; do not share screenshots. Confirm the connection and review the imported components before inserting them. The existing 100-record worksheet cap remains.

TLS 1.2+ server with exact leaf certificate pin, certificate validity and matching IP SAN, default HTTPS hostname verification, no redirects or proxy. No change to global Android trust or cleartext policy. Token in Authorization header, no URL parameters or persistent app storage. One accepted GET consumes the token even if the transfer fails. New pairings expire after five minutes for new accepted requests; current socket operations may finish later. Stop with Ctrl+C. Client uses bounded content length, timeouts, JSON parser and scope checks; leaving foreground discards results, but an in-flight call may finish. Server is a temporary single-client-at-a-time utility, not a hardened public server. Use only a trusted controlled LAN. Pairing credentials and key files are not included in reports. Inventory remains sensitive and the local source file is not encrypted by the collector.

Current tests cover private address checks, token/path checks and inventory format; certificate mismatch, expired cert, wrong token, redirects, Android TLS interoperability, foreground exit and import need end-to-end testing. No automatic re-pairing, scheduled collection or overwrite of existing records. No guarantee of completeness or verified asset identity.
