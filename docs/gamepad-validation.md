# 手柄输入与触控联合验收

2026-12-12 · 基于 [10bedd9](https://github.com/gangqipengye-hub/dongfangyongyechao/commit/10bedd967598f486a2314476e722f2e74781566f) 和 [Winlator f8a211c](https://github.com/brunodev85/winlator-app/tree/f8a211ce7fd776de9a2642b45d166016876eaa86)。移植版继续使用 0.1.6 / 38，保留原有 Windows 输入适配器和 HFR 配置。

## 选择构建目标

在仓库根目录打开 PowerShell，确保 Git、JDK 17 在 PATH 中。默认 Android SDK 位于 `$env:LOCALAPPDATA\Android\Sdk`，可用 `-AndroidSdk` 指定其他路径。首次运行需要取得固定版本的 Winlator。脚本会在 `.build` 下按补丁哈希新建独立工作树，并保留旧目录的修改。

| 目标 | 命令 | 产物 |
| --- | --- | --- |
| 仅检测手柄和触控 | `.\build.ps1 -PadCheckOnly` | `dist/TH08-PadCheck.apk` |
| 已有 v0.1.6 配套文件，只更新安卓端 | `.\build.ps1 -AndroidOnly` | `dist/TH08-Touch.apk` |
| 完整构建 | 依照根目录 README 的 PowerShell 命令 | 移植版 APK、输入 DLL 和 HFR 配置 |

检测工具需要 Python 3.9+、Android SDK Platform 35、Build Tools 34.0.0 和 JDK 17。它调用 AAPT2、javac、D8、zipalign 和 apksigner，可在已有 Winlator 源码的情况下离线构建。检测工具只用本地测试签名，不要将 `.build` 中的测试密钥用于发行。

移植版另需 Gradle 依赖、NDK 24.0.8215888 和 CMake 3.22.1。完整构建需要 32 位 MinGW-w64。移植版包名仍为 `com.winlator`，安装前核对原有签名并保留存档。手柄补丁不要求替换现有 0.1.6 的 Windows 文件。

## 手机独立检测

`dev.th08.padcheck` 支持 Android 8.0 及以上。检测程序不读取游戏目录，使用自己的缓存文件和本地设置，不申请网络、存储或蓝牙权限。先由系统配对或接入手柄，再启动检测。右侧采用移植版触控视图，左侧显示左摇杆偏移、实际输出的八个键和累计相对位移。点 **复制记录** 可以把当前按键状态、计数和最近 120 条记录复制到剪贴板。操作记录暂存在内存中。

1. 推左摇杆八个方向，检查斜向同时亮两个方向键。松开后方向键全灭。按十字键验证其优先于摇杆。
2. 逐一按 A、LB、B、Start，观察 Z、Shift、X、Esc。保持 B 或 Start，确认计数只增加一次。按住双指触控再暂停，确认射击和低速均先松开。
3. 点 **按键设置**，选择手柄，将一个动作录入为已占用的键，检查交换结果。调整死区并点确定。重开、重连后验证。两只手柄分别修改，确认不会串用。只有通用配置时，请先检查系统能否识别该设备。
4. 点右侧 **战斗**，向右推住摇杆。按住触控板时右键应灭，拖动再抬手时右键应恢复。短划后确认累计坐标保留了末段位移。触控中断开手柄再抬手，方向键应全灭。
5. 保持方向、射击和低速，分别断开蓝牙、拔出 USB、切后台或打开设置。回来后确认没有持续亮起的按键。按 **复制记录** 保存本轮结果。
6. 回到移植版后，需再设置一次键位，验证游戏菜单、实际关卡、暂停、回放及断连行为。记录机型、系统版本、手柄型号、连接方式和日志。核对系统显示刷新率及 `touhou_hfr.log` 中的 presents/s、ticks/s。

检测程序使用与移植版相同的六份输入及触控源码。构建时从 Winlator 的 ExternalController 按原文提取 12 个键位常量与三段设备识别、事件判断和按键索引方法。输出端显示按键，没有加载 XServer、Wine 或游戏。APK 的 `assets/source.zip` 包含构建所用源码和许可，解压后可用 `python build.py --staged` 重新构建。重新生成的本地测试签名可能不同。

## 测试范围

| 验证对象 | 本轮结果 | 验证范围 |
| --- | --- | --- |
| TouhouInputTest | 28/28 | 24 字节位移文件、抬手末段、快速重触、双指暂停、切换输入源、方向抵消、按键互换、固定种子 25,000 步混合输入 |
| TouhouTouchControlsTest | 7/7 | 主线触控和关卡切换回归 |
| PresentExtensionTest | 2/2 | 60 / 120 Hz 计时与排队公式 |
| PadBridgeTest | 21/21 | 主机模拟 Android 设备、事件、偏好、时钟和热插拔。含描述符、设备编号复用、短按扳机、死区和冲突 |
| 独立检测 APK | 已构建 | Android 35，min API 26。签名 v2 / v3、对齐、清单和重复构建检查通过 |
| 移植版 Android 源码 | 局部验证 | AAPT2 资源编译及手柄菜单链接、javac 和 D8。Activity 用已有 Winlator 类及部分 AndroidX / Material 接口替身校验。原有三条多语言占位符警告保留 |
| 移植版 APK | 构建受阻 | 当前环境缺少 Android Gradle Plugin 8.4.2 缓存，在线拉取也失败，未完成整包构建或安装 |
| 安卓设备与实物手柄 | 未测 | 未连接 Android 设备。Xbox、PlayStation、通用手柄的蓝牙 / USB、操作延迟、实际关卡和帧率均未验收 |

**复跑输入用例**。将检测 APK 放在 `dist`，设置 ANDROID_HOME，准备 JUnit 4.13.2 和 Hamcrest Core 1.3。以下命令会核对 APK 附带的六份共享源码与当前补丁是否一致，再复跑上述 58 项中的 56 项输入测试。JVM 模拟类只参与测试。

```powershell
python .\tools\padcheck\test.py --junit 'C:\deps\junit-4.13.2.jar' --hamcrest 'C:\deps\hamcrest-core-1.3.jar'
```

**复跑 Winlator 单测**。在已配置好 Android 构建依赖的环境中，运行以下命令，可覆盖前 37 项，包括另外两项 120 Hz 计时测试。

```powershell
$hash = (Get-FileHash .\winlator.patch -Algorithm SHA256).Hash.Substring(0, 12).ToLowerInvariant()
Push-Location ".build\winlator-$hash"
try {
    .\gradlew.bat :app:testDebugUnitTest --tests 'com.winlator.inputcontrols.Touhou*' --tests 'com.winlator.xserver.extensions.PresentExtensionTest'
} finally {
    Pop-Location
}
```
