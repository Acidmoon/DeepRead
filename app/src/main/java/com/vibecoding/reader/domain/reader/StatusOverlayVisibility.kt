package com.vibecoding.reader.domain.reader

/**
 * 应用底部状态栏（非系统顶栏）的显示策略，纯函数便于单测。
 *
 * 只在书架主页（含文件夹页）和阅读页显示；阅读时若唤起菜单或打开
 * 目录 / 书签 / 设置等会重叠的弹层，则彻底隐藏，并不再为浮层预留底边空白。
 */
object StatusOverlayVisibility {

    /**
     * 阅读页是否显示底部状态浮层。
     *
     * @param settingEnabled 用户设置 [showStatusOverlay]
     * @param chromeVisible 点屏幕中央唤起的顶/底菜单是否可见
     * @param overlaySheetVisible 目录、书签、设置、搜索、亮度等弹层是否打开
     */
    fun visibleInReader(
        settingEnabled: Boolean,
        chromeVisible: Boolean,
        overlaySheetVisible: Boolean
    ): Boolean = settingEnabled && !chromeVisible && !overlaySheetVisible

    /**
     * 书架主页或文件夹页是否显示底部状态浮层。
     * 导入进行中的全屏遮罩、长按进入的多选底栏，以及点选移动目标时，视为其他界面，此时隐藏以免重叠。
     */
    fun visibleOnShelfHome(
        importing: Boolean,
        multiSelecting: Boolean = false,
        pickingMoveTarget: Boolean = false
    ): Boolean = !importing && !multiSelecting && !pickingMoveTarget
}
