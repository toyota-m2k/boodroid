package io.github.toyota32k.boodroid.dialog

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.annotation.ColorInt
import io.github.toyota32k.binder.command.LiteUnitCommand
import io.github.toyota32k.binder.command.bindCommand
import io.github.toyota32k.binder.headlessBinding
import io.github.toyota32k.binder.observe
import io.github.toyota32k.binder.recyclerViewBinding
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.data.WhatsNewModel
import io.github.toyota32k.boodroid.databinding.DialogWhatsNewBinding
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.boodroid.viewmodel.MainViewModel
import io.github.toyota32k.boodroid.viewmodel.RatingViewModel
import io.github.toyota32k.dialog.UtDialogEx
import io.github.toyota32k.dialog.UtDialogHelper
import io.github.toyota32k.dialog.task.UtDialogViewModel
import io.github.toyota32k.dialog.task.UtImmortalTask
import io.github.toyota32k.dialog.task.createViewModel
import io.github.toyota32k.dialog.task.getViewModel
import io.github.toyota32k.utils.NamedMutex
import io.github.toyota32k.utils.android.getAttrColor
import io.github.toyota32k.utils.android.getAttrColorAsDrawable

class WhatsNewDialog : UtDialogEx() {
    class ViewModel : UtDialogViewModel() {
        lateinit var whatsNewModel: WhatsNewModel
    }

    private lateinit var controls: DialogWhatsNewBinding
    private val viewModel by lazy { getViewModel<ViewModel>() }

    @ColorInt private var normalTextColor: Int = Color.WHITE
    @ColorInt private var selectedTextColor:Int = Color.BLACK
    private lateinit var normalColor: Drawable
    private lateinit var selectedColor: Drawable

    override fun preCreateBodyView() {
        context.theme!!.apply {
            normalColor = getAttrColorAsDrawable(com.google.android.material.R.attr.colorSurface, Color.WHITE)
            normalTextColor = getAttrColor(com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
            selectedColor = getAttrColorAsDrawable(com.google.android.material.R.attr.colorSecondary, Color.BLUE)
            selectedTextColor = getAttrColor(com.google.android.material.R.attr.colorOnSecondary, Color.WHITE)
        }

        title = "What's New"
        draggable = true
        widthOption = WidthOption.LIMIT(350)
        heightOption = HeightOption.COMPACT
        gravityOption = GravityOption.CENTER
        noFooter = true
        useCompactCloseButton = true
    }

    private fun setSelectionColor(textView: TextView, selected: Boolean) {
        if(selected) {
            textView.background = selectedColor
            textView.setTextColor(selectedTextColor)
        } else {
            textView.background = normalColor
            textView.setTextColor(normalTextColor)
        }
    }

    override fun createBodyView(savedInstanceState: Bundle?, inflater: IViewInflater): View {
        controls = DialogWhatsNewBinding.inflate(inflater.layoutInflater).apply {
            binder
                .owner(requireActivity())
                .recyclerViewBinding(whatsNewList) {
                    options(
                        list=viewModel.whatsNewModel.whatsNewList,
                        itemLayoutId = R.layout.list_item_video,
                        fixedSize = false,  // アイテム追加時に高さを再計算させる
                        bindView = {itemBinder,view,item->
                            val textView = view.findViewById<TextView>(R.id.video_item_text).apply { text = item.name }
                            setSelectionColor(textView, false)
                            itemBinder.bindCommand(LiteUnitCommand {
                                setSelectionColor(textView, true)
                                AppViewModel.instance.videoListSource?.goto(item.id)
                            }, view, textView)
                        })
                }
                .headlessBinding(viewModel.whatsNewModel.hasNewItems) {
                    if (it == false) {
                        onPositive()
                    }
                }
        }
        return controls.root
    }

    companion object {
        fun showDialog(mainViewModel: MainViewModel) {
            val taskName = this::class.java.name
            if (NamedMutex.isLocked(taskName)) {
                return
            }
            UtImmortalTask.launchTask(taskName) {
                createViewModel<ViewModel> { whatsNewModel = mainViewModel.whatsNew }
                showDialog(taskName) { WhatsNewDialog() }
            }
        }
    }
}