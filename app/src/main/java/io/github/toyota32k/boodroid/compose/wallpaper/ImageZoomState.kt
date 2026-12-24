package io.github.toyota32k.boodroid.compose.wallpaper

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 画面に収まるように表示した画像（ContentScale.Fit）の、拡大とスクロールの状態。
 * 座標は、画面の中央を原点とする。画像の点 p は、画面の p * scale + offset に表示される。
 */
@Stable
class ImageZoomState(private val maxScale: Float = 10f) {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set

    private var viewSize = Size.Zero
    private var imageSize = IntSize.Zero

    /** 画面に収めるときの倍率（画像の 1 ピクセルが、画面の何ピクセルになるか） */
    private val fitScale: Float
        get() = if (imageSize.width <= 0 || imageSize.height <= 0) 0f
                else min(viewSize.width / imageSize.width, viewSize.height / imageSize.height)

    /** 画面や画像の大きさが変わったとき（回転など）に呼ぶ */
    fun updateLayout(viewSize: Size, imageSize: IntSize) {
        if (this.viewSize == viewSize && this.imageSize == imageSize) return
        this.viewSize = viewSize
        this.imageSize = imageSize
        offset = clamp(offset)
    }

    /**
     * ピンチ・ドラッグ
     * @param centroid 指の中心（画面の左上が原点）。ここにある画像の点が、指についてくるようにする。
     */
    fun transform(centroid: Offset, pan: Offset, zoom: Float) {
        val center = centroid - Offset(viewSize.width / 2, viewSize.height / 2)
        val newScale = (scale * zoom).coerceIn(1f, maxScale)
        val point = (center - offset) / scale
        scale = newScale
        offset = clamp(center - point * newScale + pan)
    }

    /** 画像の外側が必要以上に見えないように、スクロールの範囲を制限する */
    private fun clamp(o: Offset): Offset {
        val limitX = max(0f, (imageSize.width * fitScale * scale - viewSize.width) / 2)
        val limitY = max(0f, (imageSize.height * fitScale * scale - viewSize.height) / 2)
        return Offset(o.x.coerceIn(-limitX, limitX), o.y.coerceIn(-limitY, limitY))
    }

    /**
     * いま画面に見えている範囲（画像のピクセル座標）。拡大していなければ null（画像全体）。
     */
    fun visibleImageRect(): IntRect? {
        val s = fitScale * scale
        if (s <= 0f || (scale == 1f && offset == Offset.Zero)) return null
        // 画面の端を画像の座標に変換し、画像の内側に収める
        fun range(view: Float, image: Int, offset: Float): Pair<Int, Int> {
            val start = image / 2f + (-view / 2 - offset) / s
            val end = image / 2f + (view / 2 - offset) / s
            val first = start.roundToInt().coerceIn(0, image - 1)
            return first to end.roundToInt().coerceIn(first + 1, image)
        }
        val (left, right) = range(viewSize.width, imageSize.width, offset.x)
        val (top, bottom) = range(viewSize.height, imageSize.height, offset.y)
        return IntRect(left, top, right, bottom)
    }
}
