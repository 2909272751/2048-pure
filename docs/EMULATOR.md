# 本机无头模拟器（验证用，已保留）

这台机器没有可渲染的桌面会话（整屏截图是白的），但模拟器内部可以正常合成并截图。
验证使用 Android 14（google_apis 完整镜像）、1080×1920、420dpi。

> **端口 5558 上的模拟器被其他会话并发使用**（对方应用会抢占前台），
> 本项目的验证一律使用专用 AVD **`mg_verify` / 端口 5560**。

## 组件位置

| 组件 | 位置 |
|---|---|
| SDK / Emulator 37.2.13 | `C:\AndroidSdkCli` |
| 系统镜像 android-34 google_apis x86_64 | `C:\AndroidSdkCli\system-images\android-34\google_apis\x86_64\` |
| 原验证 AVD `pure2048_34` | `%TEMP%\pure2048-full\avd\`（端口 5558，可能被其他会话占用） |
| 本项目专用 AVD `mg_verify` | `%TEMP%\pure2048-full\avd\`（端口 5560，2 核 / 3GB / `hw.gpu.enabled=no`） |

## 启动 / 停止

```powershell
$sdk = "C:\AndroidSdkCli"
$base = Join-Path $env:TEMP 'pure2048-full'
$env:ANDROID_SDK_ROOT = $sdk
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_HOME = $base
$env:ANDROID_AVD_HOME = "$base\avd"
$env:ANDROID_USER_HOME = "$base\home\.android"

# 启动（放到后台作业里，否则调用进程结束会被回收）
& "$sdk\emulator\emulator.exe" -avd mg_verify -port 5560 -no-window -no-audio `
    -no-boot-anim -no-snapshot -gpu off -memory 3072 -cores 2 -no-metrics

# 停止（只停这一个，不影响 5554/5558）
& "$sdk\platform-tools\adb.exe" -s emulator-5560 emu kill
```

## 首启后的固定动作

```powershell
$adb = "C:\AndroidSdkCli\platform-tools\adb.exe"
& $adb -s emulator-5560 shell settings put global hide_error_dialogs 1
& $adb -s emulator-5560 shell input keyevent KEYCODE_WAKEUP
& $adb -s emulator-5560 shell wm dismiss-keyguard
& $adb -s emulator-5560 shell svc power stayon true
& $adb -s emulator-5560 shell settings put system screen_off_timeout 1800000
```

`hide_error_dialogs` 很关键：软件渲染下 System UI 经常 ANR，弹窗会把截图压暗。

## 截图

```powershell
& $adb -s emulator-5560 shell screencap -p /sdcard/x.png
& $adb -s emulator-5560 pull /sdcard/x.png "$env:TEMP\x.png"
```

命令行里带中文路径时，Python 可能收到乱码；先 pull 到 ASCII 临时路径再 `Copy-Item`。

## 本机必须绕开的坑

1. **必须用完整镜像**：aosp_atd 精简镜像 UI 树正常但截图全黑，已删除。
2. **必须关 GPU**：`hw.gpu.enabled=no` / `-gpu off`；`host` 与 `swiftshader` 均出黑图。
3. **`ANDROID_SDK_HOME` 指向不可写的 `C:\Android`**，模拟器会因锁文件失败；覆盖到 `%TEMP%`。
4. **中文路径**：aapt2 与 emulator 都打不开含中文的路径，构建与 AVD 都放在 ASCII 目录。
5. **`avdmanager` 不认手工解压的镜像**（缺 `package.xml`），AVD 由脚本直接写配置。
6. **并发会话**：5558 可能被其他会话占用，出现“前台是别的 App / dump 到别人的 UI”，
   一律使用 5560 上的 `mg_verify`。
7. **启动闪屏与锁屏**：`am start` 后至少等 4–6 秒再点按，否则点击会被闪屏吞掉。
8. **`uiautomator dump` 偶发失败**：先 `rm /sdcard/ui.xml` 再 dump，失败就重试一次。

## 行为验证脚本

```powershell
# 2048 的 22 项行为检查（设置、音效、主题、持久化等）
powershell -ExecutionPolicy Bypass -File tools\verify-app.ps1 -Port 5560

# 2048 结束浮层 6 项
powershell -ExecutionPolicy Bypass -File tools\verify-overlay.ps1 -Port 5560
```

五款游戏的逐项人工/脚本验证记录见 `docs/GOAL-HANDOFF.md` 与 `docs/shots/`。
