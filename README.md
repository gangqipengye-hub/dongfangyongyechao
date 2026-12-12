# 东方永夜抄 · 触控版

[下载 v0.2.0 测试版](https://github.com/gangqipengye-hub/dongfangyongyechao/releases/tag/v0.2.0) · Android 8.0 及以上 · ARM64

游戏引擎直接运行在 ARM64 上。启动器用 Android SDK 独立编写，从玩家提供的游戏数据读取标题背景、竖排标题、菜单图、选中状态和音效。标题页右下角的 GitHub 地址可点按。

## 安装

1. 安装发布页的 `TH08-Touch.apk`。
2. 首次打开时轻触屏幕，选择自备的《东方永夜抄》1.00d 数据 `th08.dat` 和音乐 `thbgm.dat`，也可以选择包含这两个文件的 ZIP。应用通过系统文件选择器读取文件，无需申请网络或全盘读取权限。
3. 轻触 **Start** 开始游戏。点 **Option** 可以调整触控、打开原版游戏设置或重新导入数据。

公开安装包和源码均不包含原作游戏数据。个人构建内置了数据时，可直接进入标题页。旧的 Winlator 版使用独立包名，旧版目录和存档不会自动迁移。旧版本使用说明见 [v0.1.8](https://github.com/gangqipengye-hub/dongfangyongyechao/tree/v0.1.8)。

## 操作

| 操作 | 效果 |
| --- | --- |
| 右侧空白处滑动 | 从角色当前所在位置按手指位移移动，支持任意方向。默认 100% 灵敏度，快滑不受原版移速上限约束，保留场地边界 |
| 抬手、换指 | 抬手停在当前位置。换指后按新手指的后续位移继续移动 |
| 点「切妖」或「切人」 | 在组队模式切换人类和妖怪。点按切换关闭时可按住切换 |
| 进入关卡 | 默认持续射击，抬手和切换队友时仍可开火 |
| 轻点另一侧边栏 | 释放符卡 |
| Option 中的灵敏度 | 点数值左右区域按 5% 调节，范围 50% 至 200% |

**全部解锁**默认开启，可用角色、关卡、222 张符卡和音乐室曲目。解锁模式不写入成绩和回放。想按正常进度记录，先在 Option 里关闭全部解锁。

**中文显示**支持读取简体汉化数据里的 GBK 对话、结局和符卡名称。汉化内容取决于导入的版本。保留原始菜单图片中的英文，另用中文显示选项说明。

**120 帧显示**在相邻两次 60 Hz 逻辑更新之间按同一对象的位置补画一帧。出生、消失或对象复用时避免把不同的弹幕、道具和角色拼接在一起。实际帧率受屏幕刷新率、系统调度和场景影响。需要对照检查闪烁时，可在 Option 里关闭此项，切回 60 帧显示。

## Windows 构建

使用 PowerShell 7、Git、Python 3.10 或更高版本、Visual Studio C++ 构建工具、Rust 1.98.0 MSVC、JDK 17、Android SDK 36、Build Tools 36.0.0 和 Android NDK。设置 `JAVA_HOME`、`ANDROID_HOME` 和 `ANDROID_NDK_HOME`，确保 `cargo` 与 `python` 在 PATH 中。

```powershell
rustup target add aarch64-linux-android --toolchain 1.98.0
./build-native.ps1 -Check
```

从仓库构建时，脚本会把固定版本的引擎取到 `.build/th08-native`，应用 `native/engine.patch`，运行测试并生成 `dist/v0.2.0/TH08-Touch.apk`。如使用发布页的 `TH08-Touch-source-v0.2.0.zip`，脚本直接使用其中已应用补丁的 `engine/`。首次编译仍需下载 Cargo 依赖。

如需为自己打包已持有的数据，使用下列命令，把路径改为自己的游戏目录。目录中存在 `th08.exe` 时，打包脚本会读取程序图标。

```powershell
./build-native.ps1 -GameDirectory 'D:\Games\TH08' -Check
```

个人 APK 在 `dist/TH08-Touch-v0.2.0-CN-arm64.apk`，仅用于本地安装。保存好本地签名密钥，后续覆盖安装需要相同签名。请勿提交密钥、个人安装包、游戏数据或存档。

## 代码和许可

新启动器、引擎改动和原生构建脚本使用 [GPL-3.0-or-later](native/LICENSE)。引擎版本、上游和第三方许可见 [来源说明](native/NOTICE.md)。仓库根目录的 `LICENSE` 及旧版文件中的许可继续适用于对应的旧版代码。
