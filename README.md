# 2048 纯净版 (2048 Pure)

## 下载

- [2048-Pure-1.0.0.apk](https://github.com/2909272751/2048-pure/releases/latest/download/2048-Pure-1.0.0.apk)（约 78 KB）

从零实现的原生 Android 2048：**零广告、零联网、无限撤回、自动存档**。
APK 约 78 KB，只申请 `VIBRATE` 一个普通权限，没有 INTERNET 权限，
因此不存在任何广告 SDK、统计 SDK 或追踪能力。

## 界面

| 浅色 | 深色 |
|---|---|
| ![浅色主页](docs/shots/01-light-home.png) | ![深色主页](docs/shots/04-dark-home.png) |

| 设置 | 5×5 | 结束浮层 |
|---|---|---|
| ![设置](docs/shots/03-settings-light.png) | ![5x5](docs/shots/06-board5-dark.png) | ![结束](docs/shots/07-gameover.png) |

## 功能

- 经典 2048 规则，标准 90% / 10% 的 2 / 4 生成概率
- **无限撤回**：整局历史都在内存里（安全上限 25 万步），重启后仍保留最近 600 步
- 6 种棋盘：3×3 / 4×4 / 5×5 / 6×6 / 7×7 / 8×8，各自独立存档、独立最高分
- 逐帧动画：滑动 90 ms + 合成弹跳 80 ms + 新块弹出；快速连划会立即打断动画
- 合成 `+N` 浮字、分数卡脉冲、可选震动反馈
- 浅色 / 深色 / 跟随系统三档主题，运行时切换
- 达成目标可继续挑战；游戏结束后可直接从浮层撤销一步
- 自动保存：每步 450 ms 防抖落盘，`onPause` 同步 flush；tmp + fsync + rename 原子写
- 统计：各尺寸最高分 / 最大方块、开局数、达成数、总步数、撤回次数、游戏时长
- 横竖屏自适应、刘海 / 手势条 insets 适配、TalkBack 描述、方向键与 WASD

## 构建

不依赖 Gradle、AndroidX 或网络，只用 SDK 自带命令行工具：

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\build.ps1
```

脚本自动探测本机 JDK 17 与 Android SDK，在 `%TEMP%\pure2048-build`（纯 ASCII 路径）
完成 aapt2 → javac → d8 → zipalign → apksigner 全流程，产出
`dist\2048-Pure-1.0.0.apk`，并打印签名校验与 badging 结果。

> ASCII 临时目录是必须的：`aapt2.exe` 打不开含中文的路径。

## 目录

```
src/com/pure2048/core/   与平台无关的游戏引擎（可 JVM 单测）
src/com/pure2048/game/   Activity、自定义棋盘 View、存档、设置弹窗
test/com/pure2048/core/  52k 条断言的自研测试
res/                     布局、主题、字符串（中/英）、图标
tools/build.ps1          完整构建与签名
tools/emu.ps1            无头模拟器一键启动/停止
tools/verify-*.ps1       行为验证（UI 自动化）
docs/EMULATOR.md         模拟器复用说明与踩坑记录
docs/GOAL-HANDOFF.md     施工记录与验证证据
```

## 引擎设计

- 状态 = 棋盘 + 分数 + 步数 + 胜负标记 + 完整撤消栈，可二进制序列化
- 每次移动返回 `MoveResult`：每个旧格子的 `src → dst` 映射、合成目标格、新块位置
  —— 视图据此做真实位移动画，而不是重绘猜测
- 行/列先压缩再合并，避免 `[2,0,2,4]` 这类经典错误

## 验证

**引擎**：52,222 条断言通过（合并规则、四方向、撤销一致性、序列化往返、坏数据拒绝、
随机对局不变量、性能 0.7–1.1 µs/步）。

**构建**：aapt2 链接、d8 dex、zipalign、apksigner v1/v2/v3 校验通过；
`minSdk 21 / targetSdk 35`，唯一权限 `VIBRATE`。

**运行**（Android 14 模拟器，1080×1920）：
- 22 项行为检查全过：冷启动、滑动计分、撤销、设置弹窗、5×5 切换（目标自动变 4,096）、
  深色主题重建、偏好落盘（theme=dark、board_size=5）、强杀重启后分数与撤回历史恢复
- 6 项结束流程检查全过：3×3 打到死局 → 结束浮层 → 浮层内撤销复活
- 全程无 `AndroidRuntime` 崩溃

## 说明

- 模拟器无法验证真实触感与屏幕刷新率，建议在真机上再滑几下确认手感
- 首次打开是“跟随系统”主题；想固定配色可在设置里切浅色/深色

