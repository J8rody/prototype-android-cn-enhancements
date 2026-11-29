# 构建与源码范围

[English](BUILDING.en.md)

本次提供当前维护的 Android Java、原生兼容层、逆向工具与补丁。已验证的启动器构建路线使用发布的 v0.67 APK 作为固定原生基底，仅重编译主 DEX。它不是完整 PC 引擎从零重建教程，也不声称输出 APK 字节完全相同。

## 启动器构建

准备 Windows PowerShell、JDK 17、Python 3、Android SDK Build Tools 36.1.0 和 android-36.1 平台。获取本次 Release 的 APK，并准备你自己的签名密钥和独立密码文件。公开仓库没有发行私钥。

    python scripts/restore_assets.py
    powershell -File scripts/build_launcher.ps1 -BaseApk C:/inputs/prototype-android-cn-v0.67.apk -KeystorePath C:/private/release.p12 -SigningPasswordFile C:/private/password.txt -JavaHome C:/jdk-17 -OutputApk C:/out/prototype-local.apk

可通过 SdkRoot、BuildToolsVersion、Platform、PythonExecutable、SigningKeyAlias 参数调整工具路径。脚本校验基底 APK SHA-256；编译主 DEX；保留已有 classes2.dex、资源和原生库；执行对齐、签名与载荷检查。MT Provider 的 Java 不进入主 DEX，避免与原 classes2.dex 重复。

更换签名后的 APK 不能覆盖本项目原签名安装，先导出存档。测试替身仅用于 JVM 检查，不会打进 APK。

## 原生部分

- src/native/：Bink、自动模式与提示、作弊、兼容接口等当前维护代码。
- android/patches/：FAudio 低延迟/节拍和 SDL 音频补丁。
- patches/dxvk-v0.67-against-android-baseline.patch：相对本地固定 DXVK Android 基线的当前差异；基线及上游来源见 SOURCE_PROVENANCE.json。根目录旧 dxvk-lsfg.patch 作为历史基线参考保留。不能直接假设当前差异可套用在未经 Android 适配的 vanilla DXVK 上。
- android/build_archive_import.ps1：独立 libarchive/liblzma 导入桥构建。需自行获取 third_party/archive-import/DEPENDENCIES.json 指定源码，按其散列校验并解压。
- third_party/SDL2/：固定的 SDL Android Java；第三方许可见 licenses/。图标以 .png.base64 存储，由 restore_assets.py 无损恢复。

完整引擎重建需要用户合法持有的游戏输入、适配的原生工具链和依赖。生成的游戏引擎 C、原版 DLL/EXE、RCF/P3D/Bink 数据与商业 Lossless.dll 不随源码发布。旧根目录 prepare_workspace.py、build_proto_re_chinese.ps1 等属于早期历史流程，不是本阶段推荐入口。
