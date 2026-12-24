package io.github.toyota32k.boodroid.data

import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.common.toIterable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

data class MarkInfo(val mark:Int, val label:String, val svgPath:String) {
    constructor(j: JSONObject) :this(
        j.getInt("mark"),
        j.getString("label"),
        j.optString("svg", ""),
    )
}
class MarkList(private val list:List<MarkInfo>) : List<MarkInfo> by list {
    fun isValidMark(m:Int):Boolean {
        return firstOrNull { it.mark == m } != null
    }
    fun isValidMarks(m:List<Int>):Boolean {
        return m.all { isValidMark(it) }
    }

    companion object {
        val emptyList: MarkList = MarkList(emptyList())

        val defaultIcons: Array<Int> = arrayOf(
            R.drawable.ic_star,
            R.drawable.ic_flag,
            R.drawable.ic_heart,
        )

        suspend fun getMarkList(capability: ICapability): MarkList {
            if (capability.supportMark== ReputationSupport.No) {
                return emptyList
            }

            val list = withContext(Dispatchers.IO) {
                val url = capability.baseUrl + "marks"
                val req = Request.Builder()
                    .url(url)
                    .get()
                    .build()

                try {
                    val json = NetClient.executeAndGetJsonAsync(req)
                    val jsonList = json.getJSONArray("marks")
                        ?: throw IllegalStateException("Server Response Null List.")
                    jsonList.toIterable().map { j -> MarkInfo(j as JSONObject) }.toList()
                } catch (e: Throwable) {
                    Data.logger.stackTrace(e)
                    null
                }
            }
            return if (list.isNullOrEmpty()) {
                emptyList
            } else {
                MarkList(list)
            }
        }
    }
}
