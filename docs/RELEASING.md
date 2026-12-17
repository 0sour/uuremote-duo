# 发布构建与签名

DuoRemote 默认只构建 debug APK。发布包需要你自己的 Android 签名材料，仓库不会提供或接收任何 keystore。

## 1. 生成 keystore（只做一次）

```bash
keytool -genkeypair -v \
  -keystore duoremote-release.jks \
  -alias duoremote \
  -keyalg RSA -keysize 4096 -validity 10000
```

把 `.jks` 放到仓库根目录，并在 `.gitignore` 覆盖范围内（已忽略 `*.jks`）。

## 2. 配置 `keystore.properties`

在仓库根目录新建 `keystore.properties`（已忽略）：

```properties
storeFile=duoremote-release.jks
storePassword=...
keyAlias=duoremote
keyPassword=...
```

CI 中也可以改用环境变量：

- `DUOREMOTE_KEYSTORE`：keystore 路径
- `DUOREMOTE_KEYSTORE_PASSWORD`
- `DUOREMOTE_KEY_ALIAS`
- `DUOREMOTE_KEY_PASSWORD`

没有签名配置时，`assembleRelease` 仍可产出未签名 APK，便于本地检查混淆/资源，但不能直接安装分发。

### 统一签名（测试版必须）

`app/build.gradle.kts` 在检测到 `keystore.properties` / 环境变量后，会同时把 **debug 与 release**
配置为同一把 key：

- 本地测试和测试版安装包可以互相覆盖安装，登录状态、签名材料与设置不会丢；
- 后续测试版必须始终使用同一份 keystore（或同一份 `signing/debug.keystore`），否则已安装用户无法覆盖升级；
- 发布前用 `apksigner verify --print-certs` 核对证书 SHA-256 与上一版一致；
- 不要把 keystore、`keystore.properties` 或证书私钥提交到仓库；CI 如需签名，用 GitHub Secrets 注入上述环境变量。

本地测试可继续使用 Android 默认 debug keystore 的副本（见 [BUILDING.md](BUILDING.md) 4.2），
只要它与之前安装包签名一致即可。

## 3. 构建

```bash
JAVA_HOME=/path/to/jdk17 ./gradlew clean :app:testDebugUnitTest :app:assembleRelease
```

产物：

- `app/build/outputs/apk/release/app-release.apk`
- 未配置签名时为 `app-release-unsigned.apk`

测试版如需同时保留 debug 包用于 `shell_preview` / 断点，`./gradlew :app:assembleDebug` 会使用同一签名。

## 4. 校验

```bash
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

## 5. 发布前检查

- `docs/feature-matrix.md` 中 v1 项已验收，已知未完成项写入 README「尚未实现/后续」。
- 不包含 `research/`、官方 APK、key、token、二维码、SDP、IP、账号数据。
- 版本号在 `app/build.gradle.kts` 的 `versionCode` / `versionName` 更新。
- 在 Duo 上完成双屏/单屏冒烟测试，并确认覆盖安装不会触发签名不一致。


## 6. 应用内更新与国内下载站

主源清单：`https://duo-remote.sourden.xyz/update-beta.json`
备用清单：`https://raw.githubusercontent.com/0sour/uuremote-duo/main/update-beta.json`

应用只比较 `versionCode`（`manifest.versionCode > BuildConfig.VERSION_CODE`）；每次发布 `versionCode` 必须递增。
`BuildConfig.VERSION_NAME` 只用于显示。下载站静态文件在仓库 `web/`（`index.html`、`icon.svg`、`update-history.json`），纯静态、无构建、无后端。

### 6.1 清单 `update-beta.json`

```json
{
  "versionCode": 10,
  "versionName": "0.5.0",
  "tag": "v0.5.0",
  "downloads": [
    {
      "name": "cn",
      "url": "https://duo-remote.sourden.xyz/releases/duo-remote-0.5.0-release.apk"
    },
    {
      "name": "github",
      "url": "https://github.com/0sour/uuremote-duo/releases/download/v0.5.0/duo-remote-0.5.0-release.apk"
    }
  ],
  "size": 12345678,
  "sha256": "<64 位小写 hex，与 APK 完全一致>",
  "notes": "· 第一条更新说明
· 第二条更新说明",
  "publishedAt": "2026-12-16T02:30:00Z",
  "minSdk": 26,
  "channel": "beta"
}
```

规则：

- `downloads` 固定提供 `cn` 与 `github` 两项，全部使用 HTTPS；App 两个按钮分别对应，**国内源失败不会静默切到 GitHub**，由用户手动选择。
- `size` 必须是 APK 精确字节数；`sha256` 必须是完整文件的小写 SHA-256（64 hex）；任何重新构建都会改变两者。
- `notes` 纯文本，一行一条，以 `· ` 开头；下载站与 App 共用同一份文本。
- `publishedAt` 使用 UTC ISO8601；`minSdk` 填 `26`；`channel` 为 `beta` 或 `stable`。
- 解析层校验：缺 `versionCode` / 没有合法 HTTPS 下载项 / `size <= 0` / `sha256` 不是 64 hex → 清单无效。
- `update-history.json` 最新在前；历史版本只保留更新内容与 GitHub 标签链接，不在国内站放旧 APK。

### 6.2 每次发版步骤

1. 修改 `app/build.gradle.kts`：`versionCode + 1`、`versionName`；更新 README/`docs/feature-matrix.md` 版本记录。
2. 跑单测 + `:app:assembleRelease`（同一 release keystore；`keystore.properties`/keystore 不进仓库）。
3. 在 GitHub 创建 Release 与 tag（如 `v0.5.0`），上传 APK 到与清单完全一致的资产名（如 `duo-remote-0.5.0-release.apk`）。
4. 计算 `size`（`stat -c%s`）与 `sha256sum`。
5. 生成/更新 `update-beta.json` 与 `update-history.json`（`python -m json.tool` 校验），先在 `dist/` 暂存；`update-beta.json` 要提交到仓库 `main` 根目录作为 GitHub raw 备用源，且与服务器副本完全一致。
6. 上传 APK 到服务器 `releases/` → `sha256sum` 校验 → 上传两个 JSON（清单最后传，避免清单先于 APK 生效）→ `web/` 的 `index.html`/`icon.svg` 有变更时一并上传。
7. 真机测更新闭环（见第六节测试矩阵/需求文档）；release 包必须开启 R8 实测一次，确认 `data.update` 包未裁字段。

### 6.3 共享服务器隔离（139.224.64.98）

- DuoRemote 使用独立子域 `duo-remote.sourden.xyz`、独立 1Panel 站点、独立证书、独立目录 `/opt/1panel/www/sites/duo-remote.sourden.xyz/index/`、独立静态容器/端口；**不碰** Bili-Duo 的站点/目录/容器/证书/`releases/`，也不停/重启其他服务。
- 服务器任何改动（建站、证书、容器、上传）逐次经用户确认；站点/证书在 1Panel「网站」「证书」页管理。
- 不在仓库/服务器保存 keystore、GitHub token、root 密码或 API Key；上传可用 1Panel 文件管理或 SFTP，一次性 root 密码用完不落盘（项目目前未配置 SSH 公钥）。
- 静态服务要求：APK 返回 `Content-Type: application/vnd.android.package-archive`、`Content-Length`、`Accept-Ranges: bytes`、`Range` 返回 `206 Partial Content`；不要 gzip APK；`/releases/` 关闭目录列表；`update-beta.json`/`update-history.json` 设 `Cache-Control: no-cache`；APK 长缓存。
- 国内源只保留当前版本（最多最近 1–2 个）APK；历史版本只用 GitHub 链接。服务器磁盘约剩 25 GB。

### 6.4 上线校验

```bash
curl -s https://duo-remote.sourden.xyz/update-beta.json | python -m json.tool
curl -sI https://duo-remote.sourden.xyz/releases/duo-remote-0.5.0-release.apk
# 期望 200 / application/vnd.android.package-archive / Content-Length / Accept-Ranges: bytes
curl -sI -r 0-0 https://duo-remote.sourden.xyz/releases/duo-remote-0.5.0-release.apk
# 期望 206 Partial Content + Content-Range: bytes 0-0/<size>
curl -sL https://duo-remote.sourden.xyz/releases/duo-remote-0.5.0-release.apk -o /tmp/dr.apk
sha256sum /tmp/dr.apk  # 必须等于 manifest 的 sha256
```

### 6.5 回滚提醒

已升级到较高 `versionCode` 的设备不能用较低 `versionCode` APK 覆盖（`INSTALL_FAILED_VERSION_DOWNGRADE`）；有问题只能发更高 `versionCode` 修复。测试更新流程必须用同一 release keystore 签名的旧版 + 新版（当前 release/debug 已统一同一 keystore；不要把假版本发到正式清单，优先用服务器 `/test/` 子目录 staging）。
测试构建可用 Gradle 属性临时指定清单目录/版本号（正式包不传属性，默认 `https://duo-remote.sourden.xyz` 与 versionCode 10）：
`-PduoUpdateManifestBase=https://duo-remote.sourden.xyz/test -PduoVersionCode=4 -PduoVersionName=0.4.0-staging`。

### 6.6 已知坑

- R8 会剥离 Gson DTO 字段，`proguard-rules.pro` 已 `-keep class com.sour.duoremote.data.update.** { *; }`，发版前检查 release DEX 里存在 `versionCode`/`downloads`/`sha256`/`publishedAt` 字段。
- `Presentation` 内禁止 `Dialog`/`AlertDialog`/`ModalBottomSheet`；更新弹窗是 Compose 内嵌 overlay，打开系统安装器/授权页必须带 `FLAG_ACTIVITY_NEW_TASK`。
- 更新请求使用独立 OkHttp 客户端，不携带 UU 登录 Cookie/Authorization/签名拦截器。
