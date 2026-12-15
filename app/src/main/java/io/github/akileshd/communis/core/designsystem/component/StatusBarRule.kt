package io.github.akileshd.communis.core.designsystem.component

/**
 * Status bar icon colour (DECISIONS.md #153 b, #180). Pure, so it is tested without a window.
 * "Light icons" means white icons, for a dark background.
 */
object StatusBarRule {
    /**
     * A screen with a dark colour field at its top (the entry view): light icons while the field's
     * bottom edge, [fieldBottomPx] from the top of the window, is still below the middle of the status
     * bar ([statusBarPx] tall); after that the theme's own icons, since the page is under them.
     */
    fun iconsLight(fieldBottomPx: Int, statusBarPx: Int, darkTheme: Boolean): Boolean =
        darkTheme || fieldBottomPx * 2 > statusBarPx

    /**
     * What the window shows: the screen on top decides, i.e. the newest of [requests] (light or not);
     * with none left, the theme's own setting [themeLight].
     */
    fun resolve(requests: List<Boolean>, themeLight: Boolean): Boolean = requests.lastOrNull() ?: themeLight
}
