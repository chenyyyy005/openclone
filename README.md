<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/readme/hero-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="./assets/readme/hero-light.svg">
    <img src="./assets/readme/hero-light.svg" width="100%" alt="OpenClone 多语言版本：在手机本地将已安装 Android 应用重打包为独立分身，内置 14 种语言，无需 Root、无广告、不联网">
  </picture>
</p>

<p align="center">
  <a href="https://github.com/chenyyyy005/openclone/releases/latest"><b>下载最新 APK</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/chenyyyy005/openclone/actions">GitHub Actions 构建产物</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/chenyyyy005/openclone/releases">全部版本</a>
</p>

<p align="center">
  <a href="https://github.com/chenyyyy005/openclone/actions/workflows/build.yml"><img alt="GitHub Actions 构建状态" src="https://github.com/chenyyyy005/openclone/actions/workflows/build.yml/badge.svg"></a>
  <a href="https://github.com/chenyyyy005/openclone/releases/latest"><img alt="最新发行版" src="https://img.shields.io/github/v/release/chenyyyy005/openclone?label=release&color=0f766e&labelColor=1e293b"></a>
  <img alt="支持 Android 8.0 及以上" src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-334155?labelColor=1e293b">
  <img alt="开发语言 Kotlin 1.9.24" src="https://img.shields.io/badge/Kotlin-1.9.24-334155?labelColor=1e293b">
  <a href="LICENSE"><img alt="开源协议 GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-2563eb?labelColor=1e293b"></a>
</p>

---

## 这是什么项目

OpenClone 多语言版本可以把手机上已安装的 Android 应用，直接重打包成一个新的独立 APK。生成的分身带有独立包名，并使用本地管理的密钥重新签名，系统会把它当成独立应用运行，适合多账号并行或隔离测试，不会改动原应用的数据。

- **内置 14 种常用语言**：包含 **English（默认）、简体中文、繁體中文、Bahasa Indonesia、Español、Português、Русский、日本語、한국어、हिन्दी、Deutsch、Français、Tiếng Việt** 以及 **العربية（RTL 镜像布局）**，可在设置页下滑切换，也兼容 Android 13 及以上的系统单应用语言设置。
- **细节随语言同步**：打包进度、报错提示、安装错误码，以及历史记录和密钥详情里的日期与文件大小，都会跟着当前语言切换。
- **离线运行且开源**：遵循 [GNU GPL v3.0](LICENSE) 协议开源，全程在手机本地离线完成，无广告、不联网。

---

## 界面预览

> 以下为 `0.4.5-build2` 在 Android 虚拟运行环境下的实测界面截图。

| 应用列表 | 分身配置 |
|:---:|:---:|
| <img src="./docs/images/01-app-list-zh.png" width="260" alt="OpenClone 多语言版本应用列表界面，支持筛选系统与用户应用并按名称或包名搜索"> | <img src="./docs/images/02-clone-config-zh.png" width="260" alt="OpenClone 多语言版本分身配置界面，支持设置数量、名称、包名、图标与高级选项"> |
| **分身历史** | **设置与语言切换** |
| <img src="./docs/images/03-clone-history-zh.png" width="260" alt="OpenClone 多语言版本分身历史界面，可重新安装、分享或删除已生成的分身 APK"> | <img src="./docs/images/04-settings-language-zh.png" width="260" alt="OpenClone 多语言版本设置界面，展示顶部点击下滑切换 14 种语言、深色模式与兼容模式选项"> |

---

## 快速安装与使用

安装包通过 GitHub 分发，不放在源码目录里，可以按下面两种方式获取（详细说明见 [apk/README.md](apk/README.md)）：

| 获取途径 | 适用情况 | 入口 |
| --- | --- | --- |
| 正式发行版 | 下载带版本号的发布包 | [Releases 最新版本](https://github.com/chenyyyy005/openclone/releases/latest) |
| CI 自动构建 | 获取最新自动编译的 `OpenClone-apk` | [GitHub Actions 记录](https://github.com/chenyyyy005/openclone/actions) |

**首次使用只需要三步：**

1. 在 Android 8.0（API 26）及以上手机安装 OpenClone，并按系统提示开启**安装未知应用**权限。
2. 在首页搜索或切到网格视图点选目标应用，按需要调整分身数量（1–20 个）、名称、包名、图标，或勾选移除广告 ID 权限。
3. 点击创建分身，等本地打包签名完成后直接安装，也可以之后在**分身历史**里随时重装或分享。

> OpenClone 只申请 `QUERY_ALL_PACKAGES`（读取已安装应用列表）和 `REQUEST_INSTALL_PACKAGES`（唤起系统安装器），没有 `INTERNET` 网络权限，也不带广告或统计 SDK。更换图标通过系统文件选择器读取单张图片，不申请宽泛的媒体读取权限。

---

## 工作原理

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/readme/pipeline-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="./assets/readme/pipeline-light.svg">
    <img src="./assets/readme/pipeline-light.svg" width="100%" alt="OpenClone 四阶段本地打包流水线：读取合并 Split APK、重写包标识、兼容模式 DEX 适配与自定义选项、资源对齐与本地密钥签名">
  </picture>
</p>

整个重打包过程都在手机本地后台完成，不经过云端。完成后，结果页会直接列出这次分身的**兼容性提示**（例如移除了 `sharedUserId`、signature 权限变化、Split APK 合并后的体积说明）和**分身标识状态**（Android ID 隔离情况、广告 ID 状态），方便直接对照排查。

### 核心功能一览

| 模块 | 主要能力 |
| --- | --- |
| 应用浏览 | 列出全部已安装应用（含系统应用），可按系统或用户筛选，或按名称和包名搜索 |
| 批量配置 | 单次创建 1–20 个分身，自动跳过手机里和历史记录中已占用的包名（`.clone1` 起递增） |
| 定制选项 | 修改分身名称与包名、通过系统文件选择器更换图标、勾选移除 `AD_ID` 广告标识符权限 |
| 兼容模式 | 默认开启，改写包名的同时同步修正 DEX 文件里的 Authority、自定义权限与账号引用，减少闪退 |
| 历史管理 | 集中保存分身记录与安装包，可搜索、按文件可用状态筛选，随时重新安装、分享或删除 |
| 密钥备份 | 查看签名证书主体、算法、有效期与 SHA-256 指纹，支持设密码导出 `.p12` 与换机恢复 |
| 语言设置 | 在设置页顶部点击下滑即可切换 14 种内置语言，无需重启即可生效 |

---

## 兼容性与使用边界

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/readme/boundaries-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="./assets/readme/boundaries-light.svg">
    <img src="./assets/readme/boundaries-light.svg" width="100%" alt="OpenClone 提供的本地分身能力与明确不做的能力边界对照图">
  </picture>
</p>

安装前先确认以下四条实际限制：

- **强风控与签名校验应用**：银行、支付、部分游戏或依赖 Play Integrity 校验的应用，重签名后可能闪退或拒绝运行。
- **Google 登录受限**：分身的新包名和签名证书未登记在原开发者的 Google Cloud / Firebase 项目里，Google 登录会被拒绝。
- **数据独立且无法经商店更新**：分身只复制安装包，不迁移原应用的登录态和本地数据，也无法直接通过应用商店覆盖升级。
- **妥善备份签名密钥**：首次创建分身时会生成一份本地 PKCS#12 密钥（`openclone-keystore.p12`）并持续复用。密钥一旦丢失，旧分身只能卸载重装并清空数据，换机或卸载前建议先在 **设置 → 签名密钥 → 导出密钥** 里做好备份。

OpenClone 仅限个人合法用途（如多账号管理与应用测试），请勿用于盗版、绕过付费或违反目标应用服务条款的行为。
