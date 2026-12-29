# 阅读字体子集

`build_reader_fonts.py` 用 fontTools 从完整字体裁出两档常用字子集，供 App 按需下载：

| 档位 | 字表 | 体积（每字重） |
| --- | --- | --- |
| tier 1 | 通用规范汉字表一级字表（3500 常用字）+ ASCII/拉丁 + 标点符号 | 楷体约 2.0 MB，宋体约 2.4 MB |
| tier 2 | 通用规范汉字表全部（一级+二级+三级）+ ASCII/拉丁 + 标点符号 | 楷体约 4.7 MB，宋体约 5.5 MB |

字表存在 `chars_tier1.txt` / `chars_tier2.txt`，构建时会把 tier 1 的字表同步到
`app/src/main/assets/fonts/tier1_chars.txt`（App 用它判断是否需要补下 tier 2）。

字体来源（个人使用，无需付费）：

- 仓耳今楷 02 W04/W05：`tw93/Kami` 仓库 `assets/fonts/`（个人免费，商用需授权）
- 思源宋体 SC Regular/Medium：Adobe Source Han Serif 2.003R（SIL OFL 1.1，`09_SourceHanSerifSC.zip`）

## 重新构建并上传

```bash
python3 tools/fonts/build_reader_fonts.py \
  --kai-dir /path/to/Kami/assets/fonts \
  --song-dir /path/to/SourceHanSerifSC/OTF/SimplifiedChinese \
  --out build/reader-fonts

python3 tools/update/publish_fonts.py --dir build/reader-fonts --env-file /tmp/deepread-cos.env
```

上传后把新产物的体积与 sha256 同步进
`app/src/main/java/com/vibecoding/reader/ui/reader/text/ReaderFont.kt` 的 `ReaderFontCatalog`。
