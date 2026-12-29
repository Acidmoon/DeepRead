# Reader — Android 平板阅读器

本地优先的 Android 平板阅读器（也适配手机），支持书架、书签、全文搜索，以及 TXT / Markdown / EPUB / DOCX / PDF。当前版本 26.12.29.1。

## 功能

- **首页**：最近阅读与我的书架两个 Tab，支持左右滑动切换
- **书架**：SAF 导入（文件或多选）、从系统目录导入、网格展示、文件夹、按中文书名字典序排列（最近阅读仍按打开时间）、长按进入多选（可按住继续滑动连选滑过的卡片，靠近列表边缘时自动滚动；重命名书架入口、设置封面、批量删除、在书架上点选文件夹后确认移动、将多本书虚拟合并为一本合集并可拆分）、阅读进度、按书名或作者搜索
- **电子书**（统一重排阅读）：TXT / Markdown / EPUB / DOCX
  - MD：标题目录 + 上下滚动富渲染；导入时会把安全范围内的本地相对图片复制进书籍目录
  - EPUB：spine 正文 + nav/ncx 目录，可选内嵌封面
  - 全文搜索并可跳转命中位置
- **版式文档**：PDF（全屏按页渲染、独立设置、可选从右往左日漫翻页、双指缩放、加密文档密码解锁与记忆）
  - 支持基于文字层的全文搜索（不做 OCR）；加密文档需先解锁
- **虚拟合集**：把多本已入库的书（PDF / TXT 等）收成一条书架入口，不拼接、不覆盖、不删除源文件；目录按分卷嵌套，读完一本可进入字典序下一本；进度按整部合集计算；拆分后源书回到书架并保留各自进度与书签
- **云端图书馆**：底部「图书馆」可浏览/搜索所有用户上传到 R2 的图书，登录后可上传（直接选文件或长按书架书籍上传）与下载；支持邮箱验证码注册、登录、忘记密码，并在登录后同步阅读进度；「我的」提供账号信息、版本更新与本地磨砂玻璃背景设置（背景图不上传服务器）
- **阅读**：手势翻页与菜单、自动翻页、应用内亮度 / 护眼叠层、可拖动进度条、阅读不息屏、底部状态浮层（章节名与进度，可隐藏）
- **正文字体**：除系统宋体外可选仓耳今楷、思源宋体；字体不打进 APK，选到时按需从 CDN 下载两档常用字子集（3500 常用字 / 8105 通用规范汉字表）并缓存到本地，缺字回退系统字体，设置里可清除缓存、联网可重新下载
- **从其他应用打开**：处理 `ACTION_VIEW` / `onNewIntent`，已在书架的同一来源会直接打开，否则导入后再打开
- **目录 / 书签 / 封面**：导入预生成，旧书自动补齐；加密 PDF 在解锁后补封面和目录
- **同步预留**：`SyncPort` + `remoteId` / `updatedAt` 字段（尚未实现同步）

## 环境

- JDK 17
- Android SDK（compileSdk / targetSdk 35，minSdk 26）
- Gradle 8.10.2（仓库已包含 `gradlew` 包装脚本）
- Kotlin 2.0.21，Android Gradle Plugin 8.7.2
- Jetpack Compose，Room 2.6.1（数据库 `reader.db` version 10，schema 导出在 `app/schemas`）
- 依赖注入为手写 `AppContainer`

## 构建

设置 `ANDROID_HOME` 指向 Android SDK 后：

```bash
./gradlew :app:assembleDebug
./gradlew :app:installDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

release 包默认开启混淆。若未提供正式签名密钥，会使用 debug 签名以便本机安装，**这不是正式发布签名**。如需正式签名，在仓库根目录或 `app/` 下放置已被 git 忽略的 `key.properties`（`storeFile` / `storePassword` / `keyAlias` / `keyPassword`），不要把密钥提交进仓库。已经用 debug 签名安装过的包，换成新密钥后将无法覆盖升级。

正式版支持从本仓库的 GitHub Releases 检查并安装更新（侧载分发）。详情见 [docs/github-release-updates.md](docs/github-release-updates.md)。当前 26.12.29.1 / versionCode 22 通过本仓库已发布的 GitHub Release（APK + `update.json`）检查更新。版本号格式固定为 `YY.MM.DD.N`，最后一段表示当天第几次发版。不要把 CI 里 debug 签名的 fallback 包当作更新资产。若以后上架 Google Play，不能使用本应用内自更新权限方案。检查更新需要设备能访问 GitHub。

## 单元测试

目前以 `app/src/test` 下的 JVM 单元测试为主，多数覆盖纯逻辑 helper（导入预检、路径安全、进度防抖、位图预算计算、密码策略等），仓库中无仪器测试源码。阅读页与 Compose 位图生命周期、Keystore 真机路径、混淆后的 PdfBox 运行，都还没有集成或真机测试。本环境没有模拟器或已连接设备时，无法做这类验证。

GitHub Actions 工作流 `.github/workflows/android.yml` 会在推送到 `master` 或向 `master` 开 PR 时运行 `assembleDebug`、单元测试、`lintDebug`、`assembleRelease` 和 `lintRelease`。

## 模块结构

```
app/src/main/java/com/vibecoding/reader/
  ui/home|bookshelf|reader|common|theme|update
  data/db|repo|parser|import|secure|update
  domain/model|sync|reader|search|bookshelf|update
  di/                    # 手写 AppContainer
```

## 已知限制

- 加密 PDF 的打开密码经 Android Keystore 加密后存放在应用的 `no_backup` 目录，不随系统备份迁移。系统全量备份 / 设备转移会走自定义 `BackupAgent`：打包前同步迁移旧明文；若库中仍有明文密码列，这一次备份会跳过数据库（书架元数据与进度不会进入该快照），书籍文件仍可备份。WAL checkpoint / VACUUM 用于降低残留，**不是**取证级擦除。恢复备份或换机后 Keystore 密钥不可用，可能需要重新输入密码。升级后若在迁移完成前产生的**旧版备份**仍可能含明文，需以升级后成功走完代理的新备份为准。
- PDF 文字层索引写在 `no_backup`（不会把加密文档解锁后的正文明文送进系统备份）；打开时会删除早期误放在书籍目录里的 `text-index`
- 未配置正式签名密钥时，release 构建仍使用 debug 签名，仅便于本机安装，不能当作上架或对外分发的正式签名
- PDF 全文搜索只覆盖文字层，扫描件或纯图片页无法命中（不做 OCR）
- 从单个 content URI 导入 Markdown 时，若提供方不给出父目录，无法复制旁边的本地图片
- 同步尚未实现
- 应用内更新依赖 GitHub 网络与已发布的正式 Release；尚无资产时不会提示强制更新。debug 包不自动检查更新。换签名后的旧安装包无法覆盖升级
