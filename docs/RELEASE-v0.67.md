# v0.67 阶段成果 / Milestone release

**游戏文件请通过合法来源自行获取。 / Obtain game files lawfully yourself.**

## 中文说明

本次发布锁定已确认的 v0.67 阶段成果，versionCode 67，包名 com.protore.game。APK 保留原签名与已确认内容。

### 本阶段最后新增

- 启动器小齿轮支持在编辑布局中调整位置、大小，并保存到布局。
- 自定义同时按组合键和顺序组合键均支持自定义名称，重命名不改变按键动作。

### 累积新增与优化

- 中文启动管理页，可选择游戏目录、导入 ZIP/7z/RAR 游戏包，显示解压进度与关闭提醒；驱动和存档也支持三种归档格式；可恢复系统驱动。
- 六种常用动作支持按住滑动镜头，三指空白区域镜头优先；自定义键盘/鼠标按钮、组合类型、显示范围、命名及布局。
- 边缘冲刺及阈值/震动、恢复视角与自动恢复、原版风格按钮与按下动画、触屏闲置渐隐。
- Android 返回手势、暂停菜单触摸点击/滚动、菜单/加载/过场自动隐藏、特定教程抓取/特技提示。
- 统一平板式设置布局、伽马 50～300、LSFG 设置与自备 DLL 导入、低延迟音频、左右上方雷达与相邻状态 HUD。
- 独立作弊页、持续补血、点数和解锁、时间/移动/攻击/跳跃/蹬墙/滑翔/坠落分别调节、无限弹药、一击必杀和大招免蓝耗。

### 累积修复

保留 Bink 播放结束/跳过崩溃与内存池修订；修复输入残留、镜头冲突、隐藏摇杆失效、重复拥挤的设置、重新检查页面跳顶、导入路径过深及部分再次启动失败恢复。部分红米异常色彩可通过伽马设置改善。

上游 v0.3.0 本身已支持 Bink 音视频、指定 SD 卡目录和手柄震动修复。本分支仍基于 47bfe9b 的历史固定基线，并非 v0.3.0 重编译版；版本号独立。详见 README 和上游比较表。

已通过 34 组 JVM 回归（含 118 项齿轮/命名断言）、APK 签名和结构检查；保留 24 个原生库。维护者已确认体验。测试替身不等于真机输入法验证，未覆盖所有机型；部分新 Adreno 闪黑问题未解决。

## English notes

This publishes the accepted **v0.67** milestone (versionCode 67, package com.protore.game), preserving the original APK and signing certificate.

### Final additions in this milestone

- The settings gear can be repositioned and resized in the layout editor and saved with the layout.
- Both simultaneous key chords and ordered sequences support custom names without changing their input actions.

### Accumulated enhancements

- Chinese startup management, game directory selection, ZIP/7z/RAR game imports with progress and a do-not-close notice; archive driver/save imports and system-driver restoration.
- Hold-and-drag camera control on six common actions, empty-area priority for three-finger play, custom keyboard/mouse controls, chord/sequence modes, visibility scopes and layouts.
- Edge sprint threshold/haptics, manual/automatic camera recentering, original-style buttons and press animation, touch-idle fading.
- Android Back mapping, pause-menu touch click/scroll, automatic control hiding for detected menus/loading/cinematics, and specific tutorial grab/special prompts.
- Unified tablet-style settings, gamma 50–300, LSFG settings with user-supplied DLL, low-latency audio, and upper-left/right radar with adjacent status HUD.
- Separate cheat tab: continuous healing, points/unlocks, separate time/movement/attack/jump/wall-jump/glide/fall controls, unlimited ammo, one-hit kills and no-cost devastators.

### Accumulated fixes

Retains Bink end/skip crash and memory-pool work; addresses stuck inputs, camera conflicts, invisible-stick input, duplicate/crowded settings, recheck scroll jumps, deeply nested imports and specific repeat-start recovery cases. Gamma adjustment can improve reported abnormal Redmi colors.

Upstream v0.3.0 already supports Bink video/audio, its SD-card directory and controller haptic fixes. This branch still follows the historical 47bfe9b baseline; it is not a rebuilt/rebased v0.3.0. Version numbers are independent.

Validation covers 34 JVM groups including 118 gear/name assertions, APK signing and structure, with 24 native libraries retained. The maintainer accepted the milestone. Test doubles do not establish real-device keyboard behavior; not all devices were tested, and some newer-Adreno flicker remains unresolved.

## Files / 文件

- prototype-android-cn-v0.67.apk — accepted original APK / 已确认原版 APK
- prototype-android-cn-v0.67-source.zip — maintained source and documents / 源码与说明
- SHA256SUMS.txt — SHA-256 checksums / 校验值

APK SHA-256: `6d596fadb41213d0f47d430fac5582f905cc0c4e64dac1fab56193861e1d8b2a`

源代码：VinTeRuS；优化：B站-风流倜傥你杰森。 [关于与支持 / About and support](https://space.bilibili.com/1927576)
