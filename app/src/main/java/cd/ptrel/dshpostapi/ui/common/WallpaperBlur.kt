package cd.ptrel.dshpostapi.ui.common

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 壁纸模糊预烘焙（v0.27.5，学习 dsh-liquid-glass 的 preblur）。
 *
 * ## 为什么要「预处理」而不是渲染期实时糊
 *
 * 网页端 `dsh-liquid-glass`（`src/client/preblur.js`）的做法是**把模糊烘焙进图片**：
 * 选定模糊等级时用 canvas 糊一次、存成 data URL 缓存，之后渲染期只换 background-image、
 * 不跑 CSS filter —— 每帧重绘都不再付出模糊的代价。
 *
 * 安卓端同理：壁纸在 `AppBackground` 里解码一次，若等级 > 0 就在那时把模糊烘焙进
 * Bitmap。之后 Compose 每帧只是 `Image(bitmap = ...)`，没有运行时模糊。
 *
 * ## 与 liquid-glass 对齐的三条
 *
 *   1. **等级**：`[0, 4, 9, 16]` px（关 / 轻 / 中 / 强），与 
 *      `WALLPAPER_BLUR_RADII` 完全一致 —— 同一张图在两端选同一档观感相同。
 *   2. **先缩放再糊**：长边上限 [MAX_SIDE]（同 liquid-glass 的 `maxSide = 1920`）；
 *      模糊半径按同一比例缩放（`r * scale`），否则大图/小图观感不一致。
 *   3. **边缘不发黑**：`boxBlur` 的边缘只平均「有效像素」（`n` 随窗口收缩），
 *      等价于 clamp 采样，不会出现模糊后四周一圈暗边。
 *
 * ## 为什么用 box blur 而不是 RenderEffect
 *
 * RenderEffect 是**渲染期** API（API 31+），只在绘制时生效、仍需每帧付出代价；
 * 而我们正好是「提前烘焙成位图」的思路，用 3 次 box blur 近似高斯即可（中心极限定理），
 * 且不挑 Android 版本（minSdk 24）。
 */
object WallpaperBlur {

    /** 4 档模糊半径（px，按「未缩放前」的 CSS 像素口径）。与 liquid-glass 同值。 */
    val RADII = intArrayOf(0, 4, 9, 16)

    /** 预烘焙后长边上限（同 liquid-glass 的 maxSide）。 */
    const val MAX_SIDE = 1920

    /** 等级 → 模糊半径（px）；越界等级夹到合法范围。 */
    fun radiusOf(level: Int): Int = RADII[level.coerceIn(0, RADII.lastIndex)]

    /**
     * 把 [src] 按 [level] 烘焙成模糊位图。
     *
     * @return 模糊后的位图；[level] <= 0 或输入非法时**原样返回 [src]**（调用方不需判空）。
     */
    fun bake(src: Bitmap, level: Int): Bitmap {
        val r = radiusOf(level)
        if (r <= 0) return src
        val nw = src.width
        val nh = src.height
        if (nw <= 0 || nh <= 0) return src

        // 先缩放（长边 <= MAX_SIDE）—— 缩完再糊，与 liquid-glass 同序。
        val scale = minOf(1f, MAX_SIDE.toFloat() / max(nw, nh).toFloat())
        val w = max(1, (nw * scale).roundToInt())
        val h = max(1, (nh * scale).roundToInt())
        val scaled = if (w < nw || h < nh) {
            Bitmap.createScaledBitmap(src, w, h, true)
        } else src

        // 半径随缩放同比（否则 4000px 的图和 800px 的图看起来糊得不一样）
        val pxRadius = max(1, (r * scale).roundToInt())
        return AcrylicBackdrop.boxBlur(scaled, pxRadius)
    }
}
