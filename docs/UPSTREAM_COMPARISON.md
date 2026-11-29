# 与上游 v0.3.0 的比较 / Comparison with upstream v0.3.0

比较日期 / Compared: 2026-11-29。这里比较公开功能及本分支实现，不代表把上游 v0.3.0 合并到了本分支。 / This compares published features and this branch's implementation; it does not claim a merge of upstream v0.3.0.

- 本分支实际基线 / Actual branch baseline: `47bfe9be6064e8b311ac95a70d44e6260f13c0c1`.
- 上游对照 / Upstream reference: [v0.3.0](https://github.com/VinTeRuS/proto-re/releases/tag/v0.3.0), `701bb1b7a92b758a8f4a7812cf60ba17eb9c4fde`, 2026-11-26.

| 项目 / Area | 上游 v0.3.0 / Upstream v0.3.0 | 本分支 v0.67 / This branch v0.67 |
| --- | --- | --- |
| Bink | 已支持画面和声音 / Video and audio supported | 较早独立集成，含结束/跳过修复 / Earlier independent integration with end/skip fixes |
| 游戏目录 / Game directory | 包括指定 SD 卡应用目录 / Includes documented SD-card app directory | 管理页选择现有目录、三种归档导入 / Directory picker and ZIP/7z/RAR imports |
| 震动 / Haptics | 修复手柄震动初始化 / Controller haptic initialization fix | 触屏/边缘冲刺振动、档位预览 / Touch and edge-sprint feedback with strength preview |
| 触屏操作 / Touch | 上游原有控制为基础 / Original upstream controls | 多指镜头路由、自定义组合键、自动隐藏、返回手势、布局编辑 / Multi-finger camera routing, named custom chords/sequences, auto-hide, Back gesture and layout editing |
| 画面 / Graphics | 上游渲染基础 / Upstream renderer | LSFG、伽马控制、雷达位置管理 / LSFG, gamma and radar placement controls |
| 游戏辅助 / Gameplay tools | 原生游戏功能 / Native game features | 启动器作弊页及拆分倍率 / Launcher cheat tab and separate gameplay multipliers |
| 平台限制 / Platform limits | 要求 Vulkan 1.3 / Requires Vulkan 1.3 | 仍需兼容硬件/驱动，未解决全部黑屏 / Still requires compatible hardware/drivers; not every black screen is fixed |

上游贡献归 VinTeRuS 与相应贡献者。本分支的汉化、触屏、设置、归档管理及其他集成优化另行记录，不应将共同能力写成上游缺陷。 / Credit for upstream work remains with VinTeRuS and its contributors. Shared capabilities must not be presented as missing upstream features.
