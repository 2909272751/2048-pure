# 小游戏集合 — 施工记录（单一事实源）

## 当前状态

- 应用已从单一 2048 改名为「小游戏集合」，首页为 5 张游戏卡片。
- 2048 保持原有能力（4×4、无限撤回、自动存档、动画、统计）。
- 新增：推箱子、华容道、跳一跳、欢乐球球，四款均可完整游玩并持久化最好成绩/进度。
- 全局设置：主题、音效开关、震动开关 + **震动强度三档**。
- 构建产物：`dist\MiniGames-2.0.0.apk`（约 106 KB，v1/v2/v3 签名，versionCode 3）。
- 模拟器实跑：五款游戏逐一启动与操作验证通过；真机未测（用户手机未连接）。

## 版本记录

### v2.0.0（当前）

- 改名「小游戏集合」（`app_name`，桌面显示；包名保持 `com.pure2048.game` 以保留升级关系）。
- 首页 `HomeActivity` + 自绘 `GameCard`（图标、名称、进度、无障碍描述）。
- 推箱子：7 关、滑动手势、撤回/重来、过关弹窗、BFS 验证可解、进度存档。
- 华容道：经典布局、拖动方块、撤回/重来、最少步数记录。
- 跳一跳：蓄力条、抛物线、相机跟随、完美落点 +2、最高分。
- 欢乐球球：旋转环塔、缝隙下落、橙色即死、连击计分（按公开玩法实现）。
- 震动强度：`haptics` 开关 + `haptic_strength` 0/1/2（轻/中/强，默认强），
  统一由 `Haptics` 工具类分发，2048 合并与各游戏操作共用。
- 图标改为四色方块合集样式；英文卡片副标题缩短以避免截断。

### v1.1.0

- 只保留经典 4×4、移除尺寸选择；新增音效开关；移除首页宣传文案。
- 震动强度是在 2.0.0 中补上的（用户反馈默认震动不明显）。

### v1.0.0（首版）

- 6 种棋盘、无限撤回、主题、动画、自动存档。

## 验证证据

### JVM 测试
```
PASSED: 52222   FAILED: 0        # 2048 + 统计
GAME TESTS PASSED: 48   FAILED: 0 # 推箱子/华容道/跳一跳/欢乐球球（含 7 关 BFS 可解性）
```

### 构建 / 签名
```
APK OK -> dist\MiniGames-2.0.0.apk (106.4 KB)
Verifies / v1 true / v2 true / v3 true
package: name='com.pure2048.game' versionCode='3' versionName='2.0.0'
minSdkVersion:'21'  targetSdkVersion:'35'
uses-permission: name='android.permission.VIBRATE'
application-label:'小游戏集合'  application-label-en:'Mini Games'
launchable-activity: name='com.pure2048.game.HomeActivity'
```

### 模拟器（Android 14，1080×1920，专用 AVD `mg_verify` / 端口 5560）
- 首页渲染 5 张卡片，图标与进度正确（截图 `docs/shots/10-home.png`）
- 2048：进入、滑动计分、返回正常（`11-2048.png`）
- 推箱子：输入滑动、过关弹窗 `LEVEL CLEAR`、`NEXT LEVEL` 后进入第 2 关（`12-sokoban.png`）
- 华容道：拖动一个兵后 `Moves 1`，方块与中文名渲染正确（`13-klotski.png`）
- 跳一跳：蓄力 570 ms 落到平台，得分 2（`14-jump.png`）
- 欢乐球球：连续滑动后得分 2（`15-ball.png`）
- 设置：`Vibration strength` 的 Light / Medium / Strong 三档存在；
  选择后 `shared_prefs` 落盘 `haptic_strength=2`（`16-settings.png`）
- 推箱子进度落盘：`sokoban_solved=1`、`sokoban_level=1`
- 全程 `logcat AndroidRuntime:E` 无输出

## 已被证伪的假设

1. **aapt2 能处理中文路径** — 不能；构建在 `%TEMP%\pure2048-build`（ASCII）中进行。
2. **PowerShell 5.1 按 UTF-8 读写无 BOM 文件** — 不会；脚本与文档需显式 `-Encoding UTF8`，
   Java 源码必须无 BOM（BOM 会让 javac 报“非法字符”）。
3. **首版合并算法正确** — 错；未压缩空格导致 `[2,0,2,4]` 错误，已改为先压缩再合并。
4. **aosp_atd 精简镜像可截图** — 不能；UI 树正常但 `screencap` 全黑，已删除该镜像。
5. **`-gpu host` / `swiftshader` 可截图** — 都不能；必须 `hw.gpu.enabled=no`（`-gpu off`）。
6. **同一台模拟器可以随时独占** — 不能；5558 被另一个会话并发使用（其应用会抢占前台、
   `uiautomator dump` 会抓到别人的窗口），因此新建专用 AVD `mg_verify` + 端口 5560。
7. **`Start-Process` 启动的模拟器能长期存活** — 不能；需作为后台作业运行。
8. **`git push` 可用** — 不能；Windows schannel 报 `SEC_E_NO_CREDENTIALS`，SSH key 未注册；
   发布改用 GitHub API（`tools/publish_release.py`）。
9. **无头模拟器启动即有画面** — 错；首次开机可能停在启动闪屏/锁屏，需 `wm dismiss-keyguard`
   并等待首帧；System UI 慢时会弹 ANR，用 `settings put global hide_error_dialogs 1` 规避。

## 下一步（按优先级）

1. 真机确认：安装 `dist\MiniGames-2.0.0.apk`，试五款游戏手感、音效与震动强度。
2. 若要上架：换正式 release keystore、准备商店素材、规划 versionCode。
3. 模拟器 `mg_verify` 与镜像已保留、进程需关闭；复用见 `docs/EMULATOR.md`。
4. 可选增强：胜利浮层截图、欢乐球球更多环层皮肤、跳一跳完美连击提示。

## v2.1.0（已完成并发布）

### 改动
- 华容道整体替换为数字华容道：3/4/5 阶、合法移动洗牌保证可解、点击/滑动、撤回、计时、每档最少步数、棋局自动保存。
- 跳一跳重做：平台可跳性调参（每次有效蓄力都能落到下一块）、3D 方块、蓄力压缩与光环、完美连击 2/4/6…、粒子与漂浮分、相机跟随。
- 欢乐球球重做：3D 环带（顶面+厚度+高光）、旋转惯性、球体渐变阴影、橙色脉冲、连击漂浮分、死亡红闪。
- 首页卡片排版与标题截断修正；图标改为深色底四色方块+播放角。

### 验证证据
- JVM：2048 52,222 断言 + 小游戏 61 项全过（含数字华容道 3×3 BFS 可解性、未解状态拒绝、跳一跳连击、欢乐球球计分）。
- 构建：`dist/MiniGames-2.1.0.apk` 190.4 KB，versionCode 5，v1/v2/v3 签名校验通过。
- 模拟器 5560 实测（`am start` + 输入事件 + uiautomator）：
  - 数字华容道：Moves 0 → 2（两次滑动），计时 0:20 → 0:25，3×3/4×4/5×5 切换可见。
  - 跳一跳：蓄力 700ms 落到平台，得分 2，Best 2。
  - 欢乐球球：旋转后得分 3，撞橙结束弹出 GAME OVER。
  - 首页卡片点击可进入对应游戏；设置面板正常。
  - 全程 logcat 无 AndroidRuntime 崩溃。
- 截图：`10-home`、`11-2048`、`12-sokoban`、`13-number`、`14-jump`、`15-ball`、`16-settings`。

### 新踩的坑
- 首页卡片点击失效：ScrollView 包住卡片网格会吞点击；改为网格直接挂在根布局后恢复。
- 非 exported 的 Activity 无法用 `am start` 验证；验证版本统一 exported=true（发版可再收紧）。
- PowerShell 的 `Get-Content` 默认 ANSI 会把 UTF-8 中文写成乱码；读写一律用 `[IO.File]::ReadAllText/WriteAllText` + UTF8 无 BOM。
- aapt2 会因 `res/**` 下残留的 `.thru` 文件直接报 invalid file path。