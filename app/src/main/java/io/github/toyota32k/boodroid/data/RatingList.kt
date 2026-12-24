package io.github.toyota32k.boodroid.data

import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.common.safeGetInt
import io.github.toyota32k.boodroid.common.toIterable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

data class RatingInfo(val rating:Int, val label:String, val svgPath:String) {
    constructor(j: JSONObject) :this(
        j.getInt("rating"),
        j.getString("label"),
        j.optString("svg", ""),
    )
}
class RatingList(private val list: List<RatingInfo>, val default:Int) : List<RatingInfo> by list {
    fun isValidRating(v:Int):Boolean {
        return firstOrNull { it.rating == v } != null
    }

    companion object {
        val emptyList:RatingList = RatingList(emptyList(), 0)

        val defaultIcons: Array<Int> = arrayOf(
            R.drawable.ic_dreadful,
            R.drawable.ic_bad,
            R.drawable.ic_normal,
            R.drawable.ic_good,
            R.drawable.ic_excellent,
        )
        suspend fun getRatingList(capability: ICapability):RatingList {
            if (capability.supportRating== ReputationSupport.No) {
                return emptyList
            }

            return withContext(Dispatchers.IO) {
                val url = capability.baseUrl + "ratings"
                val req = Request.Builder()
                    .url(url)
                    .get()
                    .build()

                try {
                    val json = NetClient.executeAndGetJsonAsync(req)
                    val default = json.safeGetInt("default", 0)
                    val jsonList = json.getJSONArray("ratings")
                        ?: throw IllegalStateException("Server Response Null List.")
                    RatingList(
                        jsonList.toIterable().map { j -> RatingInfo(j as JSONObject) }.toList(),
                        default)
                } catch (e: Throwable) {
                    Data.logger.stackTrace(e)
                    emptyList
                }
            }
        }
    }
}
