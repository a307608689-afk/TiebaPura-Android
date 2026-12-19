# TiebaPura（Android 端）

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![Platform](https://img.shields.io/badge/Platform-Android%208.0%20%2F%20API%2026-3DDC84.svg)](#)
[![Language](https://img.shields.io/badge/Language-Kotlin%20%2F%20Jetpack%20Compose-7F52FF.svg)](#)

**当前版本：`v2.0.4`** · 2026-12-18 · 与 HarmonyOS 端各自独立更新（版本线互不绑定，见 [开源发布流程](docs/05-release/TiebaPura%20开源发布流程（Android%20端）.md)）

> **⚠️ 非官方声明**
>
> 本项目是**第三方非官方开源项目**，**与百度公司及其关联企业无任何关系**，未获得百度在授权、
> 认可、赞助或支持等任何形式上的背书。「百度」「百度贴吧」及相关标识、商标、数据、接口与
> 服务的全部权利均归百度所有。
>
> 本项目**仅供学习与技术研究**，请勿用于商业用途或任何违反服务条款的用途。
> 使用者需自行承担接口风控、账号安全与合规风险。详见 [免责声明](#免责声明)。

| 平台 | 仓库 | 技术栈 |
| --- | --- | --- |
| HarmonyOS 端 | [TiebaPura](https://github.com/a307608689-afk/TiebaPura) | ArkTS / ArkUI |
| **Android 端（本仓库）** | 本仓库 | Kotlin / Jetpack Compose |

TiebaPura HarmonyOS 版的 Android 端移植：百度贴吧功能等价客户端，**原生 Kotlin + Jetpack Compose**
实现，不是 APK 二进制转换，也未使用任何跨平台框架。目标「功能与观感等价」，不追求与上游代码逐行对应。

## 目录

- [功能范围](#功能范围)
- [技术要点](#技术要点)
- [仓库结构](#仓库结构)
- [维护文档](#维护文档)
- [接口参考](#接口参考)
- [构建](#构建)
- [开源协议](#开源协议)
- [参考与致谢](#参考与致谢)
- [免责声明](#免责声明)
- [问题反馈](#问题反馈)
- [贡献](#贡献)

## 功能范围

- 应用内百度网页登录与多账号管理（Cookie 加密落盘，账号级数据隔离）
- 首页推荐流 / 关注动态：下拉刷新、触底分页、缓存、去重、错误重试
- 进吧：已关注贴吧、浏览足迹、一键签到（前台服务 + 结果通知）、吧主页（热门 / 最新 / 精选，含精选二级分类）
- 帖子详情：楼层、宫格图、正序 / 倒序、只看楼主、楼层跳转、点赞与收藏、楼中楼详情
- 回复面板：黄豆表情（122 + 最近 + 本地收藏）、@ 用户、图片（≤9 张，超限自动压缩）、回复间隔
- 发帖
- 收藏：吧分类 / 自定义分类 / 编辑 / 排序 + 坚果云 WebDAV 云同步（与 HarmonyOS 端互通）
- 全站搜索：搜吧 / 搜贴 / 搜人
- 用户主页、关注 / 粉丝列表、黑名单管理
- 消息：回复我的 / 提到我的，点击直达楼中楼
- 设置：屏蔽、使用习惯、字号（6 档）、表情管理、云盘同步、诊断日志采集与导出、隐私政策
- 新手指引 + 隐私闸门（政策版本管理，不同意即退出）
- 图片预览一镜到底（morph）、720 / 原图档、保存到相册、长按复制
- 沉浸玻璃材质（backdrop 录制—消费模型）与深色模式（三档）
- 设备形态适配：手机 / 折叠 / 平板六形态（列数、分栏、底栏随形态切换）

## 技术要点

| 主题 | 说明 |
| --- | --- |
| 语言与框架 | Kotlin 2.3 + Jetpack Compose（BOM 2026.09.00），Material 3 |
| 目标环境 | Android 8.0+（minSdk 26），targetSdk 37，compileSdk 37.2 |
| 构建 | AGP 9.4.1 · Gradle 9.6.0（仓库自带 Wrapper）· JDK 17 |
| 网络 | OkHttp 5 + 自研 Protobuf wire-format 编解码（`data/proto/`）+ 移动端公共参数 / 签名 |
| 会话 | tbs + cuid 会话凭证（TTL 缓存 + uid 校验），写操作统一走 `WriteGuard` |
| 存储 | EncryptedSharedPreferences（登录 Cookie / 云盘凭据）+ 各域本地存储，按账号分键 |
| 状态 | 组件级 Session / Store + revision 广播，无跨平台框架 |
| 材质 | Kyant0 `backdrop`（图层录制 + 模糊采样）+ `shapes`，录制—消费模型 + 三级降级链（机制参照 bdFun，自实现） |
| 依赖 | 全部为 Maven 开源库，无广告 / 统计 / 推送 SDK，清单见 [NOTICE.md](NOTICE.md) |

## 仓库结构

```text
TiebaPura-Android/
├── app/
│   └── src/main/
│       ├── java/com/tiebapura/app/
│       │   ├── common/          # 通用工具
│       │   ├── data/
│       │   │   ├── diag/        # 诊断日志（环形缓冲 / 帧采样 / 导出）
│       │   │   ├── image/       # 图片缓存 / 表情加载 / URL 降档
│       │   │   ├── net/         # HttpClient / 签名 / 会话凭证
│       │   │   ├── proto/       # Protobuf wire-format 编解码与消息模型
│       │   │   ├── repository/  # 业务仓库（首页 / 详情 / 收藏 / 消息 / 搜索 / 关注…）
│       │   │   ├── sync/        # WebDAV 云同步（客户端 / 合并引擎 / 调度）
│       │   │   └── model/       # 数据模型
│       │   └── ui/
│       │       ├── component/   # 通用组件（卡片 / 富文本 / 图片预览 / morph）
│       │       ├── page/        # 页面（首页 / 进吧 / 详情 / 收藏 / 设置 / 指引…）
│       │       └── theme/       # 令牌 / 动效 / 材质 / 设备形态
│       ├── assets/              # （已清空：表情改为运行时加载，见 NOTICE.md）
│       └── res/                 # 资源（图标 / 主题 / 通知图标）
├── docs/                        # 专项文档（分类与总索引见 docs/README.md）
├── gradle/                      # Wrapper 配置 + 依赖版本清单（libs.versions.toml）
└── tools/                       # 本机脚本（不入库，见 .gitignore）
```

## 维护文档

专项方案与 BUG 应对记录统一存放于 `docs/`，按**领域六类**组织（与 HarmonyOS 端同构），只有一个入口：

**→ [docs/文档总索引](docs/README.md)** —— 按问题路由（改布局看哪份 / 卡顿看哪份 / 发版看哪份）+ 全部文档清单 + 新增文档的分类规范。

> 移植过程方案（`plan-移植方案.md`）与验收截图（`docs/shots/`）含本机信息，**不随公开仓库分发**（本地保留）。

## 接口参考

实现参考 [TiebaLite](https://github.com/min09577/TiebaLite)（GPL-3.0）的公开接口与模型设计：

- `POST /c/f/excellent/personalized`
- `POST /c/f/frs/page`
- `POST /c/f/forum/like`
- `POST /c/f/concern/userlike?cmd=309474`
- `POST /c/f/pb/page?cmd=302001&format=json`

请求层使用移动端公共参数、签名和 JSON 兼容解析；Protobuf 采用自研 wire-format 编解码与消息模型定义。

## 构建

### 环境要求

- JDK 17
- Android SDK：Platform 37（含 37.2 扩展级）、Build-Tools、Platform-Tools
- Gradle：仓库自带 Wrapper（9.6.0），无需本机安装；`settings.gradle.kts` 已内置国内镜像（阿里云），海外环境自动回退 google() / mavenCentral()

### 步骤

1. 克隆仓库后用 Android Studio 打开，或直接命令行：

```bash
./gradlew assembleDebug          # Linux / macOS
gradlew.bat assembleDebug        # Windows
```

2. 产物位于 `app/build/outputs/apk/`。

### 版本号

版本单一真源是根目录 `gradle.properties`：

```properties
TP_VERSION_CODE=20004
TP_VERSION_NAME=2.0.4
```

命令行构建时可覆盖：`gradlew assembleRelease -PTP_VERSION_NAME=2.0.4 -PTP_VERSION_CODE=20004`。

### 签名

仓库**不含任何签名材料**（`.gitignore` 已排除 `*.jks` / `keystore.properties` / `*.p12` 等）。

`release` 构建可选签名（不配则产出 unsigned APK）：

- **本机**：在工程根目录建 `keystore.properties`（不入库），含 `storeFile` / `storePassword` / `keyAlias` / `keyPassword` 四个键；构建 `assembleRelease` 自动签名。
- **CI**：GitHub Actions 通过 secrets（`KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD`）注入，环境变量 `TP_KEYSTORE_FILE` 等由 workflow 传递。
- 公开发布的正式版 APK 使用 debug 证书签名（与 HarmonyOS 端开源 HAP 口径一致：不上架商店，无需发布证书）；如需改用自签正式证书升级，见 [开源发布流程](docs/05-release/TiebaPura%20开源发布流程（Android%20端）.md)。

### 已知限制

- 贴吧接口属第三方服务且非公开文档，接口可用性、签名算法与风控策略随时可能变化，功能可用性不做保证。
- 隐私政策正文（canonical）在 HarmonyOS 端仓库：`TiebaPura/docs/05-release/PRIVACY.md`，双端共用。

## 开源协议

本工程以 **GNU General Public License v3.0** 发布，协议全文见 [LICENSE](./LICENSE)。

```text
TiebaPura — Android 端（Kotlin / Jetpack Compose 实现的第三方百度贴吧客户端）
Copyright (C) 2026  a307608689-afk

本程序是自由软件：你可以依据自由软件基金会发布的 GNU 通用公共许可证
（第 3 版，或你选择的任何更新版本）重新分发和/或修改它。

本程序的分发是希望它有用，但不提供任何担保，甚至不提供适销性或
特定用途适用性的默示担保。详见 GNU 通用公共许可证。

你应当已随本程序收到一份 GNU 通用公共许可证副本；若没有，
请见 <https://www.gnu.org/licenses/>。
```

选择 GPLv3 的原因：上游 HarmonyOS 版以 GPLv3 发布，本工程是其移植衍生；同时参考了 GPLv3 的
TiebaLite 与 bdFun。采用相同协议可确保授权链条完整、无歧义，**不得改为更宽松的协议**。

## 参考与致谢

本项目为**独立重写实现**，仅参考以下公开项目的**接口路径、协议字段模型、机制与交互设计**，
未复制其源代码、字节码、UI 资源或签名材料。感谢原作者与社区的公开工作：

| 项目 | 协议 | 参考内容 |
| --- | --- | --- |
| [TiebaLite](https://github.com/min09577/TiebaLite) | GPL-3.0 | 贴吧接口路径、Protobuf 字段模型、部分端点（吧内搜索 / 批量签到） |
| [aiotieba](https://github.com/lumina37/aiotieba) | Unlicense | 接口公共参数、签名算法、请求 / 响应结构对照 |
| [tbclient.protobuf](https://github.com/n0099/tbclient.protobuf) | 未声明 | Protobuf 消息定义的结构性参照（仅供比对，未复制文件） |
| [bdFun](https://github.com/QxTeak/bdFun) | GPL-3.0 | 沉浸材质体系参照：录制—消费模型、三级降级链、渐显带 / 底栏玻璃参数；本工程在 Kyant0 backdrop 上自行实现，未复制源码 |
| [tieba_mobile_emotions](https://github.com/microlong666/tieba_mobile_emotions) | 未声明 | 贴吧黄豆表情的运行时加载源（jsDelivr CDN 引用，不随包分发） |

同时感谢 Android 官方：Jetpack Compose / AndroidX 生态，以及 [Kyant0](https://github.com/Kyant0)
的 [backdrop](https://github.com/Kyant0/AndroidLiquidGlass) 与 [Shapes](https://github.com/Kyant0/Shapes)（均 Apache-2.0）。

### 与 TiebaLite / bdFun 的 GPLv3 合规关系

两者均为 GPLv3 项目。本工程只参考其公开源码中的**接口路径、字段模型、行为与参数**，
以 Kotlin / Compose 重新实现，不复制 APK 的 DEX 字节码、签名材料或二进制资源。
如后续直接移植或分发其 GPLv3 源码 / 生成代码，需要：

1. 保留原作者版权和 GPLv3 文本；
2. 标注修改内容与日期；
3. 发布衍生作品时继续提供 GPLv3 授权；
4. 提供对应源代码和构建信息；
5. 不把直接衍生部分作为闭源专有组件发布。

### 与 HarmonyOS 端（上游）的关系

本工程是 HarmonyOS 端 [TiebaPura](https://github.com/a307608689-afk/TiebaPura)（GPLv3）的 Android 移植，
基线冻结于上游 v2.0.2，上游后续改动只登记差异台账、不自动追。双端功能对齐、文档体系同构。

## 免责声明

1. **非官方**：本项目为第三方非官方开源作品，与百度公司及百度贴吧**无任何关联**，未获其授权、认可或赞助。
2. **权利归属**：所有贴吧数据、接口、商标、标识及服务条款的著作权与解释权归百度所有。
3. **用途限定**：本项目仅供个人学习与技术研究，**禁止商业用途**，禁止用于批量抓取、爬虫、刷量、账号批量操控或任何违反服务条款的行为。
4. **风险自担**：使用者需自行承担因使用本项目产生的接口风控、账号封禁、数据丢失及合规责任，作者不承担任何直接或间接损失。
5. **无担保**：本程序按 GPLv3 第 15、16 条以「现状」提供，不提供任何明示或默示担保。
6. **第三方服务**：贴吧接口属于第三方服务，接口可用性、登录、风控、频率限制和服务条款**以百度贴吧实际规则为准**；接口变更导致的功能失效属正常现象。
7. **侵权处理**：若权利人认为本项目存在侵权内容，请通过 GitHub Issue 联系，作者将在核实后及时调整或移除相关内容。

## 问题反馈

遇到卡顿、闪退、显示异常、功能失效等问题，或有功能建议，欢迎到
[GitHub Issues](https://github.com/a307608689-afk/TiebaPura-Android/issues) 反馈。
提交前请先搜索[已有 Issue](https://github.com/a307608689-afk/TiebaPura-Android/issues) 避免重复；
新建 Issue 时可选用「问题反馈（Bug）」或「功能建议」模板，模板会引导你填写以下信息。

报障三要素：

1. **应用版本**：设置 → 更多 或 应用信息 中可见（如 v2.0.4 / versionCode 20004）；
2. **复现步骤**：从冷启动开始一步步写清楚在哪个页面、做了哪个操作、期望与实际结果；
3. **诊断日志**：应用内「设置 → 更多 → 诊断日志」开启采集 → 复现问题 → 导出 JSONL，
   把导出的文件拖入 Issue 附件（日志只记录性能与异常数据，不含账号密码等敏感信息）。

> 本仓库为 Android 端；HarmonyOS 端的问题与建议请到
> [TiebaPura](https://github.com/a307608689-afk/TiebaPura/issues) 反馈。

## 贡献

本项目为个人技术验证性质的原型工程，欢迎通过 [GitHub Issue](https://github.com/a307608689-afk/TiebaPura-Android/issues) 反馈问题与建议。
反馈方式与报障要素见 [问题反馈](#问题反馈)；提交 PR 前请确保：

- 不引入任何第三方跨平台 UI 框架替换现有原生 Compose 实现；
- 不提交任何账号凭据、Cookie、签名材料、设备日志与本机路径；
- 新增 Maven 依赖时同步更新 [NOTICE.md](NOTICE.md)；
- 改动涉及界面时，保持与既有布局几何一致（规范见 `docs/01-layout/`）；
- 新增排障记录请放入 `docs/` 并沿用既有分类规范。

---

Copyright (C) 2026 a307608689-afk · 以 [GNU GPL v3.0](./LICENSE) 发布 · 本项目与百度公司无关
