# 2048 纯净版 — 施工记录（单一事实源）

## 当前状态

- 引擎 `com.pure2048.core`：完成，JVM 全量测试通过。
- Android UI：完成（经典 4×4、自定义棋盘动画、胜负浮层、设置弹窗、音效/震动开关）。
- 存档：完成（单局存档、完整撤回历史、原子写入、进程重启恢复）。
- 资源 / 主题 / 图标 / 中英文：完成。
- 构建链路：完成（纯 aapt2 + javac + d8 + zipalign + apksigner，无 Gradle）。
- 产物：`dist\2048-Pure-1.1.0.apk`（78 KB，v1/v2/v3 签名）。
- 模拟器实跑：完成（Android 14，1080×1920，28 项行为检查全过，6 张界面截图）。
- 真机实跑：**未做**（用户手机未连接）；模拟器已覆盖功能与视觉验证。

## 版本记录

### v1.1.0（当前）

- 只保留经典 4×4：删除尺寸选择、`boardSize` 偏好与多尺寸切换，存档固定 `state_4.bin`。
- 新增音效开关：`Sfx` 运行时合成两个 WAV（移动短音 / 合并双音）交给 SoundPool，开关存 `sound` 偏好。
- 删除首页副标题「目标 2048 · 无限撤回」；设置里的关于只保留版本号。
- 回归：引擎 52,222 断言通过；模拟器 22 项功能 + 6 项浮层检查全过；`sound=false` 落盘。

### v1.0.0（首版）

- 6 种棋盘 3×3–8×8、无限撤回、主题、动画、自动存档。

## 验证证据

### 引擎
```
PASSED: 52222   FAILED: 0   TIME: 182 ms
perf: 5841 moves, ~1 us/move
```
覆盖：合并链、跨空格合并、四方向、无效移动零副作用、逐步撤销一致性、
生成概率 10%、胜利/死局判定、3–8 尺寸随机对局不变量（引擎仍支持，App 固定 4×4）、
序列化往返、坏数据拒绝、同种子确定性、性能。

### 构建 / 签名
```
Verifies
Verified using v1 scheme (JAR signing): true
Verified using v2 scheme (APK Signature Scheme v2): true
Verified using v3 scheme (APK Signature Scheme v3): true
package: name='com.pure2048.game' versionCode='2' versionName='1.1.0'
minSdkVersion:'21'  targetSdkVersion:'35'
uses-permission: name='android.permission.VIBRATE'
```

### 运行（模拟器 Android 14，端口 5558）
```
checks=22 failures=0   ALL CHECKS PASSED        (tools\verify-app.ps1)
checks=6  failures=0   OVERLAY CHECKS PASSED    (tools\verify-overlay.ps1)
```
- 冷启动 → 分数 0、撤回禁用、无「目标/无限撤回」副标题
- 10 次滑动 → 分数上升、`UNDO · N` 出现；点撤销 → 分数/历史变化
- 设置弹窗 → 无尺寸选择；System/Light/Dark；震动 + 音效两个开关
- 关闭音效 → `sound=false` 落盘；无崩溃
- 切深色 → Activity 重建后分数保持，`theme=2` 落盘
- `state_4.bin`、`stats.bin` 存在
- `am force-stop` + 重启 → 分数与撤回次数完整恢复
- 4×4 打到死局 → 结束浮层（本局得分、NEW GAME / UNDO MOVE）→ 浮层内撤销复活
- 全程 `logcat AndroidRuntime:E` 无输出

### 截图
`docs/shots/`：浅色主页、浅色对局、设置、深色主页、深色对局、结束浮层。

## 已被证伪的假设

1. **aapt2 能处理中文路径** — 不能，`failed to open directory`。改为在
   `%TEMP%\pure2048-build`（ASCII）构建。
2. **aapt2 link 能读中文路径下的 android.jar** — 不能，同样复制进 ASCII 目录。
3. **PowerShell 5.1 按 UTF-8 读无 BOM 脚本/文档** — 不会，按 ANSI 读；
   脚本文档因此统一转 BOM 或读写时显式 `-Encoding UTF8`。
4. **首版合并算法正确** — 错，未压缩空格，`[2,0,2,4]` 得到 `[2,2,4,0]`；已改为先压缩再合并。
5. **随机对局 400 步必有 300 步有效** — 错，随机走法约 150 步死局；测试改为下到死局再撤销。
6. **APKPure/APKCombo 可下载参考包** — 403；`web_fetch` provider 冲突不可用。
7. **本机有现成模拟器** — 只有别的任务留下的 TV 模拟器（ysptv，5554，无触摸）。
8. **aosp_atd 精简镜像可用于截图** — 不能，UI 树正常但 `screencap` 全黑；已删除该镜像。
9. **`-gpu host` / `swiftshader` 可截图** — 都不能，全黑；必须 `hw.gpu.enabled=no`（`-gpu off`）。
10. **桌面会话可截图** — 不能，整屏白色；只能靠模拟器内部 `screencap`。
11. **avdmanager 能建手工解压镜像的 AVD** — 不能（缺 `package.xml`）；改为直接写 ini/config。
12. **`Start-Process` 启动的模拟器能长期存活** — 不能，随调用进程回收；需后台作业运行。
13. **`git push` 可用** — 不能，Windows schannel 报 `SEC_E_NO_CREDENTIALS`，SSH key 未注册；
    发布改用 GitHub API（`tools/publish_release.py`）。

## 下一步（按优先级）

1. 真机安装确认（可选）：`adb install -r dist\2048-Pure-1.1.0.apk`，重点听音效、试震动、看手感。
2. 若要上架：换正式 release keystore，规划 versionCode 递增与商店素材。
3. 模拟器已关闭，镜像与 AVD 保留；复用方式见 `docs/EMULATOR.md`。
