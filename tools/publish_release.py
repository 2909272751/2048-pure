"""Publishes the project to GitHub through the REST API.

`git push` cannot be used on this machine: git for Windows goes through
schannel, which fails with SEC_E_NO_CREDENTIALS, and SSH keys are not
registered on the account. The API path works because `gh` and Python use
their own TLS stacks.

Creates (or updates) the `main` branch from the working tree, then creates the
release and uploads the APK.
"""
import base64
import hashlib
import http.client
import json
import os
import sys
import time
import urllib.error
import urllib.request

OWNER = "2909272751"
REPO = "2048-pure"
VERSION = sys.argv[1] if len(sys.argv) > 1 else "1.1.0"
TAG = "v" + VERSION
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APK = os.path.join(ROOT, "dist", "2048-Pure-" + VERSION + ".apk")
TOKEN = os.environ.get("GH_TOKEN", "")

if not TOKEN:
    sys.exit("GH_TOKEN is not set")

SKIP_DIRS = {".git", "out", "dist", "keystore", ".android-home", "__pycache__", "evidence"}
SKIP_SUFFIX = (".log",)
EMPTY_REPO = (200, 404, 409)


def api(method, path, payload=None, raw=None, content_type="application/json",
        base="https://api.github.com", ok=(200, 201)):
    url = base + path
    data = None
    if payload is not None:
        data = json.dumps(payload).encode("utf-8")
    if raw is not None:
        data = raw
    request = urllib.request.Request(url, data=data, method=method, headers={
        "Authorization": "Bearer " + TOKEN,
        "Accept": "application/vnd.github+json",
        "User-Agent": "2048-pure-publisher",
        "Content-Type": content_type,
    })
    last_error = None
    for attempt in range(5):
        try:
            with urllib.request.urlopen(request, timeout=120) as response:
                body = response.read()
                ctype = response.headers.get("Content-Type", "")
                return response.status, (json.loads(body) if "json" in ctype else body)
        except urllib.error.HTTPError as error:
            body = error.read().decode("utf-8", "ignore")
            if error.code in ok:
                return error.code, None
            if error.code in (429, 500, 502, 503, 504) and attempt < 4:
                time.sleep(2.0 * (attempt + 1))
                last_error = error
                continue
            print(f"HTTP {error.code} {method} {path}\n{body[:800]}")
            raise
        except (urllib.error.URLError, http.client.RemoteDisconnected, ConnectionError, TimeoutError) as error:
            last_error = error
            if attempt < 4:
                print(f"  network hiccup ({type(error).__name__}), retry {attempt + 1}")
                time.sleep(2.0 * (attempt + 1))
                continue
            raise
    raise last_error


def collect_files():
    files = []
    for dirpath, dirnames, filenames in os.walk(ROOT):
        rel_dir = os.path.relpath(dirpath, ROOT).replace("\\", "/")
        if rel_dir == ".":
            rel_dir = ""
        dirnames[:] = [
            d for d in dirnames
            if d not in SKIP_DIRS and os.path.join(rel_dir, d).strip("/") != "docs/evidence"
        ]
        for name in filenames:
            if name.endswith(SKIP_SUFFIX):
                continue
            rel = (rel_dir + "/" + name).lstrip("/")
            if rel.startswith("docs/evidence/"):
                continue
            files.append((rel, os.path.join(dirpath, name)))
    return sorted(files)


def read_repo_default_branch():
    _, info = api("GET", f"/repos/{OWNER}/{REPO}")
    return info.get("default_branch") or "main"


def read_ref(branch):
    status, ref = api("GET", f"/repos/{OWNER}/{REPO}/git/ref/heads/{branch}", ok=EMPTY_REPO)
    return ref if status == 200 else None


def bootstrap_empty_repo():
    """The Git Data API refuses blobs on a repo without any commit."""
    readme = os.path.join(ROOT, "README.md")
    with open(readme, "rb") as handle:
        content = base64.b64encode(handle.read()).decode("ascii")
    api("PUT", f"/repos/{OWNER}/{REPO}/contents/README.md", {
        "message": "Initialize repository",
        "content": content,
    }, ok=(200, 201, 422))
    print("  bootstrapped with an initial README commit")


def main():
    files = collect_files()
    print(f"publishing {len(files)} files")

    branch = read_repo_default_branch()
    print("default branch:", branch)
    ref = read_ref(branch)
    if ref is None:
        bootstrap_empty_repo()
        ref = read_ref(branch)
    if ref is None:
        # Last resort: ask the API for the repo again; the commit may have landed
        # on a differently named branch.
        branch = read_repo_default_branch()
        ref = read_ref(branch)
    parents = [ref["object"]["sha"]] if ref else []
    print("parent:", parents[0] if parents else "none")
    print("head branch:", branch)

    tree = []
    for rel, path in files:
        print('  upload', rel, os.path.getsize(path))
        with open(path, "rb") as handle:
            content = handle.read()
        _, blob = api("POST", f"/repos/{OWNER}/{REPO}/git/blobs", {
            "content": base64.b64encode(content).decode("ascii"),
            "encoding": "base64",
        })
        tree.append({"path": rel, "mode": "100644", "type": "blob", "sha": blob["sha"]})
        time.sleep(0.12)

    _, tree_result = api("POST", f"/repos/{OWNER}/{REPO}/git/trees", {"tree": tree})

    _, commit = api("POST", f"/repos/{OWNER}/{REPO}/git/commits", {
        "message": "2048 Pure " + TAG + " - classic 4x4 with unlimited undo, sound and haptics toggles",
        "tree": tree_result["sha"],
        "parents": parents,
    })
    print("commit:", commit["sha"])

    main_ref = read_ref("main")
    if main_ref is not None:
        api("PATCH", f"/repos/{OWNER}/{REPO}/git/refs/heads/main", {"sha": commit["sha"]})
    else:
        api("POST", f"/repos/{OWNER}/{REPO}/git/refs", {
            "ref": "refs/heads/main", "sha": commit["sha"],
        })
    api("PATCH", f"/repos/{OWNER}/{REPO}", {"default_branch": "main"})
    print("branch main ->", commit["sha"])

    with open(APK, "rb") as handle:
        apk = handle.read()
    digest = hashlib.sha256(apk).hexdigest().upper()
    print("apk sha256", digest)

    notes = f"""## 2048 纯净版 {TAG}

经典 4×4 的原生 Android 2048，安装包约 78 KB。

### 本次改动
- 只保留经典 **4×4** 棋盘，移除了尺寸选择与多尺寸存档
- 新增 **音效开关**：移动轻短音、合并双音，可完全静音
- 移除首页「目标 2048 / 无限撤回」等宣传文案，设置里只保留版本号
- 新增震动开关，与音效开关并列

### 功能
- **无限撤回**：内存中不限步数，重启后仍保留最近 600 步
- 浅色 / 深色 / 跟随系统三档主题
- 滑动 + 合成 + 新块动画，快速连划立即打断动画
- 自动保存，进程被杀也不丢进度
- 统计、达成 2048 继续挑战、死局浮层内直接撤销

### 安装
下载 APK 直接安装，需允许「未知来源」应用安装。要求 Android 5.0（API 21）及以上。

### 校验
```
SHA-256  {digest}
```

### 验证
- 引擎 52,222 条断言全部通过
- 模拟器（Android 14）28 项行为检查全部通过，覆盖冷启动、计分、撤销、设置、音效开关落盘、深色主题、强杀重启恢复与结束浮层
"""

    status, release = api("POST", f"/repos/{OWNER}/{REPO}/releases", {
        "tag_name": TAG,
        "target_commitish": "main",
        "name": "2048 纯净版 " + TAG,
        "body": notes,
        "draft": False,
        "prerelease": False,
    }, ok=(200, 201, 422))
    if status == 422:
        _, release = api("GET", f"/repos/{OWNER}/{REPO}/releases/tags/{TAG}")

    asset_name = "2048-Pure-" + VERSION + ".apk"
    upload_url = release["upload_url"].split("{")[0] + "?name=" + asset_name
    try:
        api("POST", "", raw=apk, base=upload_url,
            content_type="application/vnd.android.package-archive", ok=(200, 201))
        print("asset uploaded")
    except urllib.error.HTTPError as error:
        print("asset upload failed:", error)

    print("release:", release["html_url"])
    print("download:", f"https://github.com/{OWNER}/{REPO}/releases/download/{TAG}/{asset_name}")


if __name__ == "__main__":
    main()




