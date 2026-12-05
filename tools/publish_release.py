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
import json
import os
import sys
import urllib.error
import urllib.request

OWNER = "2909272751"
REPO = "2048-pure"
TAG = "v1.0.0"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APK = os.path.join(ROOT, "dist", "2048-Pure-1.0.0.apk")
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
    try:
        with urllib.request.urlopen(request, timeout=120) as response:
            body = response.read()
            ctype = response.headers.get("Content-Type", "")
            return response.status, (json.loads(body) if "json" in ctype else body)
    except urllib.error.HTTPError as error:
        body = error.read().decode("utf-8", "ignore")
        if error.code in ok:
            return error.code, None
        print(f"HTTP {error.code} {method} {path}\n{body[:800]}")
        raise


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
        with open(path, "rb") as handle:
            content = handle.read()
        _, blob = api("POST", f"/repos/{OWNER}/{REPO}/git/blobs", {
            "content": base64.b64encode(content).decode("ascii"),
            "encoding": "base64",
        })
        tree.append({"path": rel, "mode": "100644", "type": "blob", "sha": blob["sha"]})
        print("  blob", rel)

    _, tree_result = api("POST", f"/repos/{OWNER}/{REPO}/git/trees", {"tree": tree})

    _, commit = api("POST", f"/repos/{OWNER}/{REPO}/git/commits", {
        "message": "2048 Pure v1.0.0 - ad-free native 2048 with unlimited undo",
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

    notes = f"""## 2048 纯净版 v1.0.0

零广告、零联网的原生 Android 2048，安装包仅 78 KB。

### 亮点
- **无限撤回**：内存中不限步数，重启后仍保留最近 600 步
- **零广告 / 零联网**：无 INTERNET 权限，只申请震动权限 `VIBRATE`
- **6 种棋盘** 3×3 ~ 8×8，各自独立存档与最高分
- 浅色 / 深色 / 跟随系统三档主题
- 滑动 + 合成 + 新块动画，快速连划立即打断动画
- 自动保存，进程被杀也不丢进度
- 统计、目标达成继续挑战、死局浮层内直接撤销

### 安装
下载 APK 直接安装，需允许「未知来源」应用安装。要求 Android 5.0（API 21）及以上。

### 校验
```
SHA-256  {digest}
```

### 验证
- 引擎 52,222 条断言全部通过
- 模拟器（Android 14）28 项行为检查全部通过，覆盖冷启动、计分、撤销、设置、5×5、深色主题、强杀重启恢复与结束浮层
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

    upload_url = release["upload_url"].split("{")[0] + "?name=2048-Pure-1.0.0.apk"
    try:
        api("POST", "", raw=apk, base=upload_url,
            content_type="application/vnd.android.package-archive", ok=(200, 201))
        print("asset uploaded")
    except urllib.error.HTTPError as error:
        print("asset upload failed:", error)

    print("release:", release["html_url"])
    print("download:", f"https://github.com/{OWNER}/{REPO}/releases/download/{TAG}/2048-Pure-1.0.0.apk")


if __name__ == "__main__":
    main()
