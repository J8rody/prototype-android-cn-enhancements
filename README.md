# 虐杀原形 Android 中文增强与 Bink 修复

基于 [VinTeRuS/proto-re](https://github.com/VinTeRuS/proto-re) 的开发成果与源码补丁集合，由 **B 站 UP 主【风流倜傥你杰森】**组织汉化补全、插帧优化与真机测试，并使用 AI 辅助实现。

**原始 Android 移植作者是 VinTeRuS。** 本项目保留并致谢原作者的工作，不将原移植、游戏或第三方算法称为本项目原创。

## 本次公开内容

- **Bink 音视频：**通过 FFmpeg 解码，并使用游戏原有的 RCF 文件回调读取影片；图像交给游戏渲染器，PCM 音频交给游戏提供的 BINKSND 缓冲回调。
- **中文 Android 界面：**应用名称、设置、触屏控制及相关提示的中文修改。
- **LSFG 接入与优化：**DXVK 呈现链路接入、设置、运行状态和错误处理；参考 [GreenNaugahyde/ZeldaWWHDRecompAndroid](https://github.com/GreenNaugahyde/ZeldaWWHDRecompAndroid)，相关文件保留 MPL-2.0。
- **汉化工具：**字幕审计、资源重建、字体扩展与独立验证工具源码。完整游戏资源包、抽取的对白全集、译文缓存及模型文件不在本次发布中。
- **可复核记录：**上游基线、逐文件散列、真实影片回归方法，以及给 AI 使用的帧生成工作流。

这是面向开发者的源码补丁发布。仓库不提供可直接安装的 APK，也不附带游戏文件、原游戏 DLL/EXE、生成的游戏重编译代码、影片、商业 DLL 或签名私钥。

## 文件入口

| 文件 | 用途 |
| --- | --- |
| [proto-re.patch](proto-re.patch) | 中文界面、Bink 音视频实现、测试和 FFmpeg 构建开关 |
| [dxvk-lsfg.patch](dxvk-lsfg.patch) | DXVK Android 适配与 LSFG 接入，包含实际采用的 VMA 头文件 |
| [localization-tools.patch](localization-tools.patch) | 在本地工作目录创建汉化和验证工具 |
| [prepare_workspace.py](prepare_workspace.py) | 校验基线、应用补丁并建立新的本地构建目录 |
| [BUILDING.md](BUILDING.md) | 输入、构建路径、签名与依赖说明 |
| [TESTING.md](TESTING.md) | 已验证范围和仍需测试的场景 |
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) | 上游来源、署名与许可证范围 |
| [SOURCE_PROVENANCE.json](SOURCE_PROVENANCE.json) | 来源及补丁前后的文件 SHA-256 |

## 已验证情况

2026-11-19，在联想拯救者 Y700 四代（Snapdragon 8 Elite / Adreno 830）上，使用者已确认影片画面和声音均可正常播放。独立回归对一段真实 Bink 影片完成 1073 帧解码，并向模拟的游戏音频回调提交 6,881,280 字节非静音 PCM；另有应用实机日志验证原游戏回调收到音频数据。

这些结果仅代表已测试设备和场景；完整流程、所有记忆之网影片、长时间音画同步及其他 GPU 仍需要回归。LSFG 的目标倍率不等于测得的屏幕帧率，也不保证所有设备达到 120 FPS。

## 使用前提

请自行合法取得 PC 版游戏。启用 LSFG 时还需要自行购买 Lossless Scaling，并向应用提供自己的 `Lossless.dll`；本仓库不提供该文件或其提取资源。

本项目包含多种上游许可证，不能将整个仓库当作统一的 MIT/GPL 项目。详见 [LICENSE_NOTICE.md](LICENSE_NOTICE.md)。上游 proto-re 在本次基线中没有标准根目录 LICENSE；本仓库保留其署名与链接要求，没有替原作者授予其他权限。公开源码不代表取得游戏版权方的授权。

## 致谢

- **VinTeRuS：**Prototype Android 原生移植、重编译与兼容层。
- **3DM 工作室：**既有 PC 汉化的基础工作；原汉化资源未随本仓库再分发。
- **GreenNaugahyde / ZeldaWWHDRecompAndroid：**LSFG 接入参考实现。
- **FFmpeg、DXVK、SDL2、FAudio、Vulkan Memory Allocator、Mesa/Turnip 及相关贡献者。**
- **风流倜傥你杰森与参与测试的玩家、粉丝：**汉化补全、集成优化、AI 辅助开发与测试支持。

Prototype 的游戏内容和商标属于相应权利人。仓库与原作官方没有隶属关系。
