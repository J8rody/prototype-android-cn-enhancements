# 作者与第三方来源 / Attribution and third-party sources

| 组件 / Component | 来源 / Source |
| --- | --- |
| proto-re | https://github.com/VinTeRuS/proto-re — fixed commit 47bfe9be6064e8b311ac95a70d44e6260f13c0c1 |
| DXVK | https://github.com/doitsujin/dxvk — v2.5.3, zlib; local Android baseline and delta recorded in SOURCE_PROVENANCE.json |
| LSFG integration reference | https://github.com/GreenNaugahyde/ZeldaWWHDRecompAndroid — MPL-2.0 notices retained in corresponding files |
| SDL2 | https://github.com/libsdl-org/SDL — 2.30.9, commit c98c4fbff6d8f3016a3ce6685bf8f43433c3efcc, zlib |
| VMA | https://github.com/GPUOpen-LibrariesAndSDKs/VulkanMemoryAllocator — 3.5.0, MIT |
| FAudio | https://github.com/FNA-XNA/FAudio — 25.10, ba876ce3be73eabd7094fa276a751ede8328b608; local pacing/latency patches |
| FFmpegKit maintained | https://github.com/ffmpegkit-maintained/ffmpeg/releases/tag/v6.0.4-lts-android — notices copied from actual APK into licenses/ffmpegkit/ |
| MTDataFilesProvider | https://github.com/L-JINBIN/MTDataFilesProvider — provider source and preserved secondary DEX integration; permission/source provenance limitations below |
| libarchive / liblzma | 3.8.11 / 5.8.4 — BSD-family / 0BSD; full notices in android/third_party/archive-import-notices.txt |

源代码/Android 移植：VinTeRuS。项目整理、汉化补全、集成优化与测试：B站-风流倜傥你杰森。感谢原版 3DM 汉化工作；其游戏资源不随此源码包发布。

Original Android port: VinTeRuS. Integration, Chinese localization work and testing: B站-风流倜傥你杰森. Credit is retained for the original 3DM translation; those game data files are excluded.

Prototype 游戏、素材与商标属于相应权利人；Lossless Scaling 属于相应权利人，不含其商业 DLL。各源码保留自身许可，见 licenses/ 和文件头。 / Game assets/trademarks and commercial Lossless Scaling remain with their respective owners; no commercial DLL is included. Individual component licenses apply.

MT Provider 的 classes2.dex 沿用已有本地集成样本，SHA-256 来源记录见 android/THIRD_PARTY_NOTICES.md；不声称来自可复现的官方发布构建。现存资料未确定其重分发许可，完整 FFmpeg 对应源码材料也尚未全部核实。公开整理保留这些不确定性，不能把“已附声明”理解为所有授权或源码对应关系已解决。 / The existing MT secondary DEX originated in a local integration sample, not a verified reproducible official build. Its redistribution terms are not established in the available record, and complete FFmpeg corresponding-source provenance remains unverified. Included notices do not resolve those gaps.
