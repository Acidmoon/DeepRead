# DeepRead 通过 GitHub Releases 做应用内更新

当前版本为 **26.12.27.3 / versionCode 20**。版本号固定使用 `YY.MM.DD.N`（年份只写两位，例如 2026 年写 `26`），最后一段表示当天发版序号（例如当天第二次发版为 `26.12.27.2`）。正式更新通过已发布的 GitHub Release（唯一 APK + `update.json`）分发。可用本地 gitignored 的 `key.properties` 签名后构建，再用 `gh` 发布；请勿把密钥提交进 git 或写入仓库 Secrets，除非另行明确要求。

## 和商店渠道的区别

- **侧载 / 自建分发**（当前方案）：正式版应用查询本仓库已发布的 GitHub Release，下载 APK，校验后由系统安装界面确认覆盖安装。需要 `INTERNET` 与 `REQUEST_INSTALL_PACKAGES`，这两项只加在 `app/src/release` 的清单叠加层里，debug 包不会自动联网检查。
- **Google Play**：政策禁止使用 `REQUEST_INSTALL_PACKAGES` 做应用自更新（[敏感权限政策](https://support.google.com/googleplay/android-developer/answer/16558241)、[权限专项](https://support.google.com/googleplay/android-developer/answer/12085295)）。如果以后上架 Play，应改走 [Play In-App Updates](https://developer.android.com/guide/playcore/in-app-updates)，而不是本方案。
- 覆盖安装必须满足同一 `applicationId`、同一签名证书（或合法密钥轮转证明）、更高或相同的 versionCode。见 [How app updates work](https://developer.android.com/google/play/app-updates) 与 [Sign your app](https://developer.android.com/studio/publish/app-signing)。**换用另一套证书后，旧包无法直接覆盖升级**，用户只能先卸载（数据会丢）或作为新应用安装。

## 客户端行为

- 仅 release 构建启用自动检查：进入首页时，若距上次自动检查已超过 24 小时（含首次），在后台非阻塞查询一次。
- 首页右上角菜单提供「检查更新」。debug 构建会提示该功能仅正式版可用，不会请求网络。
- **双源更新发现（CDN 优先 + GitHub Releases 自动兜底）**：
  - **主通道（国内 CDN 直连）**：优先请求 `https://fitness.acidmoon.online/deepread/update.json` 并从 `https://fitness.acidmoon.online/deepread/releases/<apkAssetName>` 高速下载；仅接受 HTTPS 与严格白名单前缀，禁止 HTTP 或越界路径。
  - **兜底通道（GitHub Releases）**：当 CDN 不可达、尚未同步或下载遇到网络/超时故障时，自动无感降级到 `GET https://api.github.com/repos/Acidmoon/DeepRead/releases/latest` 与 GitHub Release 资产下载，保持高可用容错。不向 APK 写入任何访问令牌。
- 未认证 GitHub API 的主限额为每 IP 每小时 60 次（[官方说明](https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api)）；走主 CDN 通道时无此限额。404（尚无正式 Release）和 403/429 限流：自动检查保持安静，手动检查给出说明。离线或网络失败同样不打断阅读。
- 版本比较只用清单里的 **versionCode**，不用 tag 字符串。
- 发现更新后先展示说明，由用户确认再下载。下载支持进度、取消、超时和空间检查。随后校验 sha256、体积、包名、签名和 versionCode，再调用系统安装。**不会静默安装**。若尚未授权「安装未知应用」，会跳转系统设置，返回后可继续安装。
- 设备需要能访问 `api.github.com` 与 `github.com` / `release-assets.githubusercontent.com` 等 GitHub 资产域名，否则检查或下载会失败。

## 发布资产约定

每个正式 Release 必须恰好包含：

1. `update.json`（本清单）
2. **唯一**一个 `.apk` 文件，名称与清单中的 `apkAssetName` 一致

```json
{
  "schemaVersion": "1.0",
  "versionCode": 20,
  "versionName": "26.12.27.3",
  "minSupportedVersionCode": 8,
  "apkAssetName": "DeepRead-26.12.27.3.apk",
  "sha256": "64 位小写十六进制",
  "bytes": 12345678,
  "releaseNotes": ["更新说明"],
  "publishedAt": "2026-11-24T16:00:00+08:00",
  "mandatory": false
}
```

可选字段 `apkUrl` 若出现，必须是 HTTPS，且指向同一 GitHub 资产（可信域：本仓库 `github.com/.../releases/download/...`，以及重定向后的 `release-assets.githubusercontent.com`、`objects.githubusercontent.com`、`github-releases.githubusercontent.com`）。禁止 HTTP、内嵌凭据或任意外链。

GitHub 自 2025-06-03 起为资产提供 `digest` 字段，格式为 `sha256:<hex>`（[Changelog](https://github.blog/changelog/2025-06-03-releases-now-expose-digests-for-release-assets/)）。若该字段存在，必须与清单 sha256 一致；为 null 的旧资产则只信任清单哈希。不能只用 tag 或缺少 versionCode 的元数据来判断是否有更新。

生成清单：

```bash
python3 tools/update/generate_update_manifest.py \
  --apk DeepRead-26.12.27.3.apk \
  --version-code 20 \
  --version-name 26.12.27.3 \
  --min-supported-version-code 8 \
  --note "说明" \
  --published-at 2026-11-24T16:00:00+08:00 \
  --out update.json
```

若提供 `aapt dump badging` 的输出，可用 `--from-aapt-badging` 读取 APK 内的版本并交叉核对。

## 正式签名与草稿工作流

日常 CI 会编译 release 以确认能通过混淆，但**没有正式密钥时仍会用 debug 签名**，这个包不能当作更新资产。

`.github/workflows/draft-release.yml` 只能手动 `workflow_dispatch`，默认不会运行。它在缺少正式签名密钥时 **fail-closed**，并在打包后拒绝 `CN=Android Debug` 的证书，然后才允许把 APK 与 `update.json` 做成 **draft** Release。请先在仓库 Secrets 中自行配置（本仓库当前尚未配置，也请不要把密钥提交进 git）：

- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

如需同步推送到腾讯云 COS CDN（`https://fitness.acidmoon.online/deepread/`），另配置以下仓库 Secrets（与 `fitness-ai-android` 复用同一套桶与密钥即可）：

- `COS_SECRET_ID`
- `COS_SECRET_KEY`
- `COS_BUCKET`
- `COS_REGION`

同步方式二选一：
1. **GitHub Actions**：发布正式 Release 后运行 `.github/workflows/sync-release-cdn.yml`（填 `v26.12.27.3` 或 `latest`）；或在运行 `.github/workflows/draft-release.yml` 时勾选 `sync_cdn`。
2. **本地同步脚本**：复制 `cos.local.env.example` 为 `cos.local.env`（已 gitignore），运行：
   ```bash
   python3 tools/update/publish_cos.py --from-github-release v26.12.27.3
   ```
   脚本会先上传 `deepread/releases/DeepRead-<versionName>.apk`（`immutable`，防同名异哈希覆盖）并公网回源核对体积与 SHA-256，确认无误后再上传 CDN 专用 `deepread/update.json`（保留 GitHub Release 上的 `update.json` 不写 CDN `apkUrl`，以兼容旧版客户端升级）。

也可以继续使用本地 `key.properties` + 密钥库手动构建，再把产物上传为 Release 资产。发布前请把 draft 改为正式发布；draft / prerelease 不会被 `/releases/latest` 选中，因此安装在用户设备上的应用不会吃到未发布包。

## 尚未完成

- 真机上的下载、未知来源授权和系统安装界面尚未验收。
- 已用旧调试签名安装的包，换正式证书后不能覆盖升级，需先卸载再安装。
