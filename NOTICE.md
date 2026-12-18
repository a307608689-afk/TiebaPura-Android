# 第三方组件与内容来源声明（THIRD-PARTY NOTICES）

本工程（TiebaPura Android 端）以 GNU GPL-3.0 发布。本文件列出**随应用分发的第三方组件**
与**运行时引用的第三方内容来源**；仅做接口 / 机制参照（未复制源码）的参考项目清单见
[README「参考与致谢」](README.md#参考与致谢)。

## 一、随应用分发的依赖（Maven / AAR）

| 组件 | 坐标 | 许可证 | 版权 / 来源 |
| --- | --- | --- | --- |
| AndroidX Core / Activity / Window / Lifecycle / Splashscreen / Security-Crypto | `androidx.*` | Apache-2.0 | The Android Open Source Project |
| Jetpack Compose（ui / graphics / material3 / material-icons-extended / ui-tooling） | `androidx.compose.*`（BOM 2026.09.00） | Apache-2.0 | The Android Open Source Project |
| Kotlin 标准库与协程 / 序列化 | `org.jetbrains.kotlinx:kotlinx-coroutines-android`、`kotlinx-serialization-json` | Apache-2.0 | JetBrains s.r.o. |
| OkHttp | `com.squareup.okhttp3:okhttp` 5.5.1 | Apache-2.0 | Square, Inc. |
| backdrop（图层录制 + 模糊采样） | `io.github.kyant0:backdrop` 2.0.1 | Apache-2.0 | Kyant — <https://github.com/Kyant0/AndroidLiquidGlass> |
| Shapes（连续曲率形状） | `io.github.kyant0:shapes` 1.2.1 | Apache-2.0 | Kyant — <https://github.com/Kyant0/Shapes> |

- Apache-2.0 许可证全文：<http://www.apache.org/licenses/LICENSE-2.0>（各组件发布包内亦随附）。
- `junit` 仅在测试编译期使用，不随 APK 分发（EPL-1.0）。
- **维护规则**：新增 / 移除 Maven 依赖必须同步增删本表（登记义务见 docs/05-release 开源发布流程 §二）。

## 二、运行时引用的第三方内容源（不随包分发）

| 来源 | 用途 | 许可状况 |
| --- | --- | --- |
| `cdn.jsdelivr.net/gh/microlong666/tieba_mobile_emotions` | 贴吧黄豆表情高清源（90×90） | 仓库未声明许可证（素材源自百度贴吧客户端）；本工程仅运行时加载并本地缓存 |
| `tb2.bdstatic.com` / `tb1.bdstatic.com` `/tb/editor/images/client/` | 贴吧官方表情 CDN（兜底源） | 素材版权归百度所有 |

表情加载策略：内存 LRU → 磁盘缓存 → 网络多源候选，失败降级为 `[表情名]` 文本占位；
本工程**不随包分发任何表情或图片素材**。

## 三、变更记录

| 日期 | 变更 |
| --- | --- |
| 2026-12-18 | 移除内置离线表情包 `assets/emoji`（122 张，存档于本机 `backup/emoji_offline_20261218/`）：原随包分发构成对第三方素材的再分发，与「运行时加载、不随包再分发」口径冲突；表情改由上述内容源运行时加载。 |
