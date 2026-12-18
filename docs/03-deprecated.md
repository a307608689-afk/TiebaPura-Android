# 03 · 作废文档说明（C 类）

> **作废原因**：这批文档描述的是 HarmonyOS 官方沉浸光感体系（Navigation `title` 槽位 / Tabs `barFloatingStyle` / `systemMaterial` / `backgroundBlurStyle` / 引擎绘制扩展）。Android 侧**没有对应机制**，已被 [bdFun 沉浸材质复用指南](./02-immersive/bdFun沉浸材质复用指南.md) 的「录制—消费 + 三级降级链」整体替代。
> **处置**：不拷入本工程。原文留在上游仓库 `docs/02-immersive/`（基线 `91a2e69`），只作追溯与概念对照。

---

## 一、作废清单（4 份）

| 文档 | 上游大小 | 原用途 | 处置 |
|---|---|---|---|
| 新API26沉浸光感经验汇总 | 178KB | 官方槽位的实操口径与坑位清单 | **整体作废**（槽位不存在） |
| API 26 沉浸光感官方能力全解 | 52KB | 官方 API 参数 / 生效范围 / 算力档位 | **整体作废**（「算力档位」概念映射为 `MaterialTier`） |
| 通用-沉浸顶栏三件套 | 32KB | 顶栏 / 渐显带 / 滚动隐藏 的组合关系 | **结构概念保留，实现全换** |
| 渐显带不满宽（右缘缺一条竖带）排查与修复 | 9KB | ArkUI 绘制扩展导致的满宽缺失 | **结论保留**（见 §三） |

---

## 二、概念映射表（鸿蒙 → Android）

| HarmonyOS 侧 | Android 侧（本项目） |
|---|---|
| Navigation `title` 官方槽位 | `PageShell` 的 topBar chrome —— **挂在采集层之外** |
| Tabs `barFloatingStyle` 官方槽位 | 底栏玻璃 + BottomShade；`navigationBarsPadding()` 是安全区唯一真源 |
| `systemMaterial(ImmMaterial.tab/tabActive/dialog/bar/control)` | `Modifier.systemMaterial(shape, tier)` 语义档位 `control/bar/topBar/seg/tab/dialog` |
| `backgroundBlurStyle` 真模糊兜底 | `MaterialTier.Blur`（<API33 走软件盒模糊，Inkvol `BlurBackdrop` 移植） |
| 顶部渐显带（DDA + 绘制扩展 + 离屏合成） | `ProgressiveTopBarMaterial`：`CompositingStrategy.Offscreen` + `DstIn`（0f 白 → 0.62 白 → 1f 透明） |
| 沉浸光感「算力档位」 | `MaterialTier` 三级降级链 `Full / Blur / Solid` |
| 官方槽位 in scope / out of scope | **采样树内 / 外**：chrome 采样，页内控件一律假玻璃（防 hwui 递归） |
| `barOverlap` 的系统全宽渐变带 | 自绘 `BottomShade`：与底栏共用 alpha，**不进采样树** |
| 引擎绘制扩展 / `drawModifier` | 无等价物；Compose 用 `graphicsLayer` + `drawWithContent` + `BlendMode.DstIn` |
| 「材质不生效」三大坑（缺开关 / 覆盖层 / 背板） | 对应：`enableEdgeToEdge()` 一行、窗口背景透明（Dialog/BottomSheet）、`alpha ≤ 0.01` 门控 |

---

## 三、唯一要带走的两条结论

1. **材质层必须满宽**：`fillMaxWidth()`，不得被父容器 `padding` / `clip` 裁掉 —— 否则出现「右缘缺一条竖带」的同款症状（原症状由 ArkUI 绘制扩展造成，Android 由父容器裁剪造成）。
2. **顶栏 = 三层剥离**：材质层 / 内容层 / 滚动隐藏层；**材质只淡出不缩放**（缩放与横移全给内容层），否则采样矩形缩小会切出清晰/模糊硬边。

---

## 四、若将来要查原文

```
上游仓库 docs/02-immersive/（https://github.com/a307608689-afk/TiebaPura）
├─ 新API26沉浸光感经验汇总.md
├─ API 26 沉浸光感（Immersive Light Sense）官方能力全解.md
├─ 通用-沉浸顶栏三件套.md
└─ 渐显带不满宽（右缘缺一条竖带）排查与修复.md
```
