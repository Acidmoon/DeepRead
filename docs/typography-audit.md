# DeepRead 排版审视与修复清单（对照 Kami）

参照物：[Kami](https://github.com/tw93/Kami)（克隆在 `/data/reference/Kami`）的
`references/design.md`（十条约定的设计原则、字号阶梯、行高/字距层级、版心行宽、间距、层级）与
`references/anti-patterns.md`。Kami 是印刷/文档系统，屏幕侧按它的换算（pt×1.33≈px，中文正文 40ic）落值。

状态用 `- [ ]` / `- [x]` 标记；全部修复后再发版。

## 一、阅读页排版

- [x] **A 版心行宽（measure）不受控**
  现状：`horizontalPaddingDp` 固定 24dp，无最大行宽；20sp 时手机约 18 字/行、12 寸横屏约 62 字/行。
  Kami：阅读正文 40 字（40ic）/ 45–70 字符。
  修复：新增 `ReaderMeasure`，正文区最大宽度 = 42em（em=当前字号），超出部分转为左右留白
  `sidePad = max(paddingDp, (可用宽 - 42em)/2)`；分页与竖排、TXT 与富文本、PDF 之外的 5 个阅读组件统一使用。

- [x] **B 段落没有段间距机制**
  现状：TXT 竖排块内只有 `\n`、块间无间距；分页只有行高；富文本段落 6dp。
  Kami：长文档 `p { margin-bottom: 10pt }`（≈1 行），信件才用 `text-indent: 2em`。
  修复：统一用段间距 0.45em（不自造首行缩进，TXT 源自带全角缩进保留）。
  - 竖排 TXT：按 `\n` 拆段，段间 0.45em。
  - 分页 TXT：换行字符挂 `LineHeightSpan`，行高增加 0.45em；分页度量与绘制共用同一 Spannable。
  - 富文本竖排：段落块上下 6dp → 0.4em。
  - 富文本分页：块间空行的换行处加 0.35em 行高。

- [x] **C 中文正文没有字距**
  现状：全项目无 `letterSpacing`。
  Kami：楷体正文 +0.3pt（≈0.03em），思源宋 +0.1pt（≈0.01em），系统字 0。
  修复：`ReaderTypography.trackingEm(fontId)`，Compose `Text` 与 `StaticLayout` 的 `TextPaint`
  同时设置（楷体 0.025em、思源宋 0.01em、系统 0）。

- [x] **D 行高默认偏高、下限过低**
  现状：默认 1.6，滑块 1.2–2.4（1.2 是标题级行高，正文会撞行）。
  Kami：阅读正文 1.50–1.55（中文屏幕正文上限 1.65）。
  修复：默认 1.55；滑块 1.35–2.0；使用时 clamp 到 1.35–2.2。

## 二、颜色与可读性

- [x] **E 纸色预设未用 Kami token，界面色板偏冷**
  现状：羊皮纸 `#F5F0E6`、日间白 `#FAFAFA`（近纯白，Kami 禁止）、夜间黑 `#121212`（中性黑）、
  深灰 `#1E1E1E`；UI 用冷蓝灰（`#F5F5F7` `#EAECEF` `#8A909B`）+ 亮蓝 `#1D5FD6`。
  Kami：parchment `#f5f4ed`、ivory `#faf9f5`、near-black `#141413`、暖炭黑 `#30302e`、
  ink-blue `#1B365D`（唯一强调色），所有灰都带黄褐底、不用冷灰。
  修复：
  - 纸色预设：羊皮纸 `#F5F4ED/#141413`、象牙白 `#FAF9F5/#141413`、夜间 `#141413/#E8E6DC`、
    深灰 `#30302E/#E3E1D8`、护眼绿降饱和 `#DCE6DA/#1B201B`；默认阅读色同步为 parchment / near-black。
  - UI 色板：浅色 `primary #1B365D`（ink blue）、背景 `#F5F4ED`、surface `#FAF9F5`、
    暖灰阶 `#E8E6DC / #DDD9CB / #504E49 / #6B6A64`；深色背景 `#141413`、容器 `#1F1F1D`
    `#30302E`、文字 `#EDEBE3`、强调 `#8FB4E0`。

- [x] **F 二级文字用透明度当色阶**
  现状：`textColor.copy(alpha = 0.68f)` 等，夜间和背景图上的结果不可控。
  Kami：4 级实色文字（`#141413 / #3d3d3a / #504e49 / #6b6a64`）。
  修复：`ReaderPalette` 用实色混合（文字色向纸色混 32% / 55%）给出次级/辅助实色，替换阅读页 0.68 / 0.85 / 0.86。

- [x] **G 磨砂背景可能牺牲正文对比**
  现状：阅读页 scrim 最低 0.02、纸面 alpha 最低 0.45，正文直接压在模糊照片上。
  Kami：实色纸面，正文对比不让步。
  修复：阅读页 scrim 下限 0.35；阅读页纸面/面板 alpha 下限 0.78。

## 三、层级与一致性

- [x] **H 字号阶梯未收敛**
  现状：`Typography` 里 15 与 16 并存、11/12/13 三档小号，`labelSmall` 11sp 低于屏幕下限 12px；
  阅读页另有硬编码 12/13sp；富文本标题 1.55/1.35/1.2/1.08 倍率。
  修复：收敛成 5 档 22 / 17 / 16 / 14 / 12（最小 12sp）；阅读页硬编码小字统一到 12/14。
  富文本标题倍率固定为 1.45 / 1.3 / 1.18 / 1.08（与分页版共用一套）。

- [x] **I 标题字重**：系统字体路径仍用 700 合成粗体；统一 Medium（500/600 以内）。

- [x] **J 阴影与圆角**：普通卡片带 2dp 阴影（Kami：扁平面，卡片不用阴影）；圆角有 10 个值
  （8/9/10/11/12/14/16/18/24/999）。修复：卡片 elevation 0；圆角收敛为 8 / 12 / 16 / pill 四个 token。

- [x] **K 数字对齐**：`tnum` 推广到进度、页数、百分比等数字标签。

## 四、界面文案（不言自明）

- [x] **L 去掉解释性小字**
  规则：控件只留名称与状态（如「已下载 4.0 MB」「共 12 本」「下载失败，重试」），删除描述性长句、
  操作说明、功能解释。破坏性操作保留最短后果句（如「不会删除原文件」）。
  覆盖：登录/注册对话框、我的、阅读设置（翻页方式提示、自动翻页说明、状态栏说明、字体提示）、
  阅读页（叠暗说明、目录/书签空态、搜索提示、PDF 提示）、书架（导入/文件夹选项说明、删除确认长句）、
  合并/拆分对话框、云端图书馆（空态与分类说明）、更新对话框。

## 修复后核对

- [x] `./gradlew testDebugUnitTest :app:lintDebug` 通过（2026-12-29，BUILD SUCCESSFUL）
- [x] 发版 `26.12.29.2`（versionCode 23）并同步 COS/CDN
  （GitHub Release + COS：APK 8,774,102 字节，sha256 `604b4956…f75173`；CDN 刷新 TaskId `652641234162077788`；
  4 个 CDN 节点校验 update.json 版本号/体积/哈希一致，节点回源 APK 哈希一致）

## 落地记录（2026-12-29）

- 新增 `ui/reader/text/ReaderTypography.kt`：`ReaderMeasure`（`MAX_CHARS_PER_LINE = 42`、`PARAGRAPH_GAP_EM = 0.45`、
  `sidePaddingDp()`、`paragraphGapPx()`）、`ReaderFont.trackingEm()`、`rememberReaderSidePadding()`、
  `ParagraphGapSpan` / `withParagraphGaps()`、`ReaderPalette.secondary/tertiary/blend`。
- `TextPaginator` / `PageTextView`：`createPaint` 与 `PageRenderView` 支持 `letterSpacingEm`，
  分页对窗口文本套 `withParagraphGaps`（度量与绘制同一 `CharSequence`）。
- `TextReader`（分页）、`SeamlessVerticalScrollReader`（竖排 TXT）：版心留白、42 字行宽、楷体/宋体字距、
  0.45em 段距、行高 clamp 1.35–2.2、二级文字改实色；删掉未使用的 `VerticalScrollReader` 死代码。
- `RichEbookReader`：竖排按段 0.45em 间距，标题倍率 1.45/1.3/1.18/1.08、字重 Medium；
  横排分页同步字距/版心/行高；`EbookImageView` 增加 `paperColor` 参数，图注与失败占位改实色混合，
  `EbookBlock.Divider` 改用 `ReaderPalette.tertiary`。
- `Models.kt`：默认纸色 `#F5F4ED` / 文字 `#141413` / 行高 1.55；预设改为羊皮纸、护眼绿、象牙白、夜间黑、深灰。
- `Theme.kt`：浅/深色板换成 Kami 暖中性 + 墨蓝 `#1B365D`；`Typography` 收敛到 22/17/16/14/12 五档。
- `ReaderSettingsPanel`：行距 0.05 步进、范围 1.35–2.00；去掉面板副标题、翻页方式提示、自动翻页/常亮/状态栏说明、
  字体下载说明、PDF「对全部 PDF 生效」等解释性小字。
- 全局：圆角收敛到 8/12/16/pill，卡片阴影去平，`11sp/13sp` 统一到 12sp，`tnum` 覆盖进度/页码/数量/百分比标签。
- 界面文案清理覆盖：登录注册、我的、阅读页（亮度/目录/书签/搜索空态）、PDF（解锁/空态）、书架（导入与文件夹菜单）、
  合并/拆分与移除确认、云端图书馆（空态/上传者说明）、更新流程（提示/权限/安装中）、启动/导入错误提示。