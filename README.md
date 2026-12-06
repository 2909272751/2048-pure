# 小游戏集合 (Mini Games)

## 下载

- [MiniGames-2.1.0.apk](https://github.com/2909272751/2048-pure/releases/latest/download/MiniGames-2.1.0.apk)（约 190 KB）

一个原生 Android 小游戏合集：**2048、推箱子、数字华容道、跳一跳、欢乐球球**。
纯手写、无第三方依赖，没有广告 SDK、没有统计 SDK，也没有联网权限，
权限只有 `VIBRATE` 一个。

## 界面

| 首页 | 2048 |
|---|---|
| ![首页](docs/shots/10-home.png) | ![2048](docs/shots/11-2048.png) |

| 推箱子 | 数字华容道 |
|---|---|
| ![推箱子](docs/shots/12-sokoban.png) | ![数字华容道](docs/shots/13-number.png) |

| 跳一跳 | 欢乐球球 |
|---|---|
| ![跳一跳](docs/shots/14-jump.png) | ![欢乐球球](docs/shots/15-ball.png) |

设置面板（主题 / 音效 / 震动与强度）：

![设置](docs/shots/16-settings.png)

## 游戏

- **2048**：经典 4×4，无限撤回、自动存档、方块动画、达成 2048 可继续
- **推箱子**：7 个手工关卡（全部经 BFS 验证可解），滑动移动、撤回、重来、进度存档
- **数字华容道**：3×3 / 4×4 / 5×5 三档，保证可解洗牌，点击或滑动移动，计时 + 步数 + 最少步数记录，棋局自动保存
- **跳一跳**：按住蓄力、抛物线起跳、3D 方块与蓄力光环，完美落点连击 +2/+4/+6…，粒子与相机跟随
- **欢乐球球**：3D 环塔（顶面/厚度/高光）、滑动带惯性、球体阴影，让小球从缝隙落下，橙色区域即死，连击计分

## 全局设置

- 浅色 / 深色 / 跟随系统
- 音效开关（移动短音、合并双音，运行时合成，无音频资源文件）
- 震动开关 + **震动强度三档（轻 / 中 / 强，默认强）**
- 清除全部记录

## 构建

不依赖 Gradle、AndroidX 或网络，只用 SDK 自带命令行工具：

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\build.ps1
```

脚本自动探测本机 JDK 17 与 Android SDK，在 `%TEMP%\pure2048-build`（纯 ASCII 路径）
完成 aapt2 → javac → d8 → zipalign → apksigner 全流程，产出
`dist\MiniGames-2.1.0.apk`，并打印签名校验与 badging 结果。

## 目录

```
src/com/pure2048/core/   2048 与统计引擎
src/com/pure2048/games/  推箱子、华容道、跳一跳、欢乐球球的核心逻辑
src/com/pure2048/game/   Activity / 自定义 View / 存档 / 音效 / 震动 / 设置
test/                    JVM 测试（2048 52k 断言 + 小游戏 48 项）
res/                     布局、主题、中英文字符串、图标
tools/build.ps1          完整构建与签名
tools/verify-*.ps1       模拟器行为验证脚本
docs/EMULATOR.md         无头模拟器复用与踩坑
docs/GOAL-HANDOFF.md     施工记录与验证证据
```

## 验证

- **引擎**：52,222 条断言通过（2048 规则、撤销、序列化、随机对局不变量、性能）
- **小游戏**：61 项断言通过（推箱子规则 + 7 关 BFS 可解性、数字华容道洗牌可解性、跳一跳连击、欢乐球球下落计分）
- **构建**：aapt2 / d8 / zipalign / apksigner v1+v2+v3 校验通过；minSdk 21 / targetSdk 35
- **模拟器（Android 14，1080×1920）**：五款游戏逐一启动与操作验证——数字华容道滑动计步 2 步、跳一跳蓄力落到平台得分 2、欢乐球球旋转下落得分 3；
  震动强度选择落盘为 `haptic_strength=2`；推箱子过关进度落盘；无 `AndroidRuntime` 崩溃

## 说明

- 模拟器无法验证真实触感、音色与刷新率，建议在真机上确认手感与震动强度
- 首次打开是“跟随系统”主题；想固定配色可在设置里切换
