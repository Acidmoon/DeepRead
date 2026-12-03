package com.vibecoding.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibecoding.reader.domain.model.BookFormat
import com.vibecoding.reader.domain.model.DefaultThemePresets
import com.vibecoding.reader.domain.model.PageTurnMode
import com.vibecoding.reader.domain.model.ReadingSettings
import com.vibecoding.reader.domain.reader.AutoPageTurn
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
    modifier: Modifier = Modifier
) {
    if (format.isEbook) {
        TextSettingsPanel(settings, onChange, modifier)
    } else {
        PdfSettingsPanel(settings, onChange, modifier)
    }
}

@Composable
private fun TextSettingsPanel(
    settings: ReadingSettings,
    onChange: (ReadingSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "阅读设置",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        LiveSpecimenCard(settings = settings)

        SettingsGroupCard(title = "纸面与排版") {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = "纸面主题",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(10.dp))
                EbookThemeSwatchRow(settings = settings, onChange = onChange)
            }

            SettingsDivider()

            val fontSize = settings.fontSizeSp.roundToInt().coerceIn(14, 32)
            StepperSliderRow(
                label = "字号",
                valueText = "$fontSize sp",
                value = fontSize.toFloat(),
                valueRange = 14f..32f,
                steps = 17,
                canDecrease = fontSize > 14,
                canIncrease = fontSize < 32,
                decreaseDesc = "减小字号",
                increaseDesc = "增大字号",
                onDecrease = { onChange(settings.copy(fontSizeSp = (fontSize - 1).coerceAtLeast(14).toFloat())) },
                onIncrease = { onChange(settings.copy(fontSizeSp = (fontSize + 1).coerceAtMost(32).toFloat())) },
                onValueChange = { onChange(settings.copy(fontSizeSp = it.roundToInt().toFloat())) }
            )

            SettingsDivider()

            val lineSpacing = (settings.lineSpacingMultiplier * 10f).roundToInt() / 10f
            StepperSliderRow(
                label = "行距",
                valueText = "${"%.1f".format(lineSpacing)}×",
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
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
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
                        text = "${settings.horizontalPaddingDp.roundToInt()} dp",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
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

        SettingsGroupCard(
            title = "翻页与自动阅读",
            footer = pageTurnHint(settings.pageTurnMode)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = "翻页方式",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(10.dp))
                PageTurnModeGrid(
                    selected = settings.pageTurnMode,
                    onSelect = { onChange(settings.copy(pageTurnMode = it)) }
                )
            }

            SettingsDivider()

            AutoPageTurnSection(
                settings = settings,
                isVerticalMode = settings.pageTurnMode == PageTurnMode.VERTICAL,
                onChange = onChange
            )
        }

        ReadingComfortCard(settings = settings, onChange = onChange)
    }
}

@Composable
private fun PdfSettingsPanel(
    settings: ReadingSettings,
    onChange: (ReadingSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val isHorizontal = settings.pdfPageTurnMode != PageTurnMode.VERTICAL

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                text = "PDF 设置",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "按原版式渲染，支持双指缩放查看细节。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsGroupCard(
            title = "翻页与方向",
            footer = pageTurnHint(settings.pdfPageTurnMode)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = "翻页方式",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(10.dp))
                PageTurnModeGrid(
                    selected = settings.pdfPageTurnMode,
                    onSelect = { onChange(settings.copy(pdfPageTurnMode = it)) }
                )
            }

            AnimatedVisibility(visible = isHorizontal) {
                Column {
                    SettingsDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = "阅读方向",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(10.dp))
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
        }

        SettingsGroupCard(title = "页边背景") {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                PdfBgSwatchRow(settings = settings, onChange = onChange)
            }
        }

        SettingsGroupCard(title = "自动翻页") {
            AutoPageTurnSection(
                settings = settings,
                isVerticalMode = settings.pdfPageTurnMode == PageTurnMode.VERTICAL,
                onChange = onChange
            )
        }

        ReadingComfortCard(settings = settings, onChange = onChange)
    }
}

@Composable
private fun LiveSpecimenCard(settings: ReadingSettings) {
    val bg = Color(settings.backgroundColor)
    val fg = Color(settings.textColor)
    val activePresetName = DefaultThemePresets.firstOrNull {
        it.backgroundColor == settings.backgroundColor && it.textColor == settings.textColor
    }?.name ?: "自定义"

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.16f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = settings.horizontalPaddingDp.dp,
                    end = settings.horizontalPaddingDp.dp,
                    top = 14.dp,
                    bottom = 12.dp
                )
        ) {
            Text(
                text = "山一程，水一程，身向榆关那畔行，夜深千帐灯。",
                color = fg,
                fontFamily = FontFamily.Serif,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = TextUnit(settings.fontSizeSp, TextUnitType.Sp),
                    lineHeight = TextUnit(
                        settings.fontSizeSp * settings.lineSpacingMultiplier,
                        TextUnitType.Sp
                    )
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "$activePresetName · ${settings.fontSizeSp.roundToInt()} sp · ${"%.1f".format(settings.lineSpacingMultiplier)}×",
                color = fg.copy(alpha = 0.68f),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
            )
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
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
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
    title: String,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
        )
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
        modifier = Modifier.padding(horizontal = 16.dp),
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
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onDecrease, enabled = canDecrease) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = decreaseDesc,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onIncrease, enabled = canIncrease) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = increaseDesc,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp)
        )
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
                        .heightIn(min = 42.dp)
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
        listOf(PageTurnMode.VERTICAL to "上下滚动", PageTurnMode.SLIDE to "左右滑动"),
        listOf(PageTurnMode.BOTH to "滑动+菜单", PageTurnMode.TAP to "仅菜单")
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
                                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                Spacer(Modifier.width(6.dp))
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
    PageTurnMode.SLIDE -> "左右滑动翻页，轻点屏幕中央唤起菜单。"
    PageTurnMode.BOTH -> "左右滑动翻页，轻点屏幕中央唤起菜单。"
    PageTurnMode.TAP -> "禁用左右滑动翻页以防误触，仅轻点中央唤起菜单。"
}

@Composable
private fun AutoPageTurnSection(
    settings: ReadingSettings,
    isVerticalMode: Boolean,
    onChange: (ReadingSettings) -> Unit
) {
    ReadingToggleRow(
        label = "自动翻页",
        subtitle = "阅读时双击屏幕也可随时开关",
        checked = settings.autoPageTurnEnabled,
        onCheckedChange = { onChange(settings.copy(autoPageTurnEnabled = it)) }
    )

    SettingsDivider()

    if (isVerticalMode) {
        val speed = (AutoPageTurn.clampLinesPerSec(settings.autoScrollLinesPerSec) * 10f)
            .roundToInt() / 10f
        StepperSliderRow(
            label = "竖滑速度",
            valueText = "${"%.1f".format(speed)} 行/秒",
            value = speed,
            valueRange = AutoPageTurn.MIN_LINES_PER_SEC..AutoPageTurn.MAX_LINES_PER_SEC,
            steps = 22,
            canDecrease = speed > AutoPageTurn.MIN_LINES_PER_SEC + 0.05f,
            canIncrease = speed < AutoPageTurn.MAX_LINES_PER_SEC - 0.05f,
            decreaseDesc = "减慢滚动速度",
            increaseDesc = "加快滚动速度",
            onDecrease = {
                val next = AutoPageTurn.clampLinesPerSec(((speed * 10f).roundToInt() - 2) / 10f)
                onChange(settings.copy(autoScrollLinesPerSec = next))
            },
            onIncrease = {
                val next = AutoPageTurn.clampLinesPerSec(((speed * 10f).roundToInt() + 2) / 10f)
                onChange(settings.copy(autoScrollLinesPerSec = next))
            },
            onValueChange = { v ->
                val rounded = (AutoPageTurn.clampLinesPerSec(v) * 10f).roundToInt() / 10f
                onChange(settings.copy(autoScrollLinesPerSec = rounded))
            }
        )
    } else {
        val interval = AutoPageTurn.clampIntervalSec(settings.autoPageIntervalSec).roundToInt()
        StepperSliderRow(
            label = "分页间隔",
            valueText = "$interval 秒",
            value = interval.toFloat(),
            valueRange = AutoPageTurn.MIN_INTERVAL_SEC..AutoPageTurn.MAX_INTERVAL_SEC,
            steps = 28,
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
                onChange(settings.copy(autoPageIntervalSec = AutoPageTurn.clampIntervalSec(v.roundToInt().toFloat())))
            }
        )
    }
}

@Composable
private fun ReadingComfortCard(
    settings: ReadingSettings,
    onChange: (ReadingSettings) -> Unit
) {
    SettingsGroupCard(title = "阅读体验") {
        ReadingToggleRow(
            label = "阅读时保持亮屏",
            subtitle = "自动翻页开启时默认保持亮屏",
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
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
