# 验证记录

记录日期：2026-11-19。仓库整理日期：2026-11-20。

## 独立 Bink 回归

测试源码随 `proto-re.patch` 创建在 `src/native/tests/`。测试通过游戏导入接口调用真实 Bink 解码代码，模拟 RCF I/O 和 BINKSND 缓冲回调。

输入影片由测试者从自己的游戏中取得，本仓库不附带影片。测试过 `NIS_0_2_closing.bik`，1280×576，共 1073 帧。

结果：全部 1073 帧完成解码；提交 6,881,280 字节非静音 PCM；检查了首帧/后续帧节奏、音量、静音、暂停、恢复、关闭与损坏文件回退。禁用 FFmpeg 的基线会失败，启用后的测试通过，再次运行基线仍失败。

示例（由使用者指定自己的设备序列号及输入）：

```powershell
.\src\native\tests\run_bink_test.ps1 -MoviePath C:\private\movie.bik -FfmpegIncludeDirectory C:\sdk\ffmpeg\include -FfmpegLibraryDirectory C:\sdk\ffmpeg\lib -DeviceSerial YOUR_DEVICE_SERIAL
```

## 应用真机

设备：联想拯救者 Y700 四代，Snapdragon 8 Elite，Adreno 830，使用本地自定义 Turnip 驱动。

- 用户确认 Bink 画面和声音都能播放。
- 实机片头打开 4 条音轨并提交 4,337,664 字节 PCM。
- 一次正式 FMV 的 4 条音轨合计提交 109,969,920 字节 PCM；随后仍能返回菜单/再次进入影片。
- 采用覆盖安装保留原应用数据；APK v2/v3 签名验证通过。

原本地测试 APK SHA-256：`4c12fe03a74bd25813c3141896866cd4a478cd172d95d7251aebcc9c3a7442d7`。该散列标识之前的个人测试 APK，不代表本仓库提供下载，也不代表新签名构建会产生相同文件。

## 验证边界

尚未完成所有游戏章节、所有记忆之网、长时间同步、音轨语言组合及所有前后台/跳过影片场景的穷尽测试。其他 SoC、GPU、Android 版本及驱动需要独立验证。

当前补丁使用影片帧率的时钟节奏；没有宣称实现完整的硬件音频主时钟同步。暂停、循环、缓冲积压等边界需要继续回归。

LSFG 的运行倍率、游戏 FPS、输出 Present 和屏幕刷新率必须分开验证；不能仅凭 UI 数字声称达到 120 FPS。详见 `AI_FRAME_GENERATION_WORKFLOW.md`。
