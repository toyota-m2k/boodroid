package io.github.toyota32k.boodroid.data

import androidx.annotation.StringRes
import io.github.toyota32k.boodroid.R

/**
 * 動画リストの取得元
 * @param v サーバーに渡す値（設定の保存にも使う）
 */
enum class SourceType(val v:Int, @param:StringRes val labelId:Int) {
    DB(0, R.string.src_db),
    LISTED(1, R.string.src_listed),
    SELECTED(2, R.string.src_selected);

    companion object {
        fun valueOf(v: Int, def: SourceType = DB): SourceType {
            return entries.find { it.v == v } ?: def
        }
    }
}

object VideoItemFilter {

    private fun getQueryString(settings:Settings, date:Long, authToken:String?):String {
        val qb = QueryBuilder()
        if(authToken!=null) {
            qb.add("auth", authToken)
        }
        qb.add("f", "vap")    // Video|Audio
        if(settings.sourceType!=SourceType.DB) {
            qb.add("s", settings.sourceType.v)
        } else {
            val sos = settings.settingsOnActiveHost
            if (sos.minRating != 0) {
                qb.add("r", sos.minRating)
            }
            if (sos.marks.isNotEmpty()) {
                qb.add("m", sos.marks.joinToString(".") { "$it" })
            }
            if (sos.category.isNotEmpty() && sos.category != "All") {
                qb.add("c", sos.category)
            }
        }
        if(date>0) {
            qb.add("d","$date")
        }
        return qb.queryString
    }

    fun urlWithQueryString(settings: Settings, date:Long, authToken: String?) : String {
        val query = getQueryString(settings, date, authToken)
        return if(query.isNotEmpty()) {
            "${settings.baseUrl}list?${query}"
        } else {
            "${settings.baseUrl}list"
        }
    }

}