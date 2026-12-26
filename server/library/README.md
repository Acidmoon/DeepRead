# DeepRead 图书馆后端（Cloudflare Worker）

线上地址：`https://library.waterhill.cyou`

- 账号 / 图书元数据 / 阅读进度：Durable Object `LibraryState`（内置 SQLite）
- 图书文件与封面：R2 桶 `deepread-library`
- 邮件验证码：163 SMTP（与 fitness-ai 同款账号 `k1774035833@163.com`）
- 部署：`wrangler deploy`（绑定见 `wrangler.toml`）

## 必需 Secrets

| Secret | 说明 |
| --- | --- |
| `SMTP_HOST` / `SMTP_PORT` | 默认 `smtp.163.com` / `465` |
| `SMTP_USER` / `SMTP_PASS` / `SMTP_FROM` | 163 邮箱账号、授权码、发件人 |

## API 一览

### 账号

| 方法与路径 | 说明 |
| --- | --- |
| `POST /api/auth/register/code` | 发送注册 6 位邮箱验证码（10 分钟有效） |
| `POST /api/auth/register` | `email/password/nickname/code` 注册并返回 token |
| `POST /api/auth/login` | `account`（邮箱或昵称）+ `password` 登录 |
| `GET /api/auth/me` | 当前用户信息（Bearer token） |
| `POST /api/auth/logout` | 退出并删除当前会话 |
| `POST /api/auth/reset/code` | 发送找回密码验证码（不暴露邮箱是否存在） |
| `POST /api/auth/reset` | `email/code/password` 重置密码并清空旧会话 |

### 图书馆

| 方法与路径 | 说明 |
| --- | --- |
| `GET /api/books?q=&limit=&offset=` | 公开搜索 / 列表（只返回已完成的图书） |
| `GET /api/books/{id}/cover` | 公开封面（R2 缓存 1 年） |
| `POST /api/books/init` | 登录后创建上传任务（返回图书 id） |
| `PUT /api/books/{id}/file` | 上传原始图书文件（二进制，最大 100MB；Cloudflare Workers 请求体上限） |
| `PUT /api/books/{id}/cover` | 上传封面（JPG/PNG/WebP，最大 2MB） |
| `POST /api/books/{id}/complete` | 完成上传，图书进入图书馆 |
| `GET /api/books/{id}/download` | 登录后下载图书（流式 R2） |
| `DELETE /api/books/{id}` | 上传者删除自己的图书 |

### 阅读进度

| 方法与路径 | 说明 |
| --- | --- |
| `GET /api/progress` | 当前用户全部进度 |
| `PUT /api/progress` | `bookKey/position/progress` 上报进度 |

`bookKey` 由客户端生成：云端书为 `cloud:<bookId>`，本地书为 `local:<标题|作者|格式的 SHA-256 前缀>`。

## 频率限制

按用户 / IP 在 `LibraryState` 中计数：

- 注册验证码：同一邮箱 5 次/小时；同一 IP 30 次/小时；60 秒冷却
- 登录：同一账号 20 次/15 分钟；同一 IP 60 次/15 分钟
- 上传：同一用户 20 次/小时；同一 IP 40 次/小时；单文件 ≤ 100MB（Cloudflare Workers Free/Pro 请求体上限）
- 下载：同一用户 60 次/小时、200 次/天；同一 IP 120 次/小时
- 超限统一返回 `429` + `RATE_LIMITED`，`retryAfter` 为秒数

## 常用检查

```bash
curl https://library.waterhill.cyou/api/health
curl 'https://library.waterhill.cyou/api/books?limit=10'
```
