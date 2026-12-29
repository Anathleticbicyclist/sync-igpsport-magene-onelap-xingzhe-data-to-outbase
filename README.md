# 🚴 迈向Ob（正式版）

<p align="center"><img src="logo.png" alt="迈向Ob" width="120"></p>

**多平台运动数据 → Outbase 一键迁移工具**

[![Android](https://img.shields.io/badge/Platform-Android-green)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin-blue)](https://kotlinlang.org)
[![License](https://img.shields.io/badge/License-MIT%20%2B%20NO%20CLAUDE-yellow)](LICENSE)
[![Version](https://img.shields.io/badge/Version-v9.8.6-brightgreen)]()

<p align="center"><img src="docs/capability-map.png" width="720" alt="迈向Ob 正式版能力图谱：22 个来源汇入 Outbase、Keep 桥接、Release 下载二维码"/></p>

一款 Android 运动数据迁移工具：**一次勾选多个数据源平台，统一批量上传到 Outbase**，解决骑行/跑步数据散落在多个平台、难以集中管理的痛点。

让运动数据自由流动 🚴♂️

> **正式版**：专注「多来源 → Outbase」单向链路，主打稳定，适合日常使用。
>
> **开发体验版**：支持平台间互传等更多新功能，目前正处于开放测试阶段，功能可能还不够稳定，还请大家多多担待。欢迎体验：[开发体验版](https://github.com/Anathleticbicyclist/sports-data-sync-multiplatform)

---

## ✨ 功能特性

### 核心功能（多对一 Outbase 上传）

- 🎯 **多对一上传** — 一次勾选多个数据来源平台，统一上传到 Outbase，每条记录自动去重
- ✅ **批量同步** — 支持 1~1000 条记录，可跳过前 N 条历史数据
- 🔄 **后台自动同步** — WorkManager 调度，系统级保活，跨开机自动恢复，可配置检测间隔，支持全部 22 个来源平台
- 📊 **同步任务详情** — 任务卡片「详情」弹窗：本次运行各平台下载/上传/失败明细、历史 5 次记录、累计统计
- 📋 **详细运行日志** — 全程记录，一键复制，失败原因分类
- 💾 **同步记忆** — 已上传记录自动记忆，不重复上传；支持"忽略记忆，强制重传"
- 📅 **仅同步指定日期之前** — 开启后只同步截止日期之前的历史数据，适合回溯旧记录
- 📂 **文件本地存储** — 同步的 FIT/GPX 文件自动保存至手机 `Download/迈向Ob/` 目录，支持一键打开目录查看
- 🧭 **迈金 GCJ-02 坐标转换** — 迈金两个下载通道独立开关：七牛云直链（绝大多数为 WGS-84，默认关）与 fit_content 接口（绝大多数为 GCJ-02，默认开），可分别控制是否转换
- ⏰ **开屏动画** — 1 秒清爽开屏，浅蓝渐变
- 🔁 **6 平台登录自愈** — 咕咚/Keep/MyWhoosh/Zepp/Komoot/Zwift 记住账号密码，启动与同步前自动探活，token 失效无感自动重登（失败保留账号密码、30 分钟冷却不连环重试）；迈金/Wahoo 用 refresh token 静默续期，App 重启后同样生效；注销时自动清除保存的凭据
- ⚡ **上传并行提速** — 记录级并行流水线（前向预取：并行下载→转换→上传，3 路并发），佳明/Keep 保持串行节流；检测到 429/限流自动降回串行；日志输出下载/转换/上传 HTTP 分段计时
- 📊 **Outbase 登录卡升级** — 固定整行卡片：记录条数徽标 + ↑下载/↓跳过/✗失败统计行，点击查看完整同步详情弹窗
- 🔍 **检查更新** — 关于页一键检测正式版最新版本
- 🛡️ **上传结果确认** — Outbase 异步处理「待处理」不算成功，不写同步记忆、下次同步自动重试，杜绝假成功
- 🕐 **Keep 时间修复** — 修复 Keep 导入时间错乱（epoch 秒误判偏移约 20 天）
- 🗂️ **合并文件识别增强** — 手动选择 FIT/GPX 合并时按文件内容识别（FIT 头 / GPX XML），部分机型不再提示"未选择"
- 🧩 **轨迹合并 & 透明贴纸** — 关于页进入合并工具（4 步向导）：多选多条记录合并为一条——直取各段码表原值、按天分圈，跨段跳飞距离不计入总里程；单选生成透明底轨迹贴纸；支持已下载记录与本地 FIT/GPX 文件
- 🌙 **深色模式** — 跟随系统 / 浅色 / 深色三态开关，全页面夜间适配，App 重启后保持
- 🚴 **骑行台室内记录兼容** — 迈金 / 顽鹿骑行台无 GPS 的室内 FIT 也能正常合并、预览与上传

### 四页布局

| 页面 | 说明 |
|:----|:----|
| **登录** | 各平台登录卡片，独立登录互不影响，支持注销 |
| **设置** | 多选数据来源、同步数量、跳过前 N 条、仅同步指定日期之前、迈金坐标转换（七牛云 / fit_content 双开关）、忽略记忆开关 |
| **同步** | 开始/停止/测试下载、一键复制日志、清除同步记忆、后台自动同步开关 |
| **关于** | 版本信息、检查更新、更新日志、轨迹合并 / 贴纸工具入口、鸣谢、赞赏支持、俱乐部与仓库链接、开源软件免责声明 |

### 📱 界面预览

<p align="center">
  <img src="screenshots/01_login.png" alt="登录页" width="185">
  <img src="screenshots/02_settings_top.png" alt="设置页" width="185">
  <img src="screenshots/03_settings_bottom.png" alt="设置页·参数" width="185">
  <img src="screenshots/04_sync.png" alt="同步页" width="185">
  <img src="screenshots/05_about.png" alt="关于页" width="185">
</p>

---

## 🌐 支持平台

### 数据来源（22 个，可多选，下载数据）

| 平台 | 登录方式 | 数据格式 |
|:----|:--------|:--------|
| **iGPSPORT** | WebView 登录 / 短信验证码登录 | FIT |
| **iGPSPORT 国际** | 账号密码登录（移动 API） | FIT |
| **行者** | WebView 登录 | GPX / FIT |
| **迈金/顽鹿OTM** | WebView 登录 | FIT |
| **黑鸟单车** | WebView 登录 | FIT |
| **百锐腾** | WebView 登录 | FIT / GPX |
| **佳明国际** | WebView 登录 | FIT |
| **佳明中国** | WebView 登录 | FIT |
| **高驰中国** | WebView 登录 | FIT |
| **高驰国际** | WebView 登录 | FIT |
| **Wahoo** | OAuth2 登录 | FIT |
| **MyWhoosh** | 账号密码登录 | FIT |
| **Zwift** | 账号密码登录 | FIT |
| **Keep** | 账号密码登录 | GPX（自动转 FIT 上传） |
| **咕咚** | 手机号密码登录 | GPX（自动转 FIT 上传） |
| **Zepp** | 邮箱/手机号密码登录 | GPX（自动转 FIT 上传） |
| **Komoot** | 邮箱密码登录 | GPX（自动转 FIT 上传） |
| **松拓** | OAuth2 授权（需自行申请开发者凭证） | FIT |
| **两步路** | WebView 登录 | KML（浏览即捕获下载） |
| **悦跑圈** | 短信验证码登录 | GPX |
| **CyCity** | 手机号密码登录（纯 API） | FIT |
| **智骑 ThinkRider** | 手机号密码登录（纯 API） | FIT（origin.fit） |

> 注：登录页另有「捷安特」登录入口（预留，暂无下载接口），不作为数据来源。

### 同步目标（固定）

| 平台 | 说明 |
|:----|:----|
| **Outbase** | 所有来源数据统一上传至 Outbase |

---

## 🚀 快速开始

1. **下载安装** — 从 [GitHub Releases](https://github.com/Anathleticbicyclist/sync-igpsport-magene-onelap-xingzhe-data-to-outbase/releases) 下载最新 APK 安装到 Android 设备
2. **登录数据源** — 登录页点击各平台卡片完成登录（需账号的平台按平台登录方式操作）
3. **登录 Outbase** — 登录页点击 Outbase 卡片完成登录
4. **选择数据来源** — 设置页多选要同步的数据源（已登录才可选）
5. **设置同步参数** — 调整同步数量、跳过前 N 条、坐标转换开关等
6. **开始同步** — 同步页点击「开始同步」，统一上传到 Outbase
7. **后台自动同步**（可选）— 开启自动同步并设置检测间隔，按指引完成后台保活设置

---

## ⚠️ 已知问题

| 问题 | 影响范围 | 说明 | 状态 |
|:----|:--------|:----|:----|
| **佳明中国服务器慢** | 佳明中国作为来源 | 佳明中国服务器端响应慢，单条下载/上传约 30~60 秒属正常现象 | 服务器端限制，功能正常 |
| **智骑仅「我的路线」** | 智骑作为来源 | 智骑一期仅支持拉取「我的路线」（origin.fit）；训练记录列表接口待官方开放后再支持 | 一期功能限制 |
| **松拓需自填凭证** | 松拓作为来源 | 松拓官方要求开发者应用凭证（Client ID/Secret/Subscription Key），需在 apizone.suunto.com 自行申请后填写 | 平台限制 |
| **咕咚/Zepp/Komoot 为 GPX** | 作为来源 | 该三平台数据为 GPX 格式，上传 Outbase 时自动转换为 FIT，部分运动类型可能被归为骑行 | 已知问题 |
| **两步路仅本地捕获** | 两步路作为来源 | 两步路官方无公开下载接口，采用「浏览即捕获」模式：在 WebView 中浏览轨迹详情页自动保存 KML；需先在登录页进入两步路浏览轨迹 | 逆向方案 |
| **悦跑圈逆向接口** | 悦跑圈作为来源 | 悦跑圈轨迹下载为逆向接口，已在真机验证通过；接口若变动可能失效，会随版本修复 | 逆向方案，待长期观察 |

---

## 🛠️ 技术栈

- **语言**: Kotlin 2.2.0
- **最低 SDK**: Android 8.0 (API 26)
- **目标 SDK**: Android 16 (API 36)
- **构建工具**: Gradle 8.13 + AGP 8.13.0
- **网络**: OkHttp 4.12
- **协程**: Kotlinx Coroutines 1.7.3
- **后台任务**: WorkManager
- **UI**: Material Components

---

## 📁 项目结构

```
app/
├── build.gradle                  # 应用模块配置
└── src/main/
    ├── AndroidManifest.xml
    ├── assets/
    │   ├── bridge.html           # WebView 桥页面（GPX转FIT）
    │   ├── gpx2fit.js            # Outbase官方 GPX→FIT 转换库
    │   └── magene_fix.js         # 迈金 GCJ-02→WGS84 坐标修正
    ├── java/com/jichi/ob/
    │   ├── MainActivity.kt       # 主界面 + 多对一同步调度
    │   ├── SplashActivity.kt     # 1秒开屏动画
    │   ├── AutoSyncWorker.kt     # 后台自动同步（WorkManager）
    │   ├── api/                  # 各平台接口（下载）+ Outbase上传
    │   ├── ui/
    │   │   ├── LoginFragment.kt        # 页面1 登录
    │   │   ├── SyncSettingsFragment.kt # 页面2 设置
    │   │   ├── SyncFragment.kt         # 页面3 同步
    │   │   ├── AboutFragment.kt        # 页面4 关于
    │   │   └── LoginWebActivity.kt     # WebView 登录
    │   ├── model/Activity.kt     # 数据模型 + 平台能力声明
    │   └── util/                 # 凭证存储、日志、文件保存
    └── res/                      # 布局、配色、字符串、图标、赞赏码
```

---

## 🔧 构建（开发者）

### 环境要求

- **JDK 17**（完整JDK，含javac）
- **Android SDK**: platforms;android-36 + build-tools
- **Gradle 8.13**（项目自带 gradle wrapper）

### 构建步骤

```bash
# 1. 克隆仓库
git clone https://github.com/Anathleticbicyclist/sync-igpsport-magene-onelap-xingzhe-data-to-outbase.git
cd sync-igpsport-magene-onelap-xingzhe-data-to-outbase

# 2. 配置签名密钥 local.properties（不提交到 git）
# storeFile=../jichi-ob-dev.keystore
# storePassword=你的密钥库口令
# keyAlias=jichiobdev
# keyPassword=你的密钥口令

# 3. 构建
./gradlew assembleRelease

# 4. 产物位置
# app/build/outputs/apk/release/app-release.apk
```

### 注意事项

- ⚠️ 工程需放在**本地磁盘**编译，网络挂载文件系统（如 OSS/FUSE）不支持 Gradle 校验服务
- ⚠️ 首次构建需要下载依赖，已内置阿里云镜像（settings.gradle）
- ⚠️ `local.properties` 与密钥库文件已加入 `.gitignore`，切勿提交到仓库

---

## 📋 更新日志

### v9.8.6（2026-12-29）
- **修复新建同步任务 Outbase 登录状态不切换**：目标卡登录状态改为按真实凭据实时显示（此前固定误显示"未登录"）；向导页重新进入时强制重绘，登录后状态即时刷新，来源平台列表同步刷新
- **首页顶部标题去重**：登录页隐藏顶部"迈向Ob"工具栏标题（与页内英雄卡重复），设置/同步/关于三页保留

### v9.8.5（2026-12-25）
- **登录自愈**（对齐开发版 v9.8.5）：启动与同步前自动探活六平台（咕咚/Keep/Zepp/Komoot/MyWhoosh/Zwift），token 失效用保存账号密码无感自动重登并写回 token/user_id；失败保留账号密码、30 分钟冷却不连环重试；一键登录检测内自愈成功计「刷新」并从「失效」扣除；失效清理只清 token 系保留账号密码（仅六平台，其余平台仍全量清理；手动注销不变）
- **上传并行提速**（对齐开发版 v9.8.5）：记录级并行流水线——前向预取并行下载→转换→上传（3 路并发），佳明/Keep 保持串行节流 150ms；429/限流自动降回串行；下载/转换/上传 HTTP 分段计时随日志输出
- **咕咚自动重登回退保存账号密码**（对齐开发版 v9.8.5）：内存凭据为空时回退保存的账号密码，重登成功写回 token/user_id，失败保留账号密码不连环重试

### v9.8.4（2026-12-22）
- **修复咕咚轨迹下载为空**（对齐开发版 v9.8.4）：记录 extra 改组合编码「route_id|room」，修复 route_id 被室内标记覆盖、下载端拿到错误 ID 生成空 GPX 流向平台的问题；旧缓存值（room/空）给出明确错误提示，刷新列表即可恢复
- **咕咚室内记录「能传」**：室内无 GPS 时生成带统计（时长/热量）+ 心率序列的合法 FIT，不编造 GPS、不产空 GPX，迈金 / 佳明 / iGPSPORT 可正常接收；字段不足时明确报错缺什么

### v9.8.3（2026-12-22）
- **修复佳明国际登录失败**（对齐开发版 v9.8.3）：mobile SSO 预热会话——先发起 iPhone 端 sign-in 页面请求取得会话 Cookie 并带入登录请求，补 Referer / Accept-Language 与 2-5 秒随机停顿；风控冷却按账号维度收口（旧按通道缓存自动迁移）；OAuth1 入口冷却命中直接跳过不发请求；风控判定增强（427 与 JSON error.status-code=429 一并识别）

### v9.7.5（2026-12-14）
- **新增智骑 ThinkRider 数据源**（对齐开发版 v9.7.5）：支持手机号 + 密码纯 API 登录，拉取「我的路线」并下载 origin.fit 原件，统一上传 Outbase；正式版仅作数据来源（下载），不含课表推送等双向功能
- **修复 FIT 上传被拒 / 运动类型误判**（对齐开发版 v9.7.4）：file_id 规范布局（type 改 uint32、厂商/产品 uint16），严格平台不再拒收或误读；运动类型映射修正——登山映射 17（hiking）、训练/健身/滑雪/划船兜底骑行（目标平台拒收 0/10/16）
- **Keep 拉取优化**（对齐开发版 v9.7.1）：新增训练（training）桶；四类运动独立翻页拉全（修复老记录拉不到、一类翻完砍掉另一类）；同日多练全量展开；429/503 退避重试 + 翻页间隔防限流

---

## 📄 免责声明 / Disclaimer

**一、独立项目声明**
本应用是一款由个人开发者独立维护、完全开源的个人工具，与 OneLap、Strava、Intervals.icu、Outbase、iGPSPORT、行者、迈金、黑鸟单车、百锐腾、佳明、高驰、Wahoo 等所有在本项目中提及的平台及其官方主体均**无任何关联、合作、授权或背书关系**。本应用不以任何形式代表上述平台。各平台名称、商标、LOGO 均为其各自权利人的财产，仅用于标识用户数据来源，不构成任何关联或授权声明。

**二、使用风险自担**
本应用按"现状"（AS IS）提供，作者对其适用性、准确性、稳定性、完整性及不侵权性不作任何明示或默示的担保。用户自愿选择使用本应用，因使用、误用或依赖本应用（包括但不限于数据同步异常、数据丢失、账号异常、平台风控或第三方服务变更）所产生的一切直接或间接损失，均由用户自行承担，作者不承担任何责任。

**三、数据与隐私**
本应用**不向任何第三方或作者控制的服务器收集、存储或传输**用户个人数据。活动数据仅在用户**主动触发同步**时上传至用户指定的目标平台。所有平台账号凭证（含登录 Cookie、Token 等）仅保存在设备本地，不向任何服务器上传。

**四、合规使用**
用户应自行确保其使用方式符合各目标平台的服务条款、用户协议及所在国家或地区的法律法规。本应用仅用于用户对**自有数据**的迁移、备份与归集，不得用于商业用途、数据爬取、批量抓取或任何侵犯第三方权益的行为。因用户违规使用导致的账号封禁、数据删除或其他后果，作者不承担任何责任。

**五、开源与担保豁免**
本应用以 MIT + NO CLAUDE（MITNC-1.0）协议开源，用户可自由查看、修改与分发源码（Anthropic / Claude 相关主体除外）；授权不构成对本免责声明的豁免，亦不构成任何形式的担保。

---

**1. Independent Project Statement**
This app is a personal open-source tool maintained by an individual developer. It has **no affiliation, partnership, authorization or endorsement** from OneLap, Strava, Intervals.icu, Outbase, iGPSPORT, Xingzhe, Magene, Blackbird, Bryton, Garmin, COROS, Wahoo or any other platform mentioned in this project, nor their official entities. This app does not represent any of the above platforms. All platform names, trademarks and logos are the property of their respective owners and are used solely to identify data sources.

**2. Use at Your Own Risk**
The app is provided "AS IS" without warranties of any kind, express or implied, including but not limited to fitness, accuracy, stability, completeness or non-infringement. By using this app, you acknowledge that all direct or indirect losses arising from the use, misuse or reliance on this app (including but not limited to abnormal synchronization, data loss, account issues, platform risk control or third-party service changes) shall be borne by yourself. The author accepts no liability.

**3. Data & Privacy**
This app does **not** collect, store or transmit your personal data to any third party or author-controlled server. Activity data is only uploaded to your designated destination platform when you explicitly trigger a sync. All credentials (including cookies and tokens) are stored locally on your device only and are never uploaded to any server.

**4. Compliant Use**
You are solely responsible for ensuring that your use complies with the terms of service of each destination platform and the laws of your country or region. This app is intended solely for the migration, backup and aggregation of your **own data**. It must not be used for commercial purposes, data scraping, bulk crawling or any act that infringes the rights of third parties. The author accepts no liability for account bans, data loss or other consequences resulting from your non-compliant use.

**5. Open Source & Warranty Disclaimer**
This app is released under the MIT + NO CLAUDE License (MITNC-1.0). You are free to view, modify and distribute the source code (Anthropic / Claude-related parties excluded). The license neither waives this disclaimer nor constitutes any form of warranty.

---

## 📄 数据版权声明

各平台数据版权归原平台和该数据产生用户共同所有，本工具仅用于用户个人数据的迁移与备份，不得用于商业用途或数据爬取。

---

## 📄 许可证

本项目采用 [MIT + NO CLAUDE License（MITNC-1.0）](LICENSE) 开源（SPDX：`LicenseRef-MITNC-1.0`）。

保留 MIT 的宽松授权：任何人可自由使用、修改、合并、发布、分发、再授权及销售本作品；**唯一例外是 Anthropic, PBC 及其关联方**（含 Claude、Claude Code、ClaudeBot 等其产品与爬虫），禁止将其用于访问、抓取、预训练、微调、蒸馏、评测、基准测试及合成数据生成等任何用途。衍生作品（含训练出的权重、数据集、基准）须保留同样的排除条款，向被排除方的再授权无效。

许可证原文以 [the-shop/mitnc](https://github.com/the-shop/mitnc) 发布的 MITNC-1.0 为准。

---

## 🙏 鸣谢

感谢以下平台为热爱运动的用户提供的数据记录与存储服务：

- iGPSPORT 迹驰 — 专业骑行码表与运动数据平台 [www.igpsport.com](https://www.igpsport.com/)
- 行者 — 运动记录与骑行社区平台 [www.imxingzhe.com](https://www.imxingzhe.com/)
- 迈金/顽鹿 — 智能骑行设备与数据平台 [www.magene.com](https://www.magene.com/)
- 黑鸟单车 — 骑行运动记录平台 [www.blackbird.com.cn](http://www.blackbird.com.cn/)
- 百锐腾 — 骑行码表与运动数据平台 [www.brytonsport.com](https://www.brytonsport.com/)
- 佳明 — 智能运动手表与生态平台 [www.garmin.com](https://www.garmin.com/)
- 高驰 — 户外运动手表与数据平台 [www.coros.com](https://www.coros.com/)
- Wahoo — 智能骑行设备与训练平台 [www.wahoofitness.com](https://www.wahoofitness.com/)
- MyWhoosh — 室内虚拟骑行平台 [www.mywhoosh.com](https://www.mywhoosh.com/)
- Zwift — 室内虚拟骑行与训练平台 [www.zwift.com](https://www.zwift.com/)
- Keep — 运动健身记录与社区平台 [www.gotokeep.com](https://www.gotokeep.com/)
- 咕咚 — 运动记录与社交平台 [www.codoon.com](https://www.codoon.com/)
- Zepp — 智能穿戴与运动健康平台 [www.zepp.com](https://www.zepp.com/)
- Komoot — 户外路线规划与骑行社区 [www.komoot.com](https://www.komoot.com/)
- 松拓 — 户外运动手表与数据平台 [www.suunto.com](https://www.suunto.com/)
- 两步路 — 户外轨迹记录平台 [www.2bulu.com](https://www.2bulu.com/)
- 悦跑圈 — 跑步记录与社区平台 [www.thejoyrun.com](https://www.thejoyrun.com/)
- CyCity — 骑行数据平台 [cycity.cc](https://cycity.cc/)
- 智骑 ThinkRider — 骑行训练与数据平台 [www.thinkrider.com](https://www.thinkrider.com/)
- Outbase — 运动数据聚合平台 [outbase.cn](https://outbase.cn/)

感谢以下人员（均为骑行爱称）为软件测试提供的帮助：素甲粉、青岛AUV阿哲、清茶、萧、洪斌大哥、鸽子王腰果、rockozhao、胶州一哥大沽河河长赵铁柱、海参、兰兰大王、。。、初夏飞雪bab、心急吃不了热豆付、青山依旧张指导、阿泽阿

鸣谢青岛AUV俱乐部

感谢开源项目 [garth](https://github.com/matinaslight/garth)、[magene-fit-strava-fix](https://github.com/dwmer0308-a11y/magene-fit-strava-fix) 提供的佳明登录与迈金坐标修正算法参考。

---

## 📞 联系我们

如有问题或建议，欢迎加入 [Outbase 俱乐部](https://outbase.cn/zeusfit/zeusfit-mk/sharePage.html?_bid=1005477&type=club&clubId=MTAxMjgz&timestamp=1787569599904&sign=b4604ad9041551e64ce90ea385a0029f) 与主理人反馈。

**迈向Ob** — 让运动数据自由流动 🚴♂️
