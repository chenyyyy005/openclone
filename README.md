<p align="center">
  <img src="./assets/readme/hero.svg" width="100%" alt="OpenClone 中文版：在手机本地将已安装 Android 应用重打包为独立分身，无需 Root、无广告、不联网">
</p>

<p align="center">
  <a href="https://github.com/chenyyyy005/openclone/releases/latest"><b>下载最新 APK</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/chenyyyy005/openclone/actions">GitHub Actions 构建产物</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/chenyyyy005/openclone/releases">全部版本</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/Nbill27/openclone">上游原仓库</a>
</p>

<p align="center">
  <a href="https://github.com/chenyyyy005/openclone/actions/workflows/build.yml"><img alt="GitHub Actions 构建状态" src="https://github.com/chenyyyy005/openclone/actions/workflows/build.yml/badge.svg"></a>
  <a href="https://github.com/chenyyyy005/openclone/releases/latest"><img alt="最新发行版" src="https://img.shields.io/github/v/release/chenyyyy005/openclone?label=release&color=ffffff&labelColor=18181b"></a>
  <img alt="支持 Android 8.0 及以上" src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-18181b">
  <img alt="开发语言 Kotlin 1.9.24" src="https://img.shields.io/badge/Kotlin-1.9.24-18181b">
  <a href="LICENSE"><img alt="开源协议 GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-ffffff?labelColor=18181b"></a>
</p>

---

## 这是什么项目

OpenClone 可以把 Android 手机上已经安装的应用，直接重打包成一个新的独立 APK。生成的分身拥有新的包名，并使用 OpenClone 管理的本地密钥重新签名，因此系统会把它视为独立应用，适合双开账号或隔离测试，不会改动原应用数据。

本仓库是基于 [Nbill27/openclone](https://github.com/Nbill27/openclone)（`v0.4.5`）维护的**简体中文分支**（版本号格式为 `<上游版本> zh build<N>`，当前为 `0.4.5 zh build1`），重点补充了三项改动：

- 将默认界面资源 `values/` 切换为简体中文（未匹配其他语言时默认显示中文），同时合入上游 PR #4 英文翻译，并在设置页顶部新增点击下滑语言切换，可在 **简体中文 / English / Bahasa Indonesia / 跟随系统** 间即时切换（完整保留 `values-zh/`、`values-en/`、`values-in/` 资源）。
- 将克隆进度提示、引擎报错、安装错误码，以及历史记录与密钥详情中的日期和文件大小改为随当前应用语言适配。
- 将本分支协议调整为 [GNU GPL v3.0](LICENSE)，并在 [LICENSE-MIT](LICENSE-MIT) 中完整保留上游原作者 Nabil Deja 的 MIT 版权与许可声明。

---

## 界面预览

> 以下为 `0.4.5 zh build1` 在 Android 虚拟运行环境下的实测界面截图。

| 应用列表 | 分身配置 |
|:---:|:---:|
| <img src="./docs/images/01-app-list-zh.png" width="260" alt="OpenClone 中文版应用列表界面，支持筛选系统与用户应用并按名称或包名搜索"> | <img src="./docs/images/02-clone-config-zh.png" width="260" alt="OpenClone 中文版分身配置界面，支持设置数量、名称、包名、图标与高级选项"> |
| **分身历史** | **设置与语言切换** |
| <img src="./docs/images/03-clone-history-zh.png" width="260" alt="OpenClone 中文版分身历史界面，可重新安装、分享或删除已生成的分身 APK"> | <img src="./docs/images/04-settings-language-zh.png" width="260" alt="OpenClone 中文版设置界面，展示顶部点击下滑切换语言、深色模式与兼容模式选项"> |

---

## 快速安装与使用

仓库不直接提交二进制安装包，可通过以下任一方式获取 APK（详细发布说明见 [apk/README.md](apk/README.md)）：

| 获取途径 | 适用情况 | 入口 |
| --- | --- | --- |
| 正式发行版 | 获取带版本号的发布包 | [Releases 最新版本](https://github.com/chenyyyy005/openclone/releases/latest) |
| CI 自动构建 | 获取 `main` 分支最新编译的 `OpenClone-apk` | [GitHub Actions 记录](https://github.com/chenyyyy005/openclone/actions) |
| 自行编译 | 本地构建 Debug 或签名 Release 包 | 见下文[从源码构建](#从源码构建) |

**安装与首次创建分身只需三步：**

1. 在 Android 8.0（API 26）及以上手机安装 OpenClone，并按系统提示为其开启**安装未知应用**权限。
2. 在首页搜索或从四列应用选择器点选目标应用，按需调整分身数量（1–20 个）、名称、包名、自定义图标或移除广告 ID 权限。
3. 点击创建分身，等待本地打包签名完成后直接安装，或稍后在**分身历史**里重新安装与分享。

> OpenClone 仅申请 `QUERY_ALL_PACKAGES`（读取已安装应用列表）和 `REQUEST_INSTALL_PACKAGES`（唤起系统安装器），未申请 `INTERNET` 网络权限，也不包含广告或统计 SDK。自定义图标通过系统文件选择器读取单张图片，不申请宽泛的媒体权限。

---

## 工作原理

<p align="center">
  <img src="./assets/readme/pipeline.svg" width="100%" alt="OpenClone 四阶段本地打包流水线：读取合并 Split APK、重写包标识、兼容模式 DEX 适配与自定义选项、资源对齐与本地密钥签名">
</p>

所有处理都在后台线程完成，不依赖云端服务。结果页会主动展示本次分身的**兼容性提示**（如 `sharedUserId` 移除、signature 权限变化、Split 合并体积说明）和**分身标识说明**（Android ID 自动隔离、广告 ID 状态），不用靠猜排查问题。

### 核心功能一览

| 模块 | 主要能力 |
| --- | --- |
| 应用浏览 | 列出全部已安装应用（含系统应用），支持按类型筛选、名称/包名搜索及延迟加载图标 |
| 批量配置 | 单次创建 1–20 个分身，自动跳过已安装和历史记录中占用的包名（`.clone1` 起递增） |
| 定制选项 | 支持修改名称与包名、通过系统文件选择器更换图标、勾选移除 `AD_ID` 广告标识符权限 |
| 兼容模式 | 默认开启，重写清单标识后同步在 `classes*.dex` 中就地适配厂商 Authority、自定义权限与账号类型 |
| 历史管理 | 保存本地分身记录与安装包，支持搜索、按可用状态筛选、重新安装、系统分享与删除 |
| 密钥备份 | 查看签名证书主体、算法、有效期与 SHA-256 指纹，支持带密码导出 `.p12` 与换机导入恢复 |
| 语言切换 | 默认简体中文界面，支持在设置页顶部点击下滑切换「简体中文 / English / Bahasa Indonesia / 跟随系统」 |

---

## 兼容性与使用边界

<p align="center">
  <img src="./assets/readme/boundaries.svg" width="100%" alt="OpenClone 提供的本地分身能力与明确不做的能力边界对照图">
</p>

安装前需要了解以下实际限制：

- **强风控与签名校验应用**：银行、支付、部分游戏或依赖 Play Integrity 校验的应用在重签名后可能闪退或拒绝运行。
- **Google 登录受限**：分身包名与签名证书未注册在原开发者的 Google Cloud / Firebase 项目中，Google 登录会被拒绝。
- **全新数据与商店更新**：分身只复制安装包，不迁移原应用登录态或私有数据，也无法直接通过应用商店覆盖更新。
- **妥善备份签名密钥**：OpenClone 首次创建分身时生成本地 PKCS#12 密钥（`openclone-keystore.p12`）并复用。若密钥丢失，已安装分身将无法覆盖升级，只能卸载重装并清空数据。换机或卸载前请前往 **设置 → 签名密钥 → 导出密钥** 保存备份。

OpenClone 仅限个人合法用途（如多账号管理与应用测试），请勿用于盗版、绕过付费或违反目标应用服务条款的行为。

---

## 从源码构建

构建环境要求：**JDK 17**（AGP 8.4.2 不支持 JDK 21+）、**Android SDK Platform 34**、**Build-Tools 34.0.0**。

```bash
git clone https://github.com/chenyyyy005/openclone.git
cd openclone
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Windows PowerShell 下执行：

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

Debug 安装包输出到 `app/build/outputs/apk/debug/OpenClone-<version>-zh-build<N>-debug.apk`。推送至 `main` 分支或提交 PR 时，GitHub Actions 会自动执行单元测试、Android Lint 并上传 APK 产物；推送 `v*.*.*-zh-build*` 标签会自动创建 GitHub Release。

<details>
<summary><b>展开查看：签名 Release 构建、技术栈与项目目录结构</b></summary>

### 构建签名 Release APK

在项目根目录创建 `signing.properties`（已被 `.gitignore` 忽略），填入签名信息后运行 `./gradlew assembleRelease`：

```properties
storeFile=path/to/release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

GitHub Actions 通过仓库 Secrets（`OPENCLONE_KEYSTORE_BASE64`、`OPENCLONE_KEYSTORE_PASSWORD`、`OPENCLONE_KEY_ALIAS`、`OPENCLONE_KEY_PASSWORD`）注入发布密钥；未配置时自动回退为 Debug APK。

### 核心技术栈

| 模块 | 技术选型 |
| --- | --- |
| 开发语言与构建 | Kotlin 1.9.24、AGP 8.4.2、Gradle 8.7、Kotlin Coroutines 1.8.1 |
| 界面组件 | Android Views、Material Components 1.12.0、RecyclerView、View Binding |
| APK 处理与签名 | [REAndroid ARSCLib](https://github.com/REAndroid/ARSCLib) 1.4.0、[AOSP apksig](https://android.googlesource.com/platform/tools/apksig/) 8.5.2、[Bouncy Castle](https://www.bouncycastle.org/) 1.78.1 |
| 单元测试 | JUnit 4.13.2、Robolectric 4.13（`CloneConfigTest`、`ManifestNamingTest`、`CloneEngineIntegrationTest`、`LanguageSwitcherVirtualTest`） |

### 项目目录结构

```text
openclone/
├── .github/workflows/build.yml           # 自动单元测试、Lint 与 APK 构建发布
├── assets/readme/                        # README 原生纯 SVG 视觉资产
├── apk/README.md                         # 安装包下载与发布指引
├── app/src/main/
│   ├── AndroidManifest.xml
│   ├── java/dev/bill/openclone/          # 界面、AppLanguage、CloneEngine、DexPatcher、ApkInstaller、KeystoreManager 等
│   └── res/
│       ├── values/                       # 默认简体中文资源、配色与主题
│       ├── values-zh/                    # 显式简体中文资源，保障非中文系统手动切换生效
│       ├── values-en/                    # 英文多语言资源（合入上游 PR #4 翻译）
│       └── values-in/                    # 上游印尼语多语言资源
├── app/src/test/java/dev/bill/openclone/ # 单元、端到端签名合并与 Robolectric 界面切换测试
├── docs/images/                          # 应用图标与中文实测界面截图
├── LICENSE                               # GNU GPL v3.0 协议全文
├── LICENSE-MIT                           # 上游原版 MIT 版权与许可声明
└── README.md
```

</details>

---

## 致谢与开源协议

- 原版项目由 **Nabil Deja** 开发，上游仓库位于 [Nbill27/openclone](https://github.com/Nbill27/openclone)。
- 感谢 [REAndroid ARSCLib](https://github.com/REAndroid/ARSCLib)、[AOSP apksig](https://android.googlesource.com/platform/tools/apksig/) 与 [Bouncy Castle](https://www.bouncycastle.org/) 等开源项目提供底层能力支持。
- 本中文修改版基于 [GNU General Public License v3.0（GPL-3.0）](LICENSE) 发布；上游原始代码遵循 [MIT License](LICENSE-MIT)（`Copyright (c) 2026 Nabil Deja`），原始版权与许可声明完整保留于仓库 [LICENSE-MIT](LICENSE-MIT)。
