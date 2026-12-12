# 永夜抄全方向触控

在 ARM64 安卓设备上通过 Winlator 运行自备的《东方永夜抄》Windows 1.00d。安卓触控层把两轴浮点位移传给 Windows 端输入适配器，原版游戏处理队友切换和场地边界。

## 安装

1. 从发布页安装 `TH08-Touch.apk`。
2. 在手机的 `Download/TH08-Windows/` 放入你现有的 `th08.exe`、`th08.dat`、`thbgm.dat`，以及发布页的 `dinput8.dll`。也可以复制原版 `th08.cfg`、`score.dat` 和 `replay/`。
3. 启用 120 FPS 时，把本项目发布版的 `touhou_hfr.ini` 和 Touhou HFR v0.13-test 提供的 `touhou_hfr.dll` 放到同一个游戏目录。本项目提供的 `dinput8.dll` 负责触控和加载 HFR。 [Touhou HFR v0.13-test](https://github.com/vittorioromeo/th12_hfr/releases/tag/v0.13-test)
4. 首次启动时允许访问 Downloads，等待 Windows 运行环境初始化。打开侧栏，选择 **启动永夜抄**。

APK 沿用 Winlator 的 `com.winlator` 包名和运行时目录，并使用本地构建签名。装有其他 Winlator 构建的设备可能遇到签名冲突。

## 120 Hz 与 120 FPS

应用会向安卓请求 120 Hz，并处理触摸屏实时派发的拖动事件。Android 11 及以上会根据游戏的 120 FPS 目标选择兼容的显示模式。Touhou HFR 在 60 Hz 的关卡更新间绘制过渡画面。屏幕刷新率和触控采样频率受手机系统与硬件控制。游戏目录中的 `touhou_hfr.log` 会记录游戏端的 `presents/s` 和 `ticks/s`。

## 操作

- 在画面右侧的触控区滑动选择菜单项，单指点按确认，双指点按返回。
- 进入可操作的关卡后自动显示 **战斗中**。在右侧触控区滑动，角色从原地按手指的相对位移向任意角度移动，按住射击。快速滑动和抬手前的最后一小段位移都会计入，低速时按队伍倍率缩小位移。**战斗** 按钮可以手动切换手势模式。
- 按住右侧 **低速** 键或在拖动时按住第二根手指。组队时，低速会切换到妖怪队友，松开后切回人类。双指都在触控板上时，抬起主指可用剩下的手指接着滑。[原版游戏手册](https://www.thpatch.net/wiki/Th08/HTML_Manual/ja)
- 右侧 **B** 放 Bomb。短按 **Esc** 暂停，长按打开运行环境菜单。

已有回放使用原版输入播放。原版 `.rpy` 的移动记录是数字方向位，使用全方向触控新录的回放可能出现轨迹不同步。

从 v0.1.5 至 v0.1.7 更新时，只需安装新版 APK。若仍使用 v0.1.4 的游戏目录，请同时替换发布包中的 `dinput8.dll` 以取消触控移速上限。

## 构建

准备 JDK 17、Android SDK 35、NDK `24.0.8215888`、CMake `3.22.1` 和 32 位 MinGW-w64，然后在 Windows PowerShell 运行下面的命令。

```powershell
.\build.ps1 -NativeCompiler 'C:\mingw32\bin\i686-w64-mingw32-gcc.exe'
```

`winlator.patch` 适用于脚本固定的 Winlator 11.2 源码版本。`guest/touch_input.c` 构建同进程输入适配器。成品写入 `dist/`，游戏程序、数据和玩家存档由各自的本地副本提供。[Winlator 源码](https://github.com/brunodev85/winlator-app/tree/f8a211ce7fd776de9a2642b45d166016876eaa86) · [触控参考](https://minadukitouka.github.io/touka-touhou-droid/)
