# 来源、署名与第三方说明

## proto-re — VinTeRuS

源仓库：https://github.com/VinTeRuS/proto-re

基线：`47bfe9be6064e8b311ac95a70d44e6260f13c0c1`。

原作者 README 要求分享移植版、发布构建或使用代码时注明作者并链接原仓库。本项目遵守该要求，保留原移植归属。所核对的基线根目录没有标准 LICENSE 文件；本仓库不替 VinTeRuS 重新许可其代码。`proto-re.patch` 包含对该基线的修改及新增测试。

## LSFG 参考实现 — GreenNaugahyde / ZeldaWWHDRecompAndroid

https://github.com/GreenNaugahyde/ZeldaWWHDRecompAndroid

采用的参考文件为 `runtime/src/vk/lsfg.cpp` 与 `lsfg.h`，原文件散列记录在 `SOURCE_PROVENANCE.json`。它们被适配进 DXVK 并保留 MPL-2.0，文本见 `LICENSE-MPL-2.0.txt`；公开补丁包含这两个修改后文件的完整源码。此处没有包含 Zelda 游戏内容或其重编译代码。

## DXVK

https://github.com/doitsujin/dxvk — v2.5.3，zlib/libpng 许可证，见 `LICENSE-DXVK-ZLIB.txt`。补丁已明确标记为本地下游修改，不代表上游正式版本。

## Vulkan Memory Allocator

https://github.com/GPUOpen-LibrariesAndSDKs/VulkanMemoryAllocator — 3.5.0，MIT，见 `LICENSE-VMA-MIT.txt`。实际用于 LSFG 适配的单头文件包含在补丁中，并保留原声明。

## FFmpeg 与 FFmpegKit maintained

https://github.com/FFmpeg/FFmpeg/tree/n6.1.6

https://github.com/ffmpegkit-maintained/ffmpeg/releases/tag/v6.0.4-lts-android

源码补丁调用 FFmpeg 的 Bink/Bink audio 解码、缩放与重采样接口。测试构建使用的 free AAR 附带 LGPL-3.0；许可证见 `LICENSE-FFMPEG-LGPL-3.0.txt` 和其引用的 `LICENSE-GPL-3.0.txt`。该 AAR 包含其他库，分发二进制时须另外保留其完整声明并核对构建配置和对应源码。本仓库没有附带 FFmpeg 二进制，也不将指定一份源码 ZIP 当作完成全部二进制分发义务。

## 其余本地构建依赖

- SDL2 release-2.30.9：https://github.com/libsdl-org/SDL，zlib，见 `LICENSE-SDL-ZLIB.txt`。
- FAudio：https://github.com/FNA-XNA/FAudio，使用前按所取版本保留其许可证。
- Mesa/Turnip、libadrenotools、Vulkan 及平台头文件：由各自上游提供，本仓库未打包这些二进制。
- 汉化字体扩展需要用户自行提供字体（原开发使用 Noto Sans SC）；字体文件没有随发布提供。

## 游戏、3DM 汉化与 Lossless Scaling

Prototype 的游戏内容、原始 DLL/EXE、资源和商标属于相应权利人；原始 PC 汉化基础工作归相应 3DM 汉化作者。本仓库不再分发这些资源。

Lossless Scaling 为第三方商业软件。本仓库不含 `Lossless.dll`、其计算着色器或从中提取的网络数据。运行相关代码需要使用者自行提供自己的副本。

项目组织、集成、补全和测试署名：B 站 UP 主【风流倜傥你杰森】；AI 为辅助开发工具，不替代上游作者署名。
