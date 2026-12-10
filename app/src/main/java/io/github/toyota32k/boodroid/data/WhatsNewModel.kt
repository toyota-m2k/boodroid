package io.github.toyota32k.boodroid.data

import io.github.toyota32k.binder.list.ObservableList
import io.github.toyota32k.boodroid.common.toIterable
import io.github.toyota32k.boodroid.data.VideoListSource.Companion.getChapters
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.boodroid.viewmodel.MainViewModel
import io.github.toyota32k.boodroid.viewmodel.MainViewModel.Companion.logger
import io.github.toyota32k.utils.FlowableEvent
import io.github.toyota32k.utils.UtResetableEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import kotlin.time.Duration.Companion.seconds

class WhatsNewModel {
    data class WNItem(val id:String, val name:String) {
        companion object {
            fun fromJson(j: JSONObject):WNItem? {
                return try {
                    WNItem(j.getString("id"), j.getString("name"))
                } catch (e:Throwable) {
                    logger.error(e)
                    null
                }
            }
        }
    }
    val whatsNewList = ObservableList<WNItem>()
    val hasNewItems = MutableStateFlow<Boolean>(false)
    private var checker: Checker? = null
    private class Checker(val hostName:String, initialDate:Long, val updateItems:(Checker, List<WNItem>)->Unit) {
        companion object {
            val coolingTime = 30.seconds
        }
        var lastDate = initialDate
        val isSupported get() = AppViewModel.instance.capability.value.diff
        private var job: Job? = null
        override fun equals(other: Any?): Boolean {
            if (other !is Checker) return false
            return other.hostName == hostName
        }

        fun cancel() {
            job?.cancel()
            job = null
        }

        fun kick(onChanged:suspend (hostName:String)->Long?):Checker {
            if (!isSupported) return this
            job = CoroutineScope(Dispatchers.IO).launch {
                while (isActive) {
                    delay(coolingTime)
                    if (checkNewItems(lastDate)) {
                        val nextDate = onChanged(hostName) ?: continue
                        lastDate = nextDate
                    }
                }
            }
            return this
        }

        private suspend fun checkNewItems(date:Long):Boolean {
            if (!isSupported) {
                // このサーバーは diff/check をサポートしていない
                return false
            }
            val url = AppViewModel.url.check(date)
            val req = Request.Builder()
                .url(url)
                .get()
                .build()
            return try {
                val json = NetClient.executeAndGetJsonAsync(req)
                if (json.getString("update") == "1") {
                    val updated = json.getString("update") == "1"
                    if (updated) {
                        val jsonList = json.getJSONArray("list").toIterable()
                        withContext(Dispatchers.Main) {
                            updateItems(this@Checker, jsonList.mapNotNull { WNItem.fromJson(it as JSONObject) })
                        }
                    }
                    updated
                } else {
                    false
                }
            } catch(e:Throwable) {
                NetClient.logger.stackTrace(e)
                return false
            }
        }

        override fun hashCode(): Int {
            var result = lastDate.hashCode()
            result = 31 * result + hostName.hashCode()
            result = 31 * result + updateItems.hashCode()
            result = 31 * result + job.hashCode()
            result = 31 * result + isSupported.hashCode()
            return result
        }

    }

    fun reset() {
        synchronized(this) {
            whatsNewList.clear()
            hasNewItems.value = false
        }
    }

    fun resetOne(id:String) {
        synchronized(this) {
            whatsNewList.removeAll { it.id == id }
            if (whatsNewList.isEmpty()) {
                hasNewItems.value = false
            }
        }
    }

    fun cancel() {
        synchronized(this) {
            reset()
            checker?.cancel()
            checker = null
        }
    }

    private fun onNewItems(caller:Checker, list:List<WNItem>) {
        synchronized(this) {
            if (caller != checker||list.isEmpty()) return
            whatsNewList.addAll(list)
            hasNewItems.value = whatsNewList.isNotEmpty()
        }
    }

    fun kick(hostName:String, initialDate:Long, onChanged:suspend (hostName:String)->Long?) {
        synchronized(this) {
            if (checker?.hostName == hostName) {
                checker?.lastDate = initialDate
            }
            checker?.cancel()
            checker = Checker(hostName, initialDate, ::onNewItems).apply {
                kick(onChanged)
            }
        }
    }

}