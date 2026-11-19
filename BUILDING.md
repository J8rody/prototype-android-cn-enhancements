# 本地复现与构建

## 1. 准备源代码

使用 Git、Python 3.11+ 与 PowerShell 7。准备以下上游源码 ZIP：

- proto-re：`47bfe9be6064e8b311ac95a70d44e6260f13c0c1`。
- DXVK：v2.5.3，对应归档注释提交 `c707d9026f33b6ab89639f154b6ac5f6326fa037`。
- SDL2：release-2.30.9，提交 `c98c4fbff6d8f3016a3ce6685bf8f43433c3efcc`。

`SOURCE_PROVENANCE.json` 保存本次实际输入归档散列及被修改文件的前后散列。脚本逐项验证被修改文件，因此不能直接对任意上游新版运行。

```powershell
python .\prepare_workspace.py --proto-zip C:\inputs\proto-re.zip --dxvk-zip C:\inputs\dxvk-v2.5.3.zip --sdl-zip C:\inputs\SDL2-2.30.9.zip --output .\workspace
```

输出目录必须不存在；发生失败时保留已创建的目录供检查。脚本不改输入源码，不下载依赖，也不自动连接设备、签名或发布。

## 2. Bink 补丁库

经过真机测试的路线是在现有 `libmain.so` / `libmain_v80.so` 后加载独立补丁库。它在引擎载入前重新注册 Bink 导入，避免重建整个主库时改变驱动加载行为。

需要 Android SDK、NDK（本次 26.1.10909125）、JDK 17，以及自行取得的 proto-re v0.2.0 APK。将 APK 放到 `workspace/apk/prototype.apk`，并把其中两个主库解压到 `workspace/apk/decoded/lib/arm64-v8a/`。APK 的预期散列为 `6b4c03a76684a171d679c444fb0c1727ee34a0a4b717924788046050a992b82b`。

需要另外取得：

- FFmpegKit maintained v6.0.4-lts-android 的 free AAR，SHA-256 为 `dc8cab0b42bf26f7035345145a2f4a6388fdbad4f1f9fcdaf545465595303044`。
- FFmpeg n6.1.6 源码 ZIP，SHA-256 为 `d86c5cce8c25050fcd0453adbeeb202d763ddd76966216f9d5270088cb1e5a7c`。

```powershell
cd .\workspace
.\apk\build_bink_patch.ps1 -FfmpegAarPath C:\inputs\ffmpeg-kit-free.aar -FfmpegSourceZipPath C:\inputs\ffmpeg-n6.1.6.zip
```

生成 `proto-re-source/build/android-bink-patch/libbink_patch.so` 和 `libbink_patch_v80.so`。脚本验证依赖散列并输出构建记录。

## 3. LSFG / DXVK

`dxvk-lsfg.patch` 是相对原始 DXVK v2.5.3 的完整本地适配补丁，已包含 Android 兼容改动，因此不要再重复应用上游 `dxvk-android.patch`。DXVK 的子模块和平台头文件需要按上游 `.gitmodules` 自行补齐；源码 ZIP 不包含子模块内容。本补丁包含 VMA 3.5.0 单头文件并保留 MIT 声明。

使用上游 `android/build-deps.sh` 作为 SDL2、FAudio 和 Android Meson cross file 的基准。对已打补丁的 DXVK 源码，以同样的 NDK/SDL2 前缀运行 Meson：

```sh
meson setup build/dxvk-android PATH_TO_PATCHED_DXVK --cross-file android-arm64.cross --buildtype release -Denable_d3d9=true -Denable_d3d8=false -Denable_d3d10=false -Denable_d3d11=false -Denable_dxgi=false -Ddxvk_native_wsi=sdl2
ninja -C build/dxvk-android
```

将生成的 `src/d3d9/libdxvk_d3d9.so` 作为下一步的 `-DxvkLibraryPath`。这里提供的是集成源码及构建入口；本仓库没有重新打包完整的跨平台依赖工具链，不能保证一次命令在任意机器上重建全部依赖。

## 4. 本地构建和签名 APK

准备 SDK build-tools 36.1.0、android-36.1 platform、JDK 17，并使用自己的 keystore、别名和本地密码文件。不要将私钥或密码提交到 Git。

```powershell
.\apk\build_proto_re_chinese.ps1 -OutputApkName 'prototype-cn-local.apk' -DxvkLibraryPath C:\build\libdxvk_d3d9.so -BinkPatchLibraryPath .\proto-re-source\build\android-bink-patch\libbink_patch.so -BinkPatchV80LibraryPath .\proto-re-source\build\android-bink-patch\libbink_patch_v80.so -FfmpegAarPath C:\inputs\ffmpeg-kit-free.aar -KeystorePath C:\private\release.p12 -SigningPasswordFile C:\private\signing-password.txt -SigningKeyAlias prototype-cn-release
```

可选 `-ExpectedSignerSha256` 用于强制校验自己的证书。不同签名的 APK 不能直接更新已安装的本项目测试包；不要为此贸然卸载含有存档的数据。公开源码使用上游图标，原游戏 EXE 中提取的图标没有随本仓库发布。

## 5. 汉化工具

汉化脚本通过 `PROTOTYPE_GAME_DIR` 读取本地游戏目录。工具保留了原开发流程，字幕缓存、人工校订 JSON、原汉化 `art.rcf`、字体和本地翻译模型等输入需自行准备，详见脚本中的输入检查。

```powershell
$env:PROTOTYPE_GAME_DIR = 'C:\games\Prototype'
python .\tools\audit_resources.py --game $env:PROTOTYPE_GAME_DIR --art .\art.rcf
```

`translate_subtitles.py` 会向 Google 翻译接口发送字幕文本；不要在不准备发送文本时运行它。`translate_offline.py` 使用本地模型。本次发布不包含原文全集和完整译文缓存，所以不能仅靠仓库内容重建个人测试版的全部汉化资源。

## 对外发布前

此仓库本身只发布源码与补丁。若自行分发编译版，需另外完成 FFmpeg、MPL 及其他依赖的对应源码/许可证要求，并独立核对游戏衍生代码的再分发权限；现有本地脚本不构成发布许可证明。
