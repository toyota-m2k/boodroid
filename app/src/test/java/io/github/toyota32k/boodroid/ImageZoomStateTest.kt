package io.github.toyota32k.boodroid

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import io.github.toyota32k.boodroid.compose.wallpaper.ImageZoomState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageZoomStateTest {
    /** 1000x1000 の画面に、2000x1000 の画像（上下に 250 ずつ余白ができる） */
    private fun create() = ImageZoomState().apply { updateLayout(Size(1000f, 1000f), IntSize(2000, 1000)) }

    @Test
    fun noCropWhenNotZoomed() {
        val state = create()
        assertNull(state.visibleImageRect())
        // 拡大していなければ、ドラッグしても動かない
        state.transform(Offset(500f, 500f), Offset(100f, 100f), 1f)
        assertEquals(Offset.Zero, state.offset)
        assertNull(state.visibleImageRect())
    }

    @Test
    fun zoomAtCenter() {
        val state = create()
        state.transform(Offset(500f, 500f), Offset.Zero, 2f)
        // 横は中央の半分。縦はちょうど画面いっぱいになるので全部
        assertEquals(IntRect(500, 0, 1500, 1000), state.visibleImageRect())
        state.transform(Offset(500f, 500f), Offset.Zero, 2f)
        assertEquals(IntRect(750, 250, 1250, 750), state.visibleImageRect())
    }

    @Test
    fun zoomKeepsPointUnderFingers() {
        val state = create()
        // 画面の左上（画像の左端の中ほどより上の余白）を中心に拡大しても、画像の左端で止まる
        state.transform(Offset(0f, 500f), Offset.Zero, 4f)
        assertEquals(IntRect(0, 250, 500, 750), state.visibleImageRect())
    }

    @Test
    fun panIsLimitedToImageEdge() {
        val state = create()
        state.transform(Offset(500f, 500f), Offset.Zero, 4f)
        state.transform(Offset(500f, 500f), Offset(-10000f, -10000f), 1f)
        assertEquals(IntRect(1500, 500, 2000, 1000), state.visibleImageRect())
        state.transform(Offset(500f, 500f), Offset(100f, 0f), 1f)
        assertEquals(IntRect(1450, 500, 1950, 1000), state.visibleImageRect())
    }

    @Test
    fun partiallyZoomedKeepsMarginOutOfCrop() {
        val state = create()
        // 1.5 倍：縦はまだ余白があるので、画像の高さ全体
        state.transform(Offset(500f, 500f), Offset.Zero, 1.5f)
        assertEquals(IntRect(333, 0, 1667, 1000), state.visibleImageRect())
    }

    @Test
    fun scaleIsLimited() {
        val state = create()
        state.transform(Offset(500f, 500f), Offset.Zero, 100f)
        assertEquals(10f, state.scale)
        state.transform(Offset(500f, 500f), Offset.Zero, 0.001f)
        assertEquals(1f, state.scale)
        assertEquals(Offset.Zero, state.offset)
    }

    @Test
    fun layoutChangeClampsOffset() {
        val state = create()
        state.transform(Offset(0f, 500f), Offset.Zero, 2f)
        assertEquals(500f, state.offset.x)
        // 画像を回転（縦長になる）：横はちょうど画面いっぱいなのでスクロールできなくなる
        state.updateLayout(Size(1000f, 1000f), IntSize(1000, 2000))
        assertEquals(0f, state.offset.x)
    }
}
