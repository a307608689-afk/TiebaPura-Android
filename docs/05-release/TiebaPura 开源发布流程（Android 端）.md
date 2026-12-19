# TiebaPura 开源发布流程（Android 端）

> **状态**：🟢 活 · 来源：Android 自产 · 最后更新：2026-12-18 · 归属：`05-release/` · 索引：[docs/README.md](../README.md)

> 一句话：**方案 C 双仓互连 + 双仓同名 tag 版本同步 + 3A 链接式发布**；本文是 Android 端开源事项的唯一真源，所有开源 / 发版动作照此执行，不另开清单。

## 一、定稿决策（已拍板，不重开）

| 决策点 | 结论 |
| --- | --- |
| 仓库形态 | **方案 C**：鸿蒙仓 `TiebaPura`（保持原名不动）+ 安卓新仓 `TiebaPura-Android`，双仓互链 |
| 红线 | 鸿蒙仓**不改名**；`docs/05-release/PRIVACY.md` 路径**不动**（已分发链接与商店口径依赖它） |
| 协议 | GPL-3.0（上游鸿蒙版 GPLv3 + TiebaLite / bdFun 均 GPLv3，链条必须同协议；**不得改宽松协议**） |
| 版本线 | **独立更新（2026-12-18 拍板）**：安卓仓自定版本号，`versionCode = major×10000 + minor×100 + patch`（v2.0.4 → 20004）；**不要求与鸿蒙同 tag 同号**，鸿蒙仓按自身节奏演进、互不触发 |
| 单端 hotfix | 不再需要专门后缀约定：各自版本线内自行 hotfix |
| 发布模式 | **安卓单仓 Release（仅 APK）**：tag `v*` 触发 CI 构建，Release 正文带鸿蒙仓链接；鸿蒙仓**不建 Release**（HAP 不分发） |
| 产物 | Android：CI 出 **双 APK**——debug 签名包（可调试）+ 正式版 release 包（R8 压缩，debug 证书签名，与本地 `assembleRelease` 结果一致）；签名材料只走 GitHub secrets，永不入库。HarmonyOS：**不随 Release 分发**（需要 HAP 时自行本地构建） |
| 商店 | **不上架**应用商店，仅 GitHub Releases 分发（软著 / 备案 / 政策双源托管等商店项全部不需要） |

## 二、引用标注规范（硬性）

1. **README 致谢表固定 5 行**：TiebaLite（GPL-3.0）/ aiotieba（Unlicense）/ tbclient.protobuf（未声明）/ bdFun（GPL-3.0，材质机制参照）/ tieba_mobile_emotions（未声明，表情运行时源）——新增参考项目必须加行，不得凭记忆引用。
2. **NOTICE.md 是依赖清单唯一真源**：新增 / 移除 Maven 依赖必须同步增删（名称 / 坐标 / 许可证 / 版权）；本批已核实：backdrop ← `Kyant0/AndroidLiquidGlass`（Apache-2.0，Copyright 2026 Kyant）、Shapes ← `Kyant0/Shapes`（Apache-2.0，以仓库 LICENSE 为准）。
3. **代码注释出处约定**：机制 / 参数来自 bdFun 的写 `bdFun §x`（现存 `PageShell.kt` / `Motion.kt` / `Material.kt` 三处，保持）；端点来自 TiebaLite 的写 `对齐 TiebaLite xxx`。
4. **材质口径**：安卓材质 = bdFun **行为参照**的 R1 自实现（backdrop + shapes），不复制 bdFun 源码；未来若 vendored 任何 GPL 代码，必须保留头注释并回填本文件登记。
5. **素材红线**：不随包分发任何贴吧表情 / 图片素材（已执行，见 §三）。

## 三、仓库卫生红线（不入库清单，.gitignore 已兜住）

| 排除项 | 理由 |
| --- | --- |
| `backup/` | 历史文件备份（含已下架表情离线包存档 `backup/emoji_offline_20261218/` 122 张） |
| `tools/` | 本机脚本，硬编码本机绝对路径（用户目录 / SDK 目录） |
| `local.properties` / `keystore.properties` / `*.jks` / `*.p12` / `*.p7b` / `*.cer` | 本机配置与签名材料 |
| `docs/plan-移植方案.md` | 私有方案真源：含测试账号、设备备注与本机路径（本地保留） |
| `docs/shots/` | 244 张真机验收截图（含账号信息） |
| `docs_snapshot_20261218/` | 文档六类重组前的快照（校验无误后可删） |
| `build_log.txt` / `build_err.txt` / `*.log` | 日志 |

## 四、已完成（2026-12-18 第一批）

- [x] 根目录 `LICENSE`（GPL-3.0，与鸿蒙仓同文）
- [x] 根目录 `README.md`（双端导航 / 非官方声明 / 功能 / 构建 / 协议 / 致谢 5 行 / 免责）
- [x] 根目录 `NOTICE.md`（Apache-2.0 依赖表 + 运行时内容源 + 表情下架记录 + 维护规则）
- [x] `.gitignore` 补齐（§三红线全部排除）
- [x] Gradle Wrapper 9.6.0（`gradlew` / `gradlew.bat` / `gradle/wrapper/`，他人 clone 即可构建）
- [x] **内置表情包下架**：`assets/emoji` 122 张移入 `backup/emoji_offline_20261218/`；`EmojiLoader.readAsset` 为 `runCatching` 兜底，缺失自动落 jsDelivr / 官方 CDN 网络路径（已核代码），功能无损
- [x] 鸿蒙仓 README：顶部加平台导航（Android → TiebaPura-Android）+ 致谢表补 `tieba_mobile_emotions` 行（本地已改，待 review 后 push）
- [x] 应用内「联系我们」（`OnboardingScreen.kt` §九）改双端仓库并列
- [x] 本流程文档入库并登记 docs 索引（§一 路由 / §二 05-release 表 / §八 更新记录）

**第二批（2026-12-18 公开化）**：

- [x] 全库敏感信息扫描清理（`03-deprecated.md` / `docs/README.md` 本机路径改上游 URL；私有索引快照 `backup/docs_README_private_20261218.md`）
- [x] canonical 隐私政策补 **§1.4 Android 权限表 / §六 WebDAV / 附录 B**（最后更新 2026-12-18；非实质变更不 bump 政策版本）；应用内政策权限清单同步修正（与 Manifest 一致）；`PRIVACY.md` 改为上游同步快照
- [x] `.github/workflows/release.yml` 已入库（tag `v*` → tag 派生版本注入 → assembleDebug → Release 双端互链 + 上传 APK）；gh token 已补 `workflow` scope（2026-12-18 用户设备码授权），Actions "Release" 工作流已激活
- [x] git 初始化首提交 + 远端 `TiebaPura-Android` 建仓推送
- [x] 应用内「开源引用与致谢」页（`OssLicensesScreen`：随包依赖 6 项 / 参考项目 5 项 / GPL 合规说明，与 NOTICE·README 三处同源维护，设置页入口）

## 五、待办 runbook

1. ~~git init + 首提交~~（已完成 2026-12-18）
2. ~~建远端并 push~~（已完成 2026-12-18，`github.com/a307608689-afk/TiebaPura-Android`）
3. **鸿蒙仓改动推送**（用户 review 后自行 push）：README 平台导航 + 致谢行；`docs/05-release/PRIVACY.md` 三处 Android 补充
4. ~~公开版 docs 裁剪~~（已完成：索引已公开化，私有版快照在 backup）
5. ~~隐私政策 Android 章节~~（已完成，不 bump 政策版本）
6. ~~release workflow 入库~~（已完成 2026-12-18：token 补 `workflow` scope 后随提交入库，Actions 已激活；此后 push tag `v*` 即自动构建发布）
7. ~~首次同步发布演练 v2.1.0~~ → **首次发布 v2.0.4**（2026-12-18 执行）：按 §六 手册（单仓）推 tag → 验证 Actions 绿、Release 与 APK 附件、正文鸿蒙链接、版本注入正确
8. **鸿蒙侧 release workflow**（后置）：鸿蒙仓无 `hvigorw` 包装器且需 DevEco commandline-tools，留待演练时单独配置

## 六、发布操作手册（每个版本照此执行；独立更新单仓模式）

前置（一次性）：在仓库 Settings → Secrets → Actions 配 4 个 secrets：
`KEYSTORE_BASE64`（keystore 文件 base64）、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`。
签名材料为作者本机的 debug keystore（绝不出现在仓库/文档中）；未配 secrets 时 workflow 只出 debug 包（签名步骤条件跳过）。

```text
# 1) 定版本（示例 v2.0.4 → versionCode 20004）
gradle.properties：TP_VERSION_NAME=2.0.4 / TP_VERSION_CODE=20004

# 2) 提交并推 tag（触发 Release workflow）
git add gradle.properties
git commit -m "chore(release): 版本号提升至 v2.0.4（versionCode 20004）"
git push origin main
git tag v2.0.4 && git push origin v2.0.4

# 3) CI 自动构建并发布 Release（debug + 正式版双 APK + 正文鸿蒙链接）；4) 验证 Actions 绿、产物与版本号
```

Release 正文模板（workflow 自动生成）：

```markdown
本版本发布（v2.0.4）
- Android APK：本页附件
  - debug 签名（可直接安装、可调试）
  - 正式版（R8 压缩，debug 证书签名）
- 源码：本 tag 即完整对应源码（GPL-3.0）
- 本项目另有 HarmonyOS 端：https://github.com/a307608689-afk/TiebaPura
```

## 七、关联

- 引用与许可详情：根 [README「参考与致谢」](../../README.md) / [NOTICE.md](../../NOTICE.md)
- 隐私政策（canonical）：HarmonyOS 仓 `docs/05-release/PRIVACY.md`
- 如未来改主意上架：[上架自检清单](<./TiebaPura 上架自检清单.md>)
