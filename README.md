<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/readme/hero-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="./assets/readme/hero-light.svg">
    <img src="./assets/readme/hero-light.svg" width="100%" alt="OpenClone：在手机本地把已安装 Android 应用重打包为独立分身，无需 Root、不联网，支持批量多开与应用层机型伪装">
  </picture>
</p>

<p align="center">
  <a href="https://github.com/chenyyyy005/openclone/releases/latest"><b>下载最新 APK</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/chenyyyy005/openclone/actions">GitHub Actions 构建产物</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/chenyyyy005/openclone/releases">全部版本</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/chenyyyy005/openclone/issues">问题反馈</a>
</p>

<p align="center">
  <a href="https://github.com/chenyyyy005/openclone/actions/workflows/build.yml"><img alt="GitHub Actions 构建状态" src="https://github.com/chenyyyy005/openclone/actions/workflows/build.yml/badge.svg"></a>
  <a href="https://github.com/chenyyyy005/openclone/releases/latest"><img alt="最新发行版" src="https://img.shields.io/github/v/release/chenyyyy005/openclone?label=release&color=27272a&labelColor=18181b"></a>
  <img alt="支持 Android 8.0 及以上" src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3f3f46?labelColor=18181b">
  <img alt="开发语言 Kotlin 1.9.24" src="https://img.shields.io/badge/Kotlin-1.9.24-3f3f46?labelColor=18181b">
  <a href="LICENSE"><img alt="开源协议 GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-27272a?labelColor=18181b"></a>
</p>

---

## 这是什么项目

OpenClone 可以把手机上已安装的 Android 应用，直接在本地重打包成一个新的独立 APK。生成的分身带有独立包名，并使用本地管理的签名密钥重新签名，系统会把它当成独立应用运行，不会改动原应用的数据。

- **内置 14 种常用语言**：包含 **English（默认）、简体中文、繁體中文、Bahasa Indonesia、Español、Português、Русский、日本語、한국어、हिन्दी、Deutsch、Français、Tiếng Việt** 与 **العربية（RTL 布局）**，在设置页点击即可下滑切换，同时兼容 Android 13 及以上的系统单应用语言设置。
- **本地离线运行**：遵循 [GNU GPL v3.0](LICENSE) 协议开源，不含广告和统计 SDK，也不申请 `INTERNET` 网络权限。

---

## 界面预览

| 应用列表 | 分身配置 |
|:---:|:---:|
| <img src="./docs/images/01-app-list-zh.png" width="260" alt="OpenClone 应用列表界面，支持筛选系统与用户应用并按名称或包名搜索"> | <img src="./docs/images/02-clone-config-zh.png" width="260" alt="OpenClone 分身配置界面，支持设置数量、名称、包名、图标与高级选项"> |
| **分身历史** | **设置与语言切换** |
| <img src="./docs/images/03-clone-history-zh.png" width="260" alt="OpenClone 分身历史界面，可重新安装、分享或删除已生成的分身 APK"> | <img src="./docs/images/04-settings-language-zh.png" width="260" alt="OpenClone 设置界面，展示顶部下滑切换 14 种语言、深色模式与兼容模式选项"> |

---

## 快速安装与使用

安装包通过 GitHub 分发，不放在源码目录中（详细说明见 [apk/README.md](apk/README.md)）：

| 获取途径 | 适用情况 | 入口 |
| --- | --- | --- |
| 正式发行版 | 下载带版本号的发布包 | [Releases 最新版本](https://github.com/chenyyyy005/openclone/releases/latest) |
| CI 自动构建 | 获取最新自动编译的 `OpenClone-apk` | [GitHub Actions 记录](https://github.com/chenyyyy005/openclone/actions) |

1. 在 Android 8.0（API 26）及以上手机安装 OpenClone，并按系统提示开启**安装未知应用**权限。
2. 在首页搜索或浏览点选目标应用，按需要调整分身数量（1–20 个）、名称、包名、图标或高级选项。
3. 点击创建分身，等本地打包签名完成后直接安装，也可以之后在**分身历史**里随时重装或分享。

> OpenClone 只申请 `QUERY_ALL_PACKAGES`（读取已安装应用列表）和 `REQUEST_INSTALL_PACKAGES`（唤起系统安装器）。更换图标通过系统文件选择器读取单张图片，不申请宽泛的媒体权限。

---

## 工作原理

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/readme/pipeline-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="./assets/readme/pipeline-light.svg">
    <img src="./assets/readme/pipeline-light.svg" width="100%" alt="OpenClone 本地四步重打包流程：读取与合并、改写包标识、适配与伪装、对齐并签名">
  </picture>
</p>

打包完成后，结果页会直接列出该分身的**兼容性提示**（例如移除了 `sharedUserId`、signature 权限变化或 Split APK 合并说明）与**分身标识状态**（Android ID 隔离、广告 ID、机型伪装与签名回传状态），方便逐项对照排查。

| 模块 | 主要能力 |
| --- | --- |
| 批量配置 | 单次创建 1–20 个分身，自动跳过手机和历史记录中已占用的包名（`.clone1` 起递增） |
| 定制选项 | 修改分身名称与包名、通过系统文件选择器更换图标、勾选移除 `AD_ID` 广告标识符权限 |
| 机型与签名选项 | 在高级选项中可按需启用应用层机型伪装（内置 8 款旗舰预设、随机分配与自定义）与 Java 层原签名回传；关闭时零注入、不额外改动包结构 |
| 兼容模式 | 默认开启，改写包名时同步修正 DEX 中的 Authority、自定义权限与账号引用，并处理 Split APK 合并与 16KB 对齐 |
| 历史与密钥备份 | 集中管理分身 APK 的重装、分享与删除；查看本地签名证书 SHA-256 指纹，支持设密码导出 `.p12` 与换机恢复 |

---

## 兼容性与使用边界

| 项目 | 实际情况 |
| --- | --- |
| **适用范围** | 常规工具、效率、影音、笔记、轻度社区、单机或无强反作弊壳的应用与游戏，以及常见 Split APK 分包应用 |
| **强风控与加固应用** | 银行、支付、政务、深度商业加固壳，以及强反作弊大型网游在底层会校验官方签名与包名完整性，重打包后可能闪退或触发风控，建议这类应用优先使用手机系统自带分身 |
| **第三方登录与支付** | Google 登录、Google 内购，以及强校验原包名与签名的微信、QQ、支付宝快捷登录或支付回调通常会受限，需改用手机号或账号密码登录 |
| **机型伪装范围** | 仅作用于应用层 `Build` 字段、默认 HTTP 与 WebView UA，不修改系统版本号与硬件芯片指纹，也不能绕过底层 Native 校验 |
| **数据与签名密钥** | 分身与原应用数据彼此独立，无法通过应用商店覆盖更新。首次创建分身会生成本地 `openclone-keystore.p12` 密钥；换机或卸载前建议先在 **设置 → 签名密钥 → 导出密钥** 做好备份 |

---

## 免责声明

- 本项目遵循 [GNU GPL v3.0](LICENSE) 协议开源，仅用于个人学习、多账号管理与应用兼容测试等合法场景，上游原始代码的 MIT 版权与许可声明保留于 [LICENSE-MIT](LICENSE-MIT)。
- 请遵守目标应用的服务条款与所在地区的法律法规，勿将本工具用于盗版、绕过付费限制、破坏风控安全或批量滥用。
- 重打包和机型伪装会改变应用的签名与运行环境，由此引发的应用闪退、数据丢失或账号受限风险由使用者自行承担；使用前请做好原应用数据与本地签名密钥备份。

---

如果 OpenClone 帮到你解决了日常多开或应用测试需求，欢迎在页面右上角点一颗 **Star** 支持项目继续维护；使用中遇到兼容问题或有功能建议，也可以直接提 [Issue](https://github.com/chenyyyy005/openclone/issues)。
