# TiebaPura（Android 版）移植文档索引

> **这是 `docs/` 的唯一入口。**
> **本工程** = TiebaPura 的 Android 移植（Kotlin + Jetpack Compose），目标「功能与观感等价」，不追求代码逐行对应。
> **基线冻结**：TiebaPura **v2.0.2 / commit `91a2e69` / 2026-12-12**。上游此后改动只登记到 §六 差异台账，**不自动追**（防「边移植边追新」永远收不了尾）。
> **单一真源**：本目录是 Android 侧唯一真源；上游鸿蒙侧真源在上游仓库 `docs/`（<https://github.com/a307608689-afk/TiebaPura>，其 `README.md` 是上游索引）。**不双处维护**。
> 状态标记：🟢 **活文档**（随代码持续更新，改动前必读）· 📖 **参考**（查参数 / 查历史结论，很少变）· 🗄 **归档**（只读，不再更新）。
> 处置标记：**[1:1]** 上游结论原样继承（口径与语言无关，直接当规范用）· **[转译]** 结论可借、实现需 Compose 重写（一句话对照见 §三）。

---

## 0. 使用方式

0. 功能范围与发布状态见根 [README](../README.md)；移植过程方案（`plan-移植方案.md`）为**私有文档不入库**，仅本机保留。本索引解决"某件事查哪份文档"。
1. 再读两份地基：[设计与动画规范](./01-layout/TiebaPura设计与动画规范.md)（令牌 / 材质 / 动效）+ [bdFun沉浸材质复用指南](./02-immersive/bdFun沉浸材质复用指南.md)（材质机制）。
2. 遇到「鸿蒙这么做，Android 怎么办」→ 先查 §一 路由表与 §三 转译提示，再确认 [03-deprecated](./03-deprecated.md) 里没有已作废结论。

---

## 一、按问题找文档（路由表）

| 我要做的事 | 打开这份 | 直接跳到 |
|---|---|---|
| 查功能范围 / 发布状态 / 开源与发版流程 | [根 README](../../README.md) · [开源发布流程](<./05-release/TiebaPura 开源发布流程（Android 端）.md>) | 功能范围 · §四 已完成 / §五 待办 |
| 查某页在平板 / 折叠 / 小窗的列数、分栏、底栏宽、弹窗封顶 | [设备形态适配总篇](<./01-layout/TiebaPura设备形态适配总篇.md>) | §四 逐界面（3370 行逐页对账单） |
| 判断新设备（折叠 / 阔屏 / 小窗）走哪一档 | 同上 | §A 形态判定 · §B 通用口径 |
| 新页面开工前取令牌 / 间距 / 动效 / 查反例 | [设计与动画规范](./01-layout/TiebaPura设计与动画规范.md) | §2 令牌 · §5 组件 · §6 动效 · §10 反例库 |
| 材质不生效 / 渐显带参数 / 底栏玻璃 / 降级链 | [bdFun沉浸材质复用指南](./02-immersive/bdFun沉浸材质复用指南.md) | §4.7 渐显带 · 坑清单 |
| 列表掉帧 / 空白 / 整层消失 / 改滚动容器 | [楼层渲染架构](<./01-layout/帖子楼层与信息流渲染架构（List 虚拟化与整层消失）.md>) | §二十 整层消失 · §九 cachedCount |
| 图片慢 / 重复下载 / 占位图 / 降档命名空间 / 原图档 | [图片加载治理](./03-performance/图片加载治理.md) | §4 并发闸门 · §8 降档（`g_`/`pv_`）· §9 原图档（`o_`）· §10 卡片宫格无感秒加载（Android） |
| 分页不触发 / 预加载过频 / 触底不加载 | [帖子预加载](./03-performance/帖子预加载.md) | §2 剩余距离 · §3 五重兜底 · §7 参数速查 |
| 拿到用户导出的日志，要判断问题 | [诊断日志采集与导出方案](./03-performance/诊断日志采集与导出方案.md) | §15.3 排查速查表 |
| 收藏域：数据模型 / 排序 / UI 规范 | [收藏功能模块](./04-feature/收藏功能模块.md) | §2 · §3 · §10 |
| WebDAV 同步：键位 / 冲突合并 | [收藏分类坚果云同步方案](./04-feature/收藏分类坚果云同步方案.md) | §9 键位 · §11 落地记录 |
| 精选二级分类：协议 / 列数 / 容器 | [精选分类页](./04-feature/精选分类页.md) | §2 协议 · §8 容器收敛 |
| 楼中楼图片不显示 / 引用头多冒号 | [楼中楼宫格图实现](./04-feature/楼中楼宫格图实现.md) | 二 版本门控 · 五 去冒号 |
| 长按选择复制 | [长按复制功能补全](./04-feature/帖子详细页长按复制文字功能补全.md) | §4 方案 |
| 首次启动引导页 | [新手指引设计与实现说明](./04-feature/新手指引设计与实现说明.md) | §2 规格 · §4 设置映射 |
| 下拉刷新接入 / 指示器定位 | [下拉刷新](./02-immersive/下拉刷新.md) | 三 指示器定位 |
| 一镜到底 / morph 飞行层 | [一镜到底动画实现](./02-immersive/一镜到底动画实现.md) | §1 最终形态 · §4 踩坑 |
| 发版前自查 | [上架自检清单](<./05-release/TiebaPura 上架自检清单.md>) | 一 阻断项 · 二 三处一致性 |
| 查隐私政策原文 | [PRIVACY](./05-release/PRIVACY.md)（**上游同步快照 2026-12-18**，真源与历史见上游仓 `docs/05-release/PRIVACY.md`） | 全文 · §1.4 Android 权限 |
| Android 端开源 / 双仓发布 / 版本同步 / 引用标注 | [开源发布流程（Android 端）](<./05-release/TiebaPura 开源发布流程（Android 端）.md>) | §一 定稿决策 · §二 引用标注 · §五 待办 runbook · §六 发布手册 |
| 某条上游结论是否已作废 | [03-deprecated](./03-deprecated.md) | 全文 |

---

## 二、按目录浏览

> 目录按上游鸿蒙侧同款**领域六类**划分；「处置」列保留移植视角（[1:1] / [转译]）。每份文档头部同样标有 `状态 + 归属 + 最后更新`，与下表冲突时以文档头部为准。
>
> 迁移依据：材质选型 **R2 主路**（Maven `miuix-blur` + `miuix-glass 0.9.4`，自写页面壳），**R1 兜底**（`kyant0:backdrop-android`，Inkvol 已验证），**R3 只做机制参考 + 局部 vendor**（AdaptiveTeakUI：分段胶囊超限吸附、渐显带分层）。

### 根级特殊件

| 文件 | 说明 |
|---|---|
| plan-移植方案（不入库） | 私有方案真源（批次执行记录 / 验收矩阵）：含测试账号、设备备注与本机路径，仅本机保留；公开口径见根 README 与开源发布流程 |
| [03-deprecated](./03-deprecated.md) | 上游作废结论清单（C 类 4 份不拷）：HarmonyOS 官方槽位 / `systemMaterial` / `backgroundBlurStyle` 体系已被 bdFun 录制—消费体系整体替代，只留概念映射与唯一可迁移结论 |

### 01-layout 布局与形态架构（规则层）

| 文档 | 状态 | 处置 | 用途 / 关键章节 | 里程碑 |
|---|---|---|---|---|
| [设备形态适配总篇](<./01-layout/TiebaPura设备形态适配总篇.md>) **705KB ★** | 🟢 | [1:1] | **平板/折叠/小窗适配的全部答案**。§A 形态判定（判定函数组换 `WindowMetrics` / `WindowInfoTracker`，比例带与闸门顺序原样搬）· §B 通用口径 · **§四 逐界面（3370 行，逐页对账单）** · §六 七步自检 · §七 大折叠 · §八 阔直屏 · 附录 B 探针清单 | M6 主用；M2~M5 每页开工前查 §四 |
| [设计与动画规范](./01-layout/TiebaPura设计与动画规范.md) | 🟢 | [1:1] | v2.3-android：§2 令牌 / §3 材质（bdFun 体系）/ §4 布局 / §5 组件 / §6 动效 / §7 响应式 / §9 移植清单 / §10 反例库 / §11 存量例外 | 主规范 |
| [楼层渲染架构](<./01-layout/帖子楼层与信息流渲染架构（List 虚拟化与整层消失）.md>) | 🟢 | [转译] | Compose 天然虚拟化，**只带走 §二十 根因 + §九/§十/§十一** | M2 / M4 |

### 02-immersive 沉浸材质与通用交互（能力层）

| 文档 | 状态 | 处置 | 用途 / 关键章节 | 里程碑 |
|---|---|---|---|---|
| [bdFun沉浸材质复用指南](./02-immersive/bdFun沉浸材质复用指南.md) | 🟢 | [1:1] | 录制—消费模型 / 三级降级链 / 顶栏渐显带全参数（§4.7）/ 底栏玻璃与 shade / 坑清单 | 材质基准 |
| [下拉刷新](./02-immersive/下拉刷新.md) | 📖 | [转译] | Material3 `PullToRefresh`；带走「指示器与拉距解耦」 | M2 |
| [一镜到底动画实现](./02-immersive/一镜到底动画实现.md) | 📖 | [转译] | 与 Inkvol 实证合并；**飞行层进采集层** | M4 |

### 03-performance 性能与流畅度（能力层）

| 文档 | 状态 | 处置 | 用途 / 关键章节 | 里程碑 |
|---|---|---|---|---|
| [图片加载治理](./03-performance/图片加载治理.md) | 🟢 | [1:1] | §2 同步 IO · §3 专用 Session · §4 并发闸门 · §5 首帧 · §8 降档与命名空间（`g_`/`pv_`）· §9 原图档（`o_`）· **§10 卡片宫格无感秒加载（Android 实现：命中即出 / 持续预取 / 在途取消防连坐）**。语义 1:1，实现转译 | M1 |
| [帖子预加载](./03-performance/帖子预加载.md) | 🟢 | [1:1] | §2 剩余距离机制 · §3 五重兜底 · §4 分页落地 · §7 参数速查 | M2 |
| [诊断日志采集与导出方案](./03-performance/诊断日志采集与导出方案.md) | 🟢 | [1:1] | §3 架构 · §5 采集清单 · §9 开销硬约束 · §15.2 实施清单 · §15.3 排查速查表。帧采样换 FrameMetrics/JankStats，导出换 SAF | M5 |
| [v1.0.8 掉帧与空白修复](<./03-performance/TiebaPura v1.0.8首页信息流掉帧问题和空白问题修复.md>) | 🗄 | [转译] | 带走「特征桶占位估算（图数 + 标题行 + 摘要行）」 | M2 |

### 04-feature 功能模块

| 文档 | 状态 | 处置 | 用途 / 关键章节 | 里程碑 |
|---|---|---|---|---|
| [收藏功能模块](./04-feature/收藏功能模块.md) | 📖 | [1:1] | §2 数据模型 · §3 排序规则 · §10 UI 规范 | M3 / M5 |
| [收藏分类坚果云同步方案](./04-feature/收藏分类坚果云同步方案.md) | 🟢 | [1:1] | §3 关键决策 · §4 架构 · §9 键位 · §11 落地记录。**同时是鸿蒙→安卓的数据迁移通道** | M5 |
| [精选分类页](./04-feature/精选分类页.md) | 🟢 | [1:1] | §2 协议实测（`good_classify` / `cid`）· §4 页面架构 · §5 坑 · §8 容器收敛（Compose 不适用） | M3 |
| [楼中楼宫格图实现](./04-feature/楼中楼宫格图实现.md) | 📖 | [1:1] | **必读**：二 版本门控（`_client_version 22.11.1.0`，不做则楼中楼图全空）· 三 预览解耦 · 四 宫格 · 五 去冒号（两种形态） | M1 / M4 |
| [新手指引设计与实现说明](./04-feature/新手指引设计与实现说明.md) | 📖 | [1:1] | §2 规格 · §4 设置映射 · §7 坑 | M5 |
| [长按复制功能补全](./04-feature/帖子详细页长按复制文字功能补全.md) | 🟢 | [转译] | 需求 1:1，实现自研（Compose 无富文本选区） | M4 |

### 05-release 发布与合规

| 文档 | 状态 | 处置 | 用途 / 关键章节 | 里程碑 |
|---|---|---|---|---|
| [上架自检清单](<./05-release/TiebaPura 上架自检清单.md>) | 🟢 | [1:1] | 一 阻断项 · 二 弹窗↔政策↔后台三处一致性 · 六 迭代重跑项 | 发版前 |
| [PRIVACY](./05-release/PRIVACY.md) | 📖 | [1:1] | 隐私政策正文（应用内闸门 / 商店口径引用其内容，勿改文件名） | 发版前 |
| [开源发布流程（Android 端）](<./05-release/TiebaPura 开源发布流程（Android 端）.md>) | 🟢 | 自产 | 方案 C 双仓互连 / 版本同步（同名 tag + versionCode 公式）/ 3A 发布 runbook / 引用标注规范 / 仓库卫生红线 / 已完成与待办 | 开源与发版 |

### 06-archive 历史交付（只读，预留）

Android 侧暂无冻结交付文档。上游 `06-archive/` 的排序重构 v1.11、用户主页 + 黑名单 v1.12、关注列表页**不拷**，只做需求追溯；现行行为一律看 `设备形态适配总篇 §4.11`。

### shots/ 验收截图（本地资产，不入库）

真机验收截图与证据仅保留在本机 `docs/shots/`（含账号信息，不随公开仓库分发）；口径见 [开源发布流程](<./05-release/TiebaPura 开源发布流程（Android 端）.md>) §三。

---

## 三、B 类转译提示（一句话对照）

| 鸿蒙结论 | Compose 等价物 |
|---|---|
| 让位被容器当作视口边界（整层消失根因） | 让位用列表 **item**，不用 `contentPadding`；容器不挂 padding；悬浮底栏不参与视口计算 |
| `cachedCount` 与单卡创建成本权衡 | `LazyListState` 的 prefetch + `contentType`；Compose 无需 cachedCount 调参，改查「首帧 item 构建成本」 |
| 卡片瘦身 / 退场瘦身 | `Modifier.drawWithContent` + `graphicsLayer` 退场；组件粒度靠 `key` 与 `derivedStateOf` |
| 图片落地分批泵（ImgLandPump） | `Snapshot` 批量写 + 单帧上限；Compose 侧注意「批量换源引发重新解码」 |
| 一镜到底：关闭方向跟手补偿 | `morphFollowY`，飞行层按列表滚动量反向平移（Inkvol 已验证）；打开方向不跟手 |
| 下拉刷新指示器贴底排布 | Material3 `PullToRefreshBox` 的 indicator 定位；核心是**与拉距解耦**，不靠 padding 凑 |
| 特征桶占位估算 | 固定高 item + 特征桶均值（Compose 多列网格的 item 高自适应，单列长列表仍需） |
| 长按选择复制 | `SelectionContainer` 仅适用纯文本；楼层富文本需自研命中测试 |

---

## 四、验收基线（不要另写一份）

| 基线 | 用法 |
|---|---|
| 上游 `docs/README.md §一` 的 23 条路由（「我要做的事 → 打开这份 → 跳哪节」） | **Android 功能验收清单骨架**，M6 逐条打勾 |
| `设备形态适配总篇 §四 逐界面`（3370 行） | 逐页适配**结论对账**：这页在平板横屏几列、主栏多宽、底栏多宽、弹窗封顶多少。**不按实现照抄**（ArkUI 用 `WaterFlow + FlowItem 让位`，Compose 用 `LazyList/LazyGrid`） |
| `设计与动画规范 §8 接入清单` / §12 验收方法 | 每个新页面的 PR 自检 |
| `设备形态适配总篇 §六 七步自检` | 改任何布局几何后必须留痕（A 错位 / B 出屏 / C 重叠 / D 手机回归） |

---

## 五、里程碑 → 必读输入

| 期 | 范围 | 必读 |
|---|---|---|
| M0 | 工程骨架 + `Theme.kt`/`Motion.kt`/`Material.kt` + `PageShell` + 材质验收页 | 设计与动画规范 §2/§3/§6；bdFun 全篇 |
| M1 | HttpClient / 签名 / pb 解码 / 缓存 / 登录态 / 图片管线 | 图片加载治理全篇；楼中楼宫格图（版本门控）；精选分类页 §2 |
| M2 | 首页信息流 + 卡片 + 下拉刷新 + 预取 | 帖子预加载；v1.0.8（特征桶）；下拉刷新 |
| M3 | 进吧 / 吧主页 / 收藏 | 形态总篇 §4.2 §4.3 §4.8；收藏功能模块；精选分类页 §4 §5 |
| M4 | 帖子详情（9 批，plan §17）+ 图片预览 morph + 回复面板 | 楼层渲染架构 §二十/§九/§十/§十一；一镜到底；长按复制；楼中楼宫格图；**形态总篇 §4.9/§4.10/§7.5/§8.4（平板/折叠/阔直屏口径按鸿蒙源码，见 plan §17.4）** |
| M5 | 12 批 B0~B11（plan §18）：账号体系/我的页、历史/足迹、用户主页、关注列表、黑名单、消息、全站搜索、设置群收口、诊断日志、表情管理、WebDAV 同步、引导/隐私闸门 | **plan §18（方案定稿）**；[坚果云同步全篇](./04-feature/收藏分类坚果云同步方案.md)；[诊断日志](./03-performance/诊断日志采集与导出方案.md)；[新手指引](./04-feature/新手指引设计与实现说明.md)；收藏功能模块（同步键位）；形态总篇 §四 §4.11（用户主页/关注/黑名单） |
| M6 | 平板 / 折叠 / 小窗矩阵 + 收口 + 发版 | 形态总篇 §四 §六 §七 §八；上架自检；PRIVACY |

---

## 六、差异台账（上游更新不自动追）

| 日期 | 上游改动 | 是否移植 | 备注 |
|---|---|---|---|
| — | （基线 91a2e69 之后的改动登记于此） | — | — |

---

## 七、新增文档的分类规范（强制）

### 7.1 三问定目录（学上游判据，Android 版）

```
① 它是「上游 v2.0.2 冻结基线的文档 / 上游结论」吗？
   → 是：按其上游原领域目录归位（01-layout / 02-immersive / 03-performance / 04-feature / 05-release），
     并在头部与 §二 表标注处置：口径与语言无关 = [1:1]；结论可借、实现需重写 = [转译]
   → 否：继续 ②
② 它是「Android 侧自产」吗？
   - 移植范围 / 批次方案 / 验收矩阵 → 追加进 plan-移植方案.md 对应 §N，**不新建第二个清单**
   - 规则 / 口径（所有页面都要遵守） → 01-layout
   - 材质 / 通用交互机制 → 02-immersive；性能链路（图片 / 预取 / 渲染 / 诊断） → 03-performance
   - 单功能的技术事实与坑 → 04-feature；发版 / 隐私 / 上架 → 05-release
   - 一次性排障 → 先追加到所属文档坑清单；功能冻结且不再更新 → 06-archive
③ 它是「截图 / 资产」吗？ → shots/<里程碑分组>/，不与文档混放
```

**一句话判据**：上游拷贝按领域归位；自产规则进 01、能力进 02/03、功能进 04、发版进 05、完结进 06、方案进 plan、截图进 shots。

### 7.2 登记规则（新建文档必须做三件事）

1. **在本文 §二 对应目录表加一行**：文档链接 / 状态 / 处置 / 用途 / 里程碑；
2. **如果它解决了一个可描述的问题，在 §一 路由表加一条**（「我要做的事 → 打开这份 → 跳哪节」）；
3. **在文档头部写状态行**：`> 状态：🟢 / 📖 / 🗄 · 处置：[1:1] / [转译] · 来源：上游 v2.0.2 冻结拷贝（或 Android 自产）· 最后更新：YYYY-MM-DD`。

漏了第 1 步 = 文档等于不存在（没人会翻到）。禁止英文短名，文件名用中文语义名；跨目录引用一律 `./<目录>/<文件>.md`，带空格的路径用尖括号包住。

---

## 八、更新记录

| 日期 | 变更 |
|---|---|
| 2026-12-12 | 建立本索引；从上游 v2.0.2（`91a2e69`）冻结基线拷入 `01-spec` 11 份、`02-ref` 5 份；新增 `03-deprecated.md`；确立四大类处置与「上游不自动追」纪律 |
| 2026-12-13 | **M3 进吧侧收官**（plan §16）：关注吧列表收尾 + 签到协议层（`ForumSignRepository` / `ForumSignStore` / `TiebaSession` cuid+tbs）+ 一键签到浮层状态机 + 后台签到前台服务与通知（F-036~F-048 / F-050 / F-197 进吧点全落地）；**F-039 足迹改期 M5**（依赖浏览历史仓 F-202）；**实现约束登记：Compose Dialog 独立窗口在本机输入映射不可靠，自定义弹窗一律页内覆盖层**（bdFun 指南未来补坑条目）；吧主页 `ThreadList` 方案定稿（plan §16.6），精选分类页开工前必读 `04-feature/精选分类页.md` |
| 2026-12-13 | **吧主页 ThreadList 片 1 落地**（plan §16.6/§16.7）：**多形态列数随页面同步做**（验收设备平板——单列拉伸不可看；六形态矩阵收口仍留 M6）；列数按形态总篇 §4.8 终版（手机/窄窗 1、平板竖 3 横 4、「列数调整」档覆盖且已实证消费）；容器 `LazyVerticalStaggeredGrid` 瀑布流（与首页同款）；热度榜/三档排序/吧头/分页/会话恢复真机验收全过。**坑登记：`SolidSurface` 作 Row 子项时 content 禁用 `fillMaxSize`（占满剩余宽挤出兄弟节点）** |
| 2026-12-15 | **M4 方案定稿**（plan §17，未开工）：9 批拆分（批 1 协议/数据/形态底座）；**平板/六形态按鸿蒙 v2.0.2 源码口径拍板**（ThreadDetail 平板回复恒 2 列、竖屏多列/横屏分栏主栏 `屏宽/3`；SubPostDetail 平板竖 2 横 3、大折叠/阔折叠 1 列、宫格 120；评论岛源码分档；批 1 统一 `FormFactor` 并迁移现有列数页）；**文档-源码差异修正**：黄豆 122、最近黄豆 10/表情包 30、收藏表情走本地 `LocalMemeStore`、表情包面板只读、楼中楼无触底分页；§4 六形态矩阵同步改写 |
| 2026-12-15 | **M4 批 1 落地**（plan §17.9）：`FormFactor.kt` + 四页列数迁移 + `androidx.window`；协议/解码/AddPost/web tbs 扩展；详情缓存预取、点赞收藏、回复、表情、WriteGuard、本地表情/最近存储、EmojiLoader、ImageCache 原图/取消预取增强；构建成功 + 真机（平板 640dp）验收通过：竖 2 横 3 列、详情分页/排序/只看楼主/缓存、点赞+取消、收藏 add/remove、web tbs（c.tieba 回退）、表情双源 122；AddPost 真实发帖留待批 5 首验 |
| 2026-12-15 | **M4 批 2 落地**（plan §17.10）：`ThreadDetailScreen` + `DetailSkeleton` + `ThreadOpenTarget` 四入口接线 + 详情路由/返回键；真机（平板）验收：竖屏主楼通栏+回复 2 列、横屏分栏、101 楼分页到底、只看楼主 25 楼、返回首页；沉浸阅读因设备设置关闭待复测 |
| 2026-12-15 | **M4 批 3 落地**（plan §17.11）：`RichText`（行内表情/链接/表情包/长按复制 A11 降级）、`DetailImageGrid`、`DetailOverlays`、`FavoritePickerSheet`；详情楼中楼预览/补赞、点赞/收藏/归类、收藏刷新广播；真机抽验表情渲染、楼中楼预览、跳楼弹窗、点赞切换恢复 |
| 2026-12-15 | **M4 批 4 方案补充**（plan §17.13，未开工）：morph 改为 Inkvol 蓝本自绘优先并按本软件场景优化；ITGSA SharedView Kit 系统通道单独后置，不进批 4，仅保留 `MorphTransition` 抽象预留 |
| 2026-12-15 | **M4 批 4 落地**（plan §17.14）：`PreviewMorphController` 五阶段 + `MorphLayer` + `ImagePreviewLayer`（pager/缩放/双层交接/720/原图/保存/收藏）+ `GalleryWall`（多选）+ `ImageSaver` + 相册卡/九宫格入口 + 锚点回报；真机抽验宫格→预览、九宫格→图墙、图墙多选；构建通过 |
| 2026-12-15 | **M4 批 5 落地**（plan §17.15）：`ReplySheet`（常驻挂载 + spring morph + 输入/表情↔键盘/@/发送 + 黄豆 122/最近 10/长按气泡 + 二次确认 + WriteGuard，材质按鸿蒙无玻璃 manualGlass）+ 三处回复入口 + 热刷新落位 + 设置「回复不再提示」；真机抽验须知弹窗→面板打开；构建通过 |
| 2026-12-15 | **M4 批 6 落地**（plan §17.16）：回复面板图片与表情包 —— Photo Picker 选图（≤9/5MB/缩略图 + ×）、上传链 → 带图发布、只读表情包面板、本地收藏 tab、最近表情 30、引用已有图不重传、长按气泡；构建通过已装机 |
| 2026-12-15 | **M4 批 7 落地**（plan §17.17）：`SubPostDetailScreen` 楼中楼详情页（父楼层 + 评论瀑布流、形态列数、focusCommentId 按需翻页定位、回复面板复用与父楼层回写、图片预览）+ 详情入口接线 + 路由层；构建通过（设备断开未安装） |
| 2026-12-15 | **M4 批 8A 落地**（plan §17.18）：`ComposeThreadScreen` 发帖页 + 吧主页 FAB 接线 + 路由层；F-067 按下预取（ThreadCard 60ms/12dp、ThreadDetailRepository.shared、首页/吧列表/搜索卡片）；构建通过已装机 |
| 2026-12-16 | **M4 批 9 落地**（plan §17.20）：多形态代码口径对齐（FormFactor 阔直屏全屏越过窄窗闸门、SubPostDetail 横屏分栏左 420 + 间距 8 + 宫格 120 + 面板宽固定、ThreadDetail 分栏切换过渡 100/160ms）、清理临时打点、规范附录 A 新增 A26~A30；构建通过已装机，六形态真机走查待用户 |
| 2026-12-16 | **M5 方案定稿（plan §18，未开工）**：12 批 B0~B11（B0 横切地基：`TiebaApp` 启动初始化收口 / `SettingsStore` 键与默认值对齐 + 旧值迁移 / 页内覆盖层组件替换 Compose `Dialog` / 单一返回路由栈 / Icons / `FormFactor.isWideBarFlatDevice`）；**源码差异修正 12 处 + 上游 4 个 bug 修复**；**用户拍板 10 项全按推荐**（多账号全量保留加密、WebDAV 密码加密、表情管理双入口、四处保留确认弹窗、默认值与键格式全部对齐鸿蒙口径、同步伴随键改名迁移、顶部分段复用 `FeedTab`、搜索历史不做、清除云端 DELETE 失败即停、拖拽排序先自研）；规范附录 A 新增 A31~A36 |
| 2026-12-16 | **M5 B0 落地**（plan §18.11）：`TiebaApp` 收口全部存储 init；`SettingsStore`/`FavoriteStore` 键与默认值对齐 + 旧键迁移；`OptionSheet`/`ConfirmDialog` 改页内覆盖层 + `TpInputDialog`；`TopRoute` 单一返回路由栈；9 个新图标；`isWideBarFlatDevice`；字号全局生效（`FontSizeSwitch`）；构建通过 + 平板真机冒烟（首页/我的/设置/个性化/弹窗/返回栈/字号落盘）全部正常；备份 `backup/back_b0_20261216/` |
| 2026-12-16 | **M5 B1 落地**（plan §18.12）：多账号 `AuthManager`（加密库 `tp_auth`，旧单账号自动迁移）+ `AccountSwitcher`（epoch 广播 / 凭证失效 / 详情缓存清 / 会话清）；`HomeCache`/`FollowForumCache`/`FollowFeedStore` 账号分键；`ProfileRepository.fetchUserStats` + `FollowUserRepository`；`MineScreen` 重写（真实头像/三统计 60s 节流/7 入口/退出登录）；`AccountManagerScreen`（切号/重登/移除/添加账号，双入口）+ `TopRoute.AccountManager`；`LoginScreen` 走 `loginWith` + 广播；设置账号卡真实头像 + `logout()` 语义；`RootTabs` Tab 按 `accountEpoch` 重建；个人内容/用户主页/关注列表入口暂为占位 toast（B2/B3a/B3b）；构建通过 + 平板真机验收（迁移、统计 65/16/93、账号管理、退出→切回、设置子页、首页回归）；备份 `backup/back_b1_20261216/` |
| 2026-12-16 | **M5 B2 落地**（plan §18.13）：`HistoryStore`（`tieba_personal_history_{uid}`，串行写入/同帖去重置顶/上限 50/按账号隔离/`revision` 广播）；`PersonalContentRepository`（pb `userpost` 我的帖子 + JSON `userAgree` 我的点赞 + 本地缓存）；`PersonalContentScreen`（三模式单列表、瀑布流、下拉刷新、触底追加、历史实时重读）；详情页首屏成功写历史；进吧「我的足迹」横滑区块（头像补齐 + 长按删除确认）；`TopRoute.Personal` 路由；构建通过 + 平板真机验收（落库/去重/列表/足迹删除/空态）；本批未做改动前备份 |
| 2026-12-16 | **M5 B3a 落地**（plan §18.14）：`TiebaProto` 扩展 profile 字段 + `setUserBlack` schema/错误解码；`UserProfileRepository`（资料缓存 / follow·unfollow / block 写 `blacklist_perm` / 他人关注吧 `friend_uid`）+ `UserProfileScreen`（顶栏排序·盾牌·关注胶囊、Header、两段真玻璃胶囊对滑 320/420 + 手势拖动、帖子排序落盘与翻页、关注乐观更新/取关确认/拉黑三开关弹窗）；`UserProfileEntry` 接线详情主楼·楼层·楼中楼与楼中楼页作者；我的页本人主页入口；`RootTabs` 路由 z 序按返回栈递推（修详情→主页被盖住）；顶栏 44dp 贴状态栏修正；`TpBottomBar` 误改已完整回滚；构建通过 + 手机 M261DB 真机验收 |
| 2026-12-18 | **M5 B3b 落地**（plan §18.15）：`TiebaProto` `userMuteQuery` 协议；`FollowUserRepository` 粉丝/互关分页；`BlacklistRepository`（JSON `userBlackPage` 优先 + pb `userMuteQuery` 回退 + revision 广播）；`unblockUser` / `clearBlacklistPerm` / `MineSession.updateFollowUserCount`；`FollowListScreen`（互关切换、4 档排序、编辑态批量串行取关、下拉刷新、翻页）；`BlacklistManagerScreen`（4 档排序、PermDialog 三开关、批量串行解除、空态/错误）；`ShieldSettingsScreen` 接入设置 `shield` 子页；`TopRoute.FollowList/Blacklist`；构建通过 + 手机 M261DB 真机验收；备份 `backup/back_b3b_20261218/` |
| 2026-12-18 | **M5 B4 落地**（plan §18.16）：`MessageRepository`（`replyme/atme` 解析、`stripHtml`）；`MessagesSession`（60s TTL 模块缓存 + 换号清空）；`MessagesScreen`（回复/提到我的 `FeedTab` 胶囊、瀑布流窄卡、下拉刷新、触底加载、四态）；`ThreadOpenTarget` 消息字段；详情页消息定位（直接楼层 / 楼中楼探测 + 独立协程自动拉起 / 逐页翻找上限 + toast）；`SubPostDetailScreen` 兜底匹配；Tab 3 替换占位；构建通过 + 手机 M261DB 真机验收；备份 `backup/back_b4_20261218/` |
| 2026-12-18 | **M5 B5 落地**（plan §18.17）：`GlobalThreadSearchRepository`（全站搜贴 `c/s/searchpost`）；搜吧/搜人 `blank_type` 换 UA/no-cache 兜底重试；`SearchScreen`（搜索栏 36/40/36、单次聚焦+imePadding、底部三模块胶囊对滑、三模块独立状态+代际 token+空页保护、引导态、推荐/相关吧/用户分组、五类结果卡、页脚三态/空态/错误重试、瀑布流）；首页搜索圆钮入口 + `TopRoute.Search` + 吧/贴/人跳转；构建通过 + 手机 M261DB 真机验收；备份 `backup/back_b5_20261218/` |
| 2026-12-18 | **M5 B6 落地**（plan §18.18）：设置一级「软件设置」+7 行图标/文案对齐；更多页（新手指引重看重置标记 + 诊断分组：开关/标准·详细内联点选/状态行/SAF 导出/清除确认 + `DiagBeacon` 门面）；使用习惯重排 + 图标 + 回复间隔即时生效 + 阔直屏直板专属关闭自动旋转（requestedOrientation）；个性化 6 行独立卡片（A 方框/Moon/Sun/Grid/Bookmark/Star、双开关互斥、移除回复不再提示）；字号页重写（气泡/预览卡/底部控制条/整页左右滑切档）；`SettingsComponents` 行可选 icon；构建通过 + 手机 M261DB 真机验收；备份 `backup/back_b6_20261218/` |
| 2026-12-18 | **M5 B7 落地**（plan §18.19）：`data/diag/` 完整实现（`DiagTypes`/`DiagRecorder` 环形缓冲 + dropped/`DiagEnv` 首行环境/`DiagFrameSampler` 帧采样/`DiagBeacon` 门面 + 30min 自动关 + PSS）；`SettingsStore` 补 `diag_last_export`/`diag_crash_pending_ts`；`TiebaApp` 崩溃护栏（`crash_logs/crash_<ts>.log` 留 3 份 + 200 条尾快照 + pending 标记 + URL query 过滤）；打点 `HttpClient` req/ok/fail、`TpAsyncImage` img/fail、Tab/路由 scene enter/leave、设置项 ui/set；更多页导出/清除清标记；构建通过 + 手机 M261DB 真机验收（开启→看帖/搜索/滑动→175 条→SAF 导出 JSONL 183 行（env+事件）→清空→关/标准还原）；备份 `backup/back_b7_20261218/` |
| 2026-12-18 | **M5 B8 落地**（plan §18.20）：`LocalMemeStore` 对齐（上限 100 / `importBatch` 倒序重排 / `mergeForSync` 本地顺序优先 + `revision` + 写操作 `FavSyncManager.notifyDataChanged()` 占位）；`MemeManagerScreen`（3 列宫格、编辑勾选/全选/移除(N)、长按 350ms 拖拽排序、空态）；双入口（ReplySheet 表情面板齿轮 + 设置一级「表情管理」行）+ `TopRoute.MemeManager`；`ReplySheet` 黄豆收藏（`REPLY_EMOJI_FAVS` 上限 50：黄豆 tab 收藏/全部黄豆分组、长按气泡=放大+收藏/取消按钮；**偏差登记：不再「松开即插入」**）；`TpTopBar` trailingText；本地 tab 每次进入重读；构建通过 + 手机 M261DB 真机验收（拖拽换位/勾选/批量移除/空态、双入口、收藏/取消分组实时增删，测试偏好已清理）；备份 `backup/back_b8_20261218/` |
| 2026-12-18 | **M5 B11 收口（M1~M5 全部收官）**（plan §18.23）：打点清理（TP_ADPB/TP_ADJS/TP_JUMP 三块临时诊断整块删除，干净包）；五维度走查（RoundIcon/RoundBtn 补无障碍 desc 7 钮；返回键/触觉/剪贴板/转场核对无缺口）；空错态矩阵代码层核对（10 列表页三态全覆盖）；六形态走查（横屏旋转真机：首页三列/详情分栏/预览/底栏 rootBackdrop 无漂移；宽屏档代码层）；**§6 逐页验收矩阵 30 行全部 ✓**；M2/M3/M4 真机回归无崩溃；规范附录 A 追加 A33~A35；构建通过 + 真机验收；备份 `backup/back_b11_20261218/` |
| 2026-12-18 | **回复带图优化**：超 5MB 原图先本地压缩再上传（EXIF 回正 + 长边≤4096 降采样 + JPEG 80/60/45/35 逐档 + 仍超限减半重试；压不进才跳过；≤5MB 原样直传零损失），相机直出大照片不再被拒；备份 `backup/back_replyimg_20261218/` |
| 2026-12-18 | **B10 补充**：对齐鸿蒙「重复点击回顶+刷新」——底栏重复点「首页」→ 回顶+按当前 feed 刷新（用户真机确认）；吧主页三档重复点当前排序 → 回顶+刷新（真机验证）；精选分类页同分类胶囊 → 仅回顶；修复进吧页底栏玻璃材质内容右偏（根因：底栏采样页内 PageShell backdrop，重建型 Tab 切回重建时图层坐标漂移；改为 RootTabs 根层自建 `rootBackdrop` 录制 Tab 页面容器、底栏固定采样它）；进吧↔首页往返截图一致；备份 `backup/back_b10b_20261218/` |
| 2026-12-18 | **M5 B10 落地**（plan §18.22）：新增 `ui/page/OnboardingScreen.kt`（4 步指引：隐私/产品介绍/个性化/内容与阅读，F1 对向平移+错峰进场+进度点；深色三档接 DarkSwitch 即时换肤、沉浸阅读/吧主页排序/仅推荐关注/字号 6 档全映射既有键零新键；完整隐私政策页内覆盖层）+ `PrivacyGateScreen`（政策版本落后全屏闸门，不同意退出）；`PRIVACY_POLICY_VERSION/URL` 与鸿蒙同源同值；`MainActivity` 首帧分流 + `privacyOk` 重读修正（走完指引被闸门误拦的真机 bug）；设置更多页「新手指引」重放 → RootTabs 内 `zIndex(10f)` 覆盖层（老用户口径「已同意，继续」，返回收起，不重置隐私版本）；仅推荐关注变化清首页缓存+重载推荐流（HomeCache.clearFeed + HomeSession.prefRev）；构建通过 + 手机 M261DB 真机验收（首启四步/深色换肤/字号预览/完成进主界面/闸门弹卡同意/重放打开与收起，重放层点击用户真手确认正常）；备份 `backup/back_b10_20261218/` |
| 2026-12-18 | **M5 B9 落地**（plan §18.21）：`HttpClient.requestCustom` 独立通道；`data/sync/` WebDavClient（PROPFIND/MKCOL 幂等/PUT/GET 304/DELETE、DavError 分类、网络重试）+ SyncConfigStore（tp_sync 加密库，密码 AES256）+ FavSyncStore（favorites/{uid}.json + memes.json 双文件、LWW 合并 D1~D12、稳定指纹 skip PUT、409 逐层 MKCOL、3 连败冷却）+ FavSyncManager（冷启动恢复/2min 防抖/15s 启动延迟/退后台收口/WiFi 三态门禁）；`SyncSettingsScreen`（开关×2 + 值行×5 + 危险区清除云端 + 页内输入弹窗）；`FavoriteStore` 补 `u`/写通知/`writeBackSynced`/`revision`；收藏页元数据实时重读；`TpDoubleInputDialog`；构建通过 + 手机 M261DB 真机验收（真实坚果云：测试连接已连接/目录自动创建、自动+手动同步成功、清除云端→DELETE+重新上传成功）；备份 `backup/back_b9_20261218/` |
| 2026-12-18 | **目录重组为领域六类**：撤销处置维度的 `01-spec` / `02-ref`，18 份文档按上游领域归位（`01-layout` 3 / `02-immersive` 3 / `03-performance` 4 / `04-feature` 6 / `05-release` 2），处置信息降级为 §二 表「处置」列与文档头标记；两份地基自根移入 `01-layout` / `02-immersive`；`m0/` 截图 244 个（241 png + 1 jpg + 2 xml 临时件）迁 `shots/` 三组（m0-m2 38 / m3-m4 94 / m5 112）；新增 §一 路由表与 §七 三问判据；plan 内 34 行 `docs/m0/` 截图引用与全部 `01-spec/`、`02-ref/` 路径同步改齐；拷贝件内部互链（按上游域路径书写）随归位自动修复。整理前快照：`docs_snapshot_20261218/`（校验无误后可删） |
| 2026-12-18 | **开源准备第一批落地**（方案 C 定稿，见 [开源发布流程](<./05-release/TiebaPura 开源发布流程（Android 端）.md>)）：根目录新增 `LICENSE`（GPL-3.0，与鸿蒙仓同文）/ `README.md`（双端导航 + 致谢 5 行）/ `NOTICE.md`（依赖 + 运行时内容源）；`.gitignore` 补齐（backup / tools / plan / shots / 签名材料等红线）；Gradle Wrapper 9.6.0 入库；**内置离线表情包下架**（`assets/emoji` 122 张移 `backup/emoji_offline_20261218/`，EmojiLoader 网络路径接管，素材不再随包分发）；鸿蒙仓 README 加平台导航与表情来源致谢；应用内「联系我们」改双端仓库并列 |
| 2026-12-18 | **开源准备第二批（公开化）**：全库敏感信息扫描清理（`03-deprecated.md` 2 处 / 本索引 1 处本机路径改上游仓库 URL；私有索引快照存 `backup/docs_README_private_20261218.md`）；**canonical 隐私政策补 §1.4 Android 权限表 / §六 WebDAV 说明 / 附录 B 行**（应用内政策同步修正权限清单与 Manifest 一致，非实质变更不 bump 政策版本）；`PRIVACY.md` 改为上游同步快照；新增 `.github/workflows/release.yml`（tag v* → 版本注入 → assembleDebug → Release 双端互链）；git 初始化首提交 + 建远端 `TiebaPura-Android` 推送 |
| 2026-12-18 | **独立更新口径 + 应用内致谢页 + v2.0.4 首发**：发版改**安卓单仓模式**（自定版本线、Release 仅 APK、正文带鸿蒙仓链接；取消双仓同名 tag 同步），流程文档 §一/§五/§六 同步收敛；`OssLicensesScreen` 开源引用与致谢页落地（随包依赖 6 项 / 参考项目 5 项 / GPL 合规说明，与 NOTICE·README 三处同源维护，设置页入口）；`gradle.properties` 提升至 v2.0.4（versionCode 20004），tag 触发 CI 自动发版 |
| 2026-12-19 | **卡片宫格图无感秒加载（Android 实现）**（详见 [图片加载治理 §10](./03-performance/图片加载治理.md#img-10b)）：① `ThreadCard` / `TpAsyncImage` 去掉人为延迟——删整卡等齐揭示（`revealed`/`readyFlags`/160ms）与宫格 `index*60ms` 错峰，`paused`/`startDelayMs`/`visible` 降级为兼容参数不再进 `produceState` key，删 150ms 滚动延迟，淡入 90ms 且缓存命中当帧出图；② 新增 `CardListImagePrefetcher` 持续预取（可见区 + 后 6 项，滚动中推进），接入首页推荐/关注、吧主页、吧内搜索、精选分类（后三者此前无图片预取）；③ `ImageCache` 共享在途下载改进程级 scope + `inFlightWaiters` 计数，单方取消不再把同 key 其它等待者判成失败，仅最后等待者且非预取才取消真实请求；`prefetch` 去重 key 改用改写后的真实缓存 key；④ 未做：低清小图过渡（按约定保留灰底→真图）。备份 `backup/card_fast_20261219/`；`assembleRelease` BUILD SUCCESSFUL 4m44s → zipalign + apksigner → 正式版 APK 装真机 `fecc4f78` Success；未测试（用户要求）。另：同日 `plan-移植方案.md` 私有日志按惯例记录 18.24 平板回复单列；§10 为公开文档中 Android 实现转译口径 |
