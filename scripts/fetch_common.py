#!/usr/bin/env python3
"""Shared retrying/resumable downloader for pinned release assets.

Downloads go to <dest>.part, resume with HTTP Range, retry transient
network/proxy failures (502, reset, timeout), alternate direct connections
after repeated proxy failures, and only replace <dest> after checksum and
optional content validation.
"""
import hashlib
import os
import sys
import time
import urllib.error
import urllib.request

USER_AGENT = "androc"
CHUNK = 1 << 20
DEFAULT_RETRIES = 30


class DownloadError(RuntimeError):
    pass


class FatalDownloadError(DownloadError):
    pass


def file_hash(path, algo="sha256"):
    h = hashlib.new(algo)
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(CHUNK), b""):
            h.update(chunk)
    return h.hexdigest()


def sha256_file(path):
    return file_hash(path, "sha256")


def verify_file(path, sha256=None, sha1=None):
    if sha256:
        got = file_hash(path, "sha256").lower()
        if got != sha256.lower():
            raise DownloadError(f"sha256 mismatch for {path}: got {got}, want {sha256}")
    if sha1:
        got = file_hash(path, "sha1").lower()
        if got != sha1.lower():
            raise DownloadError(f"sha1 mismatch for {path}: got {got}, want {sha1}")


def _proxy_url():
    for key in ("HTTPS_PROXY", "https_proxy", "HTTP_PROXY", "http_proxy",
                "ALL_PROXY", "all_proxy"):
        value = os.environ.get(key)
        if value:
            return value
    return None


def _opener(use_proxy):
    proxy = _proxy_url() if use_proxy else None
    if proxy:
        return urllib.request.build_opener(
            urllib.request.ProxyHandler({"http": proxy, "https": proxy}))
    return urllib.request.build_opener(urllib.request.ProxyHandler({}))


def _fetch_once(url, part, timeout, use_proxy):
    existing = os.path.getsize(part) if os.path.isfile(part) else 0
    headers = {"User-Agent": USER_AGENT}
    if existing:
        headers["Range"] = f"bytes={existing}-"
    req = urllib.request.Request(url, headers=headers)
    try:
        with _opener(use_proxy).open(req, timeout=timeout) as resp:
            status = getattr(resp, "status", None) or resp.getcode()
            mode = "ab" if existing and status == 206 else "wb"
            length = resp.headers.get("Content-Length")
            expected = int(length) if length and length.isdigit() else None
            written = 0
            with open(part, mode) as out:
                while True:
                    chunk = resp.read(CHUNK)
                    if not chunk:
                        break
                    out.write(chunk)
                    written += len(chunk)
            if expected is not None and written != expected:
                raise DownloadError(
                    f"incomplete download: got {written} bytes, expected {expected}")
    except urllib.error.HTTPError as e:
        if e.code == 416 and existing:
            # Already have all bytes; caller validates or restarts.
            return
        if e.code in (400, 401, 403, 404, 410):
            raise FatalDownloadError(f"HTTP {e.code} for {url}") from e
        raise


def download(url, dest, *, sha256=None, sha1=None, timeout=900, retries=None,
             label=None, check=None):
    if retries is None:
        retries = int(os.environ.get("ANDROC_FETCH_RETRIES", DEFAULT_RETRIES))
    retries = max(1, retries)
    name = label or os.path.basename(dest)
    parent = os.path.dirname(os.path.abspath(dest))
    os.makedirs(parent, exist_ok=True)

    def validate(path):
        verify_file(path, sha256, sha1)
        if check:
            check(path)

    if os.path.isfile(dest):
        try:
            validate(dest)
            print("cached", dest, flush=True)
            return dest
        except Exception:
            os.remove(dest)

    part = dest + ".part"
    last = None
    for attempt in range(1, retries + 1):
        # After repeated proxy failures, alternate direct connections. This
        # helps when DNS works but the local CONNECT proxy returns 502.
        use_proxy = not (attempt > 3 and attempt % 2 == 0)
        have = os.path.getsize(part) if os.path.isfile(part) else 0
        try:
            print(f"{name}: attempt {attempt}/{retries} resume={have} proxy={use_proxy}",
                  flush=True)
            _fetch_once(url, part, timeout, use_proxy)
            if not os.path.isfile(part) or os.path.getsize(part) == 0:
                raise DownloadError("empty download")
            try:
                validate(part)
            except Exception:
                os.remove(part)
                raise
            os.replace(part, dest)
            print("wrote", dest, os.path.getsize(dest), "bytes", flush=True)
            return dest
        except FatalDownloadError:
            raise
        except Exception as e:
            last = e
            delay = min(2 ** min(attempt - 1, 4), 10)
            print(f"{name}: attempt {attempt} failed: {e}; retry in {delay}s",
                  file=sys.stderr, flush=True)
            if attempt < retries:
                time.sleep(delay)
    raise DownloadError(f"download failed: {last}")
