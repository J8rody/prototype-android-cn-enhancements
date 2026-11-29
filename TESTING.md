# v0.67 验证范围

[English](TESTING.en.md)

公开源码可运行：

    powershell -File android/tests/run_touch_tests.ps1 -JavaHome C:/jdk-17 -OutputDirectory C:/out/protore-tests

34 组 JVM 回归包括输入释放、多指镜头、自动模式、菜单滚动、恢复视角、闲置渐隐、设置布局、自定义按键/组合、导入、雷达、作弊和启动恢复。齿轮与命名新增 118 项断言。测试使用 Android/Canvas/输入记录替身，不能等同真实 GPU 渲染、安卓输入法或全部机型验证。

原交付 APK 已通过 v2/v3 签名、DEX、对齐及安装布局检查。相对 v0.66 仅 AndroidManifest.xml 与 classes.dex 有变化，24 个原生库保持不变。v0.67 已得到维护者实际体验确认。实际 APK 校验值与原生库清单见 provenance/release-v0.67.json。

本次发布整理不重新替换已确认 APK，不连接设备安装。保留上述边界；未知 GPU 闪黑、未覆盖的任务状态不能写成已修复。
