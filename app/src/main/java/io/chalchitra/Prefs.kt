package io.chalchitra

import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("p", Context.MODE_PRIVATE)

    var autoOn: Boolean
        get() = sp.getBoolean("auto", false)
        set(v) = sp.edit().putBoolean("auto", v).apply()

    /** Minutes between changes. */
    var interval: Int
        get() = sp.getInt("iv", 360)
        set(v) = sp.edit().putInt("iv", v).apply()

    var sources: Set<String>
        get() = sp.getStringSet("src", null)?.toSet() ?: setOf("bing", "wh-dark")
        set(v) = sp.edit().putStringSet("src", v).apply()

    /** 0 = home, 1 = lock, 2 = both. */
    var autoTarget: Int
        get() = sp.getInt("tg", 2)
        set(v) = sp.edit().putInt("tg", v).apply()

    /** Free key from pixabay.com/api/docs, entered by the user. Never hardcoded. */
    var pixabayKey: String
        get() = sp.getString("pxk", "")!!.trim()
        set(v) = sp.edit().putString("pxk", v.trim()).apply()

    var showReddit: Boolean
        get() = sp.getBoolean("rd", false)
        set(v) = sp.edit().putBoolean("rd", v).apply()

    var dimOn: Boolean
        get() = sp.getBoolean("dim", true)
        set(v) = sp.edit().putBoolean("dim", v).apply()

    var dimStrength: Int
        get() = sp.getInt("ds", 55)
        set(v) = sp.edit().putInt("ds", v).apply()

    /** Ignore the source chips and pick from everything, one random kind at a time. */
    var autoRandom: Boolean
        get() = sp.getBoolean("rnd", false)
        set(v) = sp.edit().putBoolean("rnd", v).apply()

    /** 0 = Puja (follows system), 1 = Material You (default on Android 12+), 2 = AMOLED black. */
    var theme: Int
        get() = sp.getInt("th", if (android.os.Build.VERSION.SDK_INT >= 31) 1 else 0)
        set(v) = sp.edit().putInt("th", v).apply()

    var autoUpdate: Boolean
        get() = sp.getBoolean("au", true)
        set(v) = sp.edit().putBoolean("au", v).apply()

    var updateWifiOnly: Boolean
        get() = sp.getBoolean("uw", true)
        set(v) = sp.edit().putBoolean("uw", v).apply()

    var useShizuku: Boolean
        get() = sp.getBoolean("sz", false)
        set(v) = sp.edit().putBoolean("sz", v).apply()

    var lastUpdateCheck: Long
        get() = sp.getLong("uc", 0L)
        set(v) = sp.edit().putLong("uc", v).apply()

    /** Saved wallpapers, newest first. Stored as a JSON array; no database for a few dozen rows. */
    fun favs(): List<Wall> = try {
        val a = org.json.JSONArray(sp.getString("fav", "[]"))
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Wall(o.getString("i"), o.getString("t"), o.getString("th"), o.getString("f"))
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun isFav(id: String) = favs().any { it.id == id }

    /** Returns true if the wall is now a favourite. */
    fun toggleFav(w: Wall): Boolean {
        val cur = favs()
        val now = cur.none { it.id == w.id }
        val next = if (now) listOf(w) + cur else cur.filter { it.id != w.id }
        val a = org.json.JSONArray()
        next.forEach {
            a.put(org.json.JSONObject().put("i", it.id).put("t", it.title).put("th", it.thumb).put("f", it.full))
        }
        sp.edit().putString("fav", a.toString()).apply()
        return now
    }

    private val seen: List<String>
        get() = sp.getString("seen", "")!!.split(',').filter { it.isNotEmpty() }

    fun isSeen(id: String) = id in seen

    fun markSeen(id: String) {
        val l = (seen + id).takeLast(200)
        sp.edit().putString("seen", l.joinToString(",")).apply()
    }
}
