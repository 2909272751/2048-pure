# 本机无头模拟器（已保留，可直接复用）

这台机器没有可渲染的桌面会话（整屏截图是白的），但模拟器内部可以正常合成并截图。
验证用 Android 14（google_apis 完整镜像）、1080×1920、420dpi，端口 **5558**。

## 组件位置

| 组件 | 位置 |
|---|---|
| SDK / Emulator 37.2.13 | `C:\AndroidSdkCli`（含 `platform-tools`、`emulator`） |
| 系统镜像 android-34 google_apis x86_64 | `C:\AndroidSdkCli\system-images\android-34\google_apis\x86_64\` |
| AVD `pure2048_34` | `%TEMP%\pure2048-full\avd\`（2 核 / 2GB / `hw.gpu.enabled=no`） |

> 早先下载的 `android-33 aosp_atd` 精简镜像**已删除**：它在本机永远合成不出像素
> （UI 树正常、`screencap` 全黑），不能用于截图。

## 一键脚本

```powershell
# 建 AVD（手写 config，绕过 avdmanager 对 package.xml 的依赖）
powershell -ExecutionPolicy Bypass -File tools\emu.ps1 -Action setup

# 启动（建议放到后台作业里，否则调用进程结束时模拟器可能被回收）
powershell -ExecutionPolicy Bypass -File tools\emu.ps1 -Action start

# 状态 / 停止（停止后镜像与 AVD 保留）
powershell -ExecutionPolicy Bypass -File tools\emu.ps1 -Action status
powershell -ExecutionPolicy Bypass -File tools\emu.ps1 -Action stop
```

## 截图

```powershell
$adb = "C:\AndroidSdkCli\platform-tools\adb.exe"
& $adb -s emulator-5558 shell screencap -p /sdcard/x.png
& $adb -s emulator-5558 pull /sdcard/x.png docs\shots\x.png
```

注意首次开机后 `System UI isn't responding` 的 ANR 弹窗（模拟器太慢所致，不是 App 问题），
点 `Wait` 即可；本项目的截图都是在关掉它之后拍的。

## 本机必须绕开的坑

1. **必须用完整镜像**：aosp_atd 精简镜像 UI 树正常但截图全黑。
2. **必须关 GPU**：`hw.gpu.enabled=no` / `-gpu off`；`host` 与 `swiftshader` 均出黑图。
3. **`ANDROID_SDK_HOME` 指向不可写的 `C:\Android`**，模拟器会因
   `emu-last-feature-flags.protobuf.lock (error: 5)` 启动失败；必须覆盖到 `%TEMP%`。
4. **中文路径**：aapt2 与 emulator 都打不开含中文的路径，AVD 与构建产物都放在 ASCII 目录。
5. **`avdmanager` 不认手工解压的镜像**（缺 `package.xml`），故 AVD 由脚本直接写配置。
6. **不要动 5554 上的 TV 模拟器（AVD `ysptv`）**，那是别的任务留下的；
   本项目固定用 5558。

## 行为验证

```powershell
powershell -ExecutionPolicy Bypass -File tools\verify-app.ps1
powershell -ExecutionPolicy Bypass -File tools\verify-overlay.ps1
```

前者 22 项（冷启动、计分、撤回、设置、音效开关落盘、深色主题、强杀重启恢复），
后者 6 项（4×4 死局 → 结束浮层 → 浮层内撤销复活）。UI 树证据在 `docs/evidence/`。

