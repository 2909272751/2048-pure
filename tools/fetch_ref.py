import urllib.request, sys, os, re

UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")

def get(url, timeout=30):
    req = urllib.request.Request(url, headers={
        "User-Agent": UA,
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Accept-Language": "en-US,en;q=0.9",
    })
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.status, r.read()

urls = [
    "https://apkpure.com/2048/com.androbaby.game2048",
    "https://apkcombo.com/2048/com.androbaby.game2048/",
    "https://apkmonk.com/app/com.androbaby.game2048/",
]
os.makedirs("out", exist_ok=True)
for i, u in enumerate(urls):
    try:
        st, body = get(u)
        print(f"[{i}] {st} {len(body)} {u}")
        with open(f"out/ref_{i}.html", "wb") as f:
            f.write(body)
    except Exception as e:
        print(f"[{i}] ERR {e} {u}")
