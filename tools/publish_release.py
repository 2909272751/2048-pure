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
VERSION = sys.argv[1] if len(sys.argv) > 1 else "2.1.0"
TAG = "v" + VERSION
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APK = os.path.join(ROOT, "dist", "MiniGames-" + VERSION + ".apk")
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
        except (urllib.error.URLError, http.client.RemoteDisconnected, http.client.IncompleteRead, ConnectionError, TimeoutError) as error:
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

    try:
        branch = read_repo_default_branch()
    except Exception as error:
        print("default branch lookup failed, assuming main:", type(error).__name__)
        branch = "main"
    print("default branch:", branch)
    ref = read_ref(branch)
    if ref is None:
        bootstrap_empty_repo()
        ref = read_ref(branch)
    if ref is None:
        # Last resort: ask the API for the repo again; the commit may have landed
        # on a differently named branch.
        try:
            branch = read_repo_default_branch()
        except Exception as error:
            print("default branch lookup failed, assuming main:", type(error).__name__)
            branch = "main"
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
    try:
        api("PATCH", f"/repos/{OWNER}/{REPO}", {"default_branch": "main"})
    except Exception as error:
        print("default branch patch skipped:", type(error).__name__)
    print("branch main ->", commit["sha"])

    with open(APK, "rb") as handle:
        apk = handle.read()
    digest = hashlib.sha256(apk).hexdigest().upper()
    print("apk sha256", digest)

    notes = f"""## 小游戏集合 {TAG}

### 本版改动
- **数字华容道替换华容道**：3×3 / 4×4 / 5×5 三档，合法移动洗牌保证可解；点击或滑动移动、撤回、计时、步数、每档最少步数记录，棋局自动保存
- **跳一跳重做**：重新调参让每次有效蓄力都能落到平台；3D 方块、棋子蓄力压缩、蓄力光环、完美连击 +2/+4/+6…、粒子爆裂与漂浮加分、相机跟随
- **欢乐球球重做**：环带做出顶面/厚度/高光三层，滑动带旋转惯性，球体渐变与接触阴影，橙色区域脉冲，穿越弹「+N」，死亡红闪
- 首页卡片排版修正，英文标题不再截断
- 图标更新为深色底四色方块 + 播放角

### 安装
下载 APK 直接安装，需允许「未知来源」应用安装。要求 Android 5.0（API 21）及以上。

### 校验
```
SHA-256  {digest}
```

### 验证
- 2048 引擎 52,222 条断言 + 小游戏 61 项断言全部通过
- 模拟器（Android 14）实测：数字华容道滑动计步、跳一跳蓄力落台得分 2、欢乐球球旋转下落得分 3，无崩溃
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

    asset_name = "MiniGames-" + VERSION + ".apk"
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




