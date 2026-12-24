package io.github.toyota32k.boodroid.viewmodel

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModel
import io.github.toyota32k.boodroid.BooApplication
import io.github.toyota32k.boodroid.compose.wallpaper.ImageZoomState
import io.github.toyota32k.boodroid.dialog.WallpaperDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.createDocument
import io.github.toyota32k.compose.dialog.showConfirmMessageBox
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.utils.android.RefBitmap
import io.github.toyota32k.utils.android.RefBitmap.Companion.toRef
import io.github.toyota32k.utils.android.RefBitmapHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 画像（スナップショット、または外部アプリから送られた画像）を、切り抜いて保存・壁紙に設定する画面の ViewModel。
 * 画面は回転すると作り直されるので、処理はすべてここで行い、終わったら [finished] で知らせる。
 */
class WallpaperViewModel : ViewModel() {
    private val logger = UtLog("WP", BooApplication.logger)
    private val context: Context get() = BooApplication.instance

    private var source: RefBitmap? by RefBitmapHolder()
    private var fileName: String? = null
    private var rotation = 0    // degree

    /**
     * 表示する画像。回転した画像は（描画中かもしれないので）recycle() せず、GC に任せる。
     */
    val bitmap = MutableStateFlow<Bitmap?>(null)
    val zoomState = ImageZoomState()
    val showToolbar = MutableStateFlow(true)
    val busy = MutableStateFlow(false)
    /** true になったら画面を閉じる */
    val finished = MutableStateFlow(false)

    /** @return 表示する画像がなければ false */
    fun prepare(intent: Intent): Boolean {
        if (source != null) return true
        val src = if (intent.action == Intent.ACTION_SEND) {
            loadSharedImage(intent)
        } else {
            fileName = intent.getStringExtra(Intent.EXTRA_TEXT)
            AppViewModel.instance.wallpaperSourceBitmap
        } ?: return false
        source = src
        AppViewModel.instance.wallpaperSourceBitmap = null
        bitmap.value = src.bitmap
        return true
    }

    /** 外部アプリから「送る」られた画像を読み込む */
    private fun loadSharedImage(intent: Intent): RefBitmap? {
        if (intent.type?.startsWith("image/") == false) return null
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return null
        return try {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }?.toRef()
        } catch (e: Throwable) {
            logger.error(e)
            null
        }
    }

    fun toggleToolbar() {
        showToolbar.value = !showToolbar.value
    }

    fun rotateRight() = rotate(90)
    fun rotateLeft() = rotate(270)

    private fun rotate(degree: Int) {
        val src = source ?: return
        rotation = (rotation + degree) % 360
        bitmap.value = if (rotation == 0) src.bitmap else {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            Bitmap.createBitmap(src.bitmap, 0, 0, src.width, src.height, matrix, true)
        }
    }

    /** 使いみちを選んで、保存または壁紙に設定する */
    fun apply() {
        val src = source ?: return
        UtComposeTask.launch("Set Wallpaper") {
            val options = createViewModel<WallpaperDialog.WallpaperDialogViewModel>()
            if (!showDialog(WallpaperDialog()).status.ok) return@launch
            // 処理中に画面が閉じられても、画像が recycle() されないようにする
            src.addRef()
            val error = try {
                val image = bitmap.value ?: return@launch
                val crop = zoomState.visibleImageRect()?.let { Rect(it.left, it.top, it.right, it.bottom) }
                if (options.saveFile.value) {
                    val name = fileName?.takeIf { it.isNotEmpty() } ?: defaultFileName()
                    val uri = createDocument(name, "image/jpeg") ?: return@launch
                    runBusy { saveAsJpeg(image.crop(crop), uri) }
                } else {
                    var flags = 0
                    if (options.lockScreen.value) flags = flags or WallpaperManager.FLAG_LOCK
                    if (options.homeScreen.value) flags = flags or WallpaperManager.FLAG_SYSTEM
                    runBusy {
                        if (options.useCropHint.value) {
                            // 画像全体を渡し、見えている範囲はヒントとして指定する
                            setWallpaper(image, crop, flags)
                        } else {
                            setWallpaper(image.crop(crop), null, flags)
                        }
                    }
                }
            } finally {
                src.release()
            }
            if (error == null) {
                finished.value = true
            } else {
                showConfirmMessageBox(null, error.message ?: error.toString())
            }
        }
    }

    /** 時間のかかる処理を、進捗リングを出して実行する。失敗したら、その例外を返す。 */
    private suspend fun runBusy(action: () -> Unit): Throwable? {
        busy.value = true
        return try {
            withContext(Dispatchers.IO) { action() }
            null
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            logger.error(e)
            e
        } finally {
            busy.value = false
        }
    }

    private fun Bitmap.crop(rect: Rect?): Bitmap =
        if (rect == null) this else Bitmap.createBitmap(this, rect.left, rect.top, rect.width(), rect.height())

    private fun setWallpaper(image: Bitmap, cropHint: Rect?, flags: Int) {
        WallpaperManager.getInstance(context).setBitmap(image, cropHint, true, flags)
    }

    private fun saveAsJpeg(image: Bitmap, uri: Uri) {
        val stream = context.contentResolver.openOutputStream(uri) ?: throw IOException("cannot open $uri")
        stream.use {
            if (!image.compress(Bitmap.CompressFormat.JPEG, 100, it)) throw IOException("cannot save the image.")
        }
    }

    private fun defaultFileName(): String =
        "img-${SimpleDateFormat("yyyy.MM.dd-HH.mm.ss", Locale.US).format(Date())}.jpg"

    override fun onCleared() {
        source = null
        super.onCleared()
    }
}
