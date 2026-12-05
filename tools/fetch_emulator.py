"""Downloads and unpacks the Android emulator + one system image into the SDK.

The SDK manager cannot reach dl.google.com from this machine (its Java HTTP
stack fails), and a single connection is throttled to ~135 KB/s here. Plain
Python HTTPS works, and 16 parallel range requests reach ~1 MB/s, so packages
are fetched in chunks and unpacked by hand.
"""
import concurrent.futures
import os
import sys
import threading
import time
import urllib.request
import zipfile

SDK = r"C:\实用软件开发\开发工具链\.android_build_tools\android-sdk"
TMP = os.path.join(os.environ.get("TEMP", "."), "android-emu")

EMULATOR_URL = "https://dl.google.com/android/repository/emulator-windows_x64-16982698.zip"
IMAGE_URL = "https://dl.google.com/android/repository/sys-img/aosp_atd/x86_64-33_r02.zip"
IMAGE_TARGET = os.path.join(SDK, "system-images", "android-33", "aosp_atd")

UA = {"User-Agent": "Mozilla/5.0"}
CHUNK = 4 * 1024 * 1024
WORKERS = 16


def head_size(url):
    req = urllib.request.Request(url, headers=UA, method="HEAD")
    with urllib.request.urlopen(req, timeout=30) as response:
        return int(response.headers.get("Content-Length") or 0)


def fetch_range(url, start, end, dest, attempts=4):
    for attempt in range(attempts):
        try:
            req = urllib.request.Request(
                url, headers=dict(UA, Range=f"bytes={start}-{end}"))
            with urllib.request.urlopen(req, timeout=90) as response:
                data = response.read()
            if len(data) != end - start + 1:
                raise IOError(f"short read {len(data)} != {end - start + 1}")
            with open(dest, "wb") as out:
                out.write(data)
            return
        except Exception as error:
            if attempt == attempts - 1:
                raise
            print(f"\n  retry {attempt + 1} for {start}-{end}: {error}")
            time.sleep(1 + attempt)


def download(url, dest):
    if os.path.exists(dest):
        size = os.path.getsize(dest)
        expected = head_size(url)
        if expected and size == expected:
            print(f"cached {dest} ({size / 1048576:.1f} MB)")
            return dest
    total = head_size(url)
    if not total:
        raise IOError(f"no content length for {url}")
    print(f"downloading {url} ({total / 1048576:.1f} MB, {WORKERS} connections)")

    ranges = []
    start = 0
    index = 0
    while start < total:
        end = min(start + CHUNK - 1, total - 1)
        ranges.append((index, start, end))
        start = end + 1
        index += 1

    done = [0]
    lock = threading.Lock()
    parts = [os.path.join(TMP, f"{os.path.basename(dest)}.{i}.part") for i in range(len(ranges))]

    def task(item):
        i, a, b = item
        fetch_range(url, a, b, parts[i])
        with lock:
            done[0] += b - a + 1
            pct = done[0] * 100 // total
            sys.stdout.write(f"\r  {done[0] / 1048576:7.1f} / {total / 1048576:7.1f} MB  {pct:3d}%")
            sys.stdout.flush()

    with concurrent.futures.ThreadPoolExecutor(max_workers=WORKERS) as pool:
        list(pool.map(task, ranges))

    print()
    with open(dest, "wb") as out:
        for part in parts:
            with open(part, "rb") as src:
                while True:
                    block = src.read(1024 * 1024)
                    if not block:
                        break
                    out.write(block)
            os.remove(part)
    print(f"  saved {dest} ({os.path.getsize(dest) / 1048576:.1f} MB)")
    return dest


def extract(zip_path, target_dir, strip_prefix=None):
    os.makedirs(target_dir, exist_ok=True)
    with zipfile.ZipFile(zip_path) as archive:
        for info in archive.infolist():
            name = info.filename
            if strip_prefix and name.startswith(strip_prefix):
                name = name[len(strip_prefix):]
            if not name or name.endswith("/"):
                continue
            out_path = os.path.join(target_dir, name)
            os.makedirs(os.path.dirname(out_path), exist_ok=True)
            with archive.open(info) as src, open(out_path, "wb") as dst:
                dst.write(src.read())


def main():
    os.makedirs(TMP, exist_ok=True)
    emu_zip = download(EMULATOR_URL, os.path.join(TMP, "emulator.zip"))
    image_zip = download(IMAGE_URL, os.path.join(TMP, "image33.zip"))

    with zipfile.ZipFile(emu_zip) as archive:
        names = archive.namelist()
    prefix = "emulator/" if names and names[0].startswith("emulator/") else ""
    print(f"emulator zip prefix={prefix!r}, entries={len(names)}")
    extract(emu_zip, os.path.join(SDK, "emulator"), prefix)

    with zipfile.ZipFile(image_zip) as archive:
        names = archive.namelist()
    print(f"image zip entries={len(names)} first={names[:3]}")
    prefix = "x86_64/" if names and names[0].startswith("x86_64/") else ""
    extract(image_zip, os.path.join(IMAGE_TARGET, "x86_64"), prefix)

    print("DONE")
    print("emulator exe:", os.path.join(SDK, "emulator", "emulator.exe"),
          os.path.exists(os.path.join(SDK, "emulator", "emulator.exe")))
    print("system.img  :", os.path.join(IMAGE_TARGET, "x86_64", "system.img"),
          os.path.exists(os.path.join(IMAGE_TARGET, "x86_64", "system.img")))


if __name__ == "__main__":
    main()
