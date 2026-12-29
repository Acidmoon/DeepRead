package com.vibecoding.reader.ui.reader.text

/**
 * 阅读正文可选字体。
 *
 * 系统字体随设备提供；内置字体按需从 CDN 下载并缓存在 App 私有目录，设置里可以清除，
 * 清除后联网会重新下载。字库是两档常用字子集（见 [ReaderFontTier]），字库之外的字由系统字体兜底。
 */
enum class ReaderFont(
    val id: String,
    val label: String,
    val hint: String
) {
    SYSTEM(
        id = "system",
        label = "系统宋体",
        hint = "设备自带衬线字体，不占存储"
    ),
    KAI(
        id = "kai",
        label = "仓耳今楷",
        hint = "楷体，笔画舒展，适合长时间阅读"
    ),
    SONG(
        id = "song",
        label = "思源宋体",
        hint = "宋体，端正清晰"
    );

    val downloadable: Boolean get() = this != SYSTEM

    companion object {
        val all: List<ReaderFont> = entries

        fun fromId(id: String?): ReaderFont = all.firstOrNull { it.id == id } ?: SYSTEM
    }
}

/** 正文字重：与排版参照一致，正文 400、标题 500，不用合成粗体。 */
object ReaderFontWeight {
    const val REGULAR = 400
    const val MEDIUM = 500
}

/** 字库档位：1 = 3500 常用字，2 = 8105 通用规范汉字表。 */
object ReaderFontTier {
    const val COMMON = 1
    const val STANDARD = 2
}

data class ReaderFontAsset(
    val font: ReaderFont,
    val weight: Int,
    val tier: Int,
    val fileName: String,
    val bytes: Long,
    val sha256: String,
    val url: String = "${ReaderFontCatalog.PUBLIC_BASE_URL}/$fileName"
)

/**
 * 可下载字体的清单（由 tools/fonts/build_reader_fonts.py 生成后写入）。
 * 改动字体子集时重新构建并用 tools/update/publish_fonts.py 上传，再同步这里的体积与哈希。
 */
object ReaderFontCatalog {
    const val PUBLIC_BASE_URL = "https://fitness.acidmoon.online/deepread/fonts"

    val assets: List<ReaderFontAsset> = listOf(
        ReaderFontAsset(ReaderFont.KAI, 400, 1, "kai-400-t1.ttf", 2007600L, "0d1c20d16232878f428f5c8b81171d71440a1ac476b9264f3a5c1cba00614bc5"),
        ReaderFontAsset(ReaderFont.KAI, 400, 2, "kai-400-t2.ttf", 4763576L, "cd7e78f304fbe6a68139902b3b80bdfa1a4cee384ebd64b8727a2bd888a98d27"),
        ReaderFontAsset(ReaderFont.KAI, 500, 1, "kai-500-t1.ttf", 2009696L, "b6e7bfef5b80b3d9854644d688125c492669b5883dd6f8a949a6d6e2eab88d64"),
        ReaderFontAsset(ReaderFont.KAI, 500, 2, "kai-500-t2.ttf", 4767200L, "edda57b5b8a13c3369da5a5482abb24bc73e4803680f337cb7bc60f7e66eb1cf"),
        ReaderFontAsset(ReaderFont.SONG, 400, 1, "song-400-t1.otf", 2459584L, "893fa37e619cfe290918d74cc64259b956f8f4f5410f96a63bee02a2fac73b21"),
        ReaderFontAsset(ReaderFont.SONG, 400, 2, "song-400-t2.otf", 5510384L, "45c4f73f4ab217e6c5e4765df71ebd308aec390501cf7930ea8617da84c6ab65"),
        ReaderFontAsset(ReaderFont.SONG, 500, 1, "song-500-t1.otf", 2477848L, "105f9b693b41d710f363314174c652fb6613d3dcd289e719aa6162548ae36ca8"),
        ReaderFontAsset(ReaderFont.SONG, 500, 2, "song-500-t2.otf", 5554848L, "cfcd3d60033942a61974dd4de7549f066d4ab7bcae20a4daf47e4679abb3201d")
    )

    fun assetsFor(font: ReaderFont, tier: Int): List<ReaderFontAsset> =
        assets.filter { it.font == font && it.tier == tier }

    fun asset(font: ReaderFont, weight: Int, tier: Int): ReaderFontAsset? =
        assets.firstOrNull { it.font == font && it.weight == weight && it.tier == tier }

    /** 下载某一档需要的字节数（含全部字重）。 */
    fun downloadBytes(font: ReaderFont, tier: Int): Long =
        assetsFor(font, tier).sumOf { it.bytes }
}