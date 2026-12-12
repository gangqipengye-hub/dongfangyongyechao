# 原生版本来源与许可

本项目是非官方的 Android 触控移植。原作《东方永夜抄 ～ Imperishable Night.》及其图像、音乐、音效和游戏数据属于上海爱丽丝幻乐团（ZUN）及相应权利人。汉化内容来自使用者提供的版本。公开构建不附带这些文件。

- Android 启动器位于 `launcher/`，以 Java 和 Android SDK 编写。使用者导入数据后，菜单和设置页会从游戏文件中读取图像与音效。
- 原生引擎基于 [MinadukiTouka/th08](https://github.com/MinadukiTouka/th08/tree/0be1b3f0fd225fa8534a23a8085167b2e8cc2bf1) 的固定提交 `0be1b3f0fd225fa8534a23a8085167b2e8cc2bf1`，其上游为 [kauri-off/th08-rs](https://github.com/kauri-off/th08-rs)。上游触控实现参考了 [some100/th07](https://github.com/some100/th07) 的 reallyportable 分支。
- 本仓库的 `native/engine.patch` 在该提交基础上调整触控位移、队友切换与射击、帧间绘制、中文文本、解锁逻辑、标题资源读取及启动器衔接。v0.2.0 的启动器、原生构建脚本及引擎改动按 [GNU GPL 第 3 版或任何后续版本](LICENSE) 分发。
- 发布页的对应源码包包含已修改的引擎及其构建所需的本地文件。引擎自带的字体及第三方组件保留各自的许可，包括 `engine/i18n/fonts/OFL.txt` 以及 `engine/vendor/android-activity/` 中的许可文件。其他 Cargo 依赖的版本由 `engine/Cargo.lock` 固定。
