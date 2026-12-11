package io.github.toyota32k.boodroid.data

import io.github.toyota32k.boodroid.BooApplication

data class PlayInfoOnHost(val address:String/*key*/, val id:String, val position:Long, val isPlaying:Boolean, val listDate:Long) {
    companion object {
        fun set(address:String, id:String, position:Long, isPlaying:Boolean, listDate:Long) {
            Data.logger.debug("save: $address, $id, $position, $isPlaying")
            val pref = BooApplication.instance.applicationContext.getSharedPreferences("playInfoOnHost", 0)
            pref.edit().apply {
                putString("${address}_id", id)
                putLong("${address}_position", position)
                putBoolean("${address}_playing", isPlaying)
                putLong("date", listDate)
                apply()
            }
        }
        fun get(address:String): PlayInfoOnHost? {
            val pref = BooApplication.instance.applicationContext.getSharedPreferences("playInfoOnHost", 0)
            val id = pref.getString("${address}_id", null) ?: return null
            val position = pref.getLong("${address}_position", 0L)
            val isPlaying = pref.getBoolean("${address}_playing", true)
            val lastDate = pref.getLong("date", 0L)
            return PlayInfoOnHost(address, id, position, isPlaying, lastDate)
        }
        fun updateAddress(oldAddress:String, newAddress:String) {
            if (oldAddress == newAddress) return
            val prev = get(oldAddress) ?: return
            val next = prev.copy(address = newAddress)
            set(next.address, next.id, next.position, next.isPlaying, next.listDate)
            remove(oldAddress)
        }

        fun remove(address:String) {
            val pref = BooApplication.instance.applicationContext.getSharedPreferences("playInfoOnHost", 0)
            pref.edit().apply {
                remove("${address}_id")
                remove("${address}_position")
                apply()
            }
        }
    }
}
