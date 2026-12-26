<p align="center">
  <img src="docs/images/feature-graphic.png" alt="OpenClone — 本地开源 Android 应用分身工具" width="100%">
</p>

<h1 align="center"><img src="docs/images/app-icon.png" width="48" alt="" valign="middle"> OpenClone 中文版</h1>

<p align="center">
  开源 Android 应用分身工具的简体中文分支。<br>
  直接从手机已安装的应用生成独立安装包——无需 Root、无广告、无需账号、不连接远程服务器。
</p>

<p align="center">
  <a href="https://github.com/chenyyyy005/openclone/releases/latest"><b>下载最新 APK</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/chenyyyy005/openclone/releases">全部版本</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/chenyyyy005/openclone/actions">GitHub Actions 构建产物</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/Nbill27/openclone">上游原仓库</a>
</p>

<p align="center">
  <a href="https://github.com/chenyyyy005/openclone/actions/workflows/build.yml"><img alt="Build" src="https://github.com/chenyyyy005/openclone/actions/workflows/build.yml/badge.svg"></a>
  <a href="https://github.com/chenyyyy005/openclone/releases"><img alt="Latest release" src="https://img.shields.io/github/v/release/chenyyyy005/openclone?label=release&color=ffffff&labelColor=242424"></a>
  <img alt="Platform: Android" src="https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white">
  <img alt="Minimum Android: 8.0" src="https://img.shields.io/badge/minAndroid-8.0%20(API%2026)-242424">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-1.9.24-7F52FF?logo=kotlin&logoColor=white">
  <a href="LICENSE"><img alt="License: GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-ffffff?labelColor=242424"></a>
  <img alt="No ads" src="https://img.shields.io/badge/ads-none-242424">
  <a href="https://github.com/chenyyyy005/openclone/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/chenyyyy005/openclone/total?label=downloads&color=ffffff&labelColor=242424"></a>
</p>

---

## 中文分支说明

本仓库基于 [Nbill27/openclone](https://github.com/Nbill27/openclone)（v0.4.5）二次开发，主要改动包括：

- **新增简体中文资源（`values-zh-rCN`）**：在中文系统环境下自动显示简体中文，同时保留上游原有的 `values/` 印尼语资源，方便后续同步上游更新。
- **补齐代码内硬编码文案的多语言支持**：将克隆进度提示、引擎报错、未知安装错误码，以及历史记录和密钥详情中的日期与文件大小格式改为跟随系统语言。
- **开源协议调整**：本中文修改版基于 **GNU GPL v3.0** 发布，同时在 [`LICENSE-MIT`](LICENSE-MIT) 中完整保留上游原作者 Nabil Deja 的 MIT 版权与许可声明。

---

## 界面预览

> 以下为上游原版界面截图；在简体中文系统的 Android 设备上安装本分支版本后，应用界面会自动显示为简体中文。

| 应用列表 | 分身配置 |
|:---:|:---:|
| <img src="docs/images/01-daftar-aplikasi.png" width="260" alt="OpenClone 应用列表"> | <img src="docs/images/02-konfigurasi-clone.png" width="260" alt="OpenClone 分身配置"> |
| **分身历史** | **设置** |
| <img src="docs/images/03-riwayat-clone.png" width="260" alt="OpenClone 分身历史"> | <img src="docs/images/04-pengaturan.png" width="260" alt="OpenClone 设置"> |

---

## OpenClone 是什么

OpenClone 可以将手机上已经安装的应用重新打包成一个新的独立 APK。生成的分身会分配新的包名，并使用 OpenClone 管理的签名密钥重新签名，因此 Android 会把它识别为另一个独立应用，适合双开账号或隔离测试，不会修改原应用本体。

整个打包和签名过程都在手机本地完成。应用没有账号系统、广告、统计 SDK 或云端服务，清单文件（`AndroidManifest.xml`）也不申请 `INTERNET` 网络权限。

> OpenClone 只负责修改**应用包标识**并在兼容模式下适配冲突的组件引用，不会伪造设备信息、绕过应用签名校验或绕过 Play Integrity。具体限制见[兼容性与限制](#兼容性与限制)。

## 主要功能

### 浏览与筛选应用

- 列出设备上全部已安装应用（包含系统应用），支持按“全部 / 系统 / 用户”筛选。
- 支持按应用名称或包名实时搜索，也提供四列网格应用选择器。
- 图标按可见列表项延迟加载并缓存，安装数百个应用时仍能流畅滚动。

### 配置单个或批量分身

- 支持单次创建 **1 至 20 个分身**，自动跳过已安装和历史记录中已占用的包名，生成连续编号（如 `com.example.app.clone1`、`.clone2`）。
- 创建单个分身时可自定义应用名称与包名，开始前自动校验格式与冲突。
- 支持通过 Android 系统文件选择器更换分身图标（无需申请相册或全盘存储权限）。
- 高级选项可查看源应用版本与 Split APK 数量，并可勾选**移除广告 ID 权限**（移除 `com.google.android.gms.permission.AD_ID`，使分身读取到归零的广告标识符）。

### 打包与签名流程

- 自动读取并合并 App Bundle 产生的 Split APK，输出单个可安装的 APK 文件。
- 同步重写清单文件与 `resources.arsc` 资源表中的包名，并调整权限声明、ContentProvider 的 `authorities`、组件权限引用、进程名和 `taskAffinity`。
- 默认开启**兼容模式**，在 `classes*.dex` 中就地适配改名后的厂商 Authority、`content://` URI、自定义权限和账号类型，使复杂应用能够与原应用共存。
- 清理旧签名信息，保留无关的 `META-INF` 服务描述文件。
- 使用本地持久保存的 OpenClone 密钥执行 APK 签名（Android 7.0+ 启用 V2 + V3，低版本 `minSdk` 同时保留 V1）。
- 全流程在后台线程执行，界面实时显示步骤与进度，支持中途取消。

### 结果检查与说明

分身生成完成后，结果页会直接列出可能影响运行的关键信息：

- **兼容性提示**：说明是否移除了 `sharedUserId`、signature 级别权限变化、原生库解压要求，以及 Split APK 合并带来的体积变化。
- **分身标识说明**：明确告知签名变更后 Android ID 会自动隔离、广告 ID 是否已归零，以及设备型号与网络 IP 仍与原应用保持一致。

### 安装、分享与历史管理

- 直接通过 Android 系统安装器安装分身，批量创建时可逐个追踪安装状态。
- 支持调用系统分享菜单发送 APK，或在文件管理器中查看。
- **分身历史**自动记录每次生成的分身，可按名称/包名搜索或按“全部 / 可用 / 已缺失”筛选，随时重新安装、分享或删除。

### 设置与签名密钥备份

- 查看当前签名密钥的主体、算法、有效期与 SHA-256 指纹。
- 支持将当前签名密钥**导出**为受密码保护的 `.p12` 备份文件。
- 支持在换机或重装后**导入**备份密钥，覆盖前会弹出二次确认提示。
- 查看分身私有存储目录与应用版本信息。

## 下载与安装

可以从 [Releases 页面](https://github.com/chenyyyy005/openclone/releases/latest) 获取正式安装包，或从 [Actions 构建记录](https://github.com/chenyyyy005/openclone/actions) 下载最新一次自动构建产出的 `OpenClone-apk` 压缩包。

| 获取方式 | 说明 |
|---|---|
| 正式发行版 | [下载最新 Release](https://github.com/chenyyyy005/openclone/releases/latest) |
| 历史版本 | [查看全部 Releases](https://github.com/chenyyyy005/openclone/releases) |
| CI 自动构建 | 在 [Actions](https://github.com/chenyyyy005/openclone/actions) 中下载 `OpenClone-apk` 产物 |
| 自行编译 | 参考下文[从源码构建](#从源码构建) |

仓库本身不提交二进制 APK 文件。有关安装步骤和发布方式，另见 [`apk/README.md`](apk/README.md)。

### 设备要求

- Android 8.0（API 26）及以上系统。
- 需为 OpenClone 开启**安装未知应用**权限，以便唤起系统安装器安装生成的分身 APK。
- 使用 `QUERY_ALL_PACKAGES` 读取已安装应用列表，使用 `REQUEST_INSTALL_PACKAGES` 发起安装。

## 工作原理

Android 系统没有提供让同一应用直接双开的公开 API，因此 OpenClone 通过生成新的独立安装包来实现分身：

```text
手机已安装的应用
     │
     ▼
直接只读加载 Base APK 与 Split APK 并合并
     │
     ▼
重写清单与资源表中的包名及相关组件标识
     │
     ▼
更新应用名称、可选替换图标、可选移除 AD_ID 权限
     │
     ▼
兼容模式下就地适配 classes*.dex 中的 Authority / 权限 / 账号字面量
     │
     ▼
清理旧签名块，保持 resources.arsc 未压缩并对齐 .so 文件
     │
     ▼
使用持久化本地密钥签名输出 APK（V2 + V3，按需 V1）
     │
     ▼
汇总兼容性与标识说明，唤起安装或分享
```

底层使用 [REAndroid ARSCLib](https://github.com/REAndroid/ARSCLib) 读写二进制清单与资源表，使用 [AOSP apksig](https://android.googlesource.com/platform/tools/apksig/) 完成 APK 签名。

### 关键实现细节

- **包标识同步重写**：同时修改 `AndroidManifest.xml` 与 `resources.arsc` 中的包名，而非只改单处。
- **组件引用处理**：重写权限声明、Provider `authorities`、组件权限属性、进程名、任务亲和性（`taskAffinity`）与账号认证 XML，避免与原应用冲突。
- **Split APK 合并**：将 App Bundle 拆分包合并为单一 APK，同时移除未安装动态模块的残留引用。
- **安装规范与对齐**：`resources.arsc` 以未压缩（STORED）方式写入，`.so` 原生库按对齐规则处理。
- **原子写入保护**：APK 签名与密钥导入均先写入临时文件再替换目标文件，防止中途中断导致已有分身或签名密钥损坏。

## 兼容性与限制

OpenClone 修改的是包标识、清单引用和兼容模式下的冲突字面量，并重新签名，无法保证所有应用都能在分身中正常运行：

- **强签名校验与风控应用**：自行校验证书签名、依赖 Play Integrity 认证或带反篡改保护的应用（常见于银行、支付和部分游戏）可能会闪退或拒绝运行。
- **Google 登录不可用**：分身的包名和签名证书未注册在原开发者的 Google Cloud / Firebase 项目中，Google 登录请求会被拒绝。应用在结果页会明确提示这一限制。
- **全新独立安装**：分身只复制安装包，不复制原应用的私有数据或已登录状态。
- **无法通过应用商店更新**：由于包名和签名均与原应用不同，无法直接接收商店推送更新。
- **`sharedUserId` 与 signature 权限**：分身会移除 `sharedUserId` 以允许共存，且与原开发者其他应用间的 signature 级别跨应用权限不再有效。
- **原生库加载**：部分要求解压原生库的应用若加载异常，请确认已在设置中开启**兼容模式**。

### OpenClone 明确不提供的能力

- 不绕过应用自身的签名校验、SafetyNet 或 Play Integrity 检测。
- 不伪造设备指纹：`Build.BRAND`、`Build.MODEL`、`Build.MANUFACTURER`、网络状态和 IP 地址由系统与网络决定，所有应用读取到的值相同（仅可通过移除 `AD_ID` 权限使广告 ID 归零）。
- 不依赖 Root、Xposed 或任何注入式 Hook 框架。

OpenClone 仅限个人合法用途（如多账号管理或应用测试），请勿用于盗版、绕过付费功能、欺诈或违反目标应用服务条款的行为。

## 隐私与安全

- 所有 APK 解析、修改与签名均在本地设备完成。
- 无账号、无远端服务器，清单未声明 `INTERNET` 权限。
- 不包含任何广告或第三方统计追踪 SDK。
- 自定义图标通过系统 Storage Access Framework 读取单张选中图片，不申请宽泛的媒体读取权限。
- 生成的 APK、分身记录与签名密钥均保存在 OpenClone 应用私有目录内。

### 请务必备份签名密钥

OpenClone 在首次创建分身时自动生成一份 PKCS#12 签名密钥（`openclone-keystore.p12`），后续所有分身均使用同一把密钥签名。

**一旦丢失该密钥，设备上已安装的分身将无法通过新版安装包覆盖更新**，只能卸载重装并清空应用数据。

在清除应用数据、卸载 OpenClone 或更换手机前，请前往 **设置 → 签名密钥 → 导出密钥**，设置密码并保存 `.p12` 备份文件。换机或重装后通过 **导入密钥** 恢复即可。导出文件的安全性取决于你设置的备份密码，请妥善保管。

## 技术栈

| 模块 | 技术选型 |
|---|---|
| 开发语言 | Kotlin 1.9.24 |
| 构建工具 | Android Gradle Plugin 8.4.2、Gradle 8.7 |
| 界面框架 | Android Views、XML 布局、Material Components 1.12.0、RecyclerView、View Binding |
| 异步处理 | Kotlin Coroutines 1.8.1 |
| APK 与资源处理 | [REAndroid ARSCLib](https://github.com/REAndroid/ARSCLib) 1.4.0 |
| APK 签名 | [AOSP apksig](https://android.googlesource.com/platform/tools/apksig/) 8.5.2 |
| 证书与密钥管理 | [Bouncy Castle](https://www.bouncycastle.org/) 1.78.1 |
| 单元测试 | JUnit 4.13.2 |

## 从源码构建

### 环境要求

- JDK 17（AGP 8.4.2 不支持 JDK 21 及以上版本）。
- Android SDK Platform 34。
- Android SDK Build-Tools 34.0.0。
- 首次构建需要联网以下载 Gradle 依赖。

### 构建 Debug APK

```bash
git clone https://github.com/chenyyyy005/openclone.git
cd openclone
./gradlew assembleDebug
```

Windows PowerShell 下执行：

```powershell
.\gradlew.bat assembleDebug
```

产物输出路径：

```text
app/build/outputs/apk/debug/OpenClone-<version>-debug.apk
```

### 构建签名 Release APK

在项目根目录新建 `signing.properties`（已被 `.gitignore` 忽略，仅供 `assembleRelease` 读取）：

```properties
storeFile=path/to/release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

然后运行：

```bash
./gradlew assembleRelease
```

若未提供 `signing.properties`，`assembleRelease` 仍可运行，但产物为未签名 APK。GitHub Actions 则通过仓库 Secrets 中的 `OPENCLONE_KEYSTORE*` 变量注入签名密钥；未配置 Secrets 时自动回退构建 Debug APK。

如果 Gradle 找不到 Android SDK，请设置 `ANDROID_HOME` / `ANDROID_SDK_ROOT` 环境变量，或在根目录新建 `local.properties` 指定 `sdk.dir`（不要提交该文件）。

### 运行检查

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

每次推送至 `main` 分支或发起 Pull Request，GitHub Actions 都会自动执行单元测试、Android Lint 和 APK 构建；推送 `v*.*.*` 标签会自动创建 GitHub Release 并附带构建好的 APK。

## 项目结构

```text
openclone/
├── .github/workflows/build.yml
├── apk/
│   └── README.md                         # APK 下载与发布说明（仓库不存放二进制文件）
├── app/src/main/
│   ├── AndroidManifest.xml
│   ├── java/dev/bill/openclone/
│   │   ├── MainActivity.kt               # 首页应用列表、搜索与筛选
│   │   ├── AppPickerActivity.kt          # 全屏四列应用选择器
│   │   ├── CloneConfigActivity.kt        # 分身数量、名称、包名、图标与高级选项
│   │   ├── CloneProgressActivity.kt      # 创建进度、结果页与批量安装
│   │   ├── HistoryActivity.kt            # 分身历史记录、搜索与管理
│   │   ├── SettingsActivity.kt           # 偏好设置与签名密钥导入/导出
│   │   ├── AboutActivity.kt              # 版本、协议与致谢
│   │   ├── CloneEngine.kt                # APK 合并、清单重写、兼容性检查与签名流水线
│   │   ├── DexPatcher.kt                 # 兼容模式 DEX 字符串就地适配
│   │   ├── ApkInstaller.kt               # PackageInstaller 分段写入与安装错误诊断
│   │   ├── InstallStatusReceiver.kt      # 系统安装结果广播接收器
│   │   ├── CloneConfig.kt                # 分身数据模型、校验与批量命名逻辑
│   │   ├── CloneStore.kt                 # 本地分身记录持久化
│   │   ├── KeystoreManager.kt            # 签名密钥生成、持久化、导出与导入
│   │   ├── ManifestNaming.kt             # 清单标识符重写规则
│   │   ├── AppRepository.kt              # 已安装应用扫描与缓存
│   │   ├── AppIcons.kt                   # 图标延迟加载与 LRU 缓存
│   │   ├── AppListAdapter.kt             # 首页列表适配器
│   │   ├── AppPickerAdapter.kt           # 网格选择器适配器
│   │   ├── HistoryAdapter.kt             # 历史列表适配器
│   │   ├── BottomNavView.kt              # 底部三标签导航栏
│   │   ├── RingProgressView.kt           # 环形进度指示器
│   │   └── InstalledApp.kt               # 已安装应用模型
│   └── res/
│       ├── layout/                       # 各界面布局、弹窗与列表项
│       ├── drawable/                     # 图标与背景样式
│       ├── values/                       # 默认资源（上游印尼语）、颜色与主题
│       ├── values-zh-rCN/                # 简体中文多语言资源
│       ├── xml/                          # FileProvider 路径配置
│       └── mipmap-*/                     # 应用启动图标
├── app/src/test/java/dev/bill/openclone/
│   ├── CloneConfigTest.kt                # 包名校验与批量命名单元测试
│   ├── ManifestNamingTest.kt             # 清单重写规则单元测试
│   └── CloneEngineIntegrationTest.kt     # 端到端 Split 合并、DEX 适配与签名验证测试
├── docs/images/                          # README 配图
├── LICENSE                               # GNU GPL v3.0 协议全文
├── LICENSE-MIT                           # 上游原版 MIT 版权与许可声明
└── README.md
```

## 测试说明

JVM 单元测试覆盖了核心逻辑与打包链路：

- `CloneConfigTest`：包名校验、默认分身名称建议与批量编号去重逻辑。
- `ManifestNamingTest`：权限名、Provider Authority、进程名、签名文件识别与幂等重命名规则。
- `CloneEngineIntegrationTest`：端到端验证多 DEX 适配、多 Split AAB 合并、`aapt2` / `apksigner` / `zipalign` 校验。

自动化测试无法完全替代真机验证，具体目标应用在分身后的安装与运行兼容性仍需在实际 Android 设备上测试。

## 致谢

- 原版项目由 **Nabil Deja** 创建，上游仓库位于 [Nbill27/openclone](https://github.com/Nbill27/openclone)。
- 中文版分支维护于 [chenyyyy005/openclone](https://github.com/chenyyyy005/openclone)。
- 感谢以下开源库与工具的支持：
  - [REAndroid ARSCLib](https://github.com/REAndroid/ARSCLib) — APK 资源与清单解析重写。
  - [AOSP apksig](https://android.googlesource.com/platform/tools/apksig/) — APK 签名。
  - [Bouncy Castle](https://www.bouncycastle.org/) — 证书与密钥库处理。
  - AndroidX、Material Components、Kotlin Coroutines 与 JUnit。

## 开源协议

本中文修改版基于 [GNU General Public License v3.0（GPL-3.0）](LICENSE) 发布。

上游原始代码基于 [MIT License](LICENSE-MIT) 发布，原始版权归属 **Copyright (c) 2026 Nabil Deja**，原许可与版权声明完整保留于 [`LICENSE-MIT`](LICENSE-MIT)。
