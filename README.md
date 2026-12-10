# 永夜抄全方向触控

在 ARM64 安卓设备上通过 Winlator 运行自备的《东方永夜抄》Windows 1.00d。安卓触控层把两轴浮点位移传给 Windows 端输入适配器，原版游戏继续处理角色速度和场地边界。

## 安装

1. 从发布页安装 `TH08-Touch.apk`。
2. 在手机的 `Download/TH08-Windows/` 放入你现有的 `th08.exe`、`th08.dat`、`thbgm.dat`，以及发布页的 `dinput8.dll`。也可以复制原版 `th08.cfg`、`score.dat` 和 `replay/`。
3. 启用 120 FPS 时，把本项目发布版的 `touhou_hfr.ini` 和 Touhou HFR v0.13-test 提供的 `touhou_hfr.dll` 放到同一个游戏目录。本项目提供的 `dinput8.dll` 负责触控和加载 HFR。 [Touhou HFR v0.13-test](https://github.com/vittorioromeo/th12_hfr/releases/tag/v0.13-test)
4. 首次启动时允许访问 Downloads，等待 Windows 运行环境初始化。打开侧栏，选择 **启动永夜抄**。

APK 沿用 Winlator 的 `com.winlator` 包名和运行时目录，并使用本地构建签名。装有其他 Winlator 构建的设备可能遇到签名冲突。

## 120 Hz 与 120 FPS

应用会为支持的屏幕请求 120 Hz，并处理触摸屏实时派发的拖动事件。Touhou HFR 将游戏的渲染目标设为 120 FPS，在 60 Hz 的关卡更新间绘制过渡画面。屏幕刷新率和触控采样频率受手机系统与硬件控制。游戏目录中的 `touhou_hfr.log` 会记录实测的 `presents/s` 和 `ticks/s`。

## 操作

- 菜单内滑动选项，单指点按确认，双指点按返回。
- 进入可操作的关卡后自动显示 **战斗中**。在画面上相对拖动即可沿任意角度移动，按住射击。拖得比角色速度快时，余下的位移会逐帧走完，抬手后也会走完已累计的位移。**战斗** 按钮可以手动切换手势模式。[触控行为参考](https://github.com/MinadukiTouka/th08/blob/v1.1.0/src/platform/touch.rs#L914-L975)
- 按住右侧 **低速** 键或在拖动时按住第二根手指。组队时，低速会切换到妖怪队友，松开后切回人类。[原版游戏手册](https://www.thpatch.net/wiki/Th08/HTML_Manual/ja)
- 左侧 **B** 放 Bomb。短按 **Esc** 暂停，长按打开运行环境菜单。

已有回放使用原版输入播放。原版 `.rpy` 的移动记录是数字方向位，使用全方向触控新录的回放可能出现轨迹不同步。

更新时，请安装新版 APK，并将同一发布版的 `dinput8.dll` 和 `touhou_hfr.ini` 放进游戏文件夹。

## 构建

准备 JDK 17、Android SDK 35、NDK `24.0.8215888`、CMake `3.22.1` 和 32 位 MinGW-w64，然后在 Windows PowerShell 运行下面的命令。

```powershell
.\build.ps1 -NativeCompiler 'C:\mingw32\bin\i686-w64-mingw32-gcc.exe'
```

`winlator.patch` 适用于脚本固定的 Winlator 11.2 源码版本。`guest/touch_input.c` 构建同进程输入适配器。成品写入 `dist/`，游戏程序、数据和玩家存档由各自的本地副本提供。[Winlator 源码](https://github.com/brunodev85/winlator-app/tree/f8a211ce7fd776de9a2642b45d166016876eaa86) · [触控参考](https://minadukitouka.github.io/touka-touhou-droid/)
