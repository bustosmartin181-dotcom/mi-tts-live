package ar.martin.mittslive

import android.content.Context

/** Ajustes guardados en el teléfono. */
class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var user: String
        get() = p.getString("user", "") ?: ""
        set(v) = p.edit().putString("user", v).apply()
    var apiKey: String
        get() = p.getString("apiKey", "") ?: ""
        set(v) = p.edit().putString("apiKey", v).apply()
    var comments: Boolean
        get() = p.getBoolean("comments", true)
        set(v) = p.edit().putBoolean("comments", v).apply()
    var readNames: Boolean
        get() = p.getBoolean("readNames", true)
        set(v) = p.edit().putBoolean("readNames", v).apply()
    var gifts: Boolean
        get() = p.getBoolean("gifts", true)
        set(v) = p.edit().putBoolean("gifts", v).apply()
    var follows: Boolean
        get() = p.getBoolean("follows", true)
        set(v) = p.edit().putBoolean("follows", v).apply()
    var likes: Boolean
        get() = p.getBoolean("likes", true)
        set(v) = p.edit().putBoolean("likes", v).apply()
    var sounds: Boolean
        get() = p.getBoolean("sounds", true)
        set(v) = p.edit().putBoolean("sounds", v).apply()
    var rate: Float
        get() = p.getFloat("rate", 1.0f)
        set(v) = p.edit().putFloat("rate", v).apply()
}
