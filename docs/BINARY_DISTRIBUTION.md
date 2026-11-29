# 二进制来源状态 / Binary provenance status

当前发布使用已确认的原始 v0.67 APK，不重新生成或替换它。每个原生库的大小及散列见 provenance/release-v0.67.json。启动器源码重建只替换主 DEX；不能据此声称全部原生二进制均已从本包源码复现。

The accepted original v0.67 APK is retained. Per-library sizes/hashes are recorded in provenance/release-v0.67.json. The launcher rebuild only replaces the primary DEX and does not establish reproducibility of all native binaries.

FFmpegKit maintained AAR 来源记录 SHA-256 为 dc8cab0b42bf26f7035345145a2f4a6388fdbad4f1f9fcdaf545465595303044。原声明来自 APK，配置字符串见 provenance/ffmpeg-runtime-config.txt。曾使用的 FFmpeg 头文件源码不能证明与 AAR 内所有运行库/外部依赖完整对应；这一点仍未核实。

The recorded FFmpegKit maintained AAR SHA-256 is dc8cab0b42bf26f7035345145a2f4a6388fdbad4f1f9fcdaf545465595303044. Original APK notices and runtime configuration are retained. Previously used FFmpeg header sources do not prove complete correspondence with every AAR runtime/external dependency; this remains unverified.

MT Provider 副 DEX 保留已有集成，现存资料没有明确重分发许可；没有把游戏签名绑定代码引入本项目。游戏主库含合法游戏输入的静态重编译逻辑，生成引擎 C 与游戏输入不在源码包内。

The MT secondary DEX retains the existing integration; redistribution terms are not established in available records. Game-specific signature binding was not imported. The native engine contains statically recompiled game logic, while generated engine C and proprietary game inputs are excluded from this source snapshot.

发行证书 SHA-256 是公开元数据，私钥/密码不发布。不同签名不能直接覆盖已有安装。 / The signing certificate digest is public metadata; private keys/passwords are excluded. A different signing key cannot update the installed release in place.
