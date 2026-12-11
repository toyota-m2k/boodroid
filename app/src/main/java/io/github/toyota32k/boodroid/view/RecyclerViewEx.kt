package io.github.toyota32k.boodroid.view

import android.content.Context
import android.util.AttributeSet
import androidx.annotation.AttrRes
import androidx.annotation.StyleRes
import androidx.recyclerview.widget.RecyclerView
import io.github.toyota32k.boodroid.R
import kotlin.math.min

open class RecyclerViewEx
    @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null, @AttrRes defStyleAttr: Int = 0)
    : RecyclerView(context, attrs, defStyleAttr) {
    var maxWidth:Int = Int.MAX_VALUE
        set(v) {
            if(field!=v) {
                field = v
                requestLayout()
            }
        }
    var maxHeight:Int = Int.MAX_VALUE
        set(v) {
            if(field!=v) {
                field = v
                requestLayout()
            }
        }
    init {
        val a = getContext().obtainStyledAttributes(attrs, R.styleable.RecyclerViewEx)
        try {
            maxWidth = a.getDimensionPixelSize(R.styleable.RecyclerViewEx_maxWidth, Int.MAX_VALUE)
            maxHeight = a.getDimensionPixelSize(R.styleable.RecyclerViewEx_maxHeight, Int.MAX_VALUE)
        } finally {
            a.recycle()
        }
    }
    private fun makeMeasureSpec(spec:Int, max:Int) :Int {
        val mode = MeasureSpec.getMode(spec)
        val size = MeasureSpec.getSize(spec)
        return when(mode) {
            MeasureSpec.EXACTLY -> spec     // 幅が明示的に指定されている場合は、mim/maxより優先しておこう。
            else -> MeasureSpec.makeMeasureSpec(min(size, max), MeasureSpec.AT_MOST)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val modifiedWidthMeasureSpec = makeMeasureSpec(widthMeasureSpec, maxWidth)
        val modifiedHeightMeasureSpec:Int = makeMeasureSpec(heightMeasureSpec, maxHeight)
        if(modifiedWidthMeasureSpec == widthMeasureSpec && modifiedHeightMeasureSpec == heightMeasureSpec) {
            return super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        } else {
            measure(modifiedWidthMeasureSpec, modifiedHeightMeasureSpec)
            setMeasuredDimension(measuredWidth, measuredHeight)
        }
    }

}