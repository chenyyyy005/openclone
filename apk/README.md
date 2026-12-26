# APK 下载与发布说明

本仓库**不直接提交二进制 APK 文件**。所有安装包均通过 GitHub Releases 或 GitHub Actions 构建产物分发，既保持 Git 仓库轻量，也方便核对每个安装包对应的版本与提交记录。

## 获取安装包

| 获取途径 | 入口 |
| --- | --- |
| 最新正式版 | [Releases — 最新版本](https://github.com/chenyyyy005/openclone/releases/latest) |
| 历史版本 | [全部 Releases](https://github.com/chenyyyy005/openclone/releases) |
| 最新 CI 构建 | 最新一次 [Actions 运行记录](https://github.com/chenyyyy005/openclone/actions) 中的 `OpenClone-apk` 产物 |

每个正式 Release 会附带构建好的 APK 文件。

## 安装方法

1. 从 Releases 或 Actions 产物页面将 APK 下载到 Android 手机。
2. 在文件管理器中点击打开该 APK 文件。
3. 若系统提示权限限制，请先为当前文件管理器或浏览器开启**安装未知应用**权限。
4. 点击**安装**，完成后打开即可。

如果手机已开启 USB 调试并连接电脑，也可以通过 ADB 安装：

```bash
adb install -r OpenClone-<version>-release.apk
```

## 说明

- 使用固定发布密钥签名的正式版可以直接覆盖升级，无需卸载旧版。
- 签名密钥**不会**保存在仓库中。GitHub Actions 会读取仓库 Secrets 中的 `OPENCLONE_KEYSTORE_BASE64`、`OPENCLONE_KEYSTORE_PASSWORD`、`OPENCLONE_KEY_ALIAS` 和 `OPENCLONE_KEY_PASSWORD`；若未配置这些 Secrets，会自动回退构建可直接安装的 Debug APK。
- 安装 OpenClone 后，还需为 OpenClone 本身开启**安装未知应用**权限，用于安装生成的分身 APK。
- 安装包不包含广告、统计追踪或网络访问权限。

## 发布新版本

本分支版本采用 `<上游版本> zh build<N>` 格式（例如 `0.4.5 zh build1`、`0.4.5 zh build2`、`0.4.6 zh build1`）：

1. 在 `app/build.gradle.kts` 中更新 `appVersionCode`、`upstreamVersion` 与 `zhBuildNumber`。
2. 推送到 `main` 分支并等待 CI 检查通过。
3. 按 `v<上游版本>-zh-build<N>` 打标签并推送，创建标题为 `OpenClone <上游版本> zh build<N>` 的 GitHub Release：

```bash
git tag v0.4.5-zh-build1
git push origin v0.4.5-zh-build1
```

`.github/workflows/build.yml` 会自动构建 APK 并上传到对应的 GitHub Release。非标签的测试构建可在本地通过 `-PtestVersion=vN` 或在 CI 中按运行号自动附加 `-vN` 测试后缀；正式发版标签保持干净文件名（例如 `OpenClone-0.4.5-zh-build1-debug.apk` 或 `OpenClone-0.4.5-zh-build1-release.apk`）。
