package com.vibecoding.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vibecoding.reader.domain.model.BookFormat
import com.vibecoding.reader.domain.model.DefaultThemePresets
import com.vibecoding.reader.domain.model.PageTurnMode
import com.vibecoding.reader.domain.model.ReadingSettings
import com.vibecoding.reader.domain.reader.AutoPageTurn
import com.vibecoding.reader.ui.reader.text.ReaderFont
import com.vibecoding.reader.ui.reader.text.ReaderFontCatalog
import com.vibecoding.reader.ui.reader.text.ReaderFontManager
import com.vibecoding.reader.ui.reader.text.ReaderFontTier
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal val PdfBgPresets = listOf(
    "纯黑" to 0xFF000000L,
    "深灰" to 0xFF1A1A1AL,
    "浅灰" to 0xFFE8E8E8L,
    "白色" to 0xFFFFFFFFL
)

private data class MarginPreset(
    val label: String,
    val horizontalDp: Float,
    val verticalDp: Float
)

private val MarginPresets = listOf(
    MarginPreset("紧凑", 16f, 16f),
    MarginPreset("适中", 24f, 20f),
    MarginPreset("宽松", 36f, 24f)
)

@Composable
fun ReaderSettingsPanel(
    settings: ReadingSettings,
    format: BookFormat,
    onChange: (ReadingSettings) -> Unit,
    onResetDefaults: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (format.isEbook) {
        TextSettingsPanel(
            settings = settings,
            onChange = onChange,
            onResetDefaults = onResetDefaults,
            modifier = modifier
        )
    } else {
        PdfSettingsPanel(
            settings = settings,
            onChange = onChange,
            onResetDefaults = onResetDefaults,
            modifier = modifier
        )
    }
}

@Composable
private fun TextSettingsPanel(
    settings: ReadingSettings,
    onChange: (ReadingSettings) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = remember { listOf("排版", "翻页", "更多") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 14.dp)
    ) {
        SettingsPanelHeader(
            title = "阅读设置",
            scopeSubtitle = "应用于全部电子书",
            onResetDefaults = onResetDefaults
        )
        Spacer(Modifier.height(10.dp))
        SettingsTabBar(
            tabs = tabs,
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it }
        )
        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    SettingsGroupCard {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Text(
                                text = "纸面主题",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(8.dp))
                            EbookThemeSwatchRow(settings = settings, onChange = onChange)
                        }

                        SettingsDivider()

                        FontChoiceSection(settings = settings, onChange = onChange)

                        SettingsDivider()

                        val fontSize = settings.fontSizeSp.roundToInt().coerceIn(14, 32)
                        StepperSliderRow(
                            label = "字号",
                            valueText = "$fontSize 号",
                            value = fontSize.toFloat(),
                            valueRange = 14f..32f,
                            steps = 17,
                            canDecrease = fontSize > 14,
                            canIncrease = fontSize < 32,
                            decreaseDesc = "减小字号",
                            increaseDesc = "增大字号",
                            onDecrease = {
                                onChange(settings.copy(fontSizeSp = (fontSize - 1).coerceAtLeast(14).toFloat()))
                            },
                            onIncrease = {
                                onChange(settings.copy(fontSizeSp = (fontSize + 1).coerceAtMost(32).toFloat()))
                            },
                            onValueChange = {
                                onChange(settings.copy(fontSizeSp = it.roundToInt().coerceIn(14, 32).toFloat()))
                            }
                        )

                        SettingsDivider()

                        val lineSpacing = (settings.lineSpacingMultiplier * 10f).roundToInt() / 10f
                        StepperSliderRow(
                            label = "行距",
                            valueText = String.format(Locale.US, "%.1f×", lineSpacing),
                            value = lineSpacing.coerceIn(1.2f, 2.4f),
                            valueRange = 1.2f..2.4f,
                            steps = 11,
                            canDecrease = lineSpacing > 1.21f,
                            canIncrease = lineSpacing < 2.39f,
                            decreaseDesc = "减小行距",
                            increaseDesc = "增大行距",
                            onDecrease = {
                                val next = ((lineSpacing * 10f).roundToInt() - 1).coerceAtLeast(12) / 10f
                                onChange(settings.copy(lineSpacingMultiplier = next))
                            },
                            onIncrease = {
                                val next = ((lineSpacing * 10f).roundToInt() + 1).coerceAtMost(24) / 10f
                                onChange(settings.copy(lineSpacingMultiplier = next))
                            },
                            onValueChange = {
                                val rounded = (it * 10f).roundToInt().coerceIn(12, 24) / 10f
                                onChange(settings.copy(lineSpacingMultiplier = rounded))
                            }
                        )

                        SettingsDivider()

                        val activeMarginIdx = MarginPresets.indices.minByOrNull { idx ->
                            abs(MarginPresets[idx].horizontalDp - settings.horizontalPaddingDp)
                        } ?: 1
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "版心边距",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = MarginPresets[activeMarginIdx].label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            SegmentedChoiceRow(
                                options = MarginPresets.map { it.label },
                                selectedIndex = activeMarginIdx,
                                onSelect = { idx ->
                                    val preset = MarginPresets[idx]
                                    onChange(
                                        settings.copy(
                                            horizontalPaddingDp = preset.horizontalDp,
                                            verticalPaddingDp = preset.verticalDp
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
                1 -> {
                    SettingsGroupCard(footer = pageTurnHint(settings.pageTurnMode)) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Text(
                                text = "翻页方式",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(8.dp))
                            PageTurnModeGrid(
                                selected = settings.pageTurnMode,
                                onSelect = { onChange(settings.copy(pageTurnMode = it)) }
                            )
                        }
                    }

                    SettingsGroupCard {
                        AutoPageTurnSection(
                            settings = settings,
                            isVerticalMode = settings.pageTurnMode == PageTurnMode.VERTICAL,
                            isPdf = false,
                            onChange = onChange
                        )
                    }
                }
                else -> {
                    ReadingComfortCard(settings = settings, onChange = onChange)
                }
            }
        }
    }
}

@Composable
private fun FontChoiceSection(
    settings: ReadingSettings,
    onChange: (ReadingSettings) -> Unit
) {
    val fonts = ReaderFont.all
    val current = ReaderFont.fromId(settings.fontFamilyId)
    val states by ReaderFontManager.states.collectAsState()
    val fontState = states[current]
    val installedTier = fontState?.installedTier ?: 0
    val downloadingProgress = if (fontState?.downloading == true) fontState.progress else null
    val downloadError = fontState?.error

    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "正文字体",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = current.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))
        SegmentedChoiceRow(
            options = fonts.map { it.label },
            selectedIndex = fonts.indexOf(current).coerceAtLeast(0),
            onSelect = { index ->
                val next = fonts[index]
                onChange(settings.copy(fontFamilyId = next.id))
                if (next.downloadable) ReaderFontManager.ensure(next, ReaderFontTier.COMMON)
            }
        )
        Spacer(Modifier.height(8.dp))

        when {
            !current.downloadable -> {
                Text(
                    text = current.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            downloadingProgress != null -> {
                Text(
                    text = "正在下载字体 ${(downloadingProgress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { downloadingProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            downloadError != null -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "下载失败：$downloadError",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { ReaderFontManager.ensure(current, ReaderFontTier.COMMON) }) {
                        Text("重试")
                    }
                }
            }
            installedTier > 0 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildString {
                            append("已下载 ")
                            append(ReaderFontManager.formatBytes(ReaderFontManager.cacheSizeBytes(current)))
                            append(if (installedTier >= ReaderFontTier.STANDARD) " · 通用规范汉字表" else " · 3500 常用字")
                            append(" · 缺字回退系统字体")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        ReaderFontManager.clear(current)
                        if (settings.fontFamilyId == current.id) {
                            onChange(settings.copy(fontFamilyId = ReaderFont.SYSTEM.id))
                        }
                    }) {
                        Text("清除缓存")
                    }
                }
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "需下载约 ${
                            ReaderFontManager.formatBytes(
                                ReaderFontCatalog.downloadBytes(current, ReaderFontTier.COMMON)
                            )
                        }，可随时清除",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { ReaderFontManager.ensure(current, ReaderFontTier.COMMON) }) {
                        Text("下载")
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfSettingsPanel(
    settings: ReadingSettings,
    onChange: (ReadingSettings) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = remember { listOf("阅读", "更多") }
    val isHorizontal = settings.pdfPageTurnMode != PageTurnMode.VERTICAL

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 14.dp)
    ) {
        SettingsPanelHeader(
            title = "PDF 设置",
            scopeSubtitle = "应用于全部 PDF",
            onResetDefaults = onResetDefaults
        )
        Spacer(Modifier.height(10.dp))
        SettingsTabBar(
            tabs = tabs,
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it }
        )
        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectedTab == 0) {
                SettingsGroupCard(footer = pageTurnHint(settings.pdfPageTurnMode)) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(
                            text = "翻页方式",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(8.dp))
                        PageTurnModeGrid(
                            selected = settings.pdfPageTurnMode,
                            onSelect = { onChange(settings.copy(pdfPageTurnMode = it)) }
                        )
                    }

                    AnimatedVisibility(visible = isHorizontal) {
                        Column {
                            SettingsDivider()
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "阅读方向",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "对全部 PDF 生效",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                SegmentedChoiceRow(
                                    options = listOf("从左往右", "从右往左（日漫）"),
                                    selectedIndex = if (settings.pdfRightToLeft) 1 else 0,
                                    onSelect = { idx ->
                                        onChange(settings.copy(pdfRightToLeft = idx == 1))
                                    }
                                )
                            }
                        }
                    }

                    SettingsDivider()

                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(
                            text = "页边背景",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(8.dp))
                        PdfBgSwatchRow(settings = settings, onChange = onChange)
                    }
                }
            } else {
                SettingsGroupCard {
                    AutoPageTurnSection(
                        settings = settings,
                        isVerticalMode = settings.pdfPageTurnMode == PageTurnMode.VERTICAL,
                        isPdf = true,
                        onChange = onChange
                    )
                }

                ReadingComfortCard(settings = settings, onChange = onChange)
            }
        }
    }
}

@Composable
private fun SettingsPanelHeader(
    title: String,
    scopeSubtitle: String,
    onResetDefaults: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = scopeSubtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = onResetDefaults,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = "恢复默认",
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun SettingsTabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onSelect(idx) }
                        ),
                    shape = RoundedCornerShape(11.dp),
                    color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    border = if (selected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    } else {
                        null
                    }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EbookThemeSwatchRow(
    settings: ReadingSettings,
    onChange: (ReadingSettings) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        DefaultThemePresets.forEach { preset ->
            val selected = settings.backgroundColor == preset.backgroundColor &&
                settings.textColor == preset.textColor
            ThemeSwatchItem(
                name = preset.name,
                swatchColor = Color(preset.backgroundColor),
                selected = selected,
                onClick = {
                    onChange(
                        settings.copy(
                            backgroundColor = preset.backgroundColor,
                            textColor = preset.textColor
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun PdfBgSwatchRow(
    settings: ReadingSettings,
    onChange: (ReadingSettings) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        PdfBgPresets.forEach { (name, color) ->
            ThemeSwatchItem(
                name = name,
                swatchColor = Color(color),
                selected = settings.pdfBackgroundColor == color,
                onClick = { onChange(settings.copy(pdfBackgroundColor = color)) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ThemeSwatchItem(
    name: String,
    swatchColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val checkTint = if (swatchColor.luminance() > 0.45f) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val darkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.35f
    val unselectedBorderAlpha = when {
        darkSurface && swatchColor.luminance() < 0.15f -> 0.82f
        darkSurface -> 0.68f
        else -> 0.55f
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier.size(44.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(
                        width = if (selected) 2.5.dp else 1.2.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = unselectedBorderAlpha),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = checkTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, top = 6.dp, end = 6.dp)
            )
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    )
}

@Composable
private fun StepperSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    canDecrease: Boolean,
    canIncrease: Boolean,
    decreaseDesc: String,
    increaseDesc: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onDecrease,
                enabled = canDecrease,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = decreaseDesc,
                    modifier = Modifier.size(20.dp)
                )
            }
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = onValueChange,
                valueRange = valueRange,
                steps = steps,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onIncrease,
                enabled = canIncrease,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = increaseDesc,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SegmentedChoiceRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            options.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onSelect(idx) }
                        ),
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    border = if (selected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    } else {
                        null
                    }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PageTurnModeGrid(
    selected: PageTurnMode,
    onSelect: (PageTurnMode) -> Unit
) {
    val rows = listOf(
        listOf(PageTurnMode.VERTICAL to "上下滚动", PageTurnMode.BOTH to "滑动+点按"),
        listOf(PageTurnMode.SLIDE to "仅左右滑动", PageTurnMode.TAP to "仅点按翻页")
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { (mode, label) ->
                    val isSelected = selected == mode
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = { onSelect(mode) }
                            ),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else Color.Transparent
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun pageTurnHint(mode: PageTurnMode): String = when (mode) {
    PageTurnMode.VERTICAL -> "上下连续滚动阅读，轻点屏幕中央唤起菜单。"
    PageTurnMode.BOTH -> "左右滑动或点按左右与底部翻页，轻点中央唤起菜单。"
    PageTurnMode.SLIDE -> "仅左右滑动翻页防误点，轻点屏幕中央唤起菜单。"
    PageTurnMode.TAP -> "单手点按左侧上一页、右侧或底部下一页，轻点中央唤起菜单。"
}

@Composable
private fun AutoPageTurnSection(
    settings: ReadingSettings,
    isVerticalMode: Boolean,
    isPdf: Boolean,
    onChange: (ReadingSettings) -> Unit
) {
    ReadingToggleRow(
        label = "自动翻页",
        subtitle = "开启后自动前进，轻点屏幕提示即可随时停止",
        checked = settings.autoPageTurnEnabled,
        onCheckedChange = { onChange(settings.copy(autoPageTurnEnabled = it)) }
    )

    AnimatedVisibility(visible = settings.autoPageTurnEnabled) {
        Column {
            SettingsDivider()
            if (isVerticalMode) {
                val speed = (AutoPageTurn.clampLinesPerSec(settings.autoScrollLinesPerSec) * 10f)
                    .roundToInt() / 10f
                val valueText = if (isPdf) {
                    String.format(Locale.US, "%.1f×", speed)
                } else {
                    String.format(Locale.US, "%.1f 行/秒", speed)
                }
                StepperSliderRow(
                    label = "自动滚动速度",
                    valueText = valueText,
                    value = speed,
                    valueRange = AutoPageTurn.MIN_LINES_PER_SEC..AutoPageTurn.MAX_LINES_PER_SEC,
                    steps = 0,
                    canDecrease = speed > AutoPageTurn.MIN_LINES_PER_SEC + 0.05f,
                    canIncrease = speed < AutoPageTurn.MAX_LINES_PER_SEC - 0.05f,
                    decreaseDesc = "减慢滚动速度",
                    increaseDesc = "加快滚动速度",
                    onDecrease = {
                        val next = AutoPageTurn.clampLinesPerSec(((speed * 10f).roundToInt() - 1) / 10f)
                        onChange(settings.copy(autoScrollLinesPerSec = next))
                    },
                    onIncrease = {
                        val next = AutoPageTurn.clampLinesPerSec(((speed * 10f).roundToInt() + 1) / 10f)
                        onChange(settings.copy(autoScrollLinesPerSec = next))
                    },
                    onValueChange = { v ->
                        val snapped = AutoPageTurn.clampLinesPerSec((v * 10f).roundToInt() / 10f)
                        onChange(settings.copy(autoScrollLinesPerSec = snapped))
                    }
                )
            } else {
                val interval = AutoPageTurn.clampIntervalSec(settings.autoPageIntervalSec).roundToInt()
                StepperSliderRow(
                    label = "分页间隔",
                    valueText = "$interval 秒",
                    value = interval.toFloat(),
                    valueRange = AutoPageTurn.MIN_INTERVAL_SEC..AutoPageTurn.MAX_INTERVAL_SEC,
                    steps = 0,
                    canDecrease = interval > AutoPageTurn.MIN_INTERVAL_SEC.roundToInt(),
                    canIncrease = interval < AutoPageTurn.MAX_INTERVAL_SEC.roundToInt(),
                    decreaseDesc = "缩短翻页间隔",
                    increaseDesc = "延长翻页间隔",
                    onDecrease = {
                        val next = AutoPageTurn.clampIntervalSec((interval - 1).toFloat())
                        onChange(settings.copy(autoPageIntervalSec = next))
                    },
                    onIncrease = {
                        val next = AutoPageTurn.clampIntervalSec((interval + 1).toFloat())
                        onChange(settings.copy(autoPageIntervalSec = next))
                    },
                    onValueChange = { v ->
                        val snapped = AutoPageTurn.clampIntervalSec(v.roundToInt().toFloat())
                        onChange(settings.copy(autoPageIntervalSec = snapped))
                    }
                )
            }
        }
    }
}

@Composable
private fun ReadingComfortCard(
    settings: ReadingSettings,
    onChange: (ReadingSettings) -> Unit
) {
    val keepScreenSubtitle = if (settings.autoPageTurnEnabled && !settings.keepScreenOn) {
        "当前因自动翻页开启，屏幕已临时保持常亮"
    } else {
        "阅读时不自动熄屏"
    }
    SettingsGroupCard {
        ReadingToggleRow(
            label = "保持屏幕常亮",
            subtitle = keepScreenSubtitle,
            checked = settings.keepScreenOn,
            onCheckedChange = { onChange(settings.copy(keepScreenOn = it)) }
        )
        SettingsDivider()
        ReadingToggleRow(
            label = "显示底部状态栏",
            subtitle = "在页底显示章节、进度、电量与时间；长按状态栏可隐藏",
            checked = settings.showStatusOverlay,
            onCheckedChange = { onChange(settings.copy(showStatusOverlay = it)) }
        )
    }
}

@Composable
private fun ReadingToggleRow(
    label: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null
        )
    }
}
